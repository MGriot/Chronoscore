package io.chronoscore.model

import kotlinx.serialization.Serializable

/** What a score mutation applies to: the seat's primary score, a sub-counter, or commander damage. */
sealed interface CounterTarget {
    data object Primary : CounterTarget
    data class Sub(val subCounterId: String) : CounterTarget

    /** Commander damage this seat has taken from [fromPlayerId]'s commander (MTG extras). */
    data class Commander(val fromPlayerId: String) : CounterTarget

    companion object {
        /** History entries store commander damage in the sub-counter column with this prefix. */
        const val COMMANDER_PREFIX = "cmd:"

        fun decode(subCounterId: String?): CounterTarget = when {
            subCounterId == null -> Primary
            subCounterId.startsWith(COMMANDER_PREFIX) -> Commander(subCounterId.removePrefix(COMMANDER_PREFIX))
            else -> Sub(subCounterId)
        }
    }
}

/** The sub-counter column value a history entry stores for [this] target. */
val CounterTarget.storedId: String?
    get() = when (this) {
        CounterTarget.Primary -> null
        is CounterTarget.Sub -> subCounterId
        is CounterTarget.Commander -> CounterTarget.COMMANDER_PREFIX + fromPlayerId
    }

@Serializable
data class SubCounter(
    val id: String,
    val name: String, // e.g., "Infect", "Tax", "VP"
    val value: Int = 0,
    /** How much one tap adds or takes away (holding repeats it). */
    val step: Int = 1,
    /** Kept and counted, but not shown on the table (still in the seat editor). */
    val hidden: Boolean = false,
)

/** A faint pattern over a seat's fill, so seats tell apart by more than colour. */
@Serializable
enum class SeatPattern { NONE, STRIPES, DOTS, GRID, WAVES }

/** A hand-set or rule-given result for a seat or a team member. */
@Serializable
enum class Mark { NONE, WINNER, LOSER }

/** How a [ResultRule] compares a seat's score with its value. */
@Serializable
enum class Compare(val symbol: String) {
    EQ("="), LE("≤"), GE("≥"), LT("<"), GT(">");

    fun test(score: Int, value: Int): Boolean = when (this) {
        EQ -> score == value
        LE -> score <= value
        GE -> score >= value
        LT -> score < value
        GT -> score > value
    }
}

/** "If a seat's score is [compare] [value], it is a [mark]." The first matching rule wins. */
@Serializable
data class ResultRule(
    val compare: Compare = Compare.EQ,
    val value: Int = 0,
    val mark: Mark = Mark.LOSER,
)

/** One person playing in a team seat; [profileId] links them to a saved player for stats. */
@Serializable
data class TeamMember(
    val name: String,
    val profileId: String? = null,
    /** Hand-set result for this person alone; NONE follows the seat. */
    val mark: Mark = Mark.NONE,
)

@Serializable
data class Player(
    val id: String,
    val name: String,
    val colorHex: String,
    val primaryScore: Int = 20,
    /**
     * Degrees (0–330, in steps of [Limits.ROTATION_STEP]) the seat is turned from its default
     * orientation. Seats in the top half of the grid already face the far side of the table;
     * 180 turns them back.
     */
    val rotation: Int = 0,
    val seatIndex: Int = 0,
    val subCounters: List<SubCounter> = emptyList(),
    /** Time this seat has spent as the active seat, excluding the turn in progress. */
    val timeMillis: Long = 0,
    /** Marked out by hand (conceded); rule-based eliminations are derived, see [outcome]. */
    val conceded: Boolean = false,
    /** Saved player profile this seat belongs to, for stats across matches. */
    val profileId: String? = null,
    /** Commander damage taken, keyed by the dealing seat's player id (MTG extras). */
    val commanderDamage: Map<String, Int> = emptyMap(),
    /**
     * Timer mode: time left in this seat's bank, excluding the turn in progress (see
     * [GameSession.liveClockMillis]); negative in overtime, null when timer mode is off.
     */
    val clockMillis: Long? = null,
    /** Team seat: the people sharing this seat's score; empty for a single player. */
    val members: List<TeamMember> = emptyList(),
    /** Hand-set result for the whole seat; NONE falls back to the match's result rules. */
    val mark: Mark = Mark.NONE,
    /** How much one tap on the score adds or takes away (holding repeats it). */
    val scoreStep: Int = 1,
    val pattern: SeatPattern = SeatPattern.NONE,
) {
    val isTeam: Boolean get() = members.isNotEmpty()

    /** The counters the table shows; hidden ones are only in the seat editor. */
    val shownCounters: List<SubCounter> get() = subCounters.filterNot { it.hidden }

    /** How much one tap on [target] adds or takes away. */
    fun stepOf(target: CounterTarget): Int = when (target) {
        CounterTarget.Primary -> scoreStep
        is CounterTarget.Sub -> subCounters.firstOrNull { it.id == target.subCounterId }?.step ?: 1
        is CounterTarget.Commander -> 1
    }

    fun valueOf(target: CounterTarget): Int? = when (target) {
        CounterTarget.Primary -> primaryScore
        is CounterTarget.Sub -> subCounters.firstOrNull { it.id == target.subCounterId }?.value
        is CounterTarget.Commander -> commanderDamage[target.fromPlayerId] ?: 0
    }
}

