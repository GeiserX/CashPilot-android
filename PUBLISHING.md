# Publishing CashPilot Club for Android

Where the app is published, what each channel still needs, and how a release
reaches each one. The listed name is **CashPilot Club**. The package is
`com.cashpilot.android` on GitHub, F-Droid and IzzyOnDroid, and
`club.cashpilot.android` on Google Play.

## Where it stands

| Channel | State | What ships there |
|---|---|---|
| GitHub Releases | **Live.** Every `vX.Y.Z` tag. | `app-release.apk` (the `sideload` flavour) and `app-release.aab` (the `play` flavour), signed with our release key |
| F-Droid | **In review.** fdroiddata MR !56196 is open. Its recipe builds 1.4.0 (10400). | Our signed APK, after F-Droid's own build matches it byte for byte |
| IzzyOnDroid | **Not requested.** | Would be our signed APK from GitHub Releases |
| Google Play | **Closed testing.** Package `club.cashpilot.android`, track "Prueba cerrada - Alpha". | The AAB, re-signed by Google (Play App Signing) |

## Two builds

`app/build.gradle.kts` has two product flavours:

- **sideload** is the APK: GitHub Releases, F-Droid and IzzyOnDroid. Its
  application ID is `com.cashpilot.android`. It watches every Android earner in
  the catalogue.
- **play** is the AAB for Google Play. Its application ID is
  `club.cashpilot.android`. It leaves out Honeygain, EarnApp, Earn.fm,
  PacketStream, ByteBenefit, Traffmonetizer, AntGain, ProxyBase Markets and
  Uprock, which Google Play does not carry or Play Protect removes.

`release.yml` builds `assembleSideloadRelease` and `bundlePlayRelease` and
publishes them as `app-release.apk` and `app-release.aab`, the names every
earlier release used. The F-Droid recipe builds the `sideload` flavour.

`fastlane/metadata/android/` describes the sideload build. The Play listing
must not name the nine sideload-only apps.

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
4. Google Play gets the AAB by hand in Play Console.

## Store text and graphics

`fastlane/metadata/android/` is the one source for F-Droid and IzzyOnDroid, and
it describes the sideload build. The Play listing takes its
graphics from here and a copy of the text that leaves out the nine
sideload-only apps. The screenshots are the same in
both stores. `StoreScreenshots` fails if a scene names a sideload-only app or a
dropped one, or says how many apps are supported. `en-US/` holds the title, short and full descriptions, the 512x512
icon, the 1024x500 feature graphic and five phone screenshots. Twenty locales,
`en-US` included, have their own text and changelogs. The screenshots show sample data only.

The five phone screenshots are the dark screens of the goldens, at 1080x1920
(9:16, the size Play recommends for promotion), saved as 8-bit RGB PNG with no
alpha channel and no transparency chunk. `StoreScreenshotRulesTest` checks every
locale that has a `phoneScreenshots` folder for the format we verified:

- 2 to 8 images per locale, `en-US` required;
- at most 8 MB per file;
- PNG with colour type 2 (RGB) and bit depth 8 and no `tRNS` chunk, or a
  baseline JPEG with 3 components;
- each side 320 to 3840 px, and the long side at most twice the short side.
  Google's help pages give 2:1 in one place and 2.3:1 in another, so 2:1 is our
  conservative limit.

A green test rules out these known failures; it does not prove Play will take
the files. To render them again after a screen changes:

```
STORE_SCREENSHOTS=1 ./scripts/remote-gradle.sh testSideloadDebugUnitTest --tests com.cashpilot.android.board.StoreScreenshots
```

The test that writes them, `board/StoreScreenshots.kt`, lists which screen
goes in which file. Without `STORE_SCREENSHOTS=1` nothing is written, and CI
never compares these pixels, so render them again when a screen changes. Look at the five images before you commit them.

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
- **Anti-feature.** `NonFreeAdd`: the app promotes apps that are not free
  software. Each app you do not have has a Sign up button that opens the
  provider's website with our referral code. Most also have a Play Store or
  Download button, without a code. Download opens the provider's APK or
  download page, outside any app store. The recipe text names all three
  buttons, so change it when they change.
- **Flavour.** The build entry has `gradle: [sideload]`, so F-Droid runs
  `assembleSideloadRelease`, the same task that makes our release APK.
- **Dependency info block.** Off in `app/build.gradle.kts`
  (`dependenciesInfo`), because F-Droid's scanner rejects it.

To bump the MR to a new release before it is merged:

1. In the fork's MR branch, set `versionName`, `versionCode`, the tag's full
   commit sha in `commit:`, `CurrentVersion` and `CurrentVersionCode`. Our tags
   are annotated, so get the sha with `git rev-parse 'vX.Y.Z^{commit}'`. Keep
   one build entry only. Reviewers ask for the latest version alone.
2. Push. The MR pipeline runs `fdroid lint`, `rewritemeta`, `checkupdates`,
   `fdroid build`, and scans of the source and the APK. The build job fails if
   our APK and F-Droid's differ.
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

**The Play build has its own package name, `club.cashpilot.android`.** On
2026-11-29 Play Console refused `com.cashpilot.android` with "this package name
is already in use". No app with it is public on Play, and our account holds no
such app. Play never frees a package name, so the `play` flavour sets its own
`applicationId`. We own cashpilot.club. `ApplicationIdTest` checks both IDs.

A Play install and a GitHub, F-Droid or IzzyOnDroid install are two different
apps on the phone. Neither updates the other, and both can sit side by side.
A user who moves between them installs the other app, enters the server again,
and the server sees a new phone.

