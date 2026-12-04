# Configuration

Everything the app stores, where you set it, and what it does. There are no config files or environment variables: the settings live in the app's own storage on the phone (Android DataStore, file `cashpilot_settings`), and the app opts out of Android backup (`allowBackup="false"`), so the key never leaves the phone that way.

## Settings

| Setting | Where you set it | Stored as | Default | What it does |
|---|---|---|---|---|
| Server address | Setup step 3, or Settings, Server | `server_url` | empty | Base URL of your CashPilot server. Heartbeats go to `<url>/api/workers/heartbeat`; a trailing `/` is ignored. Empty means standalone: no heartbeats, no earnings. |
| API key | Setup step 3, or Settings, Server | `api_key` | empty | The server's `CASHPILOT_API_KEY`. Used only until the phone has its own key (next section). |
| Server key | Setup step 3, or Settings, Server | `ui_key` | empty | Optional. The server's endpoint id, the `CASHPILOT_UI_KEY` line on its Fleet page. With it, reports go only to a server that proves it holds that key ([next section](#the-server-key-pinning-the-fleet-port)). |
| Per-worker key | Nothing to set: the server issues it | `worker_key` | empty | This phone's own key, received on its first heartbeat and used for every heartbeat after that. Saving a different API key or another server with **Test connection** drops it, so the next heartbeat enrolls again with the key you entered. The same server written with a trailing `/` or the host in capitals keeps it. |
| Watched apps | Settings, Apps to watch, or an app's detail page | `enabled_slugs` | all 10 on | Which apps the home screen and the heartbeat include. A switched-off app leaves both. |
| Heartbeat interval | No control in the app | `heartbeat_interval` | 30 seconds | Stored but no longer used. Heartbeats run every 15 minutes, the shortest period Android's WorkManager allows. |
| Setup completed | Finishing the three setup steps | `setup_completed` | false | Whether setup is shown at launch. An install that already had a URL and a key before this setting existed counts as set up. |

Typing saves nothing. **Test connection** saves the address and the key and sends one report. When reports do not go to that address yet (a new address, or one saved with no key), it first shows what a report holds: **Connect and send** saves and sends, **Not now** saves nothing. A new key for an address that already gets reports goes straight to the test. **Check connection** on the home screen sends one report with what is saved and does not change the saved address or key; if the fields hold an unsaved edit, it only opens Settings. Like every scheduled report, it may store the per-worker key the server issues, or replace the stored one with a new one, and it deletes the per-worker key if the server refuses it with 401. To stop reports, clear the address and press **Test connection**: it saves the empty address, sends nothing and drops the per-worker key. **Use without a server** at the end of setup clears both. The heartbeat reads the settings again every time it runs, so a change takes effect on the next one; no restart is needed.

## The server key: pinning the fleet port

A CashPilot server from 3.5.0 on also listens on its fleet port, `8443` by default, for boxes and phones. The port speaks TLS 1.3 only and sends a self-signed certificate made from the server's own key. To use it, copy two lines from the server's Fleet page, under **Add a box**:

- `CASHPILOT_UI_FLEET_URL`, for example `https://192.168.1.10:8443`, goes in **Server address**;
- `CASHPILOT_UI_KEY`, 64 hex characters, goes in **Server key**.

With a server key, each report checks the server before it sends anything. The server's certificate chain must be signed by exactly that key ([the check](https://geiserx.github.io/CashPilot/fleet-transport/#52-verifying-by-pin)). No certificate authority and no host name play a part, so a self-signed server on a LAN address works. A server holding another key gets nothing: Test connection says **… is not the server with this key**, and the home screen shows the report as failed. Android 8 and 9 have no TLS 1.3 of their own, so the app brings Conscrypt for this connection.

- The field accepts exactly the 64 characters, in either case. Anything else turns it red, and no report is sent.
- A server key needs an `https://` address. With an `http://` address the field turns red, and no report is sent.
- Changing the server key drops the per-worker key, so the next report enrolls again with the API key.
- The phone must reach the fleet port: on the same network, or over your VPN. The server publishes it on the same interface as its dashboard (`CASHPILOT_BIND_ADDR`).
- Without a server key, an `https://` address is checked the usual way, against the certificate authorities Android trusts. That is the setting for a server behind a reverse proxy with a public certificate. A proxy that ends TLS cannot sit in front of the fleet port: it replaces the server's certificate, so the pin refuses it.