@Serializable
data class ScoreHistoryEntry(
    val id: String,
    val timestamp: Long,
    val round: Int,
    val playerId: String,
    /** Null when the entry targets the primary score; see [CounterTarget.storedId]. */
    val subCounterId: String?,
    val delta: Int,
    val resultingValue: Int,
    /** Entries created together (e.g. "Edit all seats") share an id and undo as one step. */
    val batchId: String? = null,
) {
    val target: CounterTarget
        get() = CounterTarget.decode(subCounterId)
}

@Serializable
enum class WinMode {
    /** No automatic result; seats can still concede. */
    NONE,

    /** The match ends when a seat reaches [WinRule.target]; best score wins. */
    TARGET_SCORE,

    /** A seat at or below [WinRule.target] is out; the last seat standing wins. */
    ELIMINATION,

    /** A seat at or above [WinRule.target] is out (e.g. Scala 40 penalties); the last seat standing wins. */
    ELIMINATION_ABOVE,
}

@Serializable
data class WinRule(
    val mode: WinMode = WinMode.NONE,
    /** Target score for TARGET_SCORE, elimination threshold for ELIMINATION. */
    val target: Int = 0,
    /** TARGET_SCORE or [roundLimit]: the lowest score wins (e.g. Hearts) instead of the highest. */
    val lowestWins: Boolean = false,
    /**
     * The match ends once this many rounds are played (the round counter moves past it) and the
     * best score wins; with a target too, whichever comes first ends it. Null for no limit.
     */
    val roundLimit: Int? = null,
) {
    /** The best score is the lowest: penalty games, or "lowest wins" where a score decides. */
    val lowerIsBetter: Boolean
        get() = mode == WinMode.ELIMINATION_ABOVE ||
            (lowestWins && (mode == WinMode.TARGET_SCORE || (mode == WinMode.NONE && roundLimit != null)))
}

@Serializable
enum class TimeBonus {
    NONE,

    /** Fischer: the seat gains [TimeControl.bonusSeconds] after each of its turns. */
    INCREMENT,

    /** Simple delay: the first [TimeControl.bonusSeconds] of each turn don't touch the bank. */
    DELAY,
}

/** Timer mode: every seat counts down its own bank, like a chess clock for 1–8 seats. */
@Serializable
data class TimeControl(
    val bankSeconds: Int = 600,
    val bonus: TimeBonus = TimeBonus.NONE,
    val bonusSeconds: Int = 0,
    /** A seat whose bank runs out is out; otherwise its clock just runs into overtime. */
    val outOnTimeout: Boolean = true,
) {
    val bankMillis: Long get() = bankSeconds * 1000L
    val delayMillis: Long get() = if (bonus == TimeBonus.DELAY) bonusSeconds * 1000L else 0
    val incrementMillis: Long get() = if (bonus == TimeBonus.INCREMENT) bonusSeconds * 1000L else 0
}

