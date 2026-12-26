# Configuration

Everything the app stores, where you set it, and what it does. There are no config files or environment variables: the settings live in the app's own storage on the phone (Android DataStore, file `cashpilot_settings`), and the app opts out of Android backup (`allowBackup="false"`), so the key never leaves the phone that way.

## Settings

| Setting | Where you set it | Stored as | Default | What it does |
|---|---|---|---|---|
| Server address | Setup step 3, or Settings, Server | `server_url` | empty | Base URL of your CashPilotClub server. Heartbeats go to `<url>/api/workers/heartbeat`; a trailing `/` is ignored. Empty means standalone: no heartbeats, no earnings. |
| API key | Setup step 3, or Settings, Server | `api_key` | empty | The server's `CASHPILOT_API_KEY`. Used only until the phone has its own key (next section). |
| Server key | Setup step 3, or Settings, Server | `ui_key` | empty | Optional. The server's endpoint id, the `CASHPILOT_UI_KEY` line on its Fleet page. With it, reports go only to a server that proves it holds that key ([next section](#the-server-key-pinning-the-fleet-port)). |
| Per-worker key | Nothing to set: the server issues it | `worker_key` | empty | This phone's own key, received on its first heartbeat and used for every heartbeat after that. Saving a different API key or another server with **Test connection** drops it, so the next heartbeat enrolls again with the key you entered. The same server written with a trailing `/` or the host in capitals keeps it. |
| Watched apps | Settings, Apps to watch, or an app's detail page | `enabled_slugs` | all on: 17 in the APK, 8 in the Google Play build | Which apps the home screen and the heartbeat include. A switched-off app leaves both. |
| Heartbeat interval | No control in the app | `heartbeat_interval` | 30 seconds | Stored but no longer used. Heartbeats run every 15 minutes, the shortest period Android's WorkManager allows. |
| Setup completed | Finishing the three setup steps | `setup_completed` | false | Whether setup is shown at launch. An install that already had a URL and a key before this setting existed counts as set up. |

Typing saves nothing. **Test connection** saves the HTTPS address and the key and sends one report. A refused address leaves the saved connection alone. When reports do not go to that address yet (a new address, or one saved with no key), it first shows what a report holds: **Connect and send** saves and sends, **Not now** saves nothing. A new key for an address that already gets reports goes straight to the test. **Check connection** on the home screen sends one report with what is saved and does not change the saved address or key; if the fields hold an unsaved edit, it only opens Settings. Like every scheduled report, it may store the per-worker key the server issues, or replace the stored one with a new one, and it deletes the per-worker key if the server refuses it with 401. To stop reports, clear the address and press **Test connection**: it saves the empty address, sends nothing and drops the per-worker key. **Use without a server** at the end of setup clears both. The heartbeat reads the settings again every time it runs, so a change takes effect on the next one; no restart is needed.

