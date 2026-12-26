# CLAUDE.md — CashPilot Android

## Overview
Android monitoring agent for CashPilot that tracks passive income apps (17 in the sideload build, 8 in the play build; see Known Apps) without root, reporting their status to the CashPilot fleet dashboard via periodic heartbeats.

## Tech Stack
- Kotlin 2.1+
- Jetpack Compose (Material 3)
- Ktor HTTP client
- Kotlinx Serialization
- DataStore Preferences
- Android SDK 26+ (minSdk), compileSdk 37.1 (Android 17 minor API level 1), targetSdk 36
- Gradle with version catalogs (`libs.versions.toml`)
- ProGuard (release builds: `isMinifyEnabled = true`, `isShrinkResources = true`)

## Development

```bash
# Build the debug APK of each flavour
./gradlew assembleSideloadDebug assemblePlayDebug

# Run tests (both flavours)
./gradlew test
```

Run Gradle on the build host from a Mac. Use `scripts/remote-gradle.sh` with
`test`, `assembleSideloadDebug`, or `lintSideloadDebug`. Set `CASHPILOT_BUILD_HOST` and
`CASHPILOT_BUILD_ROOT` in the environment or in the git-ignored
`scripts/remote-gradle.env`. Check GitHub Actions for CI status. New lint errors
fail the lint task. The baseline lives in `app/lint-baseline.xml`.

### Goldens

`app/src/test/screenshots/` holds one golden PNG per icon, and `screens/` one per
screen: every screen in four situations (healthy, problems, standalone, blind),
dark and light, plus three at font scale 1.3. Roborazzi renders Compose on the
JVM through Robolectric, so there is no emulator and it runs anywhere Gradle does.

```bash
./scripts/remote-gradle.sh verifyRoborazziSideloadDebug   # fail on any visual change (what CI runs)
./scripts/remote-gradle.sh recordRoborazziSideloadDebug   # re-record, only when a change is INTENDED
```

`remote-gradle.sh` syncs the goldens and any failure diffs back from the build
host; without that the record task looks like it did nothing.

