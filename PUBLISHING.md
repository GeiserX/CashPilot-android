# Publishing CashPilotClub for Android

Where the app is published, what each channel still needs, and how a release
reaches each one. The listed name is **CashPilotClub**, package
`com.cashpilot.android`.

## Where it stands

| Channel | State | What ships there |
|---|---|---|
| GitHub Releases | **Live.** Every `vX.Y.Z` tag. | `app-release.apk` (the `sideload` flavour) and `app-release.aab` (the `play` flavour), signed with our release key |
| F-Droid | **In review.** fdroiddata MR !56196, recipe at 1.1.0 (10100). | Our signed APK, after F-Droid's own build matches it byte for byte |
| IzzyOnDroid | **Not requested.** | Would be our signed APK from GitHub Releases |
| Google Play | **Blocked.** Play reports `com.cashpilot.android` as already in use. We keep the name and are recovering it (below). | The AAB, re-signed by Google (Play App Signing) |

## Two builds

`app/build.gradle.kts` has two product flavours with the same application ID,
`com.cashpilot.android`:

- **sideload** is the APK: GitHub Releases, F-Droid and IzzyOnDroid. It watches
  every Android earner in the catalogue.
- **play** is the AAB for Google Play. It leaves out Honeygain, Repocket,
  PacketStream, Noderr, Uprock and AntGain, which Google Play does not carry or
  Play Protect removes.

`release.yml` builds `assembleSideloadRelease` and `bundlePlayRelease` and
publishes them as `app-release.apk` and `app-release.aab`, the names every
earlier release used. The F-Droid recipe builds the `sideload` flavour.

`fastlane/metadata/android/` describes the sideload build. When the Play
listing is created, its description must not name the six sideload-only apps.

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

`fastlane/metadata/android/` is the one source for F-Droid and IzzyOnDroid, and
it describes the sideload build. The Play listing, once created, takes its
graphics from here and a copy of the text that leaves out the six
sideload-only apps. Check the screenshots for their names too. `en-US/` holds the title, short and full descriptions, the 512x512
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
goes in which file. Without `STORE_SCREENSHOTS=1` it is skipped, so CI never
compares these pixels. Look at the five images before you commit them.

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
- **Flavour.** From the first release with flavours, the build entry needs
  `gradle: [sideload]`, so F-Droid runs `assembleSideloadRelease`, the same
  task that makes our release APK. The 1.1.0 entry keeps `gradle: [yes]`,
  because 1.1.0 has no flavours. `AutoName` becomes `CashPilotClub` with that
  release.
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
it is public on Play, and our account holds no such app.

We keep `com.cashpilot.android` on every channel and recover it on Play. A
second application ID would split the users: a Play install could never update
an F-Droid or GitHub install, or the other way round.

### Recovering the package name

Play never frees a package name, and Google does not say who holds one. Since
March 2026 the Create app form also checks the name against Android developer
verification. The exact message tells the two cases apart:

- "**is already in use on Android.** To register this package name, you need to
  prove ownership of an existing signing key" means the name is known from
  installs outside Play. We fix it ourselves by proving our release key.
- "**This package name is already in use.** Use a different package name" means
  another developer account holds it. Only Google or that account can move it.

Work through these in order, and stop at the first that settles it:

1. **Read the exact message.** Start Create app again with
   `com.cashpilot.android` and save a screenshot of the error.
