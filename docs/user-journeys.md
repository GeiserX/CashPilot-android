# User journeys: what user testing found

This is a record of one user-testing run, not a guide. It says what testers could and could not do, what we fixed, and what is still open.

## What we tested, and how

- **When:** walks on 2026-12-15 (UTC). Judging and fix reviews ran into 2026-12-16.
- **Baseline:** `main` at 475558d. The app under test in the first walks was the published v1.2.0 APK. The docs were the live docs site.
- **Testers:** blinded agent walkers. Each one got a persona, a goal, a done condition and a budget of 20 actions per journey. They saw only the public README, the docs site and the release page. No walker read source code.
- **Phone:** an Android 16 emulator. The walker drove it only through adb: tap, swipe, type, key, screenshot and `adb install`.
- **Server:** a throwaway CashPilotClub 3.7.0 server in a local container. It held test data only and was destroyed afterwards.
- **Docs:** read in headless Chromium.
- **Scoring:** a separate scorer read each transcript and capped any journey where the walker broke a rule. Examples: acting on something not shown in its last screenshot, or using the shell to search page text. An independent verifier then reproduced each finding. After the fixes, the same briefs were walked again, and a judge compared the two walks. The judge gave each fix one of PROVEN, NOT PROVEN or NOT EXERCISED.

## Surfaces and personas

- **W11, docs only.** A new user with an Android 13 phone and a 3.7.0 server that they open at a plain `http://` address at home. They read ahead, with no phone in hand.
- **W12, the app.** A new user on an Android 16 phone who owns a running 3.7.0 server. They install the official release, go through first run, connect to the server and read the main view.

## Journeys

Outcomes are the scorer's, capped by rule breaks. "Done with help" means the goal was met but the walk broke a rule, so it does not count as an unaided pass. Action counts are the walker's own unless marked. Several are loose; see the notes under the table.

| Journey | Persona | Walk | Outcome as scored | Actions / 20 | First useful result | Date | Commit |
|---|---|---|---|---|---|---|---|
| J1 Getting the app | W11 docs | original | done with help | ~17 | 17 s | 2026-12-15 | live site, main 475558d |
| J1 Getting the app | W11 docs | re-walk | done with help | 17 (judge) | 14 s | 2026-12-15 | docs branch at 1f9bc64 |
| J2 What it will ask of me | W11 docs | original | done with help | ~9 | ~18 s | 2026-12-15 | live site, main 475558d |
| J2 What it will ask of me | W11 docs | re-walk | done with help | 21 (judge; budget passed, not reported) | 1 s | 2026-12-15 | docs branch at 1f9bc64 |
| J3 Connecting to my server | W11 docs | original | done with a minor issue | ~7 | 8 s | 2026-12-15 | live site, main 475558d |
| J3 Connecting to my server | W11 docs | re-walk | done with help | 9 (judge) | 1 s | 2026-12-15 | docs branch at 1f9bc64 |
| J4 Knowing it works | W11 docs | original | done | ~5 | ~8 s | 2026-12-15 | live site, main 475558d |
| J4 Knowing it works | W11 docs | re-walk | done with help | 8 (judge) | 12 s | 2026-12-15 | docs branch at 1f9bc64 |
| J1 Install and first run | W12 app | original | done with help | 19 | 44 s to install; main view at 376 s | 2026-12-15 | v1.2.0 release APK |
| J1 Install and first run | W12 app | re-walk | failed (budget hit on first-run step 3) | 20 | 75 s to install; main view at 278 s, inside J2 | 2026-12-15 | merged test build (see below) |
| J2 Connect to my server | W12 app | original | failed | 12 | 162 s | 2026-12-15 | v1.2.0 release APK |
| J2 Connect to my server | W12 app | re-walk | failed | 9 | 47 s | 2026-12-15 | merged test build |
| J3 What it tells me | W12 app | original | done with a minor issue | 3 | 13 s | 2026-12-15 | v1.2.0 release APK |
| J3 What it tells me | W12 app | re-walk | done with help | 5 | 1 s | 2026-12-15 | merged test build |

**The merged test build** for the W12 re-walk was main 475558d plus the docs branch and four app fix branches: CF-6 at 9ae48cd, CF-9 at round 2 (03d4f59), CF-11 at dce66e4 and AI-3 at 4d9806f. It was a debug build.

Read the outcome changes with care:

