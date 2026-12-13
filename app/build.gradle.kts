plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.roborazzi)
    id("jacoco")
}

android {
    namespace = "com.cashpilot.android"
    // Android 17 minor release 37.1. Compose 1.13 (BOM 2026.11.01) refuses to
    // build against 37.0 (checkDebugAarMetadata). AGP 9 syntax for minor levels.
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.cashpilot.android"
        minSdk = 26 // Android 8.0 — NotificationListenerService, NetworkStatsManager
        targetSdk = 36

        versionCode = (findProperty("VERSION_CODE") as String).toInt()
        versionName = findProperty("VERSION_NAME") as String

        // Settings > About links GitHub Sponsors and Buy Me a Coffee. Google Play's
        // Payments policy refuses links to donations outside Play billing, so a build
        // for Play sets this to false.
        buildConfigField("boolean", "SUPPORT_LINKS", "true")
    }

    // Two builds from one source tree, told apart by which earning apps they
    // watch (src/<flavour>/.../model/FlavourApps.kt and the package queries in
    // src/<flavour>/AndroidManifest.xml) and by SUPPORT_LINKS.
    //
    // - sideload: the APK on GitHub Releases and F-Droid. It watches every
    //   Android earner in the catalogue, including apps Google Play does not
    //   carry or Play Protect removes (Honeygain, UpRock and others).
    // - play: the AAB for Google Play. It leaves those apps out, because a
    //   Play-listed app that sends people to install them puts its review at
    //   risk.
    //
    // The sideload build keeps applicationId com.cashpilot.android, or the
    // people who installed 1.x from GitHub, F-Droid or IzzyOnDroid could not
    // update. The play build is club.cashpilot.android, because Google Play
    // reports com.cashpilot.android as already in use and never frees a
    // package name (PUBLISHING.md). ApplicationIdTest checks both.
    flavorDimensions += "channel"
    productFlavors {
        create("sideload") {
            dimension = "channel"
            isDefault = true
        }
        create("play") {
            dimension = "channel"
            applicationId = "club.cashpilot.android"
            buildConfigField("boolean", "SUPPORT_LINKS", "false")
        }
    }

    dependenciesInfo {
        // F-Droid: strip the Google-encrypted dependency metadata block.
        includeInApk = false
        includeInBundle = false
    }

    signingConfigs {
        create("release") {
            val keystorePath = findProperty("CASHPILOT_KEYSTORE_PATH") as String?
                ?: System.getenv("CASHPILOT_KEYSTORE_PATH")
            val keystorePass = findProperty("CASHPILOT_KEYSTORE_PASSWORD") as String?
                ?: System.getenv("CASHPILOT_KEYSTORE_PASSWORD")
            val keyAliasValue = findProperty("CASHPILOT_KEY_ALIAS") as String?
                ?: System.getenv("CASHPILOT_KEY_ALIAS")
            val keyPass = findProperty("CASHPILOT_KEY_PASSWORD") as String?
                ?: System.getenv("CASHPILOT_KEY_PASSWORD")

            if (keystorePath != null && keystorePass != null && keyAliasValue != null && keyPass != null) {
                storeFile = file(keystorePath)
                storePassword = keystorePass
                keyAlias = keyAliasValue
                keyPassword = keyPass
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            val releaseConfig = signingConfigs.findByName("release")
            if (releaseConfig?.storeFile != null) {
                signingConfig = releaseConfig
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }

    lint {
        baseline = file("lint-baseline.xml")
        // Lint already DETECTS an orphaned drawable or string, but as a warning,
        // and the project's rule is that only new lint ERRORS are fatal. So
        // detection worked and nothing acted on it: a deliberately orphaned
        // drawable survived both testDebugUnitTest and lintDebug, and two dead
        // strings had already accumulated (CashPilot-android-xuc).
        error += "UnusedResources"
    }

    packaging {
        jniLibs {
            // Package prebuilt native libraries exactly as the dependency ships
            // them. AGP strips debug symbols from .so files only when it finds an
            // NDK, so a builder with one (GitHub's ubuntu runner) and a builder
            // without one (F-Droid, a plain container) produced different
            // lib/*/libdatastore_shared_counter.so and the APKs never matched.
            // Keeping the symbols makes the packaging the same everywhere.
            keepDebugSymbols += "**/*.so"
        }
    }

    buildFeatures {
        buildConfig = true
        compose = true
    }

    testOptions {
        unitTests {
            // Robolectric needs the merged resources and the manifest to inflate
            // anything; without this every screenshot test fails at startup with
            // a resource-not-found rather than a diff.
            isIncludeAndroidResources = true
        }
    }
}

dependencies {
    // Keep Play Services out of the GitHub and F-Droid APK.
    "playImplementation"(libs.play.review)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.work.runtime.ktx)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)

    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.serialization.kotlinx.json)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.conscrypt.android)
    implementation(libs.bouncycastle.prov)

    debugImplementation(libs.androidx.ui.tooling)

    testImplementation("org.junit.jupiter:junit-jupiter:5.14.5")
    testImplementation("org.junit.jupiter:junit-jupiter-params:5.14.5")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")

    // Screenshot tests. Robolectric and the Compose test rule are JUnit4-only,
    // and this module runs on the JUnit5 platform -- so the vintage engine is
    // what lets both live in one source set. Without it the JUnit4 tests are
    // silently NOT RUN, which looks exactly like passing.
    testImplementation(libs.junit4)
    testRuntimeOnly("org.junit.vintage:junit-vintage-engine:5.14.5")
    testImplementation(libs.robolectric)
    testImplementation(libs.bouncycastle.pkix)
    testImplementation(libs.androidx.work.testing)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.junit.rule)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}