@Serializable
enum class DartsGame {
    /** Count down from [DartsRules.start] to exactly 0. */
    X01,

    /** Close 15–20 and the bull with three marks each; score on numbers the others still have open. */
    CRICKET,

    /** Hit 1 to 20 in order, then the bull; the first to hit the bull wins. */
    AROUND_THE_CLOCK,

    /** Visit n aims at number n; single, double and treble of it in one visit wins outright. */
    SHANGHAI,
}

@Serializable
data class DartsRules(
    val game: DartsGame = DartsGame.X01,
    /** X01: starting score (301, 501, 701). */
    val start: Int = 501,
    /** X01: the last dart must be a double (the bull's eye counts). */
    val doubleOut: Boolean = true,
    /** X01: scoring starts with a double. */
    val doubleIn: Boolean = false,
    /** Shanghai: visits per player (7 or 20). */
    val rounds: Int = 7,
    /** X01 and Cricket: legs needed to win the match, or a set when [sets] is more than 1. */
    val legs: Int = 1,
    /** X01 and Cricket: sets needed to win the match. */
    val sets: Int = 1,
) {
    /** Legs and sets apply to X01 and Cricket; the other games are one leg. */
    val playsLegs: Boolean get() = game == DartsGame.X01 || game == DartsGame.CRICKET

    /** Every seat's score at the start of the game. */
    val startScore: Int get() = if (game == DartsGame.X01) start else 0
}

/**
 * One dart thrown in darts mode. [segment] is 1–20, 25 for the bull, or 0 for a miss;
 * [multiplier] is 1–3 (the bull only 1 or 2). [visit] numbers the visits of the match.
 */
@Serializable
data class Dart(
    val id: String,
    val playerId: String,
    val visit: Int,
    val round: Int,
    val segment: Int,
    val multiplier: Int = 1,
    /** The leg of the match this dart belongs to, counted across sets from 1. */
    val leg: Int = 1,
) {
    val points: Int get() = segment * multiplier
    val isDouble: Boolean get() = multiplier == 2 && segment > 0
}

/** Sports scored point by point, in sets, between two sides. */
@Serializable
enum class RallySport {
    /** Games of 15-30-40, sets of six games with a tie-break at 6-6. */
    TENNIS,

    /** Scored like tennis; the golden point is common. */
    PADEL,

    /** Games to 11, two serves each, one each from 10-10. */
    TABLE_TENNIS,

    /** Games to 21 (capped at 30); the side that wins a rally serves. */
    BADMINTON,

    /** Sets to 25, the deciding set to 15; the side that wins a rally serves. */
    VOLLEYBALL,

    /** Sets to 21, the deciding set to 15. */
    BEACH_VOLLEYBALL;

    /** Tennis and padel count games of 15-30-40 inside each set; the others count points. */
    val countsGames: Boolean get() = this == TENNIS || this == PADEL
}

/** Set sports: who serves first and how long the match is. Scores come from the points played. */
@Serializable
data class RallyRules(
    val sport: RallySport = RallySport.TENNIS,
    /** Sets (games in table tennis and badminton) needed to win: 2 is best of 3, 3 best of 5. */
    val setsToWin: Int = 2,
    /** Tennis and padel: at 40-40 the next point wins the game, with no advantage. */
    val goldenPoint: Boolean = false,
    /** Tennis and padel: the deciding set is one tie-break to 10. */
    val superTieBreak: Boolean = false,
    /** The side that serves first, in seat order (0 or 1). */
    val firstServer: Int = 0,
)

/** Ten-pin bowling: every roll is entered as the pins it knocked down. */
@Serializable
data class BowlingRules(
    /** Frames in a game; the last frame has the bonus balls. */
    val frames: Int = 10,
)

/** One row of a score sheet: a category each seat scores once (Yahtzee's Full house, 7 Wonders' Science). */
@Serializable
data class SheetCategory(
    val id: String,
    val name: String,
    /** Values to pick from (Full house: 0 or 25); empty to type any value. */
    val choices: List<Int> = emptyList(),
    /** Counts toward the sheet's bonus (Yahtzee's upper section). */
    val upper: Boolean = false,
)

