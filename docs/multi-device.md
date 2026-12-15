# Party tables: design

Status: phase 1 and 2 are built (room logic, Wi-Fi hosting with a guest web page). Bluetooth and joining from the app are next.

## What it does

One device hosts the match: it is the table and keeps the score as always. **Invite players** in the menu shows a QR code. Guests scan it with the phone camera and the table opens in their browser. Nothing to install, any phone, iPhone included. A guest can:

- **Watch:** every seat live, read-only.
- **Play a seat:** the whole table, plus their own seat with − and +, its counters, *End turn* while it is theirs, and their name.

The host can still change everything, undo anything, remove a guest and lock the room. Guests never touch other seats.

## Ways to join

| Guest has | How they join | Status |
|---|---|---|
| Any phone or laptop on the same Wi-Fi, or on the host's hotspot | Scan the QR code; the host serves the page | Built |
| Android phone or laptop with Chrome, no shared network | Scan the QR code, then *Connect* over Bluetooth (Web Bluetooth) | Planned |
| Chronoscore installed | *Join a table* in the app; works offline | Planned |

Every path uses the same room rules and the same messages; only the connection underneath changes.

### Network and privacy

Android has one `INTERNET` permission for the local network and the internet alike, so hosting needs it. Chronoscore uses it only while a table is hosted, and only to talk to devices on the same network: there are no servers, accounts or tracking, and the store text says exactly that. When nobody hosts, no socket is open.

## How it fits the code

The engine is a pure reducer (`GameEngine.reduce`) and `GameViewModel` holds the one `GameSession`, so the host is authoritative:

1. A guest sends a **guest command**, for example `{"type":"adjust","delta":-3}`. Commands carry no seat: the host applies them to the seat that guest claimed, so a guest can't reach another seat even by hand-crafting requests.
2. `PartyRoom` checks the command and turns it into a `GameAction` that goes through `GameViewModel.dispatch`, like a tap on the host. History, undo, saving and stats stay on the host.
3. The host pushes the new table to every guest.

Guests never save the match, so stats aren't counted twice.

### Rules (`PartyRoom`, `commonMain/party`)

- Joining needs the room key from the QR code; a locked room or a full one (24 guests) refuses.
- One guest per seat; *Just watch* takes none. A seat that leaves the table drops its guest back to watching.
- Seat guests may adjust or set their score and counters, rename their seat (20 characters) and end their turn while it is theirs.
- In games scored by plays (darts, set sports, bowling, score sheets) guests only watch and rename: those boards are scored on the host.

### Messages

JSON over plain HTTP on the local network:

| Request | Answer |
|---|---|
| `GET /` | The guest page (one HTML file with its script) |
| `POST /api/join {key, name}` | `{guest, token}`, or 403 with `wrong_key`, `locked` or `full` |
| `GET /api/events?token=` | A stream (server-sent events) of `table` updates: the `TableView` plus the guest's seat and the seats taken; `bye` when removed or closed |
| `POST /api/claim {token, seat}` | Take a seat, or `null` to watch |
| `POST /api/act {token, command}` | One guest command |
| `POST /api/leave {token}` | Leave |

`TableView` is compact (seats, scores, counters, turn, outcome; no history), a few KB at most. Names go out in their stored English form and the page shows default names ("Player 2") and built-in counter names in the guest's language.

### Joining safely

- The QR code holds `http://<host address>:<port>/#k=<key>`. The key (16 random bytes) sits after `#`, so the browser never sends it in the address; the page posts it once to join and gets a guest token back.
- Requests are size-capped, routes are fixed, and the server listens only while hosting.
- The traffic is not encrypted (plain HTTP on the local network). It carries scores and seat names only.

## Bluetooth (planned)

- **Host (Android):** a GATT server with a service UUID derived from the room id, one characteristic guests write commands to and one that notifies table updates, in length-prefixed chunks. No pairing.
- **Browser guests:** the QR code opens a page hosted on the project's GitHub Pages (Web Bluetooth needs HTTPS). It connects with `navigator.bluetooth.requestDevice` filtered on that UUID, so the browser's chooser lists only this table. Works in Chrome, Edge and Samsung Internet on Android and on laptops; not on iPhone, and not in Firefox.
- **Permissions:** `BLUETOOTH_ADVERTISE` and `BLUETOOTH_CONNECT` on Android 12+, asked when hosting starts. Phones that can't advertise host over Wi-Fi only.
- **Not used:** Google Nearby Connections (needs Google Play Services, which F-Droid builds can't include).

## Plan

| Phase | What | Status |
|---|---|---|
| 1. Room core | `PartyRoom`, `TableView`, guest commands, tests | Built |
| 2. Wi-Fi | Local server, guest page, Invite screen with QR code | Built |
| 3. Bluetooth | GATT host on Android, Web Bluetooth on a hosted page | Next |
| 4. Join from the app | Scanner and native guest screens, offline | Later |

## Known limits

- The host must stay in the foreground: Android may pause a backgrounded app and the guests then wait and reconnect.
- Guest Wi-Fi in hotels or offices often blocks devices from reaching each other; the host's hotspot works instead.
- On Windows the firewall asks once whether Chronoscore may accept connections; guests can't join until it is allowed.