## The server URL: use https

The app accepts an `http://` URL only for a server it can tell is private, because a CashPilot server on a home network often has no certificate. It decides from the host as written, without a DNS lookup:

- loopback: `localhost`, `127.0.0.1`, `::1`;
- private and link-local addresses: `10.x.x.x`, `172.16.x.x` to `172.31.x.x`, `192.168.x.x`, `169.254.x.x`, and IPv6 `fc00::/7` and `fe80::/10`;
- Tailscale addresses (`100.64.x.x` to `100.127.x.x`) and MagicDNS names ending in `.ts.net`, because the tunnel encrypts;
- names that cannot be public: ending in `.local`, `.lan`, `.home.arpa` or `.internal`, or a bare name with no dot. A bare name (`http://cashpilot:8080`) is resolved through the network's search domain, so on a network whose search domain points at public hosts it could reach one; use the address or a suffixed name there.

A public host over `http://` is refused (`http://cashpilot.example.com`, `http://8.8.8.8`). Android itself lets an app allow plain http per host name or domain suffix, never per address range, so the app keeps cleartext on at the platform level and does the refusing itself, before any request is made.

On the hosts above, the fleet key, the per-worker key and the app data travel unencrypted, and the address field says so: **Plain http:// on your own network: the key and app list travel unencrypted on it.** Any other `http://` URL is refused: the field turns red with **This address is on the public internet, so it needs https://. CashPilot never sends the key over plain http:// there.**, the home screen reads **Not sending to … · it needs https://**, and no request leaves the phone. An `http://` URL saved by an older version is refused the same way.

## The fleet key and enrollment

CashPilot servers from 1.0.0 give every worker its own key; the shared `CASHPILOT_API_KEY` is only for a worker's first contact.

1. The first heartbeat authenticates with the API key you entered (the fleet key).
2. The server answers with a key for this phone. The app stores it as `worker_key` and uses it from the next heartbeat on. The server repeats the key in its answers until the phone has used it once.
3. The per-worker key lasts only while the saved API key stays the same. Saving a different API key with **Test connection** drops it, and an empty key counts as different. With a new key, the next heartbeat enrolls again with that key. With an empty key, the phone has no key left and stops reporting. Clearing the field without **Test connection** saves nothing, so the phone keeps reporting with the saved keys.
4. If the server answers **401** to the per-worker key (for example after the worker was removed on the server), the app deletes that key and enrolls again on the next heartbeat with the fleet key.

The server side of this is on CashPilot's [fleet page](https://geiserx.github.io/CashPilot/fleet/#authentication).

## Heartbeat timing

- One heartbeat every 15 minutes while a server URL and a key are set, plus one when you open or return to the app and one when you save the server URL or key with **Test connection**. A report waits for a network connection, and Android may delay a scheduled one while the phone is idle; it promises no upper bound.
- A failed heartbeat is not retried on its own: the next one is the next 15-minute run, or the next time you open the app or test the connection.
- Each request gives up after 15 seconds (10 seconds to connect).
- Android's WorkManager keeps the schedule, including across a phone restart. Reporting needs no service of its own and shows no notification. The notification listener, which detects running apps, is still a service that Android binds.

## Monitored apps

The app knows these 10 apps. The slug is the name the CashPilot server uses for the service; the package name is what the phone looks for.

| App | Slug | Package |
|---|---|---|
| EarnApp | `earnapp` | `com.brd.earnapp.play` |
| IPRoyal Pawns | `iproyal` | `com.iproyal.android` |
| MystNodes | `mysterium` | `network.mysterium.provider` |
| Traffmonetizer | `traffmonetizer` | `com.traffmonetizer.client` |
| Bytelixir | `bytelixir` | `com.bytelixir.blapp` |
| ByteBenefit | `bytebenefit` | `io.bytebenefit.app` |
| Grass | `grass` | `io.getgrass.www` |
| Titan Network | `titan` | `com.titan_network_vip.titan_app` |
| Nodle Cash | `nodle` | `io.nodle.cash` |
| Wipter | `wipter` | `com.wipter.app` |

Adding an app takes a new release: the list is in the code, and Android 11 and later only let the app see packages declared in its manifest.