- **W12 J2 failed both times for the same reason.** The app said "Connected" both times. But the walker could not open the server's Fleet page to check that the phone was listed there. The server had no owner account, and creating one needs a setup token from the server's logs, which only the person who installed it has. That is a test setup gap, not a product defect.
- **W12 J1 got worse partly because of the test harness.** The test proxy served the debug build at the release download address. Its size and SHA-256 digest differed from those on the release page, so the walker downloaded it twice and spent actions on it. The walker also took a detour on the release page: GitHub loads the asset list only when you scroll to it, and the walker reloaded and toggled the list instead. Counting was loose in both walks. The judge's re-count gives J1 26 actions in the original walk and 22 in the re-walk. The budget numbers cannot show a slowdown.
- **The faster re-walk times do not prove the fixes made things faster.** Later journeys started on different screens, and the walkers reused answers from earlier journeys.
- **Changes between "done", "minor issue" and "with help" in W11 come mostly from the rule caps,** not from what the docs said. Every W11 re-walk journey was capped because the walker clicked or opened links it had seen only in the accessibility tree.
- **One brief changed between the W12 walks.** The server's key value was different, because the test server's TLS identity was regenerated when it was reset. The rest of the brief was byte-identical.

## Findings

Severity is the verifier's. IDs are from the run: CF-* are app-walk findings, C-* are W11 docs findings, and AI-* come from a separate inspection of the screenshots.

### Fixed

All fix branches are local and unmerged.

| ID | Severity | What the user saw | Root cause | Branch and SHA | Re-walk verdict |
|---|---|---|---|---|---|
| CF-2 | major | The consent screen said each report sends "the server key you entered". The docs said reports carry the API key. | The v1.2.0 APK predates the string fix on main (1a1ee48). The Privacy docs still described the server key. | App text already fixed on main. Docs: `tau/fix-android-docs` 450ed10 | PROVEN: consent names the API key, then the phone's own key |
| CF-4 / C-03 | major | README said server 1.73.2 or newer. Getting started said 1.0.0 or later. | Getting started was never updated. | `tau/fix-android-docs` 7234a21 | PROVEN in both re-walks |
| C-02 (CF-3 on app pages) | major | Pages disagreed on whether the app is on F-Droid, IzzyOnDroid or Google Play. | The README and changelog described store listings that do not exist. | `tau/fix-android-docs` 4f4cdc9, 26ad87f | PROVEN on the app pages. The live release notes are still wrong; see CF-3 under Open. |
| C-07 | major | App docs said `http://` is refused everywhere. The server docs said the Android app accepts plain `http://` on a home network. | The app changed its rule in 1.2.0. The server docs were not updated. | `tau/fix-android-docs` 3c67391, 9440e34 | W11 re-walk (at 1f9bc64): NOT PROVEN, because the server page still contradicts. W12 re-walk: PROVEN for the Android README, Getting started and the form. The server side is an owner item. |
| C-08 | major | With the server's defaults, a user who followed only the app docs could not reach the server. Bind address, host substitution and the compose change were only in the server docs. | The app docs left out the server-side steps. | `tau/fix-android-docs` 9de0df4, f1bd261 | PROVEN |
| CF-6 | minor | First run promised "you come straight back here". Android opened a general list, and it took 2 Backs per switch to return. | The app opened the generic settings list, and its text did not match what Android does. | `tau/fix-android-permission-return` 1d5393f, e397c52, 9ae48cd | PROVEN: each switch opens directly, and one Back returns as the app says |
| CF-9 | minor | After pairing, the app named the phone without the install-id suffix that the docs show. | The Connected text built its own name instead of using the name the accepted report carried. | `tau/fix-android-fleet-name` 84109e2, 4f461f3, 03d4f59 (round 2) | PROVEN for the first pairing. Later rounds: see below. |
| CF-11 | minor | After connecting, the main view still showed "Works without a server" next to "Last report …". | The card did not check whether a server was set. | `tau/fix-android-connected-card` 6f03c2d, dce66e4 | PROVEN: the card stayed gone after reopening |
| AI-3 | minor | The consent screen listed per-app data, then said it never sends "anything about other apps". | "Other apps" did not say "apps that are not watched". | `tau/fix-android-consent-other-apps` 4d9806f | PROVEN |
| C-04 | minor | Obtainium was offered only in the README, not on the docs site. | Docs not updated. | `tau/fix-android-docs` 9d02f78 | PROVEN |
| C-09 | minor | The fleet-port section read as if the API key was no longer needed. | Missing sentence. | `tau/fix-android-docs` b9273f4 | PROVEN |
| C-11 | minor | Troubleshooting said a self-signed certificate always fails. Configuration said it works with a Server key. | Troubleshooting left out the Server key case. | `tau/fix-android-docs` 9e28fc9 | PROVEN |
| C-06 | minor | The How it works diagram said "HTTPS if the server URL uses it". The text said HTTPS only. | The diagram was out of date. | `tau/fix-android-docs` dcac5b1 | NOT EXERCISED: the walker never looked at the diagram |

