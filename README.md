<p align="center">
  <img src="docs/images/banner.svg" alt="CashPilotClub Android" width="900"/>
</p>

# CashPilotClub Android

[![Release](https://img.shields.io/github/v/release/GeiserX/CashPilotClub-android?style=flat-square)](https://github.com/GeiserX/CashPilotClub-android/releases/latest)
[![CI](https://github.com/GeiserX/CashPilotClub-android/actions/workflows/ci.yml/badge.svg)](https://github.com/GeiserX/CashPilotClub-android/actions/workflows/ci.yml)
[![OpenSSF Scorecard](https://api.scorecard.dev/projects/github.com/GeiserX/CashPilotClub-android/badge)](https://scorecard.dev/viewer/?uri=github.com/GeiserX/CashPilotClub-android)
[![License](https://img.shields.io/github/license/GeiserX/CashPilotClub-android?style=flat-square)](LICENSE)
[![codecov](https://codecov.io/gh/GeiserX/CashPilotClub-android/graph/badge.svg)](https://codecov.io/gh/GeiserX/CashPilotClub-android)

**Every earner, every box, one view.** Website: https://cashpilot.club, on X: https://x.com/CashPilotClub

> CashPilot is now **CashPilotClub**. The app ID and your settings stay as they are, and updates install over your current app. This repository is now `GeiserX/CashPilotClub-android`; old links to it redirect.

Questions and ideas: [GitHub Discussions](https://github.com/GeiserX/CashPilotClub/discussions) or [Discord](https://discord.gg/UzsZYAh2yk).

CashPilotClub Android is the Android agent of [CashPilotClub](https://github.com/GeiserX/CashPilotClub), the self-hosted dashboard for bandwidth sharing, DePIN, mining, GPU compute and storage earners. It checks, without root, which earning apps are installed and running on your phone, and reports them to your CashPilotClub fleet, so the phone shows up next to your servers and desktops.

<p align="center">
  <img src="app/src/test/screenshots/screens/home_healthy_dark.png" alt="Home screen, dark: All 6 apps running" width="270"/>
  <img src="app/src/test/screenshots/screens/home_problems_light.png" alt="Home screen, light: 2 of 6 apps stopped, four things to fix listed in order" width="270"/>
</p>

<p align="center">
  <a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22com.cashpilot.android%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2FGeiserX%2FCashPilotClub-android%22%2C%22author%22%3A%22GeiserX%22%2C%22name%22%3A%22CashPilotClub%20for%20Android%22%7D"><img src="docs/images/badge_obtainium.png" alt="Get CashPilotClub for Android on Obtainium" height="54"/></a>
</p>

## Android testers wanted

**We need your help.** If you find CashPilotClub useful, please join the Google Play test. Google only lets us publish the app after 12 people have been in the test for 14 days in a row.

1. Join the [testers group](https://groups.google.com/g/geiserx-android-testers) with the Google account you use in the Play Store.
2. Open the [test page](https://play.google.com/apps/testing/club.cashpilot.android) with the same account and tap **Become a tester**.
3. Tap **download it on Google Play**, install the app, and keep it installed until the test ends.

More details and help: [issue #202](https://github.com/GeiserX/CashPilotClub-android/issues/202).

## Features

- Watches 19 earning apps: Trees App, MystNodes, Bytelixir, Wipter, URnetwork, Nodle Cash, Grass, Nodepay, Teneo, Titan Network, Honeygain, EarnApp, Earn.fm, PacketStream, ByteBenefit, Traffmonetizer, AntGain, ProxyBase Markets and Uprock. The APK here has all 19. The Google Play build watches the 10 carried on Google Play and leaves out the 9 off-Play / direct-APK apps
- One line says whether every app is running; when one is not, the home screen says what and gives the button that fixes it, such as **Open**
- Detects each app from its ongoing notification, and confirms activity from its network traffic and recent use
- Joins your fleet: a report every 15 minutes through WorkManager, so the phone appears next to Docker workers and CashPilotClub Desktop
- Test connection sends one report and tells you whether the server answered and accepted your key
- Sends monitoring data only to your own CashPilotClub server or CashPilotClub Desktop
- Setup explains each permission before Android asks, and you can skip the permissions or the server
- Accessibility tested: 48 dp touch targets, TalkBack labels and order, text at 1.3x, WCAG AA contrast
- No root, no permanent notification and no battery exemption request; Android 8.0 or later

## Quick start

1. Download `app-release.apk` from the [latest release](https://github.com/GeiserX/CashPilotClub-android/releases/latest) and install it. To get updates without checking by hand, tap the **Get it on Obtainium** badge above on your phone instead. It adds CashPilotClub for Android to [Obtainium](https://github.com/ImranR98/Obtainium), which checks GitHub for each new release and offers it as an update. The badge only adds the app to Obtainium: confirm the import, then tap **Install** in Obtainium before you go on to step 2.
2. Grant Notification Access and Usage Access. Turning battery optimisation off for CashPilotClub is optional and makes late reports less likely; Android can still delay them.
3. In Settings, enter your CashPilotClub server’s `https://` URL and the fleet key (`CASHPILOT_API_KEY` on the server). Plain `http://` does not work, also on your own network, even where the server's docs say it does. [Set up HTTPS on a local network](docs/configuration.md#the-server-url-use-https) if your server still uses plain HTTP.
4. Tap **Test connection**. On the screen that lists what a report sends, tap **Connect and send**. Nothing is saved or sent before that.

Needs Android 8.0 (API 26) or later. To report to a server, it needs a reachable CashPilotClub server, 1.73.2 or newer (including 2.x), or CashPilotClub Desktop 0.39.6 or newer (including 1.x).

## Documentation

Everything below is on the site, https://geiserx.github.io/CashPilotClub-android/.

- [Getting started](https://geiserx.github.io/CashPilotClub-android/getting-started/): install the APK, the first-run steps, and what a working start looks like
- [Usage](https://geiserx.github.io/CashPilotClub-android/usage/): the home screen, what each app state means, earnings, settings
- [Configuration](https://geiserx.github.io/CashPilotClub-android/configuration/): every setting, the fleet key and enrollment, heartbeat timing, the app list
- [How it works](https://geiserx.github.io/CashPilotClub-android/how-it-works/): the three detection APIs, the running rule, what a heartbeat carries, privacy
- [Troubleshooting](https://geiserx.github.io/CashPilotClub-android/troubleshooting/): symptom, cause, fix, and what to put in a bug report
- [Development](https://geiserx.github.io/CashPilotClub-android/development/): building, tests, releases, the stack
- [Related projects](https://geiserx.github.io/CashPilotClub-android/related/): the CashPilotClub server, desktop app and integrations

## Related projects

[CashPilotClub](https://github.com/GeiserX/CashPilotClub), [CashPilotClub Desktop](https://github.com/GeiserX/CashPilot-Desktop), [CashPilotClub for Home Assistant](https://github.com/GeiserX/cashpilot-ha), [CashPilotClub MCP](https://github.com/GeiserX/cashpilotclub-mcp).

## Useful tools & discounts

If you are building or growing a CashPilotClub setup, these tools and discounts pair well with it:

- **[Seeed Studio](https://www.seeedstudio.com/?ref=z9chjIn)** — single-board computers and sensors to run earners at home.
- **[FreshMiners](https://freshminers.com/?ref=35)** — mining hardware for the mining earners.
- **[CoinTracking](https://cointracking.info?ref=G962413)** — track what your earners pay out; **10% off** paid plans with code `G962413`.
- **[CoinLedger](https://coinledger.io?fpr=yzipn7)** — crypto tax forms for your earner payouts; **10% off** with code `CRYPTOTAX10`.
- **[Koinly](https://koinly.io/?via=FFF185D5)** — crypto tax reports from your wallets and exchanges.
- **[BitBox](https://bitbox.swiss/?ref=zqjjajhn)** — a hardware wallet to hold the crypto your earners pay.
- **[Better Stack](https://betterstack.com/?ref=b-kcns)** — uptime monitoring and alerts for the boxes that run your earners.
- More tools and discounts across GeiserX projects: **[geiserx.github.io/referrals](https://geiserx.github.io/referrals/)**.

<sub>Some links above may be affiliate links — if you use them, the author may earn a small commission at no extra cost to you, which helps keep this project maintained. Direct support: [GitHub Sponsors](https://github.com/sponsors/geiserx) · [Buy Me a Coffee](https://www.buymeacoffee.com/geiser).</sub>

## License

[GPL-3.0-or-later](LICENSE)

The code license does not cover the "CashPilotClub" name, the earlier name "CashPilot" or the logo. See the [name and logo policy](TRADEMARK.md).