/**
 * A score sheet: every seat scores each category once, and the total is their sum, plus a
 * [bonus] when the [SheetCategory.upper] categories reach [bonusAt].
 */
@Serializable
data class ScoreSheet(
    val name: String = "Score sheet",
    val categories: List<SheetCategory> = emptyList(),
    val bonusAt: Int? = null,
    val bonus: Int = 0,
    val bonusName: String = "Bonus",
    val lowestWins: Boolean = false,
)

/**
 * One play in a ruleset mode, in order: in a set sport the side that won the point, in bowling
 * the bowler and the pins knocked down ([value]), on a score sheet the seat's score for the
 * category [key] (or, [cleared], that category emptied again).
 */
@Serializable
data class Play(
    val id: String,
    val playerId: String,
    val value: Int = 1,
    val key: String? = null,
    val cleared: Boolean = false,
)

/** Round sheet: a calculator that works out a hand's points from what happened in it. */
@Serializable
enum class HandCalc {
    /** Cards, denari, settebello, primiera (one point each) plus one per scopa. */
    SCOPA,

    /** Burrachi, closing, the pozzetto, and the cards on the table minus those in hand. */
    BURRACO,

    /** 120 card points; whoever takes 61 wins the hand. */
    BRISCOLA,

    /** The side closest to the jack scores its bocce closer than the other side's best. */
    BOCCE,

    /** Penalty points left in hand; 100 for not having opened. */
    SCALA40,
}

/** Optional features for one match. With every option off the table behaves like 1.0. */
@Serializable
data class MatchOptions(
    /** One seat is active; Previous / Next pass the turn and advance rounds. */
    val turnTracking: Boolean = false,
    /** Total match time, with pause and resume. */
    val matchClock: Boolean = false,
    /** Time each seat has spent on its turns (needs [turnTracking]). */
    val seatTimers: Boolean = false,
    /** Per-turn countdown in seconds (needs [turnTracking]); null for none. */
    val turnLimitSeconds: Int? = null,
    val winRule: WinRule = WinRule(),
    /** Scorepad layout: points entered per round, totals summed. */
    val sheetMode: Boolean = false,
    /** Commander damage, Monarch, Initiative and Day/Night. */
    val mtgExtras: Boolean = false,
    /** Timer mode (needs [turnTracking]); null for none. */
    val timeControl: TimeControl? = null,
    /** Darts mode: scores come from the darts thrown, entered one at a time; null for none. */
    val darts: DartsRules? = null,
    /** Set sports (tennis, padel, table tennis, badminton, volleyball): points decide games and sets. */
    val rally: RallyRules? = null,
    /** Ten-pin bowling: rolls entered one at a time, frames scored with strikes and spares. */
    val bowling: BowlingRules? = null,
    /** Score sheet by category (Yahtzee, 7 Wonders, or one of your own). */
    val scoreSheet: ScoreSheet? = null,
    /** Round sheet: works out each hand's points (needs [sheetMode]); null to type them in. */
    val handCalculator: HandCalc? = null,
    /** Score-based winner/loser rules, e.g. "= 0 → Loser". Hand-set marks override them. */
    val resultRules: List<ResultRule> = emptyList(),
    /**
     * The deal passes one seat on each round (see [GameSession.dealerId]); with turns tracked,
     * each round starts with the seat after the dealer.
     */
    val rotateDealer: Boolean = false,
) {
    val usesClock: Boolean
        get() = matchClock || (turnTracking && (seatTimers || turnLimitSeconds != null || timeControl != null))
}

/**
 * Match and turn time. Accumulated values exclude the running segment, which started at
 * [runningSince] (wall clock); null while paused. See [liveMatchMillis] and [liveTurnMillis].
 */
