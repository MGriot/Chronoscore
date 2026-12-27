# Changelog

What changed in each release of Chronoscore. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and versions follow [Semantic Versioning](https://semver.org/).

The release workflow publishes the section that matches the tag (`## [1.5.0]` for `v1.5.0`) as the release notes, so rename **Unreleased** to the version before tagging.

## [Unreleased]

## [1.6.0] - 2026-12-27

### Added

- **End** in the result bar closes a decided match: a recap with the winner, every round and the overall score, then back to Home.
- **Recap** in the match log: every round (or set, frame or category) with its totals. After a **Rematch** it also lists every match played in a row, with wins and points per player; tap a match to see its rounds.
- **Documentation in Italian:** a README and the full illustrated guide with Italian screenshots. Both guides are also published on the website, at `/guide/`.

### Changed

- Home shows a decided last match as over and opens its recap instead of offering to continue it.
- **Next round** is no longer offered once the match is decided.
- The score chart and the darts table moved to the match log's Recap tab.

## [1.5.0] - 2026-12-16

### Added

- **Redo** after Undo, from the hub or the match log; in darts it throws the undone dart again.
- **Correct any log entry:** tap it in the match log to change or delete it. Later entries on that counter move with it.
- **Tap step** per score and counter (5, 10 or any step up to 1000), shown on the seat as −5 / +5.
- **Round limit:** end a match after a set number of rounds; the best score left wins.
- **Pass the deal:** a dealer badge moves one seat each round, and with the turn tracker each round opens with the seat after the dealer. On for the card presets.
- **Share the result** as a picture or as text (the share sheet on Android; a PNG file and the clipboard on desktop).
- **Vibrate on taps** (Appearance).
- **Hide a counter** from the table without losing its value, and **seat patterns** (stripes, dots, grid, waves) next to the colour.
- **Darts legs and sets**, with the 3-dart average on the cards and a darts table in the match log: average, best visit, 100+ and 180 visits, checkout rate, legs and best leg.
- **Score by round chart** in the match log.
- **Head to head and records** in Players & stats.
- **Set sports:** tennis and padel (deuce or golden point, tie-break, match tie-break), table tennis, badminton, volleyball and beach volleyball, point by point with the serve shown.
- **Bowling:** ten-pin, frame by frame, with strikes, spares and the last frame's fill balls.
- **Score sheets by category:** Yahtzee, 7 Wonders, or a sheet of your own.
- **Screen readers:** each seat reads as one line with Add, Subtract, Enter a value and Edit actions; controls carry their roles, states and headings.
- Commander preset counts commander casts for the tax.
- Release workflow, changelog, contributing guide, issue templates and store listing text.
- Chronoscore is now licensed under GPL-3.0-or-later.
- **Party table:** Invite players (in the menu) shows a QR code. Guests scan it with the phone camera and the table opens in their browser, with no app to install, on any phone. They can watch every seat live, or take a seat and keep its score, counters, name and turn; the host keeps undo, the log and the stats. Works on the same Wi-Fi or the host's hotspot, or over Bluetooth with no network at all.
- **Party table over Bluetooth (Android host):** pick Bluetooth on the Invite screen and guests join from Chrome, Edge or Samsung Internet on Android or a computer (Web Bluetooth; not iPhone). Out of range for a moment, they come back to the same seat. The guest page is published on the project's GitHub Pages, since Web Bluetooth needs HTTPS.
- The Android app now holds the `INTERNET` permission, used only while a party table is hosted, to reach phones on the same network, and asks for Nearby devices (Bluetooth) only when you host over Bluetooth. Chronoscore still contacts no server.
- Every icon button shows its name on long-press (or mouse hover), so the center hub's icons no longer have to be guessed.
- New game, Edit all seats and the hand calculators stay open on a stray tap beside them, so typed names and points aren't lost. Back and × still close them.
- **Italian:** the whole app follows the system language, English or Italian (on Android 13+ also per app in the system settings). Built-in names such as presets, counters and score sheet boxes are shown translated, while saved data stays the same in both languages.

### Changed

- The screen stays on only while a match is played (menus, setup and a finished match let it sleep), and the desktop app keeps the display awake too.
- Switch rows toggle from their title as well as the switch.

## [1.4.2] - 2026-11-22

### Changed

- The Cricket keypad has only the numbers that score (15–20, bull, Miss), so every mark row stays in view; X01 keys and recent visits fit without cut-off rows.
- Slanted seats shrink a long name to fit, and every counter value stays visible.
- Better contrast: deeper Colored seats and seat tags, visible borders in the Light theme.
- One result picker in the seat editor: Auto / Winner / Out.

## [1.4.1] - 2026-11-09

### Changed

- The keypad and Edit all seats take equations only; a leading + or − changes the current value instead of setting it.

## [1.4.0] - 2026-11-09

### Added

- Calculator keypad with + − × ÷ and brackets, and an old → new preview.
- Winner and loser marks for seats and for single team members.
- Result rules such as *0 points = loser* or *score ≥ 10 = winner*.

## [1.3.2] - 2026-10-31

### Changed

- Slanted seats keep their angle and fill their cell; solo seats drop team names. The guides describe slanted seats.

## [1.3.1] - 2026-10-30

### Changed

- Presets show what they set; adding a seat asks to confirm.

## [1.3.0] - 2026-10-26

### Added

- Teams: a seat can be a team whose members share its score.
- Darts: X01, Cricket, Around the Clock and Shanghai, one dart at a time.
- Hand calculators for the round sheet: Scopa and Scopone, Burraco, Briscola, bocce and Scala 40.
- Out at or above a score, for penalty games.
- Presets for bocce, pétanque, Italian card games and darts.
- Home with quick start tiles, a two-step New game, Rematch, a shorter Menu.

## [1.2.2] - 2026-10-23

### Added

- Start screen: continue the last match, start a new game or open a saved one.

## [1.2.1] - 2026-10-23

### Added

- Delete every match of a game from Saved matches.

## [1.2.0] - 2026-10-23

### Added

- Timer mode: a chess clock for 1–8 seats with increment or delay.
- Seats turn in 30° steps.
- The game name shows on the table.

## 1.1.0 - 2026-10-21 (not tagged)

### Added

- Turn tracker, match clock, seat timers and turn limit.
- Win rules: target score and elimination.
- Presets, round sheet, Magic: The Gathering extras, players and stats, JSON backups and CSV export.
- HTML guide and Windows installer.

## [1.0.0] - 2026-10-21

### Added

- First release: 1–8 seats on one screen, tap to count, counters, keypad, dice and coin, match log with undo, saved matches.

[Unreleased]: https://github.com/MGriot/Chronoscore/compare/v1.6.0...HEAD
[1.6.0]: https://github.com/MGriot/Chronoscore/compare/v1.5.0...v1.6.0
[1.5.0]: https://github.com/MGriot/Chronoscore/compare/v1.4.2...v1.5.0
[1.4.2]: https://github.com/MGriot/Chronoscore/compare/v1.4.1...v1.4.2
[1.4.1]: https://github.com/MGriot/Chronoscore/compare/v1.4.0...v1.4.1
[1.4.0]: https://github.com/MGriot/Chronoscore/compare/v1.3.2...v1.4.0
[1.3.2]: https://github.com/MGriot/Chronoscore/compare/v1.3.1...v1.3.2
[1.3.1]: https://github.com/MGriot/Chronoscore/compare/v1.3.0...v1.3.1
[1.3.0]: https://github.com/MGriot/Chronoscore/compare/v1.2.2...v1.3.0
[1.2.2]: https://github.com/MGriot/Chronoscore/compare/v1.2.1...v1.2.2
[1.2.1]: https://github.com/MGriot/Chronoscore/compare/v1.2.0...v1.2.1
[1.2.0]: https://github.com/MGriot/Chronoscore/compare/v1.0.0...v1.2.0
[1.0.0]: https://github.com/MGriot/Chronoscore/releases/tag/v1.0.0
