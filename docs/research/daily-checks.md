# What a user checks every day, and what the phone shows

This note follows `ui-renewal.md`. That note asked for a status board, an
empty state, onboarding and screen goldens, and all of those have shipped. This
one asks a narrower question: what does someone running passive-income apps
check every day, and does the phone answer it as well as CashPilot on the web
and on the desktop?

Measured on 2026-12-03 against `main` of this repo, CashPilot (the server and
its web dashboard) and CashPilot-Desktop.

## The daily questions

Users of these providers ask the same five things, in this order:

1. **Is every app still running?** A stopped app earns nothing, and Android
   pauses background apps.
2. **What did it earn?** Per app, and in total.
3. **Is that figure current?** Every provider reports late, so the time of the
   reading matters as much as the number.
4. **How far is each balance from cash-out?** Each provider has a minimum, for
   example $20 on Honeygain and $5 on Pawns.
5. **Is anything else wrong?** The server, a missing permission, battery
   optimisation.

## Where each surface stands

| Question | Web dashboard | Desktop | Android today |
|---|---|---|---|
| 1. Running | Per container and per worker | Per service, with status dots | **Yes.** One verdict line, one row per app, Open on a stopped app |
| 2. Earned, per app | A balance on every Services row | A balance on every row | **Only on the detail screen.** The home rows show no money |
| 2. Earned, total | Today, this month, all time | The same | The 30-day total in the strip under the rows |
| 3. Current | "Newest reading is N days old" | Last update time | "From 7 h ago", but that is when the phone heard from the server, not when the provider was read |
| 4. Cash-out | Progress to each minimum | The same | **No** |
| 5. Other problems | Fleet health, "needs attention" | The same | **Yes** for the phone: a numbered list of what to fix |

## What the phone can get

The phone holds a worker key, and every read route on the server refuses it.
That is correct: a fleet-wide read key does not belong on a phone. So the phone
knows only what the heartbeat reply sends. For each app it reports, that is the
trailing 30-day figure in USD, read from the provider account, and a flag when
the account also runs on another device (`_heartbeat_earnings` in CashPilot
`app/main.py`).

Two things follow:

- **The per-app figure can go on the home rows now.** The phone already has it.
- **Today, this month, cash-out progress and an honest reading time need the
  server to send them** in the heartbeat reply. Working "today" out from two
  30-day totals would be wrong: their difference is today minus the day that
  fell out of the window.

## What changes in the app

**The 30-day figure goes on every home row**, at the end of the app name, with
the same rule as the detail screen:

- no server: no figure on the rows (the strip under the rows asks for one);
- no reading yet: "—", which TalkBack reads as "Nothing read yet";
- a whole-account figure: starred, as on the detail screen;
- otherwise: the figure.

TalkBack reads the row as name, state, then the figure, so the answer to
question 1 still comes first.

**An app the phone cannot see keeps its figure.** Today an app reads "Can't see
it" when the phone lacks notification or usage access, and its figure is hidden.
The figure is the provider account's, read by the server. It does not depend on
the phone's access, so hiding it hid a true number.

## What waits for the server

CashPilot bead `CashPilot-lrr4`:

- **A correctness fix first.** A platform with only one reading in the window,
  or only unpriced readings, comes back as `usd: 0.0`, not `null`. The phone
  then shows $0.00 for something nothing has measured. The server already
  tracks the difference; the heartbeat path does not use it.
- **Then, in the same reply:** today, this month, the balance against the
  provider's cash-out minimum, and the time of each reading. With those the
  phone can answer questions 3 and 4 as the web does.

## Not building

- **A read-only key on the phone** to call the earnings routes. It puts a
  fleet-wide credential on a phone and adds a second auth path.
- **QR pairing.** It happens once, so it is not a daily need. It also needs the
  server to show the code and a domain that serves `assetlinks.json`. It is
  worth its own cross-repo bead later. A scanner would be CameraX with zxing
  core, never ML Kit, because the app ships on F-Droid.
- **A foreground service, ongoing notification or Live Update.** Play restricts
  the first two for this kind of app, and Live Updates are not meant for status.
- **Charts, resource graphs or a currency picker.** These are fleet views, and
  the server sends USD only.

## Open questions for the owner

1. **The widget.** A Glance home-screen widget (Glance 1.2.0 is stable, has no
   Google dependency and suits F-Droid) would answer question 1 without opening
   the app. `CLAUDE.md` still says "Widget — defer until core monitoring is
   solid". Lift that rule?
2. **Alerts.** Should the phone notify when a watched app stops, or when reports
   stop reaching the server? Neither the web nor the desktop does this today. It
   needs the notification permission prompt and a rule against flapping.
3. **Money position.** The web and the desktop lead with money; the phone leads
   with status and puts the total under the rows. We keep status first, because
   on a phone the useful question is "did something stop".

## How it looks

Demo mode on an emulator, dark theme. Every figure is sample data.

| Home | App detail |
|---|---|
| ![Home with the figure on each row](daily-checks/home_demo_dark.png) | ![Detail of a whole-account figure](daily-checks/detail_shared_dark.png) |
