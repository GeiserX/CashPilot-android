# Publishing CashPilot for Android

Where the app is published, what each channel still needs, and how a release
reaches each one. The listed name is **CashPilot**, package
`com.cashpilot.android`.

## Where it stands

| Channel | State | What ships there |
|---|---|---|
| GitHub Releases | **Live.** Every `vX.Y.Z` tag. | `app-release.apk` and `app-release.aab`, signed with our release key |
| F-Droid | **In review.** fdroiddata MR !56196, recipe at 1.1.0 (10100). | Our signed APK, after F-Droid's own build matches it byte for byte |
| IzzyOnDroid | **Not requested.** | Would be our signed APK from GitHub Releases |
| Google Play | **Blocked.** The developer account exists, but Play reports `com.cashpilot.android` as already in use. | The AAB, re-signed by Google (Play App Signing) |

## What a release does

1. Bump `VERSION_NAME` and `VERSION_CODE` in `gradle.properties` in a PR
   (`VERSION_CODE` = major*10000 + minor*100 + patch). In the same PR, add the
   version's entry to `CHANGELOG.md` and
   `fastlane/metadata/android/<locale>/changelogs/<versionCode>.txt` for every
   locale. `release.yml` fails a tag that has no `CHANGELOG.md` entry.
2. Push the tag. `release.yml` refuses a tag that disagrees with
   `gradle.properties`, writes the release notes from `CHANGELOG.md`, builds
   both files with the release key and publishes the GitHub release.
3. F-Droid, once listed, picks the tag up by itself: the recipe has
   `UpdateCheckMode: Tags` and `AutoUpdateMode: Version`, and reads the version
   from `gradle.properties` at the tag. Until then, bump the MR by hand (below).
4. Google Play, once created, gets the AAB by hand in Play Console.

## Store text and graphics

`fastlane/metadata/android/` is the one source for F-Droid, IzzyOnDroid and the
Play listing. `en-US/` holds the title, short and full descriptions, the 512x512
icon, the 1024x500 feature graphic and five phone screenshots. Twenty locales,
`en-US` included, have their own text and changelogs. The screenshots show sample data only.

## F-Droid

The recipe is `fdroid/com.cashpilot.android.yml`. It is a copy of
`metadata/com.cashpilot.android.yml` in the MR branch, so change both together.

- **Reproducible build.** `Binaries` points at our GitHub release APK and
  `AllowedAPKSigningKeys` holds our certificate's SHA-256. F-Droid builds the
  tag, copies our signature onto its build, and publishes our APK only when the
  two are identical. Users can then move between the F-Droid, IzzyOnDroid and
  GitHub installs without uninstalling. If a build ever stops matching, we can
  drop both keys and let F-Droid sign. Users then lose that freedom to switch,
  and existing F-Droid users cannot get it back.
- **Anti-feature.** `NonFreeAdd`: the install button of an app you do not have
  opens its sign-up page. Every install link carries our referral code, and
  those apps are not free software.
- **Dependency info block.** Off in `app/build.gradle.kts`
  (`dependenciesInfo`), because F-Droid's scanner rejects it.

To bump the MR to a new release before it is merged:

1. In the fork's MR branch, set `versionName`, `versionCode`, the tag's full
   commit sha in `commit:`, `CurrentVersion` and `CurrentVersionCode`. Keep one
   build entry only. Reviewers ask for the latest version alone.
2. Push. The MR pipeline runs `fdroid lint`, `checkupdates` and `fdroid build`,
   and the build job fails if our APK and F-Droid's differ.
3. Copy the file to `fdroid/com.cashpilot.android.yml` here.
4. Answer reviewers within days. The first MR, !35850, closed for inactivity.

Once the MR is merged, the app appears at
https://f-droid.org/packages/com.cashpilot.android/ after the next index run,
usually within a few days.

## IzzyOnDroid

IzzyOnDroid ships the APK from our GitHub release, so it needs no build recipe.
A request is an issue with the "App Inclusion Request" form. The form asks for
the source link, licence, categories, a summary, a description and build
instructions. It also asks how AI tools were used in development.