tasks.withType<Test> {
    useJUnitPlatform()

    // The golden images are INPUTS to the tests that compare against them.
    //
    // Without this Gradle has no idea they exist, so editing, deleting or adding
    // a golden leaves `testDebugUnitTest` UP-TO-DATE and the run passes in
    // seconds without executing anything. Caught by a negative control: adding a
    // stray PNG and deleting a real one BOTH "passed", in twelve seconds, and
    // only `--rerun-tasks` revealed the assertions were fine and the task had
    // simply been skipped.
    //
    // CI starts from a fresh checkout so it always ran; this is what makes the
    // gate trustworthy locally too, which is where the icon migration will
    // actually be done.
    inputs.dir(layout.projectDirectory.dir("src/test/screenshots"))
        .withPropertyName("roborazziGoldens")
        .withPathSensitivity(PathSensitivity.RELATIVE)

    // SettingsLinksTest reads the site config and the privacy page, so a change
    // to either must rerun the tests.
    inputs.files(rootProject.file("zensical.toml"), rootProject.file("docs/privacy.md"))
        .withPropertyName("privacyPage")
        .withPathSensitivity(PathSensitivity.RELATIVE)

    // BoardTest checks the listing copy as well as the in-app strings.
    inputs.files(fileTree(rootProject.file("fastlane/metadata/android")) { include("*/*.txt") })
        .withPropertyName("storeListingCopy")
        .withPathSensitivity(PathSensitivity.RELATIVE)

    // StoreScreenshotRulesTest reads the store screenshots, so a changed image
    // must rerun the tests. Only the phoneScreenshots folders: a text edit in
    // the listing does not.
    inputs.files(
        fileTree(rootProject.file("fastlane/metadata/android")) {
            include("*/images/phoneScreenshots/**")
        },
    )
        .withPropertyName("storeScreenshotFiles")
        .withPathSensitivity(PathSensitivity.RELATIVE)

    // STORE_SCREENSHOTS=1 makes StoreScreenshots write the store images (see
    // PUBLISHING.md). The test writes files Gradle does not track as outputs,
    // so with it on the task always runs and is never taken from the cache.
    val storeScreenshots = providers.environmentVariable("STORE_SCREENSHOTS").map { it == "1" }.orElse(false)
    inputs.property("storeScreenshots", storeScreenshots)
    outputs.upToDateWhen { !storeScreenshots.get() }
    outputs.cacheIf { !storeScreenshots.get() }

    // CATALOG_DRIFT=1 turns on KnownAppsTest's catalog check, which reads the web
    // catalog over the network. Gradle does not see an environment variable, so
    // an earlier run without it would leave the task UP-TO-DATE and the check
    // would never run. With it on, the task always runs and is never taken from
    // the build cache, because the catalog can change between two runs.
    // A failed test prints its assertion message. Gradle's default prints only
    // the exception class, so the drift run that opened issue #119 said
    // "AssertionFailedError at KnownAppsTest.kt:136" and never named the app
    // whose link had changed, although the test's message does.
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }

    val catalogDrift = System.getenv("CATALOG_DRIFT") == "1"
    inputs.property("catalogDrift", catalogDrift)
    if (catalogDrift) {
        outputs.upToDateWhen { false }
        outputs.cacheIf { false }
    }
}

tasks.register<JacocoReport>("jacocoTestReport") {
    // Coverage of the sideload build, the one users run today. The play build's
    // tests still run in CI (testPlayDebugUnitTest); only its coverage is not
    // merged. Play also has its own review integration.
    dependsOn("testSideloadDebugUnitTest")

    reports {
        xml.required.set(true)
        html.required.set(false)
    }

    val excludes = listOf(
        "**/R.class", "**/R\$*.class", "**/BuildConfig.class",
        // Android framework classes (require instrumented tests, not unit tests)
        // Composables: covered by the screen goldens and accessibility tests,
        // which JaCoCo does not count as line coverage.
        "**/ui/board/*Screen*", "**/ui/board/*ScreensKt*", "**/ui/board/KitKt*",
        "**/ui/board/OnboardingKt*", "**/ui/board/BoardAppKt*",
        "**/ui/theme/*",
        "**/ui/MainActivity*",
        "**/ui/MainViewModel.class",
        "**/ui/MainViewModel\$*.class",
        "**/service/AppDetector*",
        // AppNotificationListener instance methods require Android NotificationListenerService;
        // only the Companion (static helper methods) is unit-testable
        "**/service/AppNotificationListener.class",
        "**/service/AppNotificationListenerKt.class",
        "**/util/SettingsStore*",
        "**/CashPilotApp*",
    )
    val javaClasses = fileTree("${layout.buildDirectory.get()}/intermediates/javac/sideloadDebug") {
        exclude(excludes)
    }
    // AGP 9's built-in Kotlin writes here, not to tmp/kotlin-classes/; the old
    // path matched nothing, so the report counted no class at all.
    val kotlinClasses = fileTree("${layout.buildDirectory.get()}/intermediates/built_in_kotlinc/sideloadDebug/compileSideloadDebugKotlin/classes") {
        exclude(excludes)
    }

    classDirectories.setFrom(files(javaClasses, kotlinClasses))
    sourceDirectories.setFrom(files("src/main/java", "src/main/kotlin", "src/sideload/java"))
    executionData.setFrom(fileTree(layout.buildDirectory) {
        include("jacoco/testSideloadDebugUnitTest.exec")
    })
}
