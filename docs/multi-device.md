# Party tables: design

Status: phases 1 to 3 are built (room logic, Wi-Fi hosting with a guest web page, Bluetooth hosting on Android). Joining from the app is next.

## What it does

One device hosts the match: it is the table and keeps the score as always. **Invite players** in the menu shows a QR code, over **Wi-Fi** or (on Android) **Bluetooth**. Guests scan it with the phone camera and the table opens in their browser, with nothing to install. A guest can:

- **Watch:** every seat live, read-only.
- **Play a seat:** the whole table, plus their own seat with − and +, its counters, *End turn* while it is theirs, and their name.

The host can still change everything, undo anything, remove a guest and lock the room. Guests never touch other seats.

<p>
  <img src="images/dialog-invite.png" width="260" alt="Invite players on the host">
  <img src="images/guest-pick.png" width="200" alt="Guest page: pick a seat">
  <img src="images/guest-seat.png" width="200" alt="Guest page: the guest's seat">
</p>

How to use it is in the [user guide](USER_GUIDE.md#party-tables).

## Ways to join

| Guest has | How they join | Status |
|---|---|---|
| Any phone or laptop on the same Wi-Fi, or on the host's hotspot | Scan the QR code; the host serves the page | Built |
| Android phone or laptop with Chrome, Edge or Samsung Internet, no shared network | Scan the QR code, then *Connect* over Bluetooth (Web Bluetooth) | Built (Android host) |
| Chronoscore installed | *Join a table* in the app; works offline | Planned |

Every path uses the same room rules and the same messages; only the connection underneath changes. Wi-Fi is the default because every phone can join it; the Invite screen switches to Bluetooth, and offers it when there is no Wi-Fi.

### Network and privacy

Android has one `INTERNET` permission for the local network and the internet alike, so hosting needs it. Chronoscore uses it only while a table is hosted, and only to talk to devices on the same network: there are no servers, accounts or tracking, and the store text says exactly that. When nobody hosts, no socket is open.

Bluetooth hosting needs `BLUETOOTH_ADVERTISE` and `BLUETOOTH_CONNECT` (Nearby devices) on Android 12 and later, asked only when the host picks Bluetooth, and `BLUETOOTH`/`BLUETOOTH_ADMIN` on older versions. No location permission: the host advertises and takes connections, it never scans.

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

## Bluetooth

- **Host (Android, `BluetoothPartyHost`):** advertises a GATT service whose UUID starts with the room id (`<roomId>-6368-726f-6e6f-73636f726521`), so a scan finds only this table. The device name goes in the scan response; a name too long to fit is left out. Two characteristics: guests write to `c5c00001-…` and get notifications on `c5c00002-…`. No pairing. Every Bluetooth call and callback runs on one thread.
- **Messages (`Link.kt`):** the same room, as one message stream each way. A guest sends `join` (key and name, or the token of an earlier join), `claim`, `act` and `leave`; the host answers `joined`, `table` (the same `TableView` and guest view as over Wi-Fi), `refused` (with the error code and which request) and `bye`. `GuestLink` maps them to `PartyRoom` and is shared, so the app can join the same way later.
- **Frames:** messages are JSON, compressed with zlib from 200 bytes, and cut into frames that each start with one flags byte (`1` last frame, `2` compressed). Host frames fit the connection's packet size (MTU − 3, at least 20 bytes); guest frames are up to 512 bytes, which the browser sends as long writes. A message may be 64 KB at most. Only the newest table waits to go out: an older one still queued is dropped.
- **Browser guests:** the QR code opens `https://mgriot.github.io/Chronoscore/join/#r=<roomId>&k=<key>`, the same `party.html`, published by `.github/workflows/pages.yml` (Web Bluetooth needs HTTPS). *Connect* calls `navigator.bluetooth.requestDevice` filtered on the room's service, so the browser's list shows only this table. The guest's phone needs mobile data or Wi-Fi once to open the page; the page itself sends nothing anywhere but Bluetooth, and the key never leaves the phone (it sits after `#`). Works in Chrome, Edge and Samsung Internet on Android and on computers; not on iPhone, and not in Firefox.
- **Out of range:** the page reconnects by itself (five tries over about 15 seconds) and rejoins with its token, back on the same seat. Then it offers *Connect again*.
- **Limits:** about 10 metres; Android keeps a handful of Bluetooth connections at once (often 4 to 7, depending on the phone). The link is not encrypted, like the Wi-Fi one. Phones that can't advertise host over Wi-Fi only.
- **Not used:** Google Nearby Connections (needs Google Play Services, which F-Droid builds can't include).

## Plan

| Phase | What | Status |
|---|---|---|
| 1. Room core | `PartyRoom`, `TableView`, guest commands, tests | Built |
| 2. Wi-Fi | Local server, guest page, Invite screen with QR code | Built |
| 3. Bluetooth | GATT host on Android, Web Bluetooth on the published page | Built |
| 4. Join from the app | Scanner and native guest screens over `GuestLink`, offline | Next |

## Known limits

- The host must stay in the foreground: Android may pause a backgrounded app and the guests then wait and reconnect.
- Guest Wi-Fi in hotels or offices often blocks devices from reaching each other; the host's hotspot works instead.
- On Windows the firewall asks once whether Chronoscore may accept connections; guests can't join until it is allowed.
- Bluetooth guests need the published page: until GitHub Pages is turned on for the repository (Settings › Pages › Source: GitHub Actions), the Bluetooth QR code leads nowhere.
