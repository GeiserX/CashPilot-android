# Usage

Day to day you open the app, read the first line, and leave it alone. It keeps checking in the background.

## The home screen

From top to bottom:

- **The verdict.** One line that answers "is everything running?": **All 6 apps running**, **2 of 6 apps stopped**, **Finish setup for URnetwork** when an app still needs setup steps, or **4 of 6 apps running** when CashPilot Club can't see the rest. The ring beside it is green, red, blue or amber to match.
- **The server line.** **No server · everything stays on this phone** without a server. With one: **Last report 6 min ago · sent every 15 min**, **Paired with … · waiting for the first report** before the first, **No report has reached … for 25 min** in amber when reports fail, or **Last report 2 h ago · reports are late** in amber when none has gone out for over an hour.
- **What needs you.** When more than one thing is wrong, a numbered list in the order to fix them: stopped apps (by name), then the server, then a missing access, then battery optimisation (only with a server, because it only delays reports). Each item has its button. A single stopped app needs no list: its row has an **Open** button.
- **The apps.** One row per installed, watched app, problems first. Tap a row for its details.
- **The earnings strip** (below), and **N other supported apps** for the ones not installed.

Pull the screen down to check every app again. The app also checks each time you come back to it, for example after granting an access.

## What each app state means

| State | Colour | Meaning | What to do |
|---|---|---|---|
| Running | green | One signal proved the app is alive: an ongoing notification, foreground use in the last 15 minutes, or more than 1 KB of traffic in the last 2 hours. The row shows its traffic over the last 24 hours. | Nothing. |
| Stopped | red | Android marks the app as force-stopped, or every signal was available and none showed life. The row says when it was last opened. Android records that, not when the app stopped. | Tap **Open**. Opening the app usually starts it again. |
| 3 steps left | blue | The app needs setup steps of its own before it earns, and you have not marked them as done. Today that is URnetwork, and ProxyBase Markets in the APK. | Tap the row, follow the steps, then tap **Done**. |
| Can't see it | amber | Nothing showed life, and one of the two accesses is missing, so CashPilot Club cannot know. With both accesses on, it means that the app gave no clear sign: usually its notification ended, and its traffic can be older than that. | If an access is missing, turn it back on; do not restart the app. If both are on, open the app. |
| Not watched | grey | You switched the app off. It leaves the home screen and the reports. | Switch it back on in Settings, Apps to watch. |

Can't see it is not Stopped on purpose. A phone that cannot see used to report every app as stopped, and a restart does not fix a missing permission. The server gets three answers: `running`, `stopped` or `unknown`. An app with steps left is reported as `unknown`.

## An app's details

Tap a row to see the app's state, an **Open** button, the server's figure for it, its data use over the last 24 hours, when it was last opened, and a **Watched by CashPilot Club** switch. If the app has no launcher entry, **Open** shows its page in Android's settings instead.

### Apps that need setup steps

Some apps share nothing after you install them and sign in. Their page shows **Finish setup to earn**: the steps in order, with the names that the other app uses, and what sharing your connection means. Tap **Done** when you finish. CashPilot Club cannot read the other app's settings, so it takes your word for it.

After that, the app is judged like any other. **Show setup steps again** brings the steps back, and so does a new install of the app. Both clear your confirmation: the app shows its steps left and your server gets `unknown` until you tap **Done** again. If the app runs but uploads almost nothing in 24 hours, a day or more after you tapped Done, the page says that a step may still be off. This needs usage access.

## When the app cannot see

- **Neither access granted:** unless an app is force-stopped, which Android tells without them, the home screen is replaced by **CashPilot Club can't see your apps yet**, with **Allow notification access** and **Allow usage access**. Nothing is shown as stopped, because nothing is known.
- **One access missing:** it appears in the list of what needs you, with **Turn on**.

Each **Allow** or **Turn on** first shows what CashPilot Club reads and what it never reads, then opens Android's settings. **Not now** goes back without opening them.

## Earnings

With a server paired, each report's answer can carry what the server has recorded for the platforms on this phone. The strip shows the total for the last 30 days (the server picks the window), and each app's detail page shows its own figure.

- **Nothing read yet** means the server has no figure for these apps. It is not zero, and the app never shows `$0.00` for it.
- **From 7 h ago** appears when the newest figure is more than an hour old. The app keeps the last figure while the phone is offline rather than blanking it.
- A figure marked **\*** is a provider balance for your whole account, because the app runs on more than one of your devices; one footnote under the strip says so.
- Without a server the strip reads **Add a server to see figures**; tap it to open Settings.

## No supported app installed

The home screen says **No supported app on this phone yet**, explains that CashPilot Club works without a server (only while no server is set), and offers **Show a demo with sample data** and the list of supported apps. Installed apps appear by themselves.

## Supported apps

The list of apps CashPilot Club can watch, with a note at the top: **Sign up** opens the provider's website with CashPilot Club's referral code, which supports the project. **Play Store** opens the app's Google Play listing, and **Download** opens the provider's own download for an app that is not on Google Play. Neither carries a referral code. An app that has no official direct download shows only **Sign up**. What any app pays depends on the provider, your connection and your region.

## Demo mode

Settings, **Demo mode** (or the button on the empty home screen) shows the home screen with sample data under a **Demo · sample data, nothing here is real** banner. **Exit** or Back leaves it.

## Settings

The gear icon on the home screen opens Settings, grouped by what you are checking:

- **Server:** its state, the API key masked to its last four characters, the address and key fields, and **Test connection**, which saves the address and key, sends one report now and says what the server answered. Typing alone saves nothing, and an address that gets no reports yet gets the report disclosure first ([Configuration](configuration.md)).
- **This phone:** notification access, usage access and battery optimisation, each with its current state. Tap one to change it.
- **Apps to watch:** a switch per installed app, in order of name, and the full list of supported apps.
- **About:** the version and source code, the CashPilot Club server project, the sponsor page, and demo mode.

The app follows the phone's dark or light setting, with the CashPilot Club web dashboard's Classic night and Light colours.
