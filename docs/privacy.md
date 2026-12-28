# Privacy policy

CashPilot Club for Android is free software (GPL-3.0-or-later) by GeiserX. This page
says what the app reads on your phone, what it sends, and where it sends it.

## The short version

- The app has no account, no analytics, no ads and no crash reporter.
- The app sends monitoring data only to the CashPilot Club server **you** add.
  Without a server, that data stays on the phone.
- In the Google Play build, you can leave an optional review through Play.

## What the app reads on the phone

The app watches a fixed list of 17 earning apps (8 in the Google Play build), listed in [Configuration](configuration.md#monitored-apps). When an update adds newly supported apps to that list, they start switched on for existing installs too; you can switch any app off at any time in **Settings → Apps to watch**. Traffmonetizer, which came back in 1.3.1, can stay off ([details](configuration.md#monitored-apps)). For each watched app it reads:

| What | How | Used for |
|---|---|---|
| Is it installed, and is it force-stopped? | `<queries>` for the package names of those 17 apps (8 in the Google Play build). EarnApp has two. Not `QUERY_ALL_PACKAGES`. | The app list, and showing a force-stopped app as stopped |
| Is its ongoing notification up? | Notification access, if you grant it | Whether the app is alive. The app reads only the package name and the "ongoing" flag of a notification, and, when one goes away, Android's reason (for example, you dismissed it). It never reads the title or text. |
| When was it last in use? | Usage access, if you grant it | Whether the app is alive |
| How many bytes did it move in the last 24 hours? | Network usage history, covered by usage access | Telling a quiet app from a working one |

Android does not filter these records by app. Usage access returns usage and
network records for every app on the phone, and notification access passes the
app every notification. The app keeps only the records of the watched apps.
It drops the rest in memory, and never stores or sends them.

Both access grants are optional. Without them the app says "Can't see it" for an
app instead of guessing.

## What the app sends, and to whom

Only when you add a CashPilot Club server, the app sends a status report to that
server. Before the first report to a new address, the app shows what a report
holds, and sends nothing unless you tap Connect and send. Then it sends one
every 15 minutes, one when you open the app, and one when you test or check the
connection. The report holds:

- One entry for each watched app that is installed and turned on in the app.
  Each entry says whether the app runs, and holds the notification flag, bytes
  sent and received in 24 hours, and the last-active time.
- The phone's maker and model, the Android version, the CPU type and this app's
  version.
- A random id the app makes once, so the server can tell two phones of the
  same model apart. It is not a hardware or Android ID. Reinstalling the app or
  clearing its data makes a new one, and the server then lists the phone as a
  new worker.
- On a phone updated from app 1.1.0 or older, the name its server already
  knows it by, which holds the first 8 characters of its Android ID, so the
  phone keeps its place there. The app copied that name once, at the first
  start after the update, and sends it only to the server it was set to then,
  with the random id. A CashPilot server that can do so then moves the phone's
  worker to the random id and keeps its history, and its reply says so. Once
  the app has that reply and has saved the change, it deletes the copy and
  never sends the old name again. Until then, as when a reply is lost, the
  next report to that server carries the old name again. Reports to any other
  server use the random id. An older server, or CashPilot
  Desktop, keeps getting the old name. Once the app has saved its random id,
  it never reads the Android ID again; if that save fails, the next try
  reads it once more. Clearing the app's data drops the copy.
- The API key you entered (the server's fleet key), or the phone's own key
  once the server issues one, so the server knows the report is yours.

The server is software you run yourself. The developer cannot see it or what it
stores. To delete the data, delete this phone's worker in your CashPilot Club
server.

The app sends the API key, the phone's own key and reports over HTTPS only,
including on your local network. It never sends the **Server key**: the app
uses that key only to check that it talks to the right server.

## Google Play reviews

The Google Play build counts days when you see all watched apps running on
the home screen. If you use a server, it must also have a recent successful
report. The app keeps the count and last day on the phone. Demo screens do
not count.

On the seventh such day the app asks Google Play once to offer a review.
You can dismiss it. The app sends Play no monitoring data and receives no
review result. If you submit a rating or text, Google Play handles it under
[its review rules](https://developer.android.com/guide/playcore/in-app-review).
You can delete it through Google Play. The APK from GitHub
Releases has no review feature.

## Links you tap

For an app you do not have, **Sign up** opens the provider's sign-up page in your
browser (including CashPilot Club's referral code where available, disclosed at the
top of the Supported apps screen), **Play Store** opens the app's Google Play
page, and **Download** opens the provider's own download. After that, the provider's own
privacy policy applies.

## Data on the phone

Your settings and the server key stay in the app's private storage. Android
backup and device transfer do not copy them to another phone.
Uninstalling the app deletes all of it.

## Children

The app is not meant for children.

## Changes and contact

A change to this policy is a commit to this page in the public repository:
https://github.com/GeiserX/CashPilot-android/commits/main/docs/privacy.md

Questions go to the issue tracker:
https://github.com/GeiserX/CashPilot-android/issues
