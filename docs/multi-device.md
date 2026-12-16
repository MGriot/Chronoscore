# Multi-device tables: design

Status: proposal, not built yet.

## What it does

One phone hosts the match: it is the table, and it keeps the score as it does today. The host shows a QR code. Other players scan it with Chronoscore and join the table in one of two ways:

- **Watch:** they see every seat live (scores, counters, turn, clocks), read-only.
- **Play a seat:** they see the whole table too, and they can change their own seat. That covers score, counters, keypad, name, color and ending their turn. They can't change other seats.

The host can still change everything, undo anything, remove a guest and lock the room.

## Transport: Bluetooth LE first

| | Bluetooth LE | Same Wi-Fi |
|---|---|---|
| Needs Wi-Fi or internet | No | Same network or the host's hotspot |
| Android permission | Bluetooth (no internet) | **`INTERNET`**, even for local sockets |
| Desktop host or guest | No (the JVM has no maintained Bluetooth stack) | Yes |
| Guests without the app | Possible later through Web Bluetooth in Chrome on Android, not on iPhone | Yes: any browser, iPhone included |
| Guests per host | Usually 4–7, depends on the phone's chip | Many |

Chronoscore promises **no internet permission**. That promise is in the README and the store description, and the manifest removes `INTERNET` on purpose. Android requires that permission for any socket, including one that never leaves the room. Bluetooth keeps the promise, works where there is no Wi-Fi, and needs no setup, so it goes first. A Wi-Fi transport stays possible later, but it would change the store text, so it is a product decision, not just a technical one.

The room protocol below doesn't depend on the transport, so a second transport later reuses all of it.

## How it fits the code

The engine is already a pure reducer, `GameEngine.reduce(session, action)`, and `GameViewModel` holds the one `GameSession`. That makes a **host-authoritative** design straightforward:

1. A guest sends a `GameAction`, for example `Adjust(seatId, Primary, -3)`.
2. The host checks the action against the guest's role and dispatches it through its own view model, exactly like a tap on its screen. History, undo, saving and stats all stay on the host.
3. The host sends every guest the new table.

Guests never save matches, so stats and the library aren't counted twice.

### Who may do what

There is one pure function, `RoomRules.allows(role, action, session)`. It is easy to unit-test.

- **Watcher:** nothing.
- **Seat guest:** actions whose `playerId` is their own seat. That covers `Adjust`, `SetValue`, sub-counters, `RenamePlayer`, `SetColor`, `SetRoundPoints`, `SetConceded`, and ending their turn while it is theirs.
- **Host:** everything. Undo, new game, options and other seats stay host-only.

Names go over the wire in their stored English form. Each device shows them in its own language with the existing `SeatNames` and `builtInName` helpers.

### Messages

The messages are JSON with kotlinx.serialization. `GameAction` and the view types get `@Serializable`.

| Direction | Message | Purpose |
|---|---|---|
| guest → host | `Hello(protocol, roomKey, deviceName)` | Join. A wrong key or an old protocol gets a clear refusal. |
| guest → host | `Claim(seatId?)` | Take a seat, or `null` to watch. |
| guest → host | `Act(seq, action)` | One change. |
| host → guest | `Welcome(role, seatId?)` | Accepted, with the role granted. |
| host → guest | `Table(version, view)` | The table after each change. |
| host → guest | `Rejected(seq, reason)` | Not allowed, or the seat is already taken. |
| host → guest | `Bye(reason)` | Removed, room closed, or the host left. |

`Table` carries a compact `TableView`, not the whole `GameSession`. It has the seats, scores, counters, turn and clock state, and the last few log lines: 1–3 KB instead of a full history that grows all match. Clocks send their base time and running flag, and each guest ticks locally.

### Joining

- The QR code holds `chronoscore://join?room=<id>&key=<secret>`.
  - `room` is 4 bytes and picks the host out of the Bluetooth scan.
  - `key` is 16 random bytes. It proves the guest saw the QR code, so a stranger in Bluetooth range can't join.
