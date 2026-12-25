---
hide:
  - navigation
---

# CashPilotClub Android { .cpa-visually-hidden }

<p align="center">
  <img src="images/banner.svg" alt="CashPilotClub Android: every earner, every box, one view" width="100%">
</p>

<p align="center">
  <a href="https://github.com/GeiserX/CashPilotClub-android/releases"><img alt="Downloads" src="https://img.shields.io/github/downloads/GeiserX/CashPilotClub-android/total?style=flat-square&logo=android"></a>
  <a href="https://github.com/GeiserX/CashPilotClub-android/stargazers"><img alt="GitHub Stars" src="https://img.shields.io/github/stars/GeiserX/CashPilotClub-android?style=flat-square&logo=github"></a>
  <a href="https://github.com/GeiserX/CashPilotClub-android/releases/latest"><img alt="Release" src="https://img.shields.io/github/v/release/GeiserX/CashPilotClub-android?style=flat-square"></a>
  <a href="https://github.com/GeiserX/CashPilotClub-android/blob/main/LICENSE"><img alt="License: GPL-3.0-or-later" src="https://img.shields.io/github/license/GeiserX/CashPilotClub-android?style=flat-square"></a>
</p>

---

!!! note "CashPilot is now CashPilotClub"
    The app ID and your settings stay as they are, and updates install over your current app. The repository is now `GeiserX/CashPilotClub-android`; old links to it redirect. Questions and ideas: [GitHub Discussions](https://github.com/GeiserX/CashPilotClub/discussions) or [Discord](https://discord.gg/UzsZYAh2yk).

**Every earner, every box, one view.** **CashPilotClub Android** is the Android agent of CashPilotClub, the self-hosted dashboard for bandwidth sharing, DePIN, mining, GPU compute and storage earners. It tells you which of your earning apps are actually running on your phone, without root. It watches 19 apps in the APK and 10 in the Google Play build (MystNodes, Grass, Trees App, Bytelixir and more) through three Android APIs. A bandwidth app that has stopped earns nothing and usually shows nothing on the phone; here it goes to the top of the list in red. Paired with a [CashPilotClub](https://geiserx.github.io/CashPilotClub/) server, the phone joins your fleet next to the Docker workers and shows what its platforms earned. Start with [Getting started](getting-started.md), then [Usage](usage.md).

<div class="grid cards" markdown>

-   :material-android: **[Getting started](getting-started.md)**

    ---

    Download the APK from GitHub releases and install it on Android 8.0 or later.

-   :material-play-circle-outline: **[First run](getting-started.md#first-run)**

    ---

    Grant two accesses, and pair a server if you have one.

-   :material-view-dashboard-outline: **[Usage](usage.md)**

    ---

    The status board, what Running, Stopped and Can't see it mean, and the earnings strip.

-   :material-format-list-bulleted: **[Configuration](configuration.md)**

    ---

    Every setting, the fleet key and enrollment, heartbeat timing, the app list.

</div>

## What it does

- Leads with one line saying whether every app is running, then each watched app as **Running**, **Stopped** or **Can't see it**, the ones that need attention first, with an **Open** button on a stopped one.
- Sees a running app the moment its ongoing notification appears, and confirms quiet ones from their recent foreground use and network traffic.
- Says **Can't see it** when a missing permission hides an app, instead of calling it stopped, so you fix the permission rather than restart an app that was fine.
- Sends a heartbeat to your CashPilotClub server every 15 minutes, and when you open or return to the app, so the fleet page lists the phone and its apps next to your servers.
- Shows the earnings the server recorded for the platforms on the phone, marks figures older than an hour, and never shows a missing figure as zero.
- Works without a server as a monitor for the phone alone.

[How it works](how-it-works.md) has the detection rule and what a heartbeat carries.

## How it runs

- No always-running service and no permanent notification: Android's WorkManager runs the heartbeat, and keeps the schedule across restarts. No root, no ADB, no accessibility service.
- Two special accesses, Notification Access and Usage Access. Turning battery optimization off for CashPilotClub is optional and keeps reports on time with the screen off.
- One `POST /api/workers/heartbeat` to your server per interval, authenticated with this phone's own key after the first one. The settings are on [Configuration](configuration.md).
- Installed from the APK on [GitHub releases](https://github.com/GeiserX/CashPilotClub-android/releases/latest); it is not on Google Play or F-Droid yet. The Google Play build below exists in the code but is not published.

## What it does not do

- It does not start, stop or control the apps. It watches them; restarting a stopped one is up to you.
- It does not read notification content, only whether a monitored app has an ongoing notification.
- It does not collect earnings itself. The figures come from the CashPilotClub server, and without one the earnings card stays empty.
- It watches the 19 apps it knows (10 in the Google Play build). A new app needs a new release.

## Privacy

- App states go only to the CashPilotClub server you enter. The Play build also supports [optional reviews](privacy.md#google-play-reviews) through Google Play.
- The heartbeat carries the phone's maker and model, a random install id (a phone updated from 1.1.0 or older keeps its earlier name, with a short Android ID, for its server), the Android version and the monitored apps' states and traffic; nothing about other apps. [How it works](how-it-works.md#what-a-heartbeat-carries) lists every field.
- Reports go over HTTPS on every network. For a server at home, use the [pinned fleet port or a local HTTPS proxy](configuration.md#the-server-url-use-https).

## Disclosure

For an app that is not installed, **Sign up** opens the provider's website through a referral link: if you sign up through it, the maintainer may earn a commission, at no cost to you. To avoid it, use the **Play Store** or **Download** button next to it, which goes straight to the app. EarnApp and Uprock have only **Sign up**, because no official link gives their Android app without an account.

## Getting help

- Something wrong: read [Troubleshooting](troubleshooting.md), then open an [issue](https://github.com/GeiserX/CashPilotClub-android/issues) with what its "Reporting a bug" section lists.
- A security problem: follow the [security policy](https://github.com/GeiserX/CashPilotClub-android/blob/main/SECURITY.md), never a public issue.
- Building it or sending a fix: [Development](development.md). The server, the desktop app and the integrations: [Related projects](related.md).

## Useful tools & discounts

Looking for hardware to run earners, crypto tax and wallet tools, or uptime alerts for your boxes? See [Tools & Discounts](tools.md).

## License

CashPilotClub Android is released under the [GPL-3.0-or-later](https://github.com/GeiserX/CashPilotClub-android/blob/main/LICENSE) license.
