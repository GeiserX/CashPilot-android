# Getting started

CashPilotClub Android installs from an APK on the project's GitHub releases. It works on its own, and it can pair with a CashPilotClub server so the phone shows up in your fleet.

## Before you start

- A phone or tablet on **Android 8.0 (API 26) or later**. No root.
- Optional: a [CashPilotClub](https://geiserx.github.io/CashPilotClub/) server, version 1.73.2 or later, or CashPilotClub Desktop 0.39.6 or later, that the phone can reach, and its fleet key. Older releases mark the phone offline between its 15-minute reports. Without a server the app still shows which apps are running on the phone; the server adds the fleet view and the earnings figures.

Google Play is in closed testing: only invited testers can install the Play build. The app is not on F-Droid yet. For everyone else, the APK on GitHub is the build to install. It is signed with the project's release key.

## Install

1. Open the [latest release](https://github.com/GeiserX/CashPilotClub-android/releases/latest) on the phone and download `app-release.apk`. The `.aab` file next to it is for app stores; ignore it.
2. Open the downloaded file. Android asks you to allow installs from the browser or file manager you used ("Install unknown apps"); allow it for that app, then install.

To update, install the newer APK over the old one. Settings are kept.

To get updates without checking by hand, use [Obtainium](https://github.com/ImranR98/Obtainium) instead of step 1. With Obtainium installed, open [this link](https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22com.cashpilot.android%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2FGeiserX%2FCashPilotClub-android%22%2C%22author%22%3A%22GeiserX%22%2C%22name%22%3A%22CashPilotClub%20for%20Android%22%7D) on the phone. It adds CashPilotClub for Android to Obtainium, which checks GitHub for each new release and offers it as an update. Confirm the import, then tap **Install** in Obtainium.

## First run

The first launch walks through three short steps.

1. **Know when an earning app stops.** What the app does, in four lines. **Get started**.
2. **Let CashPilotClub see your apps.** **Allow** on **Notification access** and **Usage access** first shows what CashPilotClub reads and what it never reads, then **Continue to Android settings** opens CashPilotClub's own switch for that access (on Android 10 and older for notification access, or 9 and older for usage access, Android's list of apps, where you tap CashPilotClub). Switch it on, then press Back to return; Android does not return by itself. **Battery optimisation** is optional: **Open settings** opens Android's list of battery-optimised apps; choose All apps, then CashPilotClub, then Don't optimize. Without it, reports can arrive late while the screen is off. **Continue without them** is there too; the home screen then asks for the two accesses.
3. **Connect your server** (optional). Enter the **Server address**, for example `https://cashpilot.example.com`, and the **API key**: the server's `CASHPILOT_API_KEY`, which the owner can copy from the fleet page with **Reveal API Key** ([how the server's keys work](https://geiserx.github.io/CashPilotClub/fleet/#authentication)). With a server from 3.5.0 on, also fill the optional **Server key** with the `CASHPILOT_UI_KEY` line from its Fleet page, and use the `CASHPILOT_UI_FLEET_URL` address: the phone then reports only to that server ([the server key](configuration.md#the-server-key-pinning-the-fleet-port)). The address must start with `https://`, also on your own network, even though the server's docs list LAN addresses where `http://` works ([why](configuration.md#the-server-url-use-https)). For an HTTPS address, **Test connection** first shows where the reports go and what each one sends and never sends; **Connect and send** then saves the details, sends one report and shows **Connected**, **The server refused this API key**, **No answer from …** or **This address needs https://**. After **Connected**, **Finish**. **Use without a server** finishes without one; you can pair later from Settings.

## What a working start looks like

- The home screen leads with one line, for example **All 3 apps running**, and lists the installed supported apps. **N other supported apps** leads to the rest.
- With a server, the line under it reads **Last report 6 min ago · sent every 15 min**, and the phone appears on the server's fleet page as its maker and model plus the start of a random install id, for example `Google Pixel 8 (a1b2c3d4)`. The **Connected** message after **Test connection** quotes the same name. The first report also enrolls the phone: the server issues it its own key ([Configuration](configuration.md#the-fleet-key-and-enrollment)).
- Without a server, the line reads **No server · everything stays on this phone**. That is a supported mode, not an error.

If a step does not look like this, see [Troubleshooting](troubleshooting.md).
