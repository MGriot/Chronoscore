# Contributing to Chronoscore

Thanks for helping. Chronoscore is an offline scorekeeper for Android and desktop, built with Kotlin Multiplatform and Compose Multiplatform. This page covers how to build it, how the code is organised and what a change needs before it is merged.

## Reporting a bug or asking for a game

Open an issue with one of the templates: **Bug report**, or **Game or feature request**. For a bug, the version (in Android's app info, or the installer's name on desktop), the device and the steps that lead to it help most. Chronoscore never sends data anywhere, so attach a backup (Saved matches → Backup → Export all) only if you're happy to share its contents.

## Building

You need JDK 17. The Android build also needs the Android SDK, with `sdk.dir` in `local.properties`.

```bash
./gradlew :composeApp:run               # run the desktop app
./gradlew :composeApp:desktopTest       # all tests: engine, database, UI renders and accessibility
./gradlew :composeApp:assembleDebug     # Android debug APK
```

`desktopTest` also renders the screens offscreen to `composeApp/build/render-smoke/*.png`. Look at the ones your change touches before you open a pull request: tests pass on layouts that are cut off or overlap.

To refresh the screenshots in `docs/images/` and the store listing, run `python tools/make_doc_images.py [captures_dir]` after the tests. `--lang it` makes the Italian ones in `docs/images/it/`. Its header says how to render those, and how to capture what the renders can't show: Android device screenshots and the party table's guest page.

## How the code is organised

Everything shared lives in `composeApp/src/commonMain/kotlin/io/chronoscore/`.

- **`engine/`** holds the rules. `GameEngine.reduce(session, action)` is a pure function from a match and an action to the next match; nothing in it touches the clock, the database or the UI directly. Results (`outcome()`) are always worked out from the match, never stored.
- **Modes scored play by play** (set sports, bowling, score sheets) implement the `Ruleset` interface in `engine/Rulesets.kt`: replay the plays into scores, the seat on turn and the result, and say which plays are legal. A new game of that kind is a new `Ruleset`, a field in `MatchOptions`, a board in `ui/board/` and a preset. Darts predates the interface and has its own replay in `engine/Darts.kt`.
- **`model/`** holds the immutable data classes and the built-in presets.
- **`data/`** stores matches in SQLite through SQLDelight. New match-level fields go in `SessionState` and seat-level ones in `PlayerExtras` (both JSON columns), so they need no SQL migration. Give every new field a default, so older saves and backups still load.
- **`ui/`** holds the board, the dialogs and the design system (`ui/theme`, `ui/dialogs/DialogKit.kt`). Use the kit's controls (`Pill`, `Segmented`, `SwitchRow`, `Stepper`, `DialogFrame`, `Note`) rather than new ones, so screens stay consistent and keep their screen reader roles.

## What a change needs

- **Tests.** Engine changes get a test in `commonTest` (see `EngineTest` for the deterministic clock and ids). New screens get a render in `RenderSmokeTest`, and new controls a check in `AccessibilityTest` when they do something a screen reader user needs.
- **Screen readers.** Every control has a name: text, an `onClickLabel`, or a `contentDescription`. Tap areas drawn without a button (like the seat halves) need a semantics label and action.
- **Docs.** A change users can see is described in `docs/USER_GUIDE.md`, the HTML guide in both languages (`docs/guide/index.html` and `docs/guide/it.html`) and the **Unreleased** section of `CHANGELOG.md`. A headline feature also goes in `README.md` and `README.it.md`.
- **Text in two languages.** Every user-visible string lives in `composeResources/values/strings.xml` (English) and `values-it/strings.xml` (Italian), read with `stringResource`. Names the app ships with (presets, counters, sheet categories, "Player n") are stored in English and shown through `builtInName()` in `ui/Names.kt`; add new built-in names there. Keep `engine/` free of words: return enums or numbers and let the UI say them.
- **Line endings.** Source files use CRLF in the working tree; `.gitattributes` and `core.autocrlf` keep the repository consistent.
- **No internet.** The `INTERNET` and Bluetooth permissions are there only for the party table, which talks to guests' devices on the local network or over Bluetooth while a table is hosted (`party/`, `jvmSharedMain/`, `androidMain/.../party/`). Nothing may contact a server, add analytics, or open a socket or advertise outside hosting.

## License

Chronoscore is licensed under `GPL-3.0-or-later` (see `LICENSE`). By opening a pull request you agree that your contribution is licensed the same way.

## Commits and pull requests

Write commit subjects in the imperative and in plain words ("Darts legs and sets with stats"), with a short body listing what changed. Keep one topic per pull request. CI runs the tests and an Android release build on every push; a red build blocks the merge.

## Releasing

1. Move the **Unreleased** notes in `CHANGELOG.md` under a new version heading, such as `## [1.5.0] - 2026-12-20`.
2. Set `versionName`, `versionCode` and `packageVersion` in `composeApp/build.gradle.kts`.
3. Add `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt` (and the `it-IT` one) with a few lines for the store.
4. Commit, then push a tag such as `v1.5.0`. The release workflow checks that the tag, the versions and the changelog agree, runs the tests, builds the APK, the Windows installer and JAR and the Linux .deb, and publishes them with the changelog section as notes. The APK is signed when the repository has the `RELEASE_*` signing secrets described in `.github/workflows/release.yml`.
