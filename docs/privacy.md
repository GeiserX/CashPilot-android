# Privacy policy

CashPilot for Android is free software (GPL-3.0-or-later) by GeiserX. This page
says what the app reads on your phone, what it sends, and where it sends it.

## The short version

- The app has no account, no analytics, no ads and no crash reporter.
- The developer receives no data from the app.
- The app sends data to one place only: the CashPilot server **you** add. With
  no server, the app sends nothing.

## What the app reads on the phone

The app watches a fixed list of 10 earning apps. For each of them it reads:

| What | How | Used for |
|---|---|---|
| Is it installed? | `<queries>` for those 10 package names (not `QUERY_ALL_PACKAGES`) | The app list |
| Is its ongoing notification up? | Notification access, if you grant it | Whether the app is alive. The app reads only the package name and the "ongoing" flag of a notification, never its title or text. |
| When was it last in use? | Usage access, if you grant it | Whether the app is alive |
| How many bytes did it move in the last 24 hours? | Network usage history, covered by usage access | Telling a quiet app from a working one |

The app reads nothing about any other app on the phone. Both access grants are
optional: without them the app says "Can't see it" for an app instead of
guessing.

## What the app sends, and to whom

Only when you add a CashPilot server, the app sends a status report to that
server every 15 minutes. The report holds:

- For each of the 10 apps: installed or not, running or not, the notification
  flag, bytes sent and received in 24 hours, and the last-active time.
- The phone's maker and model, the Android version, the CPU type and this app's
  version.
- The first 8 characters of the phone's Android ID, so the server can tell two
  phones of the same model apart.

The server is software you run yourself. The developer cannot see it or what it
stores. To delete the data, delete this phone's worker in your CashPilot
server.

The app sends the server's key over plain `http://` only to an address that
cannot be on the public internet, such as a LAN or Tailscale address. For any
other server, use an `https://` URL. The app refuses `http://` there.

## Links you tap

The "Install" button of an app you do not have opens that app's sign-up page or
store page in your browser. Several of these links carry CashPilot's referral
code, and the app marks them "Referral". After that, the provider's own privacy
policy applies.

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
