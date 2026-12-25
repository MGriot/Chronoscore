<p align="center">
  <img src="docs/images/icon.png" width="120" alt="Chronoscore icon">
</p>

<h1 align="center">Chronoscore</h1>

<p align="center">
  Offline scorekeeper for tabletop, card and board games: one shared screen, 1–8 players, no internet needed.<br>
  Android 7.0+ · Windows · Linux · one Compose Multiplatform (Kotlin) codebase
</p>

<p align="center">
  <b>English</b> · <a href="README.it.md">Italiano</a>
</p>

<p align="center">
  <img src="docs/images/phone-neutral.png" width="260" alt="Four-player Commander table, Neutral seat style">
  <img src="docs/images/phone-colored.png" width="260" alt="Four-player table, Colored seat style">
  <img src="docs/images/phone-winner.png" width="260" alt="A decided match with Rematch, End and New game">
</p>

## Documentation

- **[Illustrated guide](https://mgriot.github.io/Chronoscore/guide/)**: everything the app does, with screenshots. The same page is in the repository as [`docs/guide/index.html`](docs/guide/index.html): download it and open it in a browser.
- **[User guide in Markdown](docs/USER_GUIDE.md)**, to read here on GitHub.
- **[Changelog](CHANGELOG.md)**, **[Contributing](CONTRIBUTING.md)** and **[How party tables work](docs/multi-device.md)**.

## Download

Get the latest build from [**Releases**](https://github.com/MGriot/Chronoscore/releases/latest):

| Platform | File | Notes |
| --- | --- | --- |
| Android 7.0+ | `Chronoscore-1.5.0.apk` | Signed release build. Allow installs from your browser or file manager, then open the file. Updating keeps all your matches. |
| Windows x64 | `Chronoscore-1.5.0.exe` | Installer with its own Java runtime, so you don't need Java. Adds Chronoscore to the Start menu. |
| Windows x64 (portable) | `Chronoscore-windows-x64-1.5.0.jar` | Needs Java 17+. Run it with `java -jar Chronoscore-windows-x64-1.5.0.jar`. |
| Linux x64 (Debian, Ubuntu) | `chronoscore_1.5.0-1_amd64.deb` | Install it with `sudo apt install ./chronoscore_1.5.0-1_amd64.deb`. |
| Linux x64 (portable) | `Chronoscore-linux-x64-1.5.0.jar` | Needs Java 17+. |

For other Linux packages, build from source (see below).

## Features

Everything beyond plain counting is optional and set per match. With every option off, Chronoscore is a fast counter.

### The table

- **1–8 seats on one screen.** Seats in the top half face the far side of the table, and each seat turns in 30° steps to face its player.
- **Counting by touch:** tap the left half of a seat for −1 or the right half for +1, and hold to repeat. After about a second it speeds up to ±5. The tap step can be any value up to 1000.
- **Keypad** that takes equations such as `12+5×3`, or `+5` to change the current value.
- **Up to 4 counters per seat:** Poison, Commander, Energy, VP and more, or your own.
- **Edit all seats** in one step, with one undo for the whole change.
- **Table utilities:** d4–d20, a custom dX up to d1000, a coin flip, a first-player picker and a random turn order.

### Turns, time and winning

- **Turn tracker** with rounds, and a dealer badge that passes each round.
- **Timers:** a match clock, seat timers and a turn limit, or a **chess clock** for 1–8 seats with an increment or delay.
- **Win rules:** first to a target, out below or above a score, a round limit, and rules such as *0 points = loser*.
- **Ending a match** (after 1.5.0): **End** shows a recap with the winner, every round and the totals. **Rematch** starts again in one tap, and matches played in a row count as a series with an overall score.

### Games with their own scoring

- **Darts:** X01, Cricket, Around the Clock and Shanghai, one dart at a time, with legs, sets, checkout hints and averages.
- **Set sports:** tennis, padel, table tennis, badminton, volleyball and beach volleyball, point by point.
- **Ten-pin bowling**, frame by frame.
- **Round sheet:** a scorepad with hand calculators for Scopa, Scopone, Briscola, Burraco, Scala 40 and bocce.
- **Score sheets by category:** Yahtzee, 7 Wonders or your own.
- **Magic: The Gathering extras:** commander damage, Monarch, Initiative and Day/Night.
- **Teams**, and more than 30 **presets** to start from, plus your own.

### Playing together

- **Party tables:** *Menu → Invite players* shows a QR code. Guests scan it and the table opens in their phone's browser, with nothing to install. They watch, or keep their own seat's score. It works over Wi-Fi, the host's hotspot, or Bluetooth from an Android host. See [how it is built](docs/multi-device.md).
- **Share the result** as a picture or as text.

### History and stats

- **Match log:** a **Recap** tab with every round, the totals and a chart (after 1.5.0), and a **Changes** tab where any entry can be corrected or deleted. Undo and redo work throughout.
- **Saved matches**, grouped by game. Any match can be continued.
- **Players & stats:** wins, averages, head to head and records.
- **Backups** as a JSON file, and CSV export of a match.

### Private and accessible

- **No ads, accounts, tracking or server.** Matches live in a local database, and cloud backup is off. The Android app's `INTERNET` and Bluetooth permissions serve only the party table: nothing listens or advertises unless you host.
- **English and Italian,** following the system language.
- **Screen readers:** each seat reads as one line, with TalkBack actions to add, subtract or enter a value.
- **System, Dark or Light theme,** Neutral or Colored seats, and seat patterns.

<p align="center">
  <img src="docs/images/dialog-start.png" width="260" alt="Home: continue, quick start, custom game or saved matches">
  <img src="docs/images/dialog-new-game.png" width="260" alt="New game, step 1: game and presets">
  <img src="docs/images/dialog-recap.png" width="260" alt="Recap after two rematches">
</p>

<p align="center">
  <img src="docs/images/phone-sheet.png" width="260" alt="Round sheet with leader and target progress">
  <img src="docs/images/phone-darts.png" width="260" alt="Darts 501 with recent visits">
  <img src="docs/images/dialog-menu.png" width="260" alt="Menu">
</p>

<p align="center">
  <img src="docs/images/dialog-invite.png" width="260" alt="Invite players: QR code, guests and the lock">
  <img src="docs/images/guest-pick.png" width="220" alt="A guest picks a seat in the browser">
  <img src="docs/images/guest-seat.png" width="220" alt="A guest's own seat on their phone">
</p>

<p align="center">
  <img src="docs/images/desktop-colored.png" width="800" alt="Desktop, Colored seat style">
</p>

## Build from source

You need JDK 17+. For the Android build you also need the Android SDK, with `sdk.dir` set in `local.properties`.

```bash
./gradlew :composeApp:run                         # run on desktop
./gradlew :composeApp:desktopTest                 # unit, database and offscreen UI render tests
./gradlew :composeApp:assembleDebug               # Android debug APK
./gradlew :composeApp:assembleRelease             # Android release APK (signed if keystore.properties exists)
./gradlew :composeApp:packageUberJarForCurrentOS  # desktop JAR for this OS
./gradlew :composeApp:packageExe                  # Windows .exe installer (packageMsi also works; needs WiX 3)
./gradlew :composeApp:packageDeb                  # Linux .deb (packageRpm for .rpm)
```

Release signing reads `keystore.properties` from the repo root. That file is git-ignored and has these keys:

```properties
storeFile=keystore/chronoscore-release.jks
storePassword=…
keyAlias=chronoscore
keyPassword=…
```

Native installers are built for the OS and CPU architecture of the build host. For example, Linux ARM64 packages have to be built on an ARM64 machine.

Desktop data is stored in these locations:

| Platform | Database |
| --- | --- |
| Windows | `%APPDATA%\Chronoscore\chronoscore.db` |
| Linux | `$XDG_DATA_HOME/chronoscore/` (default `~/.local/share/chronoscore/`) |

Pass `-Dchronoscore.db=<path>` to override the location.

## Project layout

Everything lives in `composeApp/src/commonMain/kotlin/io/chronoscore/`:

| Path | Contents |
| --- | --- |
| `model/` | Immutable data models and the built-in presets |
| `engine/` | The rules: the pure reducer (`GameEngine.reduce`), results and rematch series |
| `random/` | Dice, coin and seat randomizers |
| `data/` | The SQLDelight repository (migrations in `sqldelight/…/*.sqm`), JSON backups and CSV export |
| `party/` | The party table: room, messages and the link to guests |
| `viewmodel/` | The `StateFlow` ViewModel: autosave, library, settings |
| `ui/` | The board, dialogs, and the design system (`ui/theme`) |

Other folders:

| Path | Contents |
| --- | --- |
| `docs/guide/` | The HTML guide, in English (`index.html`) and Italian (`it.html`) |
| `docs/ui-kit/` | The Chronoscore UI Kit the interface follows |
| `tools/` | Icon and documentation image generators |

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md) for how the code is organised, what a change needs and how releases are made, and [CHANGELOG.md](CHANGELOG.md) for what changed in each version. Store listing text and screenshots live in `fastlane/metadata/android/` (English and Italian).

## License

Chronoscore is free software: you can redistribute it and/or modify it under the terms of the [GNU General Public License](LICENSE) as published by the Free Software Foundation, either version 3 of the License or (at your option) any later version (`GPL-3.0-or-later`). It comes without any warranty.

## Credits

Fonts: [Inter and Inter Tight](https://github.com/rsms/inter), SIL Open Font License 1.1 (see `docs/licenses/Inter-OFL.txt`).