The Play build keeps a separate local DataStore called `review_days`. It holds the number of healthy days and the last day counted for [Google Play reviews](privacy.md#google-play-reviews).

## The server key: pinning the fleet port

A CashPilotClub server from 3.5.0 on also listens on its fleet port, `8443` by default, for boxes and phones. The port speaks TLS 1.3 only and sends a self-signed certificate made from the server's own key. To use it, copy two lines from the server's Fleet page, under **Add a box**:

- `CASHPILOT_UI_FLEET_URL`, for example `https://192.168.1.10:8443`, goes in **Server address**;
- `CASHPILOT_UI_KEY`, 64 hex characters, goes in **Server key**.

Keep the **API key** filled in too, with the server's `CASHPILOT_API_KEY`. The server key only checks the server; the phone still enrolls with the API key.

With a server key, each report checks the server before it sends anything. The server's certificate chain must be signed by exactly that key ([the check](https://geiserx.github.io/CashPilot/fleet-transport/#52-verifying-by-pin)). No certificate authority and no host name play a part, so a self-signed server on a LAN address works. A server holding another key gets nothing: Test connection says **… is not the server with this key**, and the home screen shows the report as failed. Android 8 and 9 have no TLS 1.3 of their own, so the app brings Conscrypt for this connection.

- The field accepts exactly the 64 characters, in either case. Anything else turns it red, and no report is sent.
- A server key needs an `https://` address. With an `http://` address the field turns red, and no report is sent.
- Changing the server key drops the per-worker key, so the next report enrolls again with the API key.
- The phone must reach the fleet port: on the same network, or over your VPN. With the server's defaults it cannot. The server owner sets these on the server, as CashPilotClub's [A phone on the fleet port](https://geiserx.github.io/CashPilot/fleet/#a-phone-on-the-fleet-port) shows:
    - `CASHPILOT_BIND_ADDR` defaults to `127.0.0.1`, which no phone can reach. Set it in the server's `.env` to the server's LAN or Tailscale address.
    - `CASHPILOT_BIND_ADDR` sets the host address for both the fleet port and the dashboard port `8080`. So a reverse proxy that targets `127.0.0.1:8080` stops reaching the dashboard after this change. Either point the proxy at the new address on port `8080`, or bind the dashboard alone to `127.0.0.1` in the UI `ports:` line of the server's compose file and leave the fleet port on `CASHPILOT_BIND_ADDR`.
    - In the `CASHPILOT_UI_FLEET_URL` line, replace `<this host>` with that same address.
    - A server updated in place keeps its old compose file, which may not publish port `8443` yet. That page shows the two lines to add.
    - After these edits, run `docker compose up -d` on the server so they take effect. A fleet install passes the same `-f` arguments it was started with, for example `docker compose -f docker-compose.fleet.yml up -d`.
- Without a server key, an `https://` address is checked the usual way, against the certificate authorities Android trusts. That is the setting for a server behind a reverse proxy with a public certificate. A proxy that ends TLS cannot sit in front of the fleet port: it replaces the server's certificate, so the pin refuses it.

## The server URL: use https

All server addresses need `https://`, including LAN addresses, local names and addresses reached over a VPN. Reports stop if an older version saved an `http://` address. Enter an HTTPS address in Settings and test the connection to start reporting again.

**The server's docs disagree with this app, and for the phone they are out of date.** CashPilotClub's fleet page has a list of LAN addresses and local names where [plain `http://` works](https://geiserx.github.io/CashPilot/fleet/#plain-http-only-on-your-own-network), and says the Android app uses the same list. That was true before 1.2.0. Since 1.2.0 this app refuses `http://` on every network, so an address from that list does not work here. For the phone, follow this page, not the server's. The server owner has two ways to give the phone an `https://` address:

- **CashPilotClub 3.5.0 or later.** Use the [fleet port address and server key](#the-server-key-pinning-the-fleet-port). A private IP works, and the server can stay on your LAN or VPN.
- **An HTTP-only server, including the CashPilotClub Desktop hub.** Run an HTTPS reverse proxy on the server host. Use a certificate Android trusts for the name the phone will use. Keep the proxy reachable only on your LAN or VPN and forward to the server's HTTP port over loopback. In the app, enter the proxy's `https://` address and the API key, and leave **Server key** blank. A name that resolves to a private IP on your network can use a certificate issued via DNS validation, without opening an inbound port to the internet.

## The fleet key and enrollment

CashPilotClub servers from 1.0.0 give every worker its own key; the shared `CASHPILOT_API_KEY` is only for a worker's first contact.

1. The first heartbeat authenticates with the API key you entered (the fleet key).
2. The server answers with a key for this phone. The app stores it as `worker_key` and uses it from the next heartbeat on. The server repeats the key in its answers until the phone has used it once.
3. The per-worker key lasts only while the saved API key stays the same. Saving a different API key with **Test connection** drops it, and an empty key counts as different. With a new key, the next heartbeat enrolls again with that key. With an empty key, the phone has no key left and stops reporting. Clearing the field without **Test connection** saves nothing, so the phone keeps reporting with the saved keys.
4. If the server answers **401** to the per-worker key (for example after the worker was removed on the server), the app deletes that key and enrolls again on the next heartbeat with the fleet key.

The server side of this is on CashPilotClub's [fleet page](https://geiserx.github.io/CashPilot/fleet/#authentication).

## Heartbeat timing

- One heartbeat every 15 minutes while a server URL and a key are set, plus one when you open or return to the app and one when you save the server URL or key with **Test connection**. A report waits for a network connection, and Android may delay a scheduled one while the phone is idle; it promises no upper bound.
- A failed heartbeat is not retried on its own: the next one is the next 15-minute run, or the next time you open the app or test the connection.
- Each request gives up after 15 seconds (10 seconds to connect).
- Android's WorkManager keeps the schedule, including across a phone restart. Reporting needs no service of its own and shows no notification. The notification listener, which detects running apps, is still a service that Android binds.

## Monitored apps

The app knows these apps. The slug is the name the CashPilotClub server uses for the service; the package name is what the phone looks for. The APK from GitHub Releases watches all 17. The Google Play build watches the first 8 and leaves out the remaining 9, which Google Play does not carry or Play Protect removes.

| App | Slug | Package | Builds |
|---|---|---|---|
| Trees App | `trees-app` | `com.trees.treesapp` | all |
| MystNodes | `mysterium` | `network.mysterium.provider` | all |
| Bytelixir | `bytelixir` | `com.bytelixir.blapp` | all |
| Wipter | `wipter` | `com.wipter.app` | all |
| URnetwork | `urnetwork` | `com.bringyour.network` | all |
| Nodle Cash | `nodle` | `io.nodle.cash` | all |
| Grass | `grass` | `io.getgrass.www` | all |
| Teneo | `teneo` | `teneo.node` | all |
| Honeygain | `honeygain` | `com.honeygain.make.money` | APK only |
| EarnApp | `earnapp` | `com.brd.earnapp` or `com.brd.earnapp.play` | APK only |
| Earn.fm | `earnfm` | `com.earn_fm.app` | APK only |
| PacketStream | `packetstream` | `io.packetstream.packeter` | APK only |
| ByteBenefit | `bytebenefit` | `io.bytebenefit.app` | APK only |
| Traffmonetizer | `traffmonetizer` | `com.traffmonetizer.client` | APK only |
| AntGain | `antgain` | `com.antgain.mobile` | APK only |
| ProxyBase Markets | `proxybase-xyz` | `xyz.proxybase.desktop` | APK only |
| Uprock | `uprock` | `com.uprock.mining` | APK only |

IPRoyal Pawns and Repocket (both ended bandwidth sharing) are no longer watched. Neither is Noderr: its app's code does things its site does not explain. Neither is Titan Network: Titan's own guide opens its Android app only for China ([sources](https://github.com/GeiserX/CashPilot/blob/main/docs/discontinued-services.md#titan-network-on-android)). Neither is Nodepay: its Android app only shows a notice that sends you to the website ([sources](https://github.com/GeiserX/CashPilot/blob/main/docs/discontinued-services.md#nodepay-on-android)). Neither are Acurast Lite, Money SMS, McMoney and SMS Profit: the CashPilotClub catalog does not list them.

An app added in an update starts switched on, also for people who saved settings before. Traffmonetizer, which came back in 1.3.1, is the exception. It stays off if you switched it off before, and it can be off if you first installed the app with 1.3.0. Switch it on in Settings > Apps to watch.

Adding an app takes a new release: the list is in the code, and Android 11 and later only let the app see packages declared in its manifest.