The installs outside Play still need `com.cashpilot.android` registered in
[Android developer verification](#android-developer-verification). Count that
as settled only when Package names shows it registered to our account with the
release certificate, or the Android Developer ID Status API answers
`REGISTERED`:

```
curl -H "X-Goog-Api-Key: $KEY" "https://androiddeveloperidstatus.googleapis.com/v1/packages/com.cashpilot.android/packageRegistrationStatus:check?certificateFingerprint=6ecaaf97d35ea59e18a70cb88d8928bd9d3e6dd27f78ee0d859439b06bf058da"
```

If the name is "already in use on Android", prove the release key:

1. Add the release certificate in Android developer verification.
2. Put the snippet Google shows into `assets/adi-registration.properties` of a
   small throwaway project with the same package name.
3. Sign that APK with the release key and upload it.

The snippet belongs to our account, so it stays out of this repository
(https://support.google.com/googleplay/android-developer/answer/16761053).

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

Play App Signing is mandatory for new apps. The Play app is a different package
from the sideload app, so the two never need the same signature. Google
generates and holds the app signing key. Our release key is only the upload
key: `release.yml` signs the AAB with it, and Play re-signs the APKs it
delivers.

Keep any keystore out of this repository.

### Policy points

- **Proxy rule.** Play's Device and Network Abuse policy limits apps that let
  third parties use the device as a proxy. This app proxies nothing. It only
  watches other apps:
  https://support.google.com/googleplay/android-developer/answer/9888379
- **All eight apps that the play build watches are on Play.** The apps outside
  Play are only in the sideload build.
- **HTTPS and the phone ID.** Play's User Data policy asks for modern
  encryption for sensitive data. Pairing and every report go over HTTPS only,
  on every network, LAN and VPN included: the manifest and the network security
  config forbid cleartext, and the app refuses an `http://` server address.
  The report names the phone by a random install id that a reinstall or a
  data clear resets. A phone updated from 1.1.0 or older sends its old name,
  with the first 8 characters of its Android ID, copied once, only to the
  server it was set to at the update, together with the install id. A
  CashPilot server that supports it moves that worker to the install id, and
  the app then deletes the copy. A Play install is never such a phone,
  because it is a separate app from the 1.1.0 APK.
- **In-app disclosure of the report.** Before the first report to an address
  that gets no reports yet (a new address, or one an older version saved with
  no key), the app shows the address and what each report sends and never
  sends, with Connect and send and Not now; nothing is saved or sent before
  Connect and send. Typing an address saves nothing. A server that version
  1.1.0 already saved with a key keeps getting reports after the update, with
  no new disclosure.
- **No battery-optimisation exemption and no foreground service.** Play
  restricts both for this kind of app. `BackgroundPolicyTest` fails if either
  comes back.

### Data safety answers

The app sends monitoring data only to the CashPilot Club server the user adds.
The report goes every 15 minutes, when the app opens and when the server details change.

| Data type | Collected | Why |
|---|---|---|
| Installed apps | Yes, optional | Running state of each watched app that is installed and turned on, for the user's server |
| App interactions | Yes, optional | Last-active time and 24-hour byte counts of those apps |
| Device or other IDs | Yes, optional | Maker, model and a random install id, to name the phone on the server. A phone updated from 1.1.0 or older also sends the server it was set to at the update its earlier name, with the first 8 characters of the Android ID, copied once, until that server moves the phone's worker to the install id |

- Shared with third parties: no. Purpose: app functionality.
- Encrypted in transit: yes. Pairing and reports go over HTTPS only, on every
  network. Version 1.1.0 still allowed `http://` on a LAN, so this answer
  holds from the first release after it.
- Notification content: not read. The listener reads only the package name and
  the "ongoing" flag.
- Android passes the app every notification, and usage and network records for
  every app. The app keeps only the watched apps' records, drops the rest in
  memory, and never stores or sends them.
- Data deletion: the app has no account, so there is no account to delete.
  Uninstalling it deletes everything it stores. To remove a phone from the
  server, disconnect or uninstall the app first, then remove the worker on the
  server; a phone still reporting adds itself again. What the server keeps, and
  for how long, is up to whoever runs it. We receive no monitoring data.

Only the Play build includes [In-App Review](https://developer.android.com/guide/playcore/in-app-review).
The healthy day count and last day stay on the device. Google Play handles
any rating and text the user submits. Reviews are public on the store or
private to the developer in a closed test. Check Play’s data safety guidance
for the library before submission.

The privacy policy is https://geiserx.github.io/CashPilot-android/privacy/
(source `docs/privacy.md`), also linked from Settings in the app. Change it and
this table together.

### Other App content answers

| Form | Answer |
|---|---|
| App access | Nothing needs a login. A reviewer reaches the demo with sample data through Get started > Continue without them > Use without a server > Show a demo with sample data, or later through Settings > About > Demo mode. The demo cannot open or install apps and does not pair with a server. To review pairing and reports, the reviewer needs a CashPilot Club server; give Google a test server address and key in the review notes. |
| Ads | The app has no ad SDK and shows no ad placements. An install link marked **Referral** opens the provider's sign-up page with our referral code. The full store description already says so in every language, and the disclosure applies only to links marked Referral. Answer the Ads question with that in mind. |
| Advertising ID | No. The app does not declare `AD_ID` and has no ads or analytics SDK. |
| Financial features | None. The app shows figures the user's own server reports. It grants no rewards, holds no wallet and makes no transactions. |
| Target audience | 18 and over. `docs/privacy.md` says the app is not meant for children. |
| Content rating | No violence, sexual content, gambling, user-generated content or location sharing. |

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
