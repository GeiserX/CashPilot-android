# How it works

CashPilot Club Android detects which passive income apps are installed and running on the phone with three Android APIs. None of them needs root.

| API | Signal | Latency |
|-----|--------|---------|
| **NotificationListenerService** | The app has an ongoing (non-dismissable) notification showing | Instant |
| **NetworkStatsManager** | The app sent or received more than 1 KB in the last 2 hours | Up to about 4 h |
| **UsageStatsManager** | The app was in the foreground in the last 15 minutes | Up to 15 min |

The latency is how long the signal can stay on after the app dies. Android counts traffic in blocks of two hours and hands out part of a block in proportion, so the last 2 hours can include bytes that are almost 4 hours old.

It sends periodic heartbeats to your CashPilot Club server, so the fleet view shows phones next to the Docker workers.

```
CashPilot Club Server (fleet dashboard)
        ^
        | POST /api/workers/heartbeat (Bearer auth, HTTPS only)
        |
CashPilot Club Android
├── HeartbeatWorker (WorkManager, POST every 15 min)
├── AppNotificationListener (instant app detection)
├── AppDetector (UsageStats + NetworkStats)
└── Jetpack Compose UI (status board, onboarding, settings)
```

## Running, stopped or can't tell

One signal is enough to call an app running. Calling it stopped needs every signal to have been available and silent. Anything in between is "can't tell", never a guess:

| Signals the phone can see | Any of them positive | Answer |
|---|---|---|
| any | yes | running |
| all (both accesses granted) | no | stopped |
| some or none | no | can't tell |

Two things outweigh traffic, because traffic only shows that the app was alive at some point in the last hours:

- **Android marks the app as force-stopped.** Such an app cannot run until someone opens it, so it is stopped at once. Android gives this mark without either access, and keeps it after a restart of the phone.
- **The app's ongoing notification ended.** The traffic can be from before or after that moment, so traffic alone is "can't tell" for the next 4.5 hours. After that, all the traffic in the window is from after the notification ended, and it proves the app is running again. If there is no traffic, the app is stopped. A notification that you swipe away does not count, because the app still runs.

An app that never shows a notification keeps its running state on traffic alone. Some deaths leave no sign, and then old traffic can keep an app at running for up to about 4 hours:

- the phone killed an app that showed no notification;
- Notification Access is off, so CashPilot Club did not see the notification end;
- CashPilot Club was not running when the notification ended;
- the phone restarted and the app did not start again.

Usage Access covers two of the three signals (foreground time and traffic), so without it most bandwidth apps, which run in the background without a visible notification, cannot be judged. The heartbeat sends the same three answers as `running`, `stopped` and `unknown`, so the fleet page does not report a stopped app the phone never saw.

## What a heartbeat carries

- `client_id`: a random install id the app makes once. It never leaves the phone in a backup, so reinstalling the app or clearing its data makes a new one. The app reads no hardware or Android ID for it.
- A name: the phone's maker and model plus the first 8 characters of that id, for example `Google Pixel 8 (a1b2c3d4)`.
- A phone updated from app 1.1.0 or older sends the server it was set to at the update its earlier name instead of `client_id`, so that server keeps seeing the same worker. The name holds the first 8 characters of the phone's Android ID: the app copied it once, at the first start after the update, and once it has saved its install id it never reads the Android ID again (a failed save means the next try reads it once more). Clearing the app's data drops the copy. Any other server gets the install id.
- With the old name, the phone sends its install id as `new_client_id`. A CashPilot server that supports it moves the worker to the install id when the phone reports with its own key, and keeps the row, its key, settings and history. The reply's `client_id` tells the phone the worker moved. Once the phone has that reply and has saved the change, it deletes the copied name and reports under the install id from then on. Until then, as when a reply is lost, the next report to that server carries the old name again (any other server gets the install id), and the server answers it under the install id. An older server, or CashPilot Desktop, ignores the field, and the phone keeps the old name for it.
- For each installed, switched-on app: its slug, the running answer, whether its ongoing notification is showing, bytes uploaded and downloaded over the last 24 hours, and its last foreground time.
- The same apps again as `containers`, the shape older CashPilot Club servers read, so they still list the phone.
- `system_info`: `Android`, the Android version and API level, the CPU architecture, `device_type: android` and this app's version, which lets the fleet page flag phones on an old build.

The server's answer can carry this phone's own key (see [Configuration](configuration.md#the-fleet-key-and-enrollment)) and the earnings figures the home screen shows.

## Privacy

The app sends reports only to your own CashPilot Club server, once you add one. Links you tap in the app (GitHub, signup pages, the Play Store) open in your browser. The Play build can also ask Google Play to offer an [optional review](privacy.md#google-play-reviews).

The app sends reports and bearer tokens only over HTTPS, including on your own network. See [how to connect to a local server](configuration.md#the-server-url-use-https).