2. **Check our own consoles.** In every Play Console and Android Developer
   Console account we control, look under All apps (deleted apps too) and under
   Android developer verification > Package names. If one of our accounts holds
   the app, an app transfer moves it
   (https://support.google.com/googleplay/android-developer/answer/6230247). A
   deleted app must be restored first, within its seven-day window. Deleting an
   app frees the name for anyone only when it never had an install, so deletion
   is no way to move it
   (https://support.google.com/googleplay/android-developer/answer/16483176).
3. **Prove the release key**, when the message asks for it. In Android developer
   verification, add the release certificate (SHA-256 above) and copy the
   snippet Google shows into `assets/adi-registration.properties` of a small
   throwaway project with the same package name. Sign that APK with the release
   key and upload it where Google asks. The snippet belongs to our account, so
   it stays out of this repository and out of every release. Google decides
   between keys by known installs: a key with over half of them has priority;
   without one, every key with at least 50 qualifies; when no key has 50, the
   first to register wins. A key that does not qualify can still ask, with the
   proof and a reason
   (https://support.google.com/googleplay/android-developer/answer/16761053).
4. **Open a package registration case**, when another account holds the name:
   https://support.google.com/android-developer-console/contact/package_registration_issue
   Attach the screenshot and ask which recovery route applies. Cite what proves
   we are the app's author: this repository, every signed GitHub release since
   2026-04-04 with the certificate above, and the F-Droid merge request with its
   reproducible build. Offer to upload a proof APK signed with that key. Google
   may answer that it cannot move the name; we then decide again.

A cross-check, not a verdict: the Android Developer ID Status API says whether a
certificate is registered for the name in developer verification. It cannot see
a Play app record in another account.

```
curl -H "X-Goog-Api-Key: $KEY" "https://androiddeveloperidstatus.googleapis.com/v1/packages/com.cashpilot.android/packageRegistrationStatus:check?certificateFingerprint=6ecaaf97d35ea59e18a70cb88d8928bd9d3e6dd27f78ee0d859439b06bf058da"
```

`REGISTERED` means our certificate is registered for it,
`REGISTERED_WITH_ANOTHER_CERTIFICATE_FINGERPRINT` that another one is, and
`NOT_REGISTERED` settles nothing about Play
(https://developer.android.com/developer-verification/guides/check-registration-status).

The installs outside Play need the same registration. Count
[Android developer verification](#android-developer-verification) as settled
only when Package names shows `com.cashpilot.android` registered to our account
with the release certificate, or the status API answers `REGISTERED`. A
rejected request or a "cannot move" answer registers nothing.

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

A new app gets a key Google generates unless we choose otherwise. Play builds
the installed APKs from our AAB and signs them with the app signing key, so that
key decides whether a Play install can update an F-Droid or GitHub install, and
the other way round. It can still change until the first open-testing or
production release. A later key upgrade can affect updates as well as new
installs, depending on the Android version
(https://support.google.com/googleplay/android-developer/answer/9842756).

To keep one signature on every channel:

1. Before the first upload, give Google our release key with PEPK as the app
   signing key.
2. Sign the uploads with a separate upload key. `release.yml` signs the AAB with
   the release key today, so the first Play upload needs its own signing step.
3. Before a rollout, compare the certificate of an APK Play delivers with the
   GitHub one.

A Play install that replaces an install signed with another key starts with
empty settings, so it makes a new install id and shows up on the server as a
new phone. An update signed with the same key keeps its settings and its id.
Keep any keystore out of this repository.

### Policy points

- **Proxy rule.** Play's Device and Network Abuse policy limits apps that let
  third parties use the device as a proxy. This app proxies nothing. It only
  watches other apps:
  https://support.google.com/googleplay/android-developer/answer/9888379
- **Two of the ten watched apps are not on Play** (Traffmonetizer and
  ByteBenefit). A reviewer may ask about links to apps outside Play.
- **HTTPS and the phone ID.** Play's User Data policy asks for modern
  encryption for sensitive data. Pairing and every report go over HTTPS only,
  on every network, LAN and VPN included: the manifest and the network security
  config forbid cleartext, and the app refuses an `http://` server address.
  The report names the phone by a random install id that a reinstall or a
  data clear resets. A phone updated from 1.1.0 or older sends its old name,
  with the first 8 characters of its Android ID, copied once, only to the
  server it was set to at the update, together with the install id. A
  CashPilot server that supports it moves that worker to the install id, and
  the app then deletes the copy. A Play install is never such a phone unless
  it updates an install signed with the same key.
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

The app sends monitoring data only to the CashPilotClub server the user adds.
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
| App access | Nothing needs a login. A reviewer reaches the demo with sample data through Get started > Continue without them > Use without a server > Show a demo with sample data, or later through Settings > About > Demo mode. The demo cannot open or install apps and does not pair with a server. To review pairing and reports, the reviewer needs a CashPilotClub server; give Google a test server address and key in the review notes. |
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