The docs branch also carries review-round corrections: troubleshooting browser checks (3516068, 95a0a54, 1f9bc64) and a changelog line saying Google Play is in closed testing (5d440e1). The branch head is 9440e34, and its review approved it.

**CF-9 after round 2.** Two later rounds are not in the re-walk build:

- 5f1275c makes the shown name follow the name that later accepted reports carry.
- 1493365 closes two races: a report sent before the same server is saved again, and a write that was not synchronized.

1493365 passed review, with the full test suite green. Nobody re-walked either round.

### Open, needs a fix, with owner

- **CF-3, the live v1.2.0 release notes (major, owner).** They still say the APK comes from "GitHub Releases, F-Droid and IzzyOnDroid". The repo docs are fixed. The W12 re-walk walker read the release notes and saw the conflict, so the judge gave CF-3 NOT PROVEN. Only the owner can edit published release notes.
- **Server docs: plain HTTP for phones (major, owner, server repo).** The server's fleet page, under "Plain HTTP only on your own network", still says the Android app uses the same plain-HTTP list as Desktop. It must say that Android needs `https://` since app 1.2.0. Until it changes, C-07 stays NOT PROVEN for a reader who starts on the server docs.
- **CF-2, which server value goes in which field (unverified).** The app's hints point to "Fleet → Reveal API Key" and "the `CASHPILOT_UI_KEY` line". No walker could open the server's Fleet page to check those labels, so both walkers matched the longer key to Server key by elimination. This needs a walk with an owner account.
- **C-05, Android 13 notification and restricted-setting prompts (needs a device).** The docs say nothing on whether Android 13+ asks to allow notifications, or whether a sideloaded APK hits the "restricted setting" block on Notification access. Site search for "restricted" gives no results. No walk installed on the phone itself, so nobody knows whether the block happens.
- **CF-9 rounds 3 and 4.** 5f1275c and 1493365 are not merged. Both passed review.

Minor items the re-walks reported. Nothing in them is fixed, and the judge found that no fix caused them:

- The docs home lists Honeygain among the Google Play apps, but the README says the Play build leaves Honeygain out.
- The release page shows a SHA-256 digest, but no doc says how to check it.
- Three pages describe the referral links in three different ways.
- The Server key is called "Optional", but the docs do not say that the app sends it only to an `https://` address. A server reached only over plain HTTP cannot use the key. Give the app an HTTPS address instead, for example through an HTTPS proxy.
- "1.73.2 or newer (including 2.x)" does not say that 3.x qualifies.
- Getting started says "This address needs https://". Troubleshooting says "Not sending to …: it needs https://". The docs don't say whether these are two screens.
- The docs do not say how to find the server's LAN address to put in place of `<this host>`.

### Cosmetic, or reported only