@Serializable
data class Timing(
    val matchMillis: Long = 0,
    val turnMillis: Long = 0,
    val runningSince: Long? = null,
) {
    val isRunning: Boolean get() = runningSince != null
    private fun running(now: Long) = runningSince?.let { (now - it).coerceAtLeast(0) } ?: 0
    fun liveMatchMillis(now: Long): Long = matchMillis + running(now)
    fun liveTurnMillis(now: Long): Long = turnMillis + running(now)

    /** Folds the running segment into the accumulators; keeps running from [now] if it was. */
    fun settled(now: Long): Timing =
        if (runningSince == null) this
        else Timing(liveMatchMillis(now), liveTurnMillis(now), now)

    /** Folds the running segment in and stops the clock. */
    fun paused(now: Long): Timing = settled(now).copy(runningSince = null)
}

/** A turn clock reading: [millis] to show, and whether it is past its limit (shown in red). */
data class TurnClock(val millis: Long, val overtime: Boolean)

@Serializable
enum class DayNight { DAY, NIGHT }

@Serializable
data class GameSession(
    val id: String,
    val players: List<Player>,
    val historyLog: List<ScoreHistoryEntry> = emptyList(),
    val round: Int = 1,
    val startingScore: Int = 20,
    val timestamp: Long = 0L,
    /** Optional game this match belongs to (e.g. "Catan"); groups matches in the library. */
    val gameName: String? = null,
    val options: MatchOptions = MatchOptions(),
    /** The seat whose turn it is; null unless [MatchOptions.turnTracking] is on. */
    val activePlayerId: String? = null,
    val timing: Timing = Timing(),
    val monarchId: String? = null,
    val initiativeId: String? = null,
    val dayNight: DayNight? = null,
    /** Darts mode: every dart thrown, in order; seat scores are derived from these. */
    val darts: List<Dart> = emptyList(),
    /** Score changes taken back by Undo, oldest first; Redo puts back the last. A new change clears them. */
    val redo: List<ScoreHistoryEntry> = emptyList(),
    /** Darts mode: darts taken back by Undo, oldest first; Redo throws the last again. */
    val redoDarts: List<Dart> = emptyList(),
    /** Set sports and bowling: every point or roll, in order; seat scores are derived from these. */
    val plays: List<Play> = emptyList(),
    /** Set sports and bowling: plays taken back by Undo, oldest first. */
    val redoPlays: List<Play> = emptyList(),
    /** Dealer rotation: shifts which seat opens round 1 (see [firstSeatIndex]). */
    val dealerOffset: Int = 0,
    /** The first match of the run of rematches this one belongs to; null when it isn't a rematch. */
    val seriesId: String? = null,
) {
    /** Shared by a match and all its rematches (see [io.chronoscore.engine.seriesOf]). */
    val seriesKey: String get() = seriesId ?: id

    /** Display name: the game, or "Match" when none is set. */
    val title: String get() = gameName ?: "Match"

    /** Undo has something to take back: a logged change, or a dart (misses aren't logged). */
    val canUndo: Boolean get() = historyLog.isNotEmpty() || darts.isNotEmpty() || plays.isNotEmpty()

    /** Redo has an undone change, dart or play to put back. */
    val canRedo: Boolean get() = redo.isNotEmpty() || redoDarts.isNotEmpty() || redoPlays.isNotEmpty()

    /** Scores come from darts, points or rolls entered one at a time, not from taps on the seats. */
    val scoredByPlays: Boolean get() = options.darts != null || options.rally != null || options.bowling != null || options.scoreSheet != null

    /** The round limit has been played out, so the match is over. */
    val roundLimitReached: Boolean
        get() = !scoredByPlays && options.winRule.roundLimit?.let { round > it } == true

    fun player(id: String): Player? = players.firstOrNull { it.id == id }

    /**
     * Index, in seat order, of the seat that opens [round]: the first seat, or with dealer
     * rotation the seat after that round's dealer, one seat further each round.
     */
    fun firstSeatIndex(round: Int = this.round): Int = when {
        players.isEmpty() -> 0
        // Darts: the seat that opened the leg (the opener moves one seat each leg).
        options.darts != null -> dealerOffset.mod(players.size)
        !options.rotateDealer -> 0
        else -> (dealerOffset + round - 1).mod(players.size)
    }

    /** Dealer rotation: the seat dealing this round (the one before the round's first seat); null when off. */
    val dealerId: String?
        get() = if (!options.rotateDealer || players.isEmpty()) null
        else players.sortedBy { it.seatIndex }[(firstSeatIndex() - 1).mod(players.size)].id

    /** Timer mode: [player]'s bank right now, counting the turn in progress; null when off. */
    fun liveClockMillis(player: Player, now: Long): Long? {
        val bank = player.clockMillis ?: return null
        val control = options.timeControl ?: return bank
        if (player.id != activePlayerId) return bank
        return bank - (timing.liveTurnMillis(now) - control.delayMillis).coerceAtLeast(0)
    }

    /**
     * What [player]'s turn clock reads: the bank in timer mode, otherwise (on its turn only)
     * the countdown to the turn limit, or the time on this turn. Null for an idle seat
     * outside timer mode.
     */
    fun turnClock(player: Player, now: Long): TurnClock? {
        liveClockMillis(player, now)?.let { return TurnClock(it, overtime = it < 0) }
        if (!options.turnTracking || player.id != activePlayerId) return null
        val turn = timing.liveTurnMillis(now)
        val limit = options.turnLimitSeconds?.let { it * 1000L } ?: return TurnClock(turn, overtime = false)
        return TurnClock(limit - turn, overtime = turn > limit)
    }
}