- Issues: https://codeberg.org/IzzyOnDroid/repodata/issues
- Inclusion policy: https://izzyondroid.org/docs/general/AppInclusionPolicy/

## Google Play

**The package name is taken on Play.** On 2026-11-29 Play Console refused
`com.cashpilot.android` with "this package name is already in use". No app with
it is public on Play, and the account holds no such app. Play never frees a
package name, so the Play build needs either that name back from whoever
registered it or its own `applicationId`.

The app goes in the existing personal developer account. That account is newer
than November 2023, so each new app must pass a closed test first. At least 12
testers must stay opted in for 14 days in a row. Then we request production
access. Recruit
the testers before anything else, because the 14 days start only when they are
in.

### Signing

Two keys, easy to confuse:

- The **upload key** signs the AAB we upload.
- The **app signing key** is what Google signs the installed app with.

Play App Signing is mandatory for new apps. The choice is which app signing
key Google holds:

- **A key Google generates.** Simplest. Play installs then carry a different
  signature from the F-Droid, IzzyOnDroid and GitHub APKs, so a user who moves
  between Play and the others must uninstall first.
- **Our existing release key**, uploaded to Google encrypted with its PEPK tool.
  Every channel keeps one signature. Google then holds a copy of the key that
  also signs the F-Droid build.

Choose before the first upload: the app signing key of a Play app cannot be
swapped later, only rotated for new installs. Keep any keystore out of this
repository.

### Policy points

- **Proxy rule.** Play's Device and Network Abuse policy limits apps that let
  third parties use the device as a proxy. This app proxies nothing. It only
  watches other apps:
  https://support.google.com/googleplay/android-developer/answer/9888379
- **Two of the ten watched apps are not on Play** (Traffmonetizer and
  ByteBenefit). A reviewer may ask about links to apps outside Play.
- **No battery-optimisation exemption and no foreground service.** Play
  restricts both for this kind of app. `BackgroundPolicyTest` fails if either
  comes back.

### Data safety answers

Collection, in Play's sense, means data leaves the phone. Here it leaves only
for the CashPilot server the user adds, never for us. The report goes every 15
minutes, when the app opens and when the server details change.

| Data type | Collected | Why |
|---|---|---|
| Installed apps | Yes, optional | Running state of each watched app that is installed and turned on, for the user's server |
| App interactions | Yes, optional | Last-active time and 24-hour byte counts of those apps |
| Device or other IDs | Yes, optional | Maker, model and the first 8 characters of the Android ID, to name the phone on the server |

- Shared with third parties: no. Purpose: app functionality.
- Encrypted in transit: not always. The app allows `http://` to LAN and
  Tailscale addresses, so the answer is no.
- Notification content: not read. The listener reads only the package name and
  the "ongoing" flag.
- Android passes the app every notification, and usage and network records for
  every app. The app keeps only the watched apps' records, drops the rest in
  memory, and never stores or sends them.

The privacy policy is https://geiserx.github.io/CashPilot-android/privacy/
(source `docs/privacy.md`). Change it and this table together.

### Permissions Play asks about

| Access | Why the app needs it |
|---|---|
| `PACKAGE_USAGE_STATS` | Special access the user grants in Settings. When each watched app was last in use. |
| `READ_NETWORK_USAGE_HISTORY` | Bytes each watched app moved in 24 hours, through `NetworkStatsManager`, covered by the same usage access. |
| Notification listener | Special access. Whether a watched app has its ongoing notification up, which means it runs. |
| `RECEIVE_BOOT_COMPLETED`, `WAKE_LOCK`, `ACCESS_NETWORK_STATE`, `FOREGROUND_SERVICE` | Merged from AndroidX WorkManager, which schedules the 15-minute report. The app starts no foreground service. |

### Every year

Play raises the minimum target API level each year, and an app that falls
behind stops getting new installs. Keep `targetSdk` current.

## Android developer verification

Google now requires a verified developer identity for apps installed outside
Play on certified Android devices. It started on 2026-09-30 in Brazil,
Indonesia, Singapore and Thailand, and goes worldwide in 2027. That covers the F-Droid,
IzzyOnDroid and GitHub installs, so the package must be registered in Play
Console's Android developer verification before it takes effect worldwide.
