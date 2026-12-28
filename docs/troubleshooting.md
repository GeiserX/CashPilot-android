# Troubleshooting

Symptom, cause, fix. The texts in bold are what the app shows.

## Apps show Can't see it, or CashPilot Club can't see your apps yet

**Cause:** Notification Access or Usage Access is off. Without both, a quiet app cannot be told apart from a stopped one, so the app says it cannot tell.

**Fix:** tap **Allow notification access** and **Allow usage access** on the home screen (or **Turn on** in the list of what needs you), or find CashPilot Club under Android's Settings, Apps, Special app access, and switch both on. Come back to the app; it checks again when it opens.

## An app shows Can't see it, and both accesses are on

**Cause:** the app gave no clear sign. Usually its ongoing notification ended a short time ago. The app moved data in the last hours, but Android does not tell if that was before or after the notification ended. CashPilot Club can also need a moment to connect to Android's notifications after it starts.

**Fix:** open the app. If its notification comes back, it shows Running again. If you do not want to open it, wait 4.5 hours, then pull the home screen down to check again: it usually shows Running or Stopped then.

## An app shows Running but I stopped it

**Cause:** an app that you force-stop shows **Stopped** the next time CashPilot Club checks. If the app died in another way and CashPilot Club did not see its notification end, traffic from before keeps it at Running for up to about 4 hours. [How it works](how-it-works.md#running-stopped-or-cant-tell) lists these cases.

**Fix:** pull the home screen down to check again. Turn on both accesses, so that CashPilot Club sees notifications end.

## An app shows Stopped but it is running

**Cause:** Stopped means one of two things. Android marks the app as force-stopped, or, with both accesses granted, the app had no ongoing notification, no foreground use in the last 15 minutes and no more than 1 KB of traffic in the last 2 hours. Android's traffic counters are grouped in blocks of about two hours, so an app that only just started may not show traffic yet.

**Fix:** pull the home screen down to check again after a few minutes. If it stays Stopped while the app is earning, open an issue with the app's name and version.

## Heartbeats arrive late when the screen is off

**Cause:** first check that the phone has a connection: a report waits for a network, so a phone with no Wi-Fi or data sends nothing. If it is online, it is usually battery optimization. Android holds back scheduled work of optimized apps while the phone is idle, and some makers add their own limits on top. Reports are due every 15 minutes, but Android sets no upper bound on the delay; a phone Android rates as rarely used can wait hours.

**Fix:** Settings, This phone, **Battery optimisation**. It opens Android's list; choose All apps, then CashPilot Club, then Don't optimize, until the row reads **Off for CashPilot Club**. On phones with an extra "auto-start" or "background activity" setting, allow CashPilot Club there too. The schedule survives a restart of the phone.

## Server rejected heartbeat (401)

**Cause:** the server did not accept the key. If the phone had its own key, the app deletes it and enrolls again on the next heartbeat with the fleet key. If that key is wrong or was changed on the server, enrollment fails too.

**Fix:** copy the current `CASHPILOT_API_KEY` from the server's fleet page (**Reveal API Key**) into Settings, Server, API key, then tap **Test connection**: it reads **Connected** once the key is right. See [The fleet key and enrollment](configuration.md#the-fleet-key-and-enrollment).

## Server rejected heartbeat with another code

**Cause:** the URL reaches something that is not the CashPilot Club heartbeat endpoint (404: a wrong path or an older server), or the server failed (5xx).

**Fix:** enter the server's base URL only, for example `https://cashpilot.example.com`, without `/api/...`. The app adds `/api/workers/heartbeat` itself. Check the server's log for the 5xx.

## No report has reached your server

**Cause:** the last report failed; the home screen reads **No report has reached … for …** and lists **Reports aren't getting through**. If the server answered with an error, see the 401 and other-code entries above. Otherwise the phone cannot reach the server: wrong host or port, the phone is off your network, or a certificate the phone does not trust. Without a **Server key**, the app trusts only the system certificate authorities, so a self-signed certificate, or one from an authority you installed on the phone yourself, fails. With a **Server key** on the server's fleet port, a self-signed certificate works, because the app checks the server's key instead ([the server key](configuration.md#the-server-key-pinning-the-fleet-port)). The app tries again at the next 15-minute report, or when you open it or change the server URL or key.

**Fix:** **Check connection** (or Settings, **Test connection**) sends a report now and names the cause (with an unsaved edit in Settings, **Check connection** only opens Settings, so tap **Test connection** there): **No answer from …**, **The server refused this API key**, **The server answered with an error**, or **… answered, but not as CashPilot Club** (the address is a login page or another app). For an address without a **Server key**, you can also open the address with `/api/health` added (for example `https://cashpilot.example.com/api/health`) in the phone's browser. A CashPilot Club server or Desktop answers it with a short status in JSON. If the browser gets no answer or a certificate warning, check the address and the certificate. The address itself can show 404 even when reports work: Desktop answers nothing at `/`. **Test connection** has the last word. Do not use the browser to check the fleet port with a **Server key**: the browser does not trust that port's own certificate, and the port answers 404 to every page, even when reports work. Use **Test connection** for that address. A server that is only on your home network needs the phone on that network or on a VPN to it.

## Reports are late

**Cause:** the last report went through, but none has gone out for over an hour. Android runs background work when it chooses: battery optimisation, Doze while the screen is off, or no network all hold it back.

**Fix:** open the app, which sends a report at once. If it keeps happening, turn battery optimisation off for CashPilot Club.

## Not sending to …: it needs https://

**Cause:** the server address does not use HTTPS. The app sends no requests to that address, also on your own network. The server's docs list LAN addresses where plain `http://` works for workers and Desktop; this app does not accept them.

**Fix:** enter the server's `https://` address in Settings and test the connection. See [how to use HTTPS on your LAN or VPN](configuration.md#the-server-url-use-https) if the server only speaks HTTP.

## Earnings say Nothing read yet

**Cause:** the server has no earnings figure for the platforms on this phone yet, or it is a server version that does not send them. This is not zero.

**Fix:** nothing on the phone. Figures appear once the server has collected balances for those platforms.

## Reporting a bug

Open an [issue](https://github.com/GeiserX/CashPilot-android/issues) with:

- the app version (Android's Settings, Apps, CashPilot Club) and the Android version;
- the phone's maker and model;
- the state the app shows and the one you expected, and the notification text;
- whether a server is paired, and its CashPilot Club version.

Leave out the server URL and the keys. For a security problem, follow the [security policy](https://github.com/GeiserX/CashPilot-android/blob/main/SECURITY.md) instead of opening an issue.