/** A reusable match setup: seats, starting score, counters and options. */
@Serializable
data class GamePreset(
    val id: String,
    val name: String,
    val gameName: String? = null,
    val playerCount: Int = 4,
    val startingScore: Int = 20,
    val counters: List<String> = emptyList(),
    val options: MatchOptions = MatchOptions(),
    /** Players per seat for team games (e.g. 2 for Scopone); null for one player per seat. */
    val teamSize: Int? = null,
)

/** A saved player, reused across matches so stats can follow them. */
@Serializable
data class Profile(
    val id: String,
    val name: String,
    val colorHex: String,
)

object Limits {
    const val MIN_PLAYERS = 1
    const val MAX_PLAYERS = 8
    const val MAX_SUB_COUNTERS = 4
    const val MAX_TEAM_MEMBERS = 4
    const val MAX_RESULT_RULES = 5
    const val MAX_VALUE = 99_999
    const val MIN_VALUE = -99_999
    const val MAX_NAME_LENGTH = 20
    const val MAX_GAME_NAME_LENGTH = 32
    const val MAX_TURN_LIMIT_SECONDS = 99 * 60
    const val MIN_BANK_SECONDS = 10
    const val MAX_BANK_SECONDS = 10 * 3600
    const val MAX_BONUS_SECONDS = 600
    const val MAX_STEP = 1_000
    const val MAX_ROUND_LIMIT = 999
    const val MAX_LEGS = 11
    const val MAX_SETS = 7
    const val MAX_SHEET_CATEGORIES = 30

    /** Seats turn in steps of this many degrees. */
    const val ROTATION_STEP = 30

    /** MTG: commander damage from a single commander that knocks a player out. */
    const val COMMANDER_LETHAL = 21

    /** MTG: poison counters that knock a player out. */
    const val POISON_LETHAL = 10
}

/** Seat accent colors: the four spec accents first, then four more so 8 seats stay distinct. */
object Accents {
    const val ROSE = "#E11D48"
    const val BLUE = "#2563EB"
    const val GREEN = "#16A34A"
    const val AMBER = "#D97706"
    const val VIOLET = "#7C3AED"
    const val CYAN = "#0891B2"
    const val LIME = "#65A30D"
    const val SLATE = "#64748B"

    val all = listOf(BLUE, ROSE, GREEN, AMBER, VIOLET, CYAN, LIME, SLATE)
}

/** Lightweight row for the saved-matches library. */
data class SessionSummary(
    val id: String,
    val gameName: String?,
    val round: Int,
    val createdAt: Long,
    val updatedAt: Long,
    val playerNames: List<String>,
    val entryCount: Int,
)

/** Common sub-counter names offered when adding a counter. */
val SubCounterPresets = listOf("Poison", "Commander", "Casts", "Energy", "VP", "Fouls", "Tax")
