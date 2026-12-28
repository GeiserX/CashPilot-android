# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [1.4.1] - 2026-12-29

### Changed

- **The app is now called CashPilot Club, in two words.** Its earlier names were CashPilot and CashPilotClub. Only the name changed, in the app, its store texts and its docs, in all 20 languages. The app ID and your settings stay the same, and this version installs over your current app.

## [1.4.0] - 2026-12-27

### Added

- **Setup steps for apps that do not earn after sign-in alone.** URnetwork starts with Provide mode off, and ProxyBase Markets (only in the APK) starts as a buyer. Such an app now shows **3 steps left** or **2 steps left** instead of **Running**. Its page lists the steps in order and says what sharing your connection means. Tap **Done** when you finish. CashPilotClub cannot read the other app's settings, so your tap is the only confirmation.
- **Your server gets `unknown` for such an app until you tap Done.** If you already use URnetwork or ProxyBase Markets, open its page after the update and tap **Done** once. If you install the app again, the steps come back.
- **A hint when almost nothing is uploaded.** If the app runs but uploads less than 1 KB in 24 hours, a day or more after you tapped Done, its page says that a step may still be off. This needs usage access.
- **Supported apps says it before you install.** URnetwork and ProxyBase Markets each show one line about the extra step.

### Removed

- **The app no longer watches Titan Network.** Titan's own guide opens its Android app only for China, and we found no evidence that it pays elsewhere ([Titan's guide](https://titannet.gitbook.io/titan-network-en/galileo-testnet/titan-agent-installation-guide/android/install-titan-agent-on-android-phone)). After the update Titan is gone from every screen and from the reports to your server. Your other apps keep their settings.
- **The app no longer watches Nodepay.** Its Android app no longer earns on the phone: it only sends you to the website. After the update Nodepay is gone from every screen and from the reports to your server. Your other apps keep their settings.

### Fixed

- **A force-stopped app shows Stopped at the next check.** An app that still needs setup steps shows its steps left instead. Before, its older traffic kept it at Running for hours, and the home screen said that all apps were running.
- **When an app's notification ends, its older traffic no longer counts as proof that it runs.** The app shows **Can't see it**, and asks you to open the app to be sure. A notification that you swipe away does not count (the notification access page now says that the app sees this), and an app that never shows one is judged as before.
- **Without a server, the home screen no longer warns that reports may arrive late.** The warning returns when you add a server.
- **Settings > Apps to watch keeps its order while you tap.** The list is in order of name. Before, an app that you switched off moved to the end, and a second tap switched off a different app.
- **Without a server, the battery row in Settings no longer mentions late reports.** The text returns when you add a server.

## [1.3.2] - 2026-12-25

### Removed

- **The APK no longer watches Noderr.** Its app's code does things that its site does not explain. After the update Noderr is gone from every screen and from the reports to your server. Your other apps keep their settings. The Google Play build never watched it.

### Changed

- **The store listing has new screenshots.** They show the official logos and the current screens.

### Fixed

- **The empty home screen gives MystNodes as an example, not EarnApp.** The Google Play build does not watch EarnApp.

## [1.3.1] - 2026-12-25

### Fixed

- **The APK watches Traffmonetizer again.** 1.3.0 removed it because we found no official Android app. That was wrong: the provider offers one from its own dashboard, but not on Google Play or on its public downloads page. **Supported apps** has **Sign up** and **Download** for it, and **Download** gets the APK from the provider's own server. The Google Play build does not watch it.
- **After the update, Traffmonetizer has the setting that it had in 1.2.0.** If it was on, it is on again. If you switched it off, it stays off. If you installed the app for the first time with 1.3.0, it can be off: switch it on in Settings > Apps to watch.

## [1.3.0] - 2026-12-25

### Added

- **Every app shows its official logo.** The logos replace the two-letter tiles on the home screen, on each app's page, in Settings and in Supported apps.
- **URnetwork is watched in every build, and the APK also watches Earn.fm and ProxyBase Markets.** After the update they start switched on. You can switch any app off in Settings > Apps to watch.

### Changed

- **Supported apps is in groups.** Settings lists the apps you have first. The others are split into bandwidth sharing and DePIN & network nodes. Each one says how it pays, such as cash, crypto or points, and where the app comes from.
- **Each supported app you do not have shows where its buttons go.** **Sign up** opens the provider's website with CashPilotClub's referral code. Next to it, **Play Store** opens the app's Google Play listing, or **Download** opens the provider's own download when the app is not on Google Play. EarnApp and Uprock show only **Sign up**, because no official link gives their Android app directly. These replace the single **Get** button, in all 20 languages.
- **EarnApp and ByteBenefit are now only in the APK build.** The Google Play build no longer watches them. The APK now also finds the EarnApp app from EarnApp's own site (`com.brd.earnapp`). The one from Google Play that 1.2.0 watched (`com.brd.earnapp.play`) keeps working, and both count as one app.
- **The two access buttons in setup open CashPilotClub's own switch.** Notification access does this from Android 11 and usage access from Android 10. Older phones, and phones without such a page, still open the list of all apps. The page now says to press Back to return.

### Removed

- **Traffmonetizer is no longer watched.** It has no official Android app.
- **Repocket is no longer watched.** Its website says that individual bandwidth sharing has ended: https://repocket.com/

### Fixed

- **The result of Test connection is always on screen.** On a small phone the answer could land below the visible part of the page, so a failed test looked as if nothing had happened. Setup and Settings now close the keyboard and scroll to the result, and TalkBack reads it out once. Typing clears the result without moving the field.
- **A closed keyboard no longer leaves half the screen empty on Android 8 to 10.** After you typed the server details and tapped Test connection, the page that says what a report sends could open squeezed into the top half, with its text cut off. It now uses the full height. In setup on a phone in landscape, the field you type in stays visible above the keyboard.
- **The 1.2.0 notes named F-Droid and IzzyOnDroid as places to get the APK. Neither lists the app yet.** The APK on GitHub Releases is the download anyone can install. Google Play is in closed testing, so only invited testers get the Play build. The rest of those notes still holds for that APK: it is the `sideload` build and keeps the app ID `com.cashpilot.android`.
- **Connected names this phone as your server's Fleet page lists it.** It used to leave out the short ID at the end of the name, so two phones of the same model looked the same.
- **A new Server key clears the last report and figures.** They came from the server that the old key checked, so they no longer stay on screen as if the new one had sent them.
- **The page before the first report names the right key.** It said that each report sends the server key. A report sends the API key, or the phone's own key once the server issues one, and never the Server key.
- **The empty home screen no longer says the app works without a server when you have set one.**

## [1.2.0] - 2026-12-13

### Added

- **One link per provider, checked by a test.** A provider with a referral link is offered only that link: no second store or plain link to it anywhere in the app. A new test draws every screen that lists providers, taps everything on it, and fails if a screen offers a provider twice or opens one without its referral code.
- **Buy Me a Coffee in About.** Settings > About links Buy Me a Coffee next to GitHub Sponsors, for people who like CashPilotClub and want to support it. Both links sit behind a new `SUPPORT_LINKS` build flag. The Google Play build turns it off, because Play refuses donation links outside its billing.
- **The APK watches Honeygain, Repocket, PacketStream, Noderr and Uprock.** The app now comes in two builds. The APK from GitHub Releases and F-Droid (the `sideload` build) watches every Android earner in the CashPilotClub catalogue. The Google Play bundle (the `play` build) leaves out these five, because Google Play does not carry them or Play Protect removes them. The APK keeps the app ID `com.cashpilot.android`, so it installs over 1.1.0 as an update.
- **Nodepay and Teneo are watched in every build.**
- **Trees App is watched in every build, and the APK also watches AntGain.** The CashPilotClub catalogue lists both as not verified yet. It has found no independent proof that AntGain pays out, and the only payout reports for Trees App are app-store reviews. AntGain ships its Android app only as an APK from its own site, so the Google Play build leaves it out.
- **Apps added in an update start switched on.** The app remembers which apps it knew when you last saved settings, so a new one is on by default and an app you switched off stays off.

- **The phone can pin your server.** Settings and setup have an optional **Server key** field: the server's `CASHPILOT_UI_KEY`. With it, and the `https://` address of the server's fleet port, each report goes over TLS 1.3 and only to a server whose certificate is signed by that key. No certificate authority is needed, and nothing is sent to a server holding another key. Android 8 and 9 get TLS 1.3 through the bundled Conscrypt. Needs CashPilot 3.5.0 or later on the server.

- **Each app's figure is on its home row.** The 30-day figure your server reports now sits at the end of each app's row, so you no longer open every app to see it. A provider your server has sent no figure for shows "—", not $0, and a whole-account figure keeps its star.

- **The app says what a report sends before the first one goes.** Before the first report to a server that gets no reports yet (a new address, or one saved with no key), the app shows the address, what each report holds and what it never holds. Nothing is saved or sent until you tap Connect and send. A server that version 1.1.0 already saved with a key keeps getting reports after the update, with no new disclosure.

- **Settings links the privacy policy.** Settings > About opens the page that says what the app reads on your phone and what it sends where.
- **A review prompt in the Google Play build.** It can offer a review once after seven healthy days. The GitHub and F-Droid builds stay free of Play Services.

### Changed

- **CashPilot is now CashPilotClub.** The app name, every screen in all 20 languages, the store listing, the docs and the banner use the new name. The package names and the signing key stay the same. The APK keeps its app ID, so nothing changes for an installed APK.
- **The Google Play build has its own app ID, `club.cashpilot.android`.** Google Play reports `com.cashpilot.android` as already in use. The APK from GitHub Releases, F-Droid and IzzyOnDroid keeps `com.cashpilot.android`, so it still updates 1.1.0. A Play install and an APK install are separate apps: neither updates the other.
- **Fleet reports require HTTPS on every network.** Phones with a saved `http://` address stop reporting until you give them an HTTPS address. On a LAN or VPN, use the [pinned fleet port or a local HTTPS proxy](docs/configuration.md#the-server-url-use-https).

- **The store listing says which links carry CashPilot's referral code.** Links marked Referral on the Supported apps screen include it, and the listing now says so in all 20 languages.
- **The phone names itself by a random install id, not its Android ID.** A reinstall or clearing the app's data makes a new one. A phone already set to a server keeps sending that server the name it shows, copied once at the first start after the update, so it stays the same worker there; any other server gets the install id. With the old name the phone sends its install id, and a CashPilot server that supports it moves the worker to the install id, with its history. The phone then deletes the copied name and never sends it again. The app no longer reads the Android ID after that copy.

### Removed

- **IPRoyal Pawns is no longer watched.** Pawns ended bandwidth sharing in 2026, so the app no longer looks for it or links to it.

### Fixed

- **The store screenshots have the format Google Play asks for.** They are now 1080x1920 PNGs in 8-bit RGB with no transparency. The first set had transparency and a long side 2.17 times the short one. A test checks every committed screenshot: 2 to 8 per language, at most 8 MB each, 8-bit RGB PNG with no transparency chunk or baseline RGB JPEG, each side 320 to 3840 px, and a long side at most twice the short one. Google's help pages give both 2:1 and 2.3:1, so 2:1 is our conservative limit.
- **Typing a server address no longer sends it your key.** The address and key were saved half a second after each keystroke, and a report went out straight away, so a half-typed address could get a report with the key. Typing now saves nothing; only Test connection saves the details and sends a report. For a server that gets no reports yet, it first shows what a report holds, and only Connect and send saves and sends. A server that version 1.1.0 already saved with a key keeps reporting after the update, with no new disclosure.
- **An app the phone can't see keeps its figure.** Without notification or usage access an app reads "Can't see it", and its figure was hidden too. The figure comes from the provider account through your server, so it now shows.

## [1.1.0] - 2026-11-27

### Added

- **The app is in 20 languages:** English, Spanish, Portuguese (Brazil), French, German, Italian, Dutch, Polish, Russian, Ukrainian, Turkish, Arabic, Hindi, Indonesian, Vietnamese, Thai, Filipino, Simplified Chinese, Japanese and Korean. It follows the phone's language and falls back to English. Settings, Language picks another one, and Android 13 and later also list the app in the system's own app language setting. Arabic lays out right to left. The translations use the same words as CashPilot on the web, and each disclosure about what the app reads and sends keeps its full meaning.
- **The store listing is in the same 20 languages.**
- **CI checks the translations.** A missing string, a changed placeholder or a missing plural form fails the build, and a translation whose English changed later shows as stale.

### Changed

- **Numbers, data sizes and money follow the phone's language and region**, such as "4,12 $" on a German phone.

## [1.0.3] - 2026-11-27

### Fixed

- **Nodle's Get button opens CashPilot's Nodle invite**, not the bare Play listing, so a Nodle sign-up from the phone counts as CashPilot's referral. The link is the one in the CashPilot web catalog.
- **The release notes on GitHub are this changelog's entry** for the tag, not a list of merged pull requests.

## [1.0.2] - 2026-11-26

### Changed

- **Dependency updates:** Jetpack Compose BOM 2026.11.01, kotlinx-serialization 1.13.0, Android Gradle plugin 9.5.2 and Gradle 9.9.2.

### Fixed

- **Wipter's Get button opens Wipter's sign-up page with CashPilot's referral code**, not the bare Play listing. A check now compares every app's referral link with the CashPilot web catalog, weekly and on each push to main, and keeps an issue open while one differs. It never runs on a pull request, so a change on the web side cannot block an unrelated PR here.

## [1.0.1] - 2026-11-12

### Security

- **The keys that link the phone to your server stay on the phone.** On Android 12 and later, the app's backup switch does not stop a phone-to-phone transfer, so the fleet key and this phone's own key could travel to a new device. The app now leaves its settings and its report state out of the transfer, and out of cloud backup by an explicit rule.
- **The release is built with actions pinned to exact commits.** A moved tag on a third-party build action can no longer run new code in the job that holds the signing key.

## [1.0.0] - 2026-11-07

1.0 is the first release we consider complete. The app answers one question when you open it, whether every app you run is running, and it does that without root, without an account and without sending anything to anyone but your own server. It ships alongside CashPilot web 2.0 and CashPilot Desktop 1.0.

### Added

- **A new home screen that leads with one line.** "All 6 apps running", or what is wrong and what to do about it. When more than one thing needs you, the home screen shows them as a short ordered list. A stopped app has an **Open** button. One line shows the server state: when the phone last reported, or "No server · everything stays on this phone". Earnings come from your server, labelled with how old they are, and a single footnote marks a balance the provider reports for the whole account rather than for this phone.
- **A three-step setup** (welcome, permissions, server). Before each Android permission prompt, a screen says what CashPilot reads with that access and what it never reads. You can continue without the permissions or without a server; the home screen then says calmly what it cannot see.
- **A real connection test.** "Test connection" sends one report to your server and says what happened: connected, the server refused the key, the address needs `https://`, the address answers but is not CashPilot (a login page or another app), or no answer. Each case says what to check next. A report counts only when the server registered the phone.
- **Late reports show.** When no report has gone out for over an hour, the server line turns amber and the home screen says reports are late, instead of staying green while Android holds the work back.
- **Grouped settings** with the API key masked, a **Classic night** and a **Light** palette that follow the system theme, a demo mode with sample data and a banner saying so, a screen for when no supported app is installed, and a list of supported apps where links that carry CashPilot's referral code are labelled **Referral**.
- **Accessibility checked by tests.** Every tappable control is at least 48 dp and has a name TalkBack reads; every screen has a heading; the home screen reads in visual order; nothing is cut off or unreachable at font scale 1.3; text in both palettes meets WCAG AA contrast. Screenshot goldens of every screen, dark and light, in four situations (all running, problems, no server, no permissions) fail CI on any unintended visual change.

### Security

- **This phone's own key never goes to another server.** Changing the server address, or typing a different fleet key, drops the key the old server issued, so the next report enrolls again with the details just entered.

### Removed

- **The public IP lookup.** Earlier versions asked `api.ipify.org` for the phone's public address. Nothing uses it now, so the app makes no request except to the server you set.
- **Uprock is no longer watched on Android.** Android's built-in app scanner removes Uprock's own app from phones, so CashPilot no longer sends people to install it. The app now watches 10 apps. CashPilot web and Desktop keep Uprock.

### Changed

- **Heartbeats run every 15 minutes on WorkManager instead of every 30 seconds from a foreground service.** The always-on special-use foreground service and its permanent notification are gone, and so is the restart-on-boot receiver: WorkManager keeps the schedule across restarts. The app also reports once when it is opened and once when the server URL or key changes. The last report and the last earnings figure are kept on disk, so the dashboard still shows them after Android stops the app between runs, and it now says "Last report 6 min ago · sent every 15 min" instead of implying live monitoring.
- **The battery button opens Android's battery-optimisation list instead of the direct exemption dialog**, and the app no longer requests `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`. That permission is meant only for chat, VoIP, safety, automation and peripheral apps. The setup screen says which entries to pick in the list. `POST_NOTIFICATIONS` is no longer requested either, because nothing posts a notification any more.

## [0.4.0] - 2026-11-06

### Changed

- **Native libraries are packaged exactly as their dependency ships them.** AGP strips debug symbols from `.so` files only when it finds the NDK it wants, so a builder with that NDK and one without produced different `lib/*/libdatastore_shared_counter.so`, and F-Droid's rebuild could not match our APK. `packaging.jniLibs.keepDebugSymbols` now keeps every `.so` untouched, and two clean builds, one with NDK 28.2 and one with none, give a byte-identical APK.
- **The release refuses a tag that disagrees with `gradle.properties`.** v0.3.0 was built as 0.3.0 / 300 while the file still said 0.2.0 / 200. F-Droid builds from the file, so its APK could never match the one we publish. The file now says 0.4.0 / 400, and `scripts/check-release-version.sh` stops the release before it builds if the tag and the file differ.
- Store listing: a corrected description, an icon and a feature graphic for F-Droid and Play, plus the F-Droid recipe in `fdroid/`.

### Security

- **The fleet key no longer goes to a public host over plain `http://`.** The app sent its bearer token to any `http://` URL and only showed a warning. Now it refuses `http://` to any host that can be on the public internet, before a request leaves the phone and including for a URL saved by an older version: `http://` is accepted only for loopback, a private, link-local or Tailscale address (`192.168.x.x`, `10.x.x.x`, `172.16-31.x.x`, `169.254.x.x`, `100.64-127.x.x`, `fc00::/7`, `fe80::/10`) or a name ending in `.local`, `.lan`, `.home.arpa`, `.internal` or `.ts.net`. The URL field, the dashboard and the notification say why. `https://` works as before. The network security config keeps cleartext on at the base, because Android can allow plain http per name or domain suffix but never per address range and the common home setup is a server at `http://192.168.x.x`; a test reads the config through Android's own parser and fails if it ever refuses a host the app allows, or if the app stops refusing a public one.

### Fixed

- The install buttons for MystNodes, ByteBenefit, Bytelixir and Grass now open the same referral sign-up pages as the CashPilot web catalog. MystNodes and ByteBenefit had no link, Bytelixir and Grass used outdated URLs.
- **The app now reports its own version to the server.** Every heartbeat's `system_info` carried `os`, `arch`, `os_version` and `device_type`, but never a `version`. The CashPilot server reads exactly that key to tell whether a worker is on a different release series from the UI, so every Android device showed as "version unknown" on the fleet page and there was no way to see which phones were running an outdated build.

  That is not cosmetic. Per-worker key enrollment shipped in 0.2.0, but two devices stayed on an older build for weeks, still authenticating with the shared bootstrap key, and nothing surfaced it — the fleet page had no version to show. It only came to light when the server began bounding how long an unconfirmed worker may keep using the shared key.

  An absent version still reads as *unknown*, never as a match: the server only reports a mismatch when both sides are known releases.

## [0.2.0] - 2026-07-11

### Added

- **Per-worker fleet keys.** The app now enrolls automatically on its first heartbeat against a CashPilot server (v1.0.0+): it receives its own per-worker key, persists it, and authenticates every subsequent heartbeat with it. The configured fleet API key becomes an enrollment-only bootstrap credential. No setup change is needed — existing devices re-enroll on their next heartbeat. Interoperates with both the CashPilot web UI and CashPilot-Desktop's fleet server. If the server ever rejects the per-worker key (HTTP 401), the app clears it and automatically re-enrolls on the next heartbeat. Heartbeats also keep working on the per-worker key even if the shared bootstrap key is later removed from Settings.

## [0.1.0] - 2026-03-31

### Added

- Heartbeat foreground service that sends periodic status to the CashPilot server via `POST /api/workers/heartbeat` with bearer auth
- NotificationListenerService for instant detection of running passive income apps via their foreground notifications
- AppDetector combining NotificationListener, UsageStatsManager, and NetworkStatsManager for comprehensive app health monitoring
- Detection of 17 passive income apps: Honeygain, EarnApp, IPRoyal Pawns, Mysterium, PacketStream, Traffmonetizer, Repocket, Peer2Profit, Bytelixir, ByteBenefit, Grass, GagaNode, Titan Network, Nodle Cash, PassiveApp, Uprock, Wipter
- Jetpack Compose UI with Material 3 dashboard showing real-time app status
- Settings screen with server URL, fleet API key, heartbeat interval, and per-app toggle
- Permission setup buttons for Notification Access, Usage Access, and Battery Optimization
- DataStore-backed settings persistence
- Boot receiver to restart heartbeat service after reboot
- Unique worker identification via ANDROID_ID
- Android 11+ package visibility support via `<queries>` manifest block
- Android 14+ foreground service compliance with `PROPERTY_SPECIAL_USE_FGS_SUBTYPE`
- Backup disabled (`allowBackup="false"`) to prevent API key leakage

[0.1.0]: https://github.com/GeiserX/CashPilot-android/releases/tag/v0.1.0