- The room id also appears as a short code ("K7QF") under the QR code. A guest whose camera fails can type it in, and the host then approves that guest by hand.
- If the room is locked, nobody new can join. A guest who drops out comes back with the same key and gets their seat again.

## Bluetooth details (Android)

- **Host:** a GATT server with one Chronoscore service. It has two characteristics: guests *write* to one and get *notifications* from the other. The service UUID is derived from the room id, so guests scan with a filter for that exact UUID. No pairing, and no prompt to make the phone discoverable.
- **Guest:** scans with that filter and connects. It asks for MTU 517 and splits messages into length-prefixed chunks, so a 3 KB table arrives in a few notifications.
- **Permissions:**

  | Android version | Permissions |
  |---|---|
  | 12 and later | `BLUETOOTH_ADVERTISE` (host); `BLUETOOTH_SCAN` with `neverForLocation` and `BLUETOOTH_CONNECT` (guest) |
  | 7–11 | Bluetooth and location permission for the guest's scan. Android also needs location switched on to scan on these versions. |

  All of these are requested only when someone taps **Invite** or **Join**, never at start. They are declared with `maxSdkVersion` where possible.
- `<uses-feature android:name="android.hardware.bluetooth_le" android:required="false"/>`, so the app still installs on phones without BLE. Those phones just don't show the options.
- Some low-end phones can't advertise (`isMultipleAdvertisementSupported` is false). They can still join, but they can't host, and the Invite sheet says so.
- **Not used: Google Nearby Connections.** It hides most of this work, but it needs Google Play Services, which F-Droid builds can't include and which sits badly with GPL distribution.

## QR code

- **Show:** [qrose](https://github.com/alexzhirkevich/qrose) draws the code as a Compose `Painter` in common code. It is MIT-licensed with no other dependencies.
- **Scan:** CameraX with ZXing core (Apache-2.0, no Play Services) on a **Join a table** screen. The camera permission is asked there and nowhere else. Typing the code works without a camera.

## Screens

- **Host:**
  - The menu gets **Invite players**. It opens a sheet with the QR code, the room code and a row per seat showing the device on it, with *Remove* and *Lock room* buttons.
  - The hub shows a small "3 connected" chip while anyone is connected.
- **Guest:**
  - The Start dialog gets **Join a table**. After scanning, the guest picks a free seat or *Just watch*.
  - A seat guest lands on a large card for their own seat, with score, +/−, keypad, counters and *End turn*. A **Table** tab shows every seat read-only.
  - A banner appears while the host is out of reach, and the guest reconnects on their own.
- **Host leaves:** guests keep the last table on screen, marked as stale. They don't save it.

## Plan

| Phase | What | Size |
|---|---|---|
| 1. Room core | Protocol, `RoomRules`, `TableView`, a host and guest state machine, and an in-memory transport. All in `commonMain`, with tests that run a host and three guests together. | S–M |
| 2. Bluetooth on Android | GATT host and guest, chunking, permissions, Invite sheet with QR code, Join screen with scanner and code entry, guest screens, reconnecting. | L |
| 3. Optional | Guests in Chrome on Android with no install (Web Bluetooth page). Or a Wi-Fi transport for desktop and iPhone, which needs `INTERNET` and new store text. | M each |

Testing:

- Phase 1 is covered by unit tests.
- Phase 2 needs at least two real phones. Include one on Android 8–11 to check the location rule, plus a check of how many guests the host phone takes before refusing more.

## Open questions

1. When a guest joins mid-match, does the host approve each one, or does the QR key admit them straight away? Proposal: the key admits them; typing the code needs the host's approval.
2. May seat guests rename and recolor their seat, or only score? Proposal: yes, since it is their seat.
3. Should guests' devices keep a copy of the finished match in their own library? Proposal: not in the first version, to avoid double stats.