- **CF-8 / AI-4.** Android's own notification-access dialog lists "Read your notifications … Reply to messages". That is broader than the app's promise. The wording is the system's, and the app's pre-screen comes first.
- **CF-10 / AI-1.** The Server key shows in plain text while the API key is masked. The docs treat the Server key as a pin, not a secret.
- **CF-12 (server repo).** The server's onboarding says "Step 1 of 3" over 4 items and still brands itself "CashPilot".
- **Keyboard covers the Server key field** on first-run step 3. Present in the original APK too.
- **Battery hint only in Settings.** "Reports may arrive late" does not show on the main view.
- **AI-5 to AI-20** (screenshot inspection): no status on the Battery card, footer covering card text, app vs Android names for the switches, an unlabelled gear as the only way into Settings, summary rows above a filled form, term drift ("Fleet", "your fleet", "your other machines"), wrap and indent glitches, and the "Test" button that also sends a real report.
- **Not product defects:** CF-1 (no owner account; harness), CF-5 / C-01 (GitHub lazy-loads the asset list), CF-7 (adb install skips the on-phone prompt by design of the test), C-13 (the test network's split DNS), CF-13 (referral links are disclosed). Not reproduced: C-10, C-12, AI-2, AI-19.

## What held up

- The official APK installed cleanly. First run explained each access before asking: what it reads, what it never reads, and that both accesses are optional.
- The Privacy page's reads / never-reads table answered the permission question in both docs walks.
- Test connection gave a plain answer in the app's own words: "Connected. Your server answered and accepted the key."
- The main view's status line was right in both walks. "Last report just now · sent every 15 min" moved to "1 min ago" on reopen.
- The app refused a plain `http://` address with a clear message. Both docs walkers chose HTTPS correctly, even while the server docs disagreed.
- The W12 re-walk found no new regression. The keyboard, plain-text pin and battery items it saw were already in the v1.2.0 APK.
- No walker needed source code to finish any journey.

## Not verified, and why

- **Real devices.** Only one Android 16 emulator was used. No real phone, no manufacturer skin, no Android 13 or 14.
- **Installing on the phone itself.** Every install used `adb install`. That skips Android's "Install unknown apps" prompt and any restricted-setting block on Notification access (C-05).
- **Play, F-Droid and IzzyOnDroid installs.** No walker could install any of them. Google Play is in closed testing and limited to invited testers, and the walkers were not invited. F-Droid and IzzyOnDroid do not list the app yet.
- **The release-signed APK in the re-walk.** The re-walk ran a debug build served in place of the release file. It proves the fixed code, not the release artifact.
- **The server's Fleet page.** Server onboarding needs a setup token from the server's logs, which only a person who installed the server has. No walker saw the phone listed in Fleet, its name there, its red "stopped reporting" state, or the server's labels for the keys.
- **CF-9 later rounds.** 5f1275c and 1493365 were never re-walked. Both passed review.
- **C-06.** The fixed diagram was on the page, but no walker examined it.
- **Long-running behaviour.** Each walk lasted minutes. Nobody checked reporting over hours, with battery optimisation on, or the 45-minute offline threshold.
- **App detection.** No earning apps were on the emulator, so the app only ever said "No supported app on this phone yet".

## What an agent cannot judge here

- Whether the consent and permission screens reassure a real person, or worry them. Android's own dialog is the likely worry point.
- Whether a person on a real phone follows the "press Back to return" step without thinking.
- Readability on real screen sizes and font scales, and use with TalkBack.
- Whether the referral disclosure feels fair to a real person.
- Anything that needs a real account, a setup token, or real earning apps.

## Prompt for a person's walk

Give this to a person with a real phone. Use Android 13 or newer, and if you can, also a phone from another maker such as Samsung or Xiaomi. They need a CashPilotClub server they installed themselves, with its owner account.

---

You are trying the CashPilotClub Android app for the first time. Use only the README (https://github.com/GeiserX/CashPilotClub-android) and the docs site (https://geiserx.github.io/CashPilotClub-android/). Write down what you expected, what you saw (exact words) and how long each step took. Take a screenshot whenever something surprises you.

1. **Install on the phone itself.** Open the latest release in the phone's browser, download `app-release.apk` and open it. Write down every question Android asks. If you can, check the file's SHA-256 against the digest on the release page, and say whether the docs helped.
2. **First run.** Answer each step. When the app sends you to Android's settings, does it open CashPilotClub's own switch? Does one Back bring you back? Does Android block Notification access as a "restricted setting", and if so, could you get past it from the docs? Does Android ask to allow notifications?
3. **Connect.** On your server's Fleet page, find the values the app asks for. Do the server's labels match the app's hints ("Reveal API Key", "the `CASHPILOT_UI_KEY` line")? Try your usual `http://` address first, then the `https://` address. Tap Test connection and copy the app's exact words.
4. **Check the server.** On the Fleet page, is the phone listed? Is its name exactly the name the app showed you, including the short id in brackets? Save the same server again in the app, then check whether the name still matches after the next report.
5. **Leave it alone.** Put the phone down for at least an hour with battery optimisation left as it is. Then check: what does the app say about its last report? Does the Fleet page ever show the phone in red?
6. **Install an earning app you already use,** if you have one. Does CashPilotClub see it?
7. **Say how it felt.** Which screen worried you or confused you? Was anything about permissions or referral links unclear?