Screen goldens are stable because Robolectric's NATIVE graphics draw text with
the fonts bundled in its android-all jar (not the machine's), the SDK is pinned
to 34, and every age and the version string on screen come from fixed test
values (the clock in `board/Situations.kt`, the version string in `board/Screens.kt`),
never the real clock or `BuildConfig`. Look at a
re-recorded image before committing it: a golden only proves "unchanged".

The screen list in `board/Screens.kt` also drives `AccessibilityTest` (48 dp
targets measured on the node's own size, since Compose widens touch bounds of
every clickable; a name on every tappable node; a heading per screen; no text
unreachable at font scale 1.3; TalkBack order on the home screen). Contrast is
`PaletteContrastTest`.

### Repository & Infrastructure

- **Package:** `com.cashpilot.android` (sideload build); `club.cashpilot.android` (play build, because Play reports `com.cashpilot.android` as taken)
- **Version source of truth:** `gradle.properties` (`VERSION_NAME`, `VERSION_CODE` = major*10000 + minor*100 + patch). Bump it in a PR before tagging: `release.yml` runs `scripts/check-release-version.sh` and refuses a tag that disagrees, because F-Droid builds from this file without our `-P` flags.
- **Release workflow:** Push a `v*` tag -> GitHub Actions builds signed APK+AAB, creates GitHub Release with the tag's CHANGELOG.md entry as its notes (`scripts/release-notes.sh`; a tag without an entry fails before the build)
- **CI workflow (`ci.yml`)** runs unit tests and verifies screenshot goldens. CI runs on upstream `main` also build and upload the signed APK as `app-release`. PR runs skip signing.
- **Signing keystore:** a JKS file kept outside the repository (alias: `cashpilot`). **The password is NOT recorded here — this repository is public.** It is kept with the maintainer's other credentials. The keystore is base64-encoded in the GitHub secret `KEYSTORE_BASE64`.
- **F-Droid: submitted, not listed yet.** MR !56196 (fdroiddata) adds the app at 1.3.2 (10302). Its recipe uses `UpdateCheckMode: Tags` and `AutoUpdateMode: Version`, so after inclusion F-Droid's checkupdates adds each new `vX.Y.Z` tag by itself, reading the version from `gradle.properties` at that tag; the APK it builds must match our release APK byte for byte. The recipe is `fdroid/com.cashpilot.android.yml`, with NonFreeAdd declared; steps in `PUBLISHING.md`.

## Architecture

```
com.cashpilot.android/
├── model/           # Data classes (Heartbeat, AppStatus, MonitoredApp, Settings)
├── service/         # Background work (Heartbeat, HeartbeatWorker, AppNotificationListener, AppDetector)
├── ui/              # Compose UI (MainActivity, screens, theme, components)
│   ├── board/       # The screens: Board.kt (every word and colour, pure, unit-tested), Kit, HomeScreens, Onboarding, SettingsScreen, BoardApp (navigation)
│   └── theme/       # Classic night and Light palettes
└── util/            # Utilities (SettingsStore, formatters)
```

### Key Components

- **HeartbeatWorker / Heartbeat**: WorkManager job every 15 minutes (plus one on app open and on server-detail changes) that POSTs app status to the CashPilot server with Ktor. `Heartbeat` keeps the last result on disk so the UI survives process death. No foreground service and no `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`: Google Play restricts both for this kind of app, and `BackgroundPolicyTest` guards it.
- **AppNotificationListener**: NotificationListenerService that detects when monitored apps have active foreground notifications. Primary detection mechanism — instant callback.
- **AppDetector**: Combines NotificationListener state with UsageStatsManager (last active time) and NetworkStatsManager (per-app bytes tx/rx) for complete app health picture.
- **SettingsStore**: DataStore-backed persistence for server URL, fleet API key, heartbeat interval, and enabled app list.

### Detection Strategy

Three complementary APIs, no root required:

1. **NotificationListenerService** — proves the app's foreground service is alive (instant)
2. **UsageStatsManager** — last foreground time, ~2h bucket resolution
3. **NetworkStatsManager** — per-app bandwidth in last 24h, proves data is flowing

### Heartbeat Protocol

POST to `{serverUrl}/api/workers/heartbeat` with bearer auth (fleet API key via `CASHPILOT_API_KEY`). Payload matches the server's `WorkerHeartbeat` schema (`name`, `url`, `containers`, `system_info`). Android-specific app status is packed into `system_info.apps`.

## Key Rules
- Never hardcode the CashPilot server URL or API key
- Uses Bearer auth for server communication
- minSdk is 26 — guard any API 29+ calls with `Build.VERSION.SDK_INT` checks (lint enforces)
- Use cancel-and-replace Job pattern for concurrent coroutine operations (see `refreshJob` in MainViewModel)
- Use `ensureActive()` after `withContext(Dispatchers.IO)` blocks to discard stale results
- Use `AppOpsManager` to check usage access permission (not `UsageStatsManager.queryUsageStats` heuristic)
- DataStore text field writes should be debounced (500ms per-field cancel-and-replace)
- License: GPL-3.0

## Known Apps

Two product flavours (`app/build.gradle.kts`): sideload keeps applicationId `com.cashpilot.android`, play uses `club.cashpilot.android`:

- **sideload**: the APK on GitHub Releases and F-Droid. Watches `KnownApps.everywhere` (8 apps, all on Google Play) plus `FlavourApps.extra` in `src/sideload/` (9 apps: Honeygain, EarnApp, Earn.fm, PacketStream, ByteBenefit, Traffmonetizer, AntGain, ProxyBase Markets, Uprock — off Play, or removed by Play Protect). Their package queries are in `src/sideload/AndroidManifest.xml`.
- **play**: the AAB for Google Play. Watches `KnownApps.everywhere` only.

The release APK is the sideload build, the AAB the play build; `release.yml` publishes them as `app-release.apk` and `app-release.aab`.

Titan Network and Nodepay are left out on purpose, with the reasons in `LEFT_OUT` in `KnownAppsTest`. Do not add them back without reading the records linked there.

When adding new apps:
1. **Verify exact package name** via `adb shell pm list packages | grep -i <name>`, or `aapt2 dump badging` on the provider's APK. Play Store URLs are unreliable
2. On Play and not removed by Play Protect: add to `KnownApps.everywhere` and to `<queries>` in `src/main/AndroidManifest.xml`. Otherwise: add to `FlavourApps.extra` and `<queries>` in `src/sideload/`, and to `SIDELOAD_ONLY` in `KnownAppsTest`
   Set `installSource` to what the link really gives: `GOOGLE_PLAY` for a live Play listing, with no `downloadUrl`; `DIRECT_APK` for a `downloadUrl` that reaches an APK without signing up; `PROVIDER_SITE` for an app with neither, which shows only Sign up
3. The slug must be the file name of the app's entry in the CashPilot catalogue (`services/<folder>/<slug>.yml`)
4. Update the README, `docs/configuration.md` and the store listing counts
5. `KnownAppsTest` checks, with `CATALOG_DRIFT=1` (the Catalog drift workflow, weekly and on each push to main, never on a PR), that each referral link matches the catalogue and that each flavour watches exactly the live (`active` or `beta`) catalogue entries whose `platforms` list `android`. Run it locally with `CATALOG_DRIFT=1 ./gradlew testSideloadDebugUnitTest --tests '*KnownAppsTest*'`; check the report says 0 skipped

An app added in a release starts switched on for existing users too: `SettingsStore` keeps the set of apps it knew (`seen_slugs`), and `Settings.enabledFrom` switches on every app not in it. An app that comes back, such as Traffmonetizer in 1.3.1, is already in that set, so it keeps its saved setting. The first save also adds the apps of 1.1.0 (`watchedIn110`), so one of those can be off on a phone first set up while it was missing.

Dropped: IPRoyal Pawns and Repocket (ended bandwidth sharing in 2026), Peer2Profit and GagaNode (dead), Noderr (its app's code does things its site does not explain), PassiveApp, Acurast Lite, Money SMS, McMoney and SMS Profit (not in the CashPilot catalogue).

## APK Installation via adb

Install `app-release.apk` signed with the release key. Android requires a
matching signing key to update an installed app.

Download the latest tagged APK from
[GitHub Releases](https://github.com/GeiserX/CashPilot-android/releases/latest).

```bash
unset GITHUB_TOKEN GH_TOKEN
APK_DIR=$(mktemp -d)
gh release download --pattern app-release.apk --dir "$APK_DIR"
```

To test an unreleased build, find a successful run with an `app-release`
artifact in [CI runs on `main`](https://github.com/GeiserX/CashPilot-android/actions/workflows/ci.yml?query=branch%3Amain).
Use that run's ID in place of `RUN_ID`. CI artifacts expire.

```bash
unset GITHUB_TOKEN GH_TOKEN
APK_DIR=$(mktemp -d)
gh run download RUN_ID --name app-release --dir "$APK_DIR"
```

Install the downloaded APK with `adb install -r "$APK_DIR/app-release.apk"`.
If the signing keys differ, uninstall with `adb uninstall com.cashpilot.android`
before retrying. Uninstalling erases app data.

## What NOT to Build Yet

- Earnings collection on Android (server handles this)
- Auto-start monitored apps (requires accessibility service)
- Root-only features (Shizuku process enumeration)
- Widget — defer until core monitoring is solid

*Generated by [LynxPrompt](https://lynxprompt.com) CLI*


<!-- BEGIN BEADS INTEGRATION v:1 profile:minimal hash:6cd5cc61 -->
## Beads Issue Tracker

This project uses **bd (beads)** for issue tracking. Run `bd prime` to see full workflow context and commands.

### Quick Reference

```bash
bd ready              # Find available work
bd show <id>          # View issue details
bd update <id> --claim  # Claim work
bd close <id>         # Complete work
```

### Rules

- Use `bd` for ALL task tracking — do NOT use TodoWrite, TaskCreate, or markdown TODO lists
- Run `bd prime` for detailed command reference and session close protocol
- Use `bd remember` for persistent knowledge — do NOT use MEMORY.md files

**Architecture in one line:** issues live in a local Dolt DB; sync uses `refs/dolt/data` on your git remote; `.beads/issues.jsonl` is a passive export. See https://github.com/gastownhall/beads/blob/main/docs/SYNC_CONCEPTS.md for details and anti-patterns.

## Agent Context Profiles

The managed Beads block is task-tracking guidance, not permission to override repository, user, or orchestrator instructions.

- **Conservative (default)**: Use `bd` for task tracking. Do not run git commits, git pushes, or Dolt remote sync unless explicitly asked. At handoff, report changed files, validation, and suggested next commands.
- **Minimal**: Keep tool instruction files as pointers to `bd prime`; use the same conservative git policy unless active instructions say otherwise.
- **Team-maintainer**: Only when the repository explicitly opts in, agents may close beads, run quality gates, commit, and push as part of session close. A current "do not commit" or "do not push" instruction still wins.

## Session Completion

This protocol applies when ending a Beads implementation workflow. It is subordinate to explicit user, repository, and orchestrator instructions.

1. **File issues for remaining work** - Create beads for anything that needs follow-up
2. **Run quality gates** (if code changed) - Tests, linters, builds
3. **Update issue status** - Close finished work, update in-progress items
4. **Handle git/sync by active profile**:
   ```bash
   # Conservative/minimal/default: report status and proposed commands; wait for approval.
   git status

   # Team-maintainer opt-in only, unless current instructions forbid it:
   git pull --rebase
   git push
   git status
   ```
5. **Hand off** - Summarize changes, validation, issue status, and any blocked sync/commit/push step

**Critical rules:**
- Explicit user or orchestrator instructions override this Beads block.
- Do not commit or push without clear authority from the active profile or the current user request.
- If a required sync or push is blocked, stop and report the exact command and error.
<!-- END BEADS INTEGRATION -->

## Where the tracker syncs

This repo is public, so its tracker syncs only to the private remote named by `sync.remote` in `.beads/config.yaml`. The block above says sync uses "your git remote". Here that never means this GitHub repo. Don't add it as a Dolt remote and don't push `refs/dolt/*` to it.
