# Development

## Building

```bash
./gradlew assembleSideloadDebug
# APK at app/build/outputs/apk/sideload/debug/app-sideload-debug.apk
```

## Tests

```bash
./gradlew test                    # unit tests (JVM, Robolectric; no emulator)
./gradlew verifyRoborazziSideloadDebug    # icon and screen goldens: fails on any visual change
./gradlew lintSideloadDebug               # lint against app/lint-baseline.xml; new errors fail
```

The icon goldens live in `app/src/test/screenshots/`, the screen goldens in `app/src/test/screenshots/screens/`: every screen in four situations (healthy, problems, no server, no access), dark and light, plus three at font scale 1.3. Re-record them with `./gradlew recordRoborazziSideloadDebug` only when a visual change is intended, and look at the new images before committing them. The list of screens is `app/src/test/java/com/cashpilot/android/board/Screens.kt`; the same list drives the accessibility checks in `AccessibilityTest`.

CI (`.github/workflows/ci.yml`) runs on pull requests and pushes to `main` that touch the app or the Gradle files: a check for credentials written into tracked files (`scripts/check-no-committed-credentials.sh`), the tests of both flavours with coverage of the sideload build (`./gradlew jacocoTestReport testPlayDebugUnitTest`, sent to Codecov), the goldens, and on a PR an unsigned release build of each flavour.

## Releases

The version lives in `gradle.properties` (`VERSION_NAME`, `VERSION_CODE`). Pushing a `v*` tag runs `.github/workflows/release.yml`, which builds the signed `app-release.apk` (the sideload flavour) and `app-release.aab` (the play flavour) and attaches both to a GitHub release.

## Flavours

`sideload` is the APK on GitHub Releases, and the build F-Droid uses once it lists the app. `play` is the Google Play bundle, not published yet. The sideload build keeps the application ID `com.cashpilot.android`, so an APK update installs over 1.x. The play build uses `club.cashpilot.android`, because Google Play reports `com.cashpilot.android` as already in use. The play build also leaves out the earning apps Google Play does not carry or Play Protect removes (`app/src/sideload/java/.../model/FlavourApps.kt`). It also sets `SUPPORT_LINKS` to false, which hides the donation links in Settings > About. The release workflow derives the version code from the tag (`1.2.3` becomes `10203`).

## Documentation

The site is built with [Zensical](https://zensical.org/) from `docs/` and `zensical.toml`. To build it:

```bash
python3 -m venv .venv && . .venv/bin/activate
pip install -r docs/requirements-docs.txt
python -m zensical build --clean --strict
python -I .github/scripts/site-check.py site
```

The Docs check runs the same two steps on every pull request. The strict build fails on a broken link or anchor; `site-check.py` fails on what the build lets through: a page left out of the nav, a nav entry for a missing file, a missing image, a link rooted at `/`. `python -m zensical serve` previews the site locally. `docs/research/` holds working notes, read on GitHub and never published.

## Stack

- Kotlin and Jetpack Compose
- Ktor HTTP client
- Kotlinx Serialization
- DataStore Preferences
- WorkManager (planned: periodic sync while the app is in the background)
- Material 3 with dynamic colour
