# Chronoscore user guide

Chronoscore keeps score on one shared screen. Put the device in the middle of the table, or pass it around. Everything stays on the device: there's no account, no sync and no server. Other phones can follow along on a [party table](#party-tables), and only then does Chronoscore use Wi-Fi or Bluetooth.

For the full illustrated guide, open the **[HTML guide](https://mgriot.github.io/Chronoscore/guide/)** (also in **[Italian](https://mgriot.github.io/Chronoscore/guide/it.html)**), or `docs/guide/index.html` in a browser.

Everything new in 1.1 (turns, timers, win rules, presets, round sheet, MTG extras, stats and backups) is an **optional per-match setting**. With all of it off, the table works exactly like 1.0.

## Opening the app

<p>
  <img src="images/dialog-start.png" width="280" alt="Home: continue the last match, quick start, custom game or saved matches">
  <img src="images/dialog-new-game.png" width="280" alt="New game setup, step 1: game">
</p>

When Chronoscore opens, Home asks what to play before showing the table:

- **Continue** (or tap the *Last match* card) puts your most recent match back on the table, with its game, players, round and when it was last played. Closing Home does the same.
- **Quick start** tiles start a game in **one tap**, with the players already at the table:
  - *"Catan again"* (the game on the table) starts the same game with the same players and setup.
  - The other tiles are the games you played most recently, or the first presets.
  - **Long-press** a tile to open it in the setup first, to change something before starting.
- **Custom game…** opens the [New game setup](#new-game).
- **Saved matches** lists every match by game, so you can pick an older one to continue.

Starting a new game never deletes the last match. It stays in Saved matches, so there is nothing to confirm.

## The table

<p>
  <img src="images/phone-neutral.png" width="280" alt="Four seats, Neutral style">
  <img src="images/phone-colored.png" width="280" alt="Four seats, Colored style">
</p>

Each player has a **seat**, a card showing their name, their score and any counters.

- **The left half subtracts and the right half adds.** Tap a half for ±1. Hold it to repeat, and after about a second it switches to steps of ±5.
- A seat can count in bigger steps, for example 5 for Burraco or 10 for Uno (**✎ → Tap step**). The halves then show the step (**−5 / +5**) instead of − and +, and holding goes five steps at a time. Counter chips show theirs too (for example *VP ±2*).
- While you count, the **running delta** (for example **−7**) shows next to the name. When you pause, it folds into the match log as one entry, so one undo reverts the whole press.
- **Seats in the top half are rotated 180°** so they face the players sitting across from the device. To turn a seat by hand, tap its **⟲** rotate button. Each tap turns it 30°, so a seat can face a player at a corner or along the side of the table. *Edit seat* also has **−30° / +30°** and **Flip 180°**. A tilted seat keeps its whole space: the name and score turn to face the player, the left and right halves of the space still count − and + from that player's side, and **✎** and **⟲** move to the two empty corners. This works on phones too.
- The header buttons are **#** (keypad), **⟲** (rotate) and **✎** (edit seat). On narrow phone seats only ✎ is shown, and the other actions are inside the seat editor.
- On narrow seats the name gets the whole header. Tags such as **1ST**, **TURN**, **OUT** or **MON**, and the seat timer, sit on a second line below it.
- **The score always keeps at least half the seat.** When a seat's counters don't fit under it, they shrink to a row of small chips (for example *PSN 0*); tap one to open the keypad. All seats show their score at the same size, so equal scores look equal.
- A seat that is **out** has no − / + any more. Long-press it to open its editor.

The layout adapts to how many players there are and to the orientation. On a phone, up to 8 seats fit:

<img src="images/phone-8-players.png" width="280" alt="Eight seats on a phone">

## The center hub

The pill between the two halves of the table holds the shared controls. When the turn tracker or a clock is on, the turn bar sits just above it. Once a match is decided, the turn bar is replaced by the [result bar](#winning-and-elimination).

| Button | Action |
| --- | --- |
| ↶ Undo | Reverts the last change (or the last batch). It's dimmed when the log is empty. |
| ↷ Redo | Shows after an Undo and puts the undone change back. A new change clears it. |
| ⚄ Dice | Opens the table utilities |
| ▦ Edit all seats | Changes a score or counter on many seats at once |
| ☰ Log | Opens the match log, organized by round |
| ⚌ Menu (sliders) | This match, new game, saved matches, stats and appearance |

When the match has a game name and the screen is wide enough (tablets, landscape, desktop), it shows as a small title above the hub (for example **CATAN**). Tap it to open the menu. The name always shows in the menu and in the match log title.

## Match options

<img src="images/dialog-options.png" width="320" alt="Match options">

Open **Menu → Match options** to change the match on the table (changes apply immediately), or **Options** in the [New game](#new-game) setup for the next match. Both open the same screen. A [preset](#presets) can set them for you.

### Turn tracker

<img src="images/phone-commander.png" width="280" alt="Commander match with the turn bar">

One seat is active: it gets a ring and a **TURN** tag, and the **turn bar** appears on the center line.

- **Next ›** passes the turn to the next seat. After the last seat, the round advances.
- **‹ Previous** passes it back. Before the first seat, the round goes back one (never below 1). In darts Previous is greyed out: **Undo** takes back the last dart and gives the turn back with it.
- Seats that are out are skipped. A seat that concedes on its own turn hands the turn on.
- **Edit seat → Give turn** jumps to any seat.

**Pass the deal** (Match options → Turns & time) adds a **DEALER** badge that moves one seat on each round. With the turn tracker on, each round starts with the seat after the dealer, so the first turn rotates too. **Edit seat → Deal this round** moves the deal to that seat; the next rounds follow from there. It is on by default for the card presets (Uno, Rummy, Skyjo, Hearts, Briscola, Scopa, Scopone, Scala 40, Burraco) and off for boules and darts.

### Match clock, seat timers and turn limit

- **Match clock:** total match time, shown in the turn bar.
- **Seat timers:** each seat's own time on its turns, counting up; nothing runs out (needs the turn tracker). For a countdown, use Timer mode.
- **Turn limit:** a countdown per turn (30 s, 1, 2 or 5 min). Past the limit, the time turns rose and counts overtime.
- **⏸** in the turn bar pauses. While paused, the turn bar shows a white **▶ Start** button (with the match time, when the match clock is on). The clock also pauses by itself when you leave the app or close the window.

### Timer mode (chess clock for 1–8 seats)

<img src="images/phone-timer.png" width="280" alt="Timer mode with eight seats">

For any game where each player has a fixed amount of thinking time, such as chess, Go, or long board games where turns drag on. Turn on **Timer mode** and each seat becomes a large clock tile that counts down its own time bank.

- **Time per seat:** 1, 3, 5, 10, 15, 30 or 60 minutes.
- **Bonus per turn:**
  - **None.**
  - **Increment:** the seat gains 2, 5, 10 or 30 s after every turn it finishes in time (Fischer).
  - **Delay:** the first seconds of each turn are free, and only time past the delay comes off the bank.
- **When time runs out:**
  - **Seat is out:** the seat is dimmed with *OUT OF TIME* and skipped from then on. The last seat left wins.
  - **Overtime:** the clock keeps going below zero in red, and nobody is knocked out.

An increment shows under every clock (for example *+5s*). A delay is the same for everyone, so it shows once, in the turn bar.

The clock starts paused. Tap the active seat's tile (*TAP TO START*) or **Start** in the turn bar to start it. After that, **tapping your own tile ends your turn** and starts the next seat's clock, just like pressing a chess clock. Other tiles ignore taps, so a stray touch can't pass the turn. The tile turns red in the last 10 seconds. ⏸ in the turn bar pauses everyone. **Edit seat → −1 min / +1 min** corrects a clock, gives a handicap, or brings back a seat that ran out by mistake. Scores are still in the seat editor (*Set score*).

Timer mode turns the turn tracker on. Seats take turns in seat order, and the turn bar shows the active seat's remaining time.

### Winning and elimination

<img src="images/phone-winner.png" width="280" alt="Result bar with Rematch and New game">

| Rule | How it works |
| --- | --- |
| None | No automatic result. When everyone else is out (**Edit seat → Out**), the last seat wins. |
| Target | The match ends when a seat reaches the target. *Highest wins* or *Lowest wins* (e.g. Hearts to 100). |
| Low out (elimination) | Seats at or below the threshold (0 by default) are **OUT**. The last seat standing wins. |
| High out | For penalty points: seats at or above the threshold (101 by default, as in Scala 40) are **OUT**. The last seat standing wins. |

**Round limit** works with any of these: turn it on and set the number of rounds, and the match ends once that many rounds are played. The best score left wins: the highest, or the lowest with *Lowest wins* (penalty games count the fewest points). With a target too, whichever comes first ends the match. Rounds move on with **Next round →**, or with the turn tracker after the last seat's turn; the turn bar then reads *Round 3 / 10*.

Seats that are out are dimmed but stay editable from their editor. Results are worked out from the scores, so **Undo brings an eliminated seat back**.

#### Result rules and marks

- **Result rules** (in Match options and New game) turn a score into a result: *If a seat's score is = / ≤ / ≥ / < / > a value → Winner or Loser*. For example, **0 points = loser**. A Loser is out; a Winner ends the match. Rules are saved with presets.
- **Edit seat → Auto / Winner / Out** marks a whole seat by hand, and overrides the rules. **Auto** hands the call back to them.
- On a team seat, each member also has **Seat / Winner / Loser**. A marked member shows ✓ or ✗ next to their name, and Stats count that result for them instead of the team's. Hand-set marks are not part of Undo; set them back to Auto or Seat.

When the match is decided, the **result bar** names the winner and offers:

- **Rematch:** the same game, players and options, with scores back to the start. One tap. Matches played this way count as one series in the [recap](#match-log).
- **End:** shows the recap (winner, every round, and the overall score after rematches). **Back to Home** leaves the match; × goes back to the table.
- **New game** (**+** on a phone): opens the [New game](#new-game) setup.

### Round sheet

<img src="images/phone-sheet.png" width="280" alt="Round sheet">

A scorepad instead of seat cards: one column per seat, one row per round, and totals right after the last round (they stay at the bottom once the rounds fill the screen). Tap a cell to enter that seat's points for the round (earlier rounds too). **Next round →** adds a row.

- The seat in the lead has a line in its colour under its total (the lowest total when lowest wins, as in Hearts).
- With a target, each total shows it (for example */ 100*) and a thin progress bar.
- With a round limit, the round column is headed *OF 10*. After the last round the sheet ends there and **Next round →** goes away.
- On wide screens the sheet stays at a readable width, centred.

#### Hand calculators

<img src="images/dialog-hand-scopa.png" width="320" alt="Scopa hand calculator">

With a **Hand calculator** chosen (Match options → Layout, or set by the card and bocce presets), tapping a round opens a calculator for the whole hand. It shows each seat's points before you **Apply**; applying the current round moves the sheet on to the next one, and one Undo reverts the whole hand. **Type points** goes back to the plain keypad. **How scoring works** shows the card values when you need them.

| Calculator | You enter | Points |
| --- | --- | --- |
| Scopa | Cards, denari and scope per side; who took the settebello and the primiera | 1 each for most cards, most denari (a tie scores nobody), settebello, primiera; +1 per scopa |
| Burraco | Clean and dirty burrachi, cards on the table and in hand, pozzetto taken, who closed | +200 / +100 per burraco, +100 for closing, −100 without the pozzetto, + table − hand |
| Briscola | One side's card points | 61 of 120 wins the hand (1 point); 60–60 is a draw |
| Bocce | The side closest to the jack and how many bocce | Only that side scores |
| Scala 40 | Who closed; for the others, opened or not and the cards in hand | 0 for closing, 100 for not opening, else the cards in hand |

Card values are listed in each calculator: Burraco jolly 30, pinella 20, ace 15, 8–K 10, 3–7 5; Scala 40 ace 11, faces 10, numbers face value, jolly 25; primiera 7 = 21, 6 = 18, ace = 16, 5 = 15, 4 = 14, 3 = 13, 2 = 12, faces 10.

### Darts

<img src="images/phone-darts.png" width="280" alt="Darts 501">

Choose a game under **Match options → Darts game** (or a darts preset). Seat scores sit on top, then the **visit** in progress (its three darts and their total) and as many of the last three visits as fit, and a keypad at the bottom: pick **Single / Double / Treble**, then the number (the ring goes back to Single after each dart). **25** is the single bull; with Double it is the bull's eye (50). After three darts, a bust or a win the turn passes by itself; **Next** in the turn bar ends a visit early, counting the darts not thrown as misses. The outlined **↶** key, set apart from Miss, takes back one dart, and a bust or a win with it. In Cricket the keypad only has the numbers that score (15–20, bull and Miss; any other number is a miss), so every mark row stays in view, in a column under each player.

| Game | Rules |
| --- | --- |
| X01 (301, 501, 701) | Count down to exactly 0. With *double out* the last dart must be a double (or the bull's eye); going below 0, or to 1, is a bust and the visit doesn't count. *Double in* starts scoring with a double. The active seat shows a checkout, e.g. *T20 T20 Bull* for 170. |
| Cricket | Three marks close 15–20 or the bull (a treble closes in one). Extra marks score the number while an opponent still has it open. Close everything without trailing on points to win. |
| Around the Clock | Hit 1 to 20 in order, then the bull. Any ring counts as one hit. First to the bull wins. |
| Shanghai | Round n aims at n; doubles and trebles multiply. Single, double and treble of n in one visit wins outright; otherwise the highest score after 7 (or 20) rounds wins. |

**Legs and sets** (X01 and Cricket): under the darts game, *Legs to win* sets how many legs win the match (1–7), and *Sets* turns it into sets of that many legs (2–5 sets to win). Each leg starts over from the starting score and opens with the next seat in turn. The cards show **LEGS** (and **SETS**) won, and X01 cards show the **3-dart average**.

The **match log** has a darts table for every seat: the 3-dart average in X01 (points per visit in the other games), the best visit, visits of 100+ and of 180, the checkout rate with double out (legs won over darts thrown at a finishing double), legs won and darts thrown, and the best leg (fewest darts).

Changing the darts game or its start starts the scores over. Changing legs or sets keeps the darts thrown so far.

### Set sports

Choose **Match options → Sport** (or a *Sports* preset): tennis, padel, table tennis, badminton, volleyball or beach volleyball. A set sport is played between two sides (seats, or teams for doubles). The board shows the score line (each finished set, the games in the set in play for tennis and padel, and sets won) and a big area for each side: **tap the side that won the point**. The side to serve next shows **SERVING**; before the first point, tap **SERVE** on the other side to have it serve first. Undo takes back a point.

| Sport | Scoring |
| --- | --- |
| Tennis, padel | Games of 15-30-40 with deuce and advantage, or the **golden point** (at 40-40 the next point wins). Sets to six games, two clear, with a tie-break to 7 at 6-6. A **match tie-break** to 10 can replace the deciding set. Serve changes every game; in a tie-break, two serves each. |
| Table tennis | Games to 11, two clear. Two serves each, one each from 10-10; the other side starts the next game. |
| Badminton | Games to 21, two clear, capped at 30. The side that wins a rally serves. |
| Volleyball, beach volleyball | Sets to 25 (21 on the beach), two clear; the deciding set to 15. The side that wins a rally serves. |

**Best of** sets the match length (1, 3, 5, or 7 for table tennis). Golden point, match tie-break and best of can change mid-match: the points played so far are counted again under the new rules. Another sport starts over. A seat's score is its sets won, so the match log, stats and records count sets.

### Bowling

Choose **Match options → Sport → Bowling** (or the *Bowling* preset). Each bowler has a score sheet line: the marks of each frame (X strike, / spare, - no pins) and the running total once it is known (a strike waits for its next two balls, a spare for one). Enter each ball on the pin keypad; keys for more pins than are standing are off, and the key that knocks down the rest reads X or /. Bowlers take turns frame by frame, and the last frame gets its fill balls after a strike or spare. **Frames** can be 10, 5 or 3 for a short game. The highest total wins.

### Score sheets

For games scored by category, choose **Match options → Score sheet**: **Yahtzee**, **7 Wonders**, or **New sheet of your own** (also in the *Board games* presets). The table becomes a sheet with a row per category and a column per seat. Tap a box to score it: boxes with fixed values (Yahtzee's full house, straights and the upper section) offer those values, the others open the keypad. Tap a filled box to change or **Clear** it. Yahtzee adds the 35-point bonus once the upper section reaches 63. The match ends when every box is filled, and boxes can still be corrected after that.

For a sheet of your own, name it and edit its categories (rename, add, remove; boxes already scored stay with their category), and turn on **Lowest total wins** for games like golf. Save the match as a preset to use the sheet again.

### Teams

A seat can be a team whose members share its score: choose **Teams of 2** (or 3) in step 2 of [New game](#new-game), or **Edit seat → Make this seat a team**. Add members by name or from your saved players, and remove them in the same place (remove all of them to make it a single seat again). Member names show under the team name, and **Players & stats** counts a team's result for each member.

### Magic: The Gathering extras

<img src="images/dialog-commander.png" width="320" alt="Commander damage">

- **Commander damage:** each seat has a **CMDR ›** chip; tap it to track damage from each opponent's commander. It also comes off that seat's life, as one undo step.
- **Monarch** (with a crown) and **Initiative:** assign from a seat's editor, under *In this match*.
- **Day / Night:** set in Table utilities; shown in the turn bar as a sun or a moon.
- With Elimination on, **21 commander damage** from one commander or **10 Poison** also knocks a seat out.

## Presets

Pick a preset in step 1 of [New game](#new-game) to fill in players, starting score, counters and options, or start one in one tap from Home. Presets are grouped: *Your presets*, *Card games*, *Board games*, *Darts*, *Sports*, *Timers* and *Bocce & boules*.

| Preset | Setup |
| --- | --- |
| Commander | 4 at 40, Poison and Casts (times the commander was cast; tax is 2 per cast), turn tracker, Elimination, MTG extras |
| Magic 1v1 | 2 at 20, Poison, Elimination, MTG extras |
| Hearts | 4 at 0, Round sheet, Target 100, lowest wins |
| Race to 10 | 4 at 0, turn tracker, Target 10 |
| Catan | 4 at 0, turn tracker, Target 10 |
| Carcassonne | 4 at 0, turn tracker |
| Uno / Rummy 500 | 4 at 0, Round sheet, Target 500 |
| Skyjo | 4 at 0, Round sheet, Target 100, lowest wins |
| Chess clock | 2 players, timer mode: 10 min each, +5 s increment, out on time |
| Board game timer | 4 players, timer mode: 20 min each, 10 s delay, overtime; match clock |
| Bocce · Raffa / Pétanque | 2 sides, Round sheet with the bocce calculator, Target 12 / 13 |
| Briscola | 2 sides, Round sheet with the Briscola calculator, Target 2 hands |
| Scopa / Scopone | 2 players / 2 teams of 2, Round sheet with the Scopa calculator, Target 11 |
| Scala 40 | 4 players, Round sheet with the Scala 40 calculator, out at 101 |
| Burraco | 2 teams of 2, Round sheet with the Burraco calculator, Target 2005 |
| Darts 501 / 301, Cricket, Around the Clock, Shanghai | 2 players, darts board |

When a preset is selected, a card under the list shows what it sets: game, players, starting score, counters and options. A preset doesn't store player names or colors; those come from the table. If you change any of those values afterwards, the card is marked **Edited** and each changed row says *changed*. The changes apply to this game only unless you save them.

At the bottom of New game:
- **Save as new preset** stores the setup on screen under *Your presets* and selects it.
- With one of your presets selected and edited, **Update "…"** saves the changes into that preset instead.
- Select one of your presets to delete it.

## Keypad

<img src="images/dialog-keypad.png" width="320" alt="Keypad">

Open it with **#** on a seat, or by tapping a counter's value.

- An equation **sets** the value; start it with **+** or **−** to **change** the current value instead (`+5`, `−3×2`). The preview reads *old → new*, for example *40 → 33*.
- Type a whole equation with **+ − × ÷** and **( )**, for example `12+5×3`. The preview shows the result as you type; **=** folds the equation into its result, **C** clears it and ⌫ deletes the last key. **Apply** commits it as before, and Undo takes it back.
- **Only *name* / All seats** chooses the scope: the change applies to this seat only, or to every seat at once.

A keypad opened from a flipped seat is turned to face that player.

## Counters

Each seat holds up to **4 counters** (for example Poison, Commander, Casts, Energy, VP, Fouls, Tax, or one you name yourself). To add them to one seat, use **✎ → Counters**, or on desktop **+ COUNTER**, which shows while the pointer is over a seat. To add them to the whole table, use **Menu → Counters on every seat**:

<img src="images/dialog-counters-all.png" width="320" alt="Counters on every seat">

Turning a counter on adds it to every seat at 0. A half-filled switch means the counter is only on some seats. Seats that already hold 4 counters are skipped, and their names are listed.

To keep a counter without showing it on the table, tap the **eye** next to it in **✎ → Counters**. A hidden counter keeps its value and still counts for the rules (10 Poison is still lethal); tap the eye again to bring it back.

## Edit all seats

<img src="images/dialog-edit-all.png" width="320" alt="Edit all seats">

1. Pick the seats (or **All**).
2. Pick what to change: **Score** or a counter by name.
3. Type an equation on the calculator keys. A plain equation sets every seat to its result; starting with **+** or **−** changes each seat's own value.

Each seat shows its preview as *old → new*. Seats the change leaves as they are are dimmed, and aren't counted in **Apply to n seats**. Apply writes one log entry per seat, and a single **Undo** reverts all of them.

## Table utilities

<img src="images/dialog-utilities.png" width="320" alt="Table utilities">

- **Dice:**
  - d4, d6, d8, d10, d12 and d20, or a custom **dX** from 2 to 1000.
  - **Dice per roll** rolls several dice and shows their total.
- **Flip coin:** heads or tails.
- **First player:** picks a random seat. That seat gets a ring and a **FIRST** tag for a few seconds.
- **Turn order:** a random order of all players.
- **Day / Night** (MTG extras on).

**Roll** is for the custom dX; tapping d4–d20 rolls straight away.

## Match log

<p>
  <img src="images/dialog-recap.png" width="320" alt="Recap of three matches">
  <img src="images/dialog-log.png" width="320" alt="Match log, Changes tab">
</p>

The log has two tabs. It opens on **Changes** while you play and on **Recap** once the match is decided.

### Recap

- **Overall** (after a Rematch): each player's wins across the matches played in a row, and their points where adding them up makes sense (games that start from 0; not life totals, X01 or sets).
- **Matches** (after a Rematch): one row per match with the final scores and the winner. Tap a match to see its rounds below.
- **Round by round:** what each seat scored in every round, with the total. Set sports list sets, bowling frames, score sheets categories; darts show the [darts table](#darts).

Only matches started with **Rematch** are joined; a new game, or the same game started from Home, begins a new series.

### Changes

Every change is listed under its round, with the player, what changed, the change (green for up, red for down) and the resulting value. Darts over several legs group it by leg and round.

From round 2, **Score by round** (in the Recap tab) charts every seat's score at the end of each round, one line in each seat's colour. The legend names every seat with its score; tap or drag across the chart to read the scores after any round. The round by round table above it has the same data.

- **Next round →** starts a new round. With the turn tracker on it is hidden, because passing the last seat's turn already moves the round on.
- **Undo** reverts the most recent entry, and **Redo** puts it back.
- **Tap an entry to correct it.** Type its new change (`+5`, `−3`, or an equation) and **Apply**: the counter moves by the difference, and later entries on that counter move with it, so the log still adds up. **Delete entry** (tap twice) takes the change out altogether. Correcting commander damage corrects the life it cost too. Darts entries come from the darts thrown, so in darts use Undo instead.

## Saved matches and game history

<img src="images/dialog-library.png" width="320" alt="Saved matches">

Every match is saved automatically and kept until you delete it. Each match has its own players, counters and log. In **Saved matches** (from Home or the menu):

- Matches are **grouped by game** and sorted with the most recently played first.
- **Tap a match** to bring it back to the table exactly as you left it.
- The 🗑 button deletes a match. You have to tap it a second time to confirm.
- **⋯** next to a game's name offers **Delete all … matches**: every match filed under that game, for good. If the match on the table is one of them, your most recent remaining match comes back to the table, or a new match starts. Presets with that game name are kept.
- **This match belongs to** files the current match under a game. You can type a name or tap a game you've played before.

### Backup, import and CSV

Nothing is uploaded, and uninstalling the Android app deletes its data, so keep a backup file:

- **Export all** saves one `.json` file with every match, preset and saved player, wherever you choose.
- **Import** adds a backup's contents. Ones with the same id are replaced, and the match on the table is never overwritten. Backups work across Android, Windows and Linux.
- **This match as CSV** saves the current match for a spreadsheet: every change, then the final standings.

## Sharing a result

When a match is decided, the result bar has a **share** button; **Menu → Share standings** works at any time. The dialog shows a card with the game, the date, every seat in order (winners first, seats that are out last), the round and the match time.

- **Android:** *Share image* and *Share text* open the share sheet, so you pick the app (a chat, email, …). Nothing leaves the phone otherwise.
- **Desktop:** *Save image* saves the card as a PNG file; *Copy text* puts the result on the clipboard, ready to paste.

## Party tables

<p>
  <img src="images/dialog-invite.png" width="280" alt="Invite players: the QR code, who is in and the lock">
  <img src="images/guest-seat.png" width="240" alt="A guest's phone: their seat with − and +, Poison and End turn, the whole table below">
</p>

Other people at the table can follow the match on their own phone, or keep their own seat's score, without installing anything.

1. Open **Menu → Invite players**. It shows a QR code.
2. Guests scan it with the phone camera, and the table opens in their browser.
3. Each guest picks a seat, or **Just watch**. A name typed on the guest's phone becomes their seat's name.

A guest on a seat gets a big card with − and +, their counters, and **End turn** while it's their turn. Tapping the score lets them type a value. The whole table updates live below it. Watchers see the table only.

The host stays in charge:

- Undo, the match log, saving and stats stay on the host. A guest's change is logged like a tap on the host's screen.
- One guest per seat, and a guest can't change anyone else's seat.
- **Lock the table** stops new guests from joining; guests already in stay. The × next to a guest removes them.
- **Done** closes the screen and keeps hosting: the hub shows a QR icon with the number of guests, which reopens it. **Stop hosting** ends it and tells every guest.
- Darts, set sports, bowling and score sheets are scored on the host only; guests watch those.

### Wi-Fi or Bluetooth

<p>
  <img src="images/dialog-invite-bluetooth.png" width="280" alt="Invite players over Bluetooth, with the name guests pick">
  <img src="images/guest-pick.png" width="240" alt="A guest picks a seat or just watches">
</p>

Wi-Fi is the default. An Android host can switch to Bluetooth at the top of the Invite screen.

| | Wi-Fi | Bluetooth (Android host) |
| --- | --- | --- |
| Guests need | The same Wi-Fi as the host, or the host's hotspot | Chrome, Edge or Samsung Internet, on Android or a computer |
| iPhone | Yes | No: use Wi-Fi |
| Range | The whole network | About 10 metres |
| Internet | Not needed | Only for the guest's phone to open the page from the Chronoscore website; the scores then go over Bluetooth only |

With Bluetooth, guests tap **Connect** and pick the host's phone in the list; the Invite screen shows the name to look for. The first time, Android asks to allow **Nearby devices**. If a guest walks out of range, their page reconnects by itself and puts them back on the same seat.

### When a guest can't join

- **Hotel, office or school Wi-Fi** often keeps devices apart. Turn on the host's hotspot and have guests join it, or use Bluetooth.
- **No Wi-Fi at all:** the Invite screen offers Bluetooth.
- **On a computer,** Windows asks once whether Chronoscore may accept connections. Allow it.
- **"This code is no longer valid":** every hosting gets a new code. Scan the one on screen now.
- **"The table is locked"** or **"The table is full"** (24 guests).
- Keep Chronoscore open on the host. Android may pause it in the background, and guests wait until it's back.

### Privacy

Nothing goes through a server. While you host, the table (seat names, scores, counters and whose turn it is) goes only to the guests' phones on your network or in Bluetooth range, and nothing listens when you don't host. The QR code holds a one-time key that lets guests join only this hosting. The connection isn't encrypted, so keep private things out of seat names.

## Players and stats

<img src="images/dialog-stats.png" width="320" alt="Players and stats">

**Menu → Players & stats** lists every player across saved matches: matches played, wins and win rate, average and best score, time on turns. Filter by game with the chips.

- Wins count only matches with a result (a win rule, or everyone else marked out).
- **Head to head:** tap two players. A card shows how many of the matches they both played each one won (a tie, or neither winning, counts for nobody). Tap a player again to unpick them.
- **Records** (for the game picked, or all games): the highest score (the lowest in penalty games such as Hearts; only when every match counts the same way), the widest win over the runner-up, the longest win streak, and the longest match by time and by rounds.
- In **Edit seat → Saved player**, save a seat as a player or pick an existing one, so stats follow them even if the seat is renamed. Other seats are counted by name and tagged **Unsaved**.

## Menu

<p>
  <img src="images/dialog-menu.png" width="280" alt="Menu">
  <img src="images/dialog-appearance.png" width="280" alt="Appearance">
</p>

The menu fits on one phone screen:

- **This match:**
  - **This match's game:** names the game on the table (for example Catan). It's saved right away, shown on the hub and in the match log, and used to group the match in Saved matches. A note confirms where the match is filed. Games you played before show as suggestions while you type.
  - **Match options** (with how many are on) and **Counters on every seat**.
  - **Share standings**: the ranking so far, as a picture or as text (see [Sharing a result](#sharing-a-result)).
  - **Invite players**: a QR code that opens the table on other phones (see [Party tables](#party-tables)).
  - **Add seat** shows how many seats the table has out of 8, for example *Add seat · 4 of 8*. After a tap, a note names the new seat. Close the menu to see it on the board. At 8 seats the button reads *Table full*.
- **New game**, **Saved matches**, **Players & stats** and **Appearance**.
- **Reset scores**, set apart at the bottom. Tap it twice to confirm.

**Edit all seats** is on the hub (▦), next to the table.

### Appearance

- **Seat style:** *Neutral* (dark cards with a color bar) or *Colored* (each card filled with the seat's color).
- **Theme:** System, Dark or Light.
- **Vibrate on taps** (on by default): a short tick for each score change, dart, turn change, Undo and Redo, so you can count without looking. It follows the phone's own touch vibration setting; computers have none.
- **Keep the screen on** (on by default): the screen stays awake while a match is being played. In the menus, Saved matches, New game and once a match is decided, it sleeps as usual. On Windows and Linux the desktop app asks the system to keep the display awake in the same way.

## New game

<p>
  <img src="images/dialog-new-game.png" width="280" alt="New game, step 1: game">
  <img src="images/dialog-new-game-players.png" width="280" alt="New game, step 2: players">
</p>

Open it from **Home → Custom game…**, **Menu → New game**, or **New game** in the result bar. It has two steps; switch between them at the top:

1. **Game:** a [preset](#presets), or your own setup: an optional game name, the **starting score** (20, 30, 40 or *Custom*), and **Options** for the new match.
2. **Players:** the number of players, or of teams (*One per seat*, *Teams of 2*, *Teams of 3*), and a row per seat with its **name** and **colour** (tap the dot for the next colour). The rows start from the players at the table.

**Start new game** stays at the bottom of both steps and starts in one tap. **Save as new preset** (or **Update "…"** for one of your presets) under it keeps the setup for next time; see [Presets](#presets).

Starting a new game clears the table but never deletes a match. The one you leave stays in Saved matches, so you can continue it.

## Editing a seat

<img src="images/dialog-editor.png" width="320" alt="Edit seat">

Tap a seat's name or **✎** to edit it. The actions are in two groups:

- **Seat:** set its score, flip it 180° or turn it in 30° steps.
- **In this match** (depending on the match options): **Give turn**, the result picker **Auto / Winner / Out** (Auto follows the rules; Out concedes), **Clock −1 min / +1 min** (timer mode), **Monarch** and **Initiative**.

Below them: rename the seat, link it to a **Saved player** or make it a team, change its color and **pattern** (*None, Stripes, Dots, Grid, Waves*, drawn faintly over the seat so seats tell apart by more than colour), manage its counters (the eye hides one from the table), or remove the seat (tap twice to confirm). With **Pass the deal** on, **Deal this round** makes this seat the dealer.

**Tap step** sets how much one tap adds or takes away, for the score and for each counter: every value from 1 to 10, then 15, 20, 25, 50, 100 and up to 1000. **Use these steps on every seat** copies them to the whole table. Steps carry over into a rematch or another match of the same game. Round sheet and darts matches enter scores another way, so they don't show it.

## Desktop

<img src="images/desktop-neutral.png" width="720" alt="Desktop, Neutral style">

The desktop app works the same way. Click the halves to count, and click and hold to repeat. On wide windows the seat headers show the keypad and rotate buttons directly, the − half of each seat is faintly tinted, and **+ COUNTER** shows while the pointer is over a seat. Closing the window saves the match and pauses its clock.

## Screen readers

With TalkBack on, each seat reads as one line: its name, score, whose turn it is, the dealer, winner or out, and its counters ("Mara, 40, their turn. Poison 2"). Swipe up then down (or open TalkBack's actions menu) on a seat for **Add**, **Subtract**, **Enter a value** and **Edit**, so you don't have to find the halves. The halves are buttons too ("Add 1 to Mara"), as are each counter's − and +.

Darts keys say their ring ("Treble 20"), and the Single / Double / Treble choice reads as selected. Dialog titles and section labels are headings, so you can jump between them, and every switch reads with its title and its state.

## Your data

Data stays only on your device:

| Platform | Where it's stored |
| --- | --- |
| Android | Private app storage. It's excluded from cloud backup and device transfer. |
| Windows | `%APPDATA%\Chronoscore\chronoscore.db` |
| Linux | `~/.local/share/chronoscore/chronoscore.db` |

Uninstalling the Android app deletes its data, so export a backup first. On desktop, delete the file to start fresh.

Guests at a [party table](#party-tables) get the table while you host and nothing else; their browser keeps only the name they typed.
