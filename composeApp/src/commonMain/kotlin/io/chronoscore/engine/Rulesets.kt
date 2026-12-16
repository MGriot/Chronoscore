package io.chronoscore.engine

import io.chronoscore.model.BowlingRules
import io.chronoscore.model.GameSession
import io.chronoscore.model.MatchOptions
import io.chronoscore.model.Play
import io.chronoscore.model.ScoreSheet
import io.chronoscore.model.RallyRules
import io.chronoscore.model.RallySport

/**
 * A game whose scores come from plays entered one at a time ([GameSession.plays]): the rules
 * replay them into every seat's score, the seat to play next and the result. New modes plug in
 * here without touching the engine.
 */
interface Ruleset {
    fun replay(session: GameSession): RulesetState

    /** Whether [play] is legal next (in bowling, no more pins than are standing). */
    fun accepts(session: GameSession, play: Play): Boolean
}

/** What a ruleset makes of the plays so far. */
data class RulesetState(
    /** The score shown on each seat (sets won, or pins). */
    val scores: Map<String, Int>,
    /** The seat that plays next (bowling); null where anyone can win the next point. */
    val activeId: String?,
    /** The round to show: the set in play, or the frame. */
    val round: Int,
    val winners: List<String>,
    val finished: Boolean,
)

/** The rules this match is scored by, if its scores come from plays. */
val MatchOptions.ruleset: Ruleset?
    get() = rally?.let(::RallyRuleset) ?: bowling?.let(::BowlingRuleset) ?: scoreSheet?.let(::SheetRuleset)

// Set sports

/** One finished set (or game, in table tennis and badminton): each side's games or points. */
data class SetScore(
    val first: Int,
    val second: Int,
    /** Tennis and padel: the tie-break points of the side that lost it, as in 7-6(5). */
    val tieBreakLoser: Int? = null,
    /** Tennis and padel: the deciding set was a match tie-break; [first] and [second] are its points. */
    val matchTieBreak: Boolean = false,
)

/**
 * A set sport replayed from its points. Sides are the first two seats in seat order; index 0
 * and 1 below. Tennis and padel count [points] inside [games] inside sets; the other sports
 * count [points] inside sets.
 */
data class RallyState(
    val sides: List<String>,
    val sets: List<SetScore>,
    val setsWon: List<Int>,
    /** Games in the set in play (tennis, padel). */
    val games: List<Int>,
    /** Points in the game, tie-break or set in play. */
    val points: List<Int>,
    /** The game in play is a tie-break (7 points), or the deciding super tie-break (10). */
    val tieBreak: Boolean,
    val superTieBreak: Boolean,
    /** Index of the side serving the next point; null once the match is won. */
    val server: Int?,
    /** Index of the side that won the match. */
    val winner: Int?,
) {
    /** The set in play, from 1. */
    val set: Int get() = sets.size + if (winner == null) 1 else 0

    val serverId: String? get() = server?.let { sides.getOrNull(it) }
    val winnerId: String? get() = winner?.let { sides.getOrNull(it) }
}

fun GameSession.rallyState(): RallyState? = options.rally?.let { rules -> replayRally(this, rules) }

class RallyRuleset(private val rules: RallyRules) : Ruleset {
    override fun replay(session: GameSession): RulesetState {
        val state = replayRally(session, rules)
        val winner = state.winnerId
        return RulesetState(
            scores = state.sides.withIndex().associate { (i, id) -> id to state.setsWon[i] },
            activeId = null,
            round = state.set.coerceAtLeast(1),
            winners = listOfNotNull(winner),
            finished = winner != null,
        )
    }

    override fun accepts(session: GameSession, play: Play): Boolean {
        val state = replayRally(session, rules)
        return state.winner == null && play.playerId in state.sides
    }
}

private fun replayRally(session: GameSession, rules: RallyRules): RallyState {
    val sides = session.players.sortedBy { it.seatIndex }.take(2).map { it.id }
    val first = rules.firstServer.coerceIn(0, 1)
    if (sides.size < 2) {
        return RallyState(sides, emptyList(), listOf(0, 0), listOf(0, 0), listOf(0, 0), false, false, null, null)
    }
    val sport = rules.sport
    val setsToWin = rules.setsToWin.coerceAtLeast(1)
    val sets = mutableListOf<SetScore>()
    val setsWon = intArrayOf(0, 0)
    val games = intArrayOf(0, 0)
    val points = intArrayOf(0, 0)
    var winner: Int? = null
    // Tennis and padel: games played in the match, a tie-break counting as one, for the serve.
    var gamesPlayed = 0
    // Rally scoring: the side that won the last point.
    var lastPoint: Int? = null

    fun deciding() = setsWon[0] == setsToWin - 1 && setsWon[1] == setsToWin - 1
    fun superTieBreak() = sport.countsGames && rules.superTieBreak && setsToWin > 1 && deciding()
    fun tieBreak() = superTieBreak() || (sport.countsGames && games[0] == 6 && games[1] == 6)

    fun winSet(s: Int, score: SetScore) {
        sets += score
        setsWon[s]++
        games.fill(0)
        points.fill(0)
        if (setsWon[s] >= setsToWin) winner = s
    }

    for (play in session.plays) {
        if (winner != null) break
        val s = sides.indexOf(play.playerId)
        if (s < 0) continue
        val o = 1 - s
        points[s]++
        lastPoint = s
        if (sport.countsGames) {
            val superTb = superTieBreak()
            val tb = tieBreak()
            val target = when {
                superTb -> 10
                tb -> 7
                else -> 4
            }
            val wonGame = when {
                tb -> points[s] >= target && points[s] - points[o] >= 2
                // Golden point: at 40-40 the next point takes the game.
                rules.goldenPoint -> points[s] >= 4
                else -> points[s] >= 4 && points[s] - points[o] >= 2
            }
            if (!wonGame) continue
            gamesPlayed++
            if (superTb) {
                winSet(s, SetScore(points[0], points[1], matchTieBreak = true))
                continue
            }
            val loserPoints = points[o]
            points.fill(0)
            games[s]++
            if (tb || (games[s] >= 6 && games[s] - games[o] >= 2)) {
                winSet(s, SetScore(games[0], games[1], loserPoints.takeIf { tb }))
            }
        } else {
            val target = when (sport) {
                RallySport.TABLE_TENNIS -> 11
                RallySport.BADMINTON -> 21
                RallySport.VOLLEYBALL -> if (deciding() && setsToWin > 1) 15 else 25
                RallySport.BEACH_VOLLEYBALL -> if (deciding() && setsToWin > 1) 15 else 21
                else -> 11
            }
            val cap = if (sport == RallySport.BADMINTON) 30 else null
            val wonSet = points[s] >= target && (points[s] - points[o] >= 2 || (cap != null && points[s] >= cap))
            if (wonSet) winSet(s, SetScore(points[0], points[1]))
        }
    }

    val other = 1 - first
    val server: Int? = if (winner != null) null else when (sport) {
        RallySport.TENNIS, RallySport.PADEL -> {
            // Serve alternates every game; in a tie-break the first point is served by the
            // side due, then two each. A tie-break counts as a game, so the next set opens
            // with the side that received first in it.
            val due = if (gamesPlayed % 2 == 0) first else other
            if (!tieBreak()) due
            else {
                val k = points[0] + points[1]
                if (((k + 1) / 2) % 2 == 0) due else 1 - due
            }
        }
        RallySport.TABLE_TENNIS -> {
            // Two serves each, one each from 10-10; the other side starts the next game.
            val starter = if (sets.size % 2 == 0) first else other
            val k = points[0] + points[1]
            val block = if (k < 20) k / 2 else 10 + (k - 20)
            if (block % 2 == 0) starter else 1 - starter
        }
        RallySport.BADMINTON ->
            // The side that won the last rally serves, into the next game too.
            lastPoint ?: first
        else -> {
            // Volleyball: the side that won the last rally serves; the first serve alternates by set.
            val inSet = points[0] + points[1] > 0
            if (inSet) lastPoint ?: first else if (sets.size % 2 == 0) first else other
        }
    }
    return RallyState(
        sides, sets.toList(), setsWon.toList(), games.toList(), points.toList(),
        tieBreak = winner == null && tieBreak(), superTieBreak = winner == null && superTieBreak(),
        server = server, winner = winner,
    )
}

/**
 * The point score as it is called: "15", "30", "40", "AD" in a tennis game; the plain count in a
 * tie-break and in the other sports. [side] is 0 or 1.
 */
fun RallyState.pointLabel(side: Int, rules: RallyRules): String {
    val mine = points[side]
    val theirs = points[1 - side]
    if (!rules.sport.countsGames || tieBreak) return "$mine"
    return when {
        mine >= 3 && theirs >= 3 -> when {
            mine > theirs -> "AD"
            mine < theirs -> "40"
            else -> "40"
        }
        else -> listOf("0", "15", "30", "40")[mine.coerceAtMost(3)]
    }
}

/** What the umpire would call at this moment; the UI words it in the app's language. */
enum class Callout { MATCH_TIE_BREAK, TIE_BREAK, GOLDEN_POINT, DEUCE, ADVANTAGE }

/** The call for the moment (deuce, golden point, tie-break…); null when there's nothing to call. */
fun RallyState.callout(rules: RallyRules): Callout? = when {
    winner != null -> null
    superTieBreak -> Callout.MATCH_TIE_BREAK
    tieBreak -> Callout.TIE_BREAK
    !rules.sport.countsGames -> null
    points[0] >= 3 && points[0] == points[1] -> if (rules.goldenPoint) Callout.GOLDEN_POINT else Callout.DEUCE
    points[0] >= 3 && points[1] >= 3 -> Callout.ADVANTAGE
    else -> null
}

// Bowling

/** One bowler's game: rolls grouped into frames, and each frame's running total once it is known. */
data class BowlingLine(
    val frames: List<List<Int>>,
    /** Running total after each frame; null while a strike or spare waits for its bonus. */
    val totals: List<Int?>,
    /** Frames finished. */
    val done: Int,
    /** Pins standing for the next roll (10 when a frame starts or the last frame resets). */
    val standing: Int,
) {
    val score: Int get() = totals.lastOrNull { it != null } ?: 0
}

data class BowlingState(
    val lines: Map<String, BowlingLine>,
    val activeId: String?,
    val frame: Int,
    val winners: List<String>,
    val finished: Boolean,
)

fun GameSession.bowlingState(): BowlingState? = options.bowling?.let { replayBowling(this, it) }

class BowlingRuleset(private val rules: BowlingRules) : Ruleset {
    override fun replay(session: GameSession): RulesetState {
        val state = replayBowling(session, rules)
        return RulesetState(
            scores = state.lines.mapValues { it.value.score },
            activeId = state.activeId,
            round = state.frame,
            winners = state.winners,
            finished = state.finished,
        )
    }

    override fun accepts(session: GameSession, play: Play): Boolean {
        val state = replayBowling(session, rules)
        val line = state.lines[play.playerId] ?: return false
        return !state.finished && play.playerId == state.activeId && play.value in 0..line.standing
    }
}

private const val PINS = 10

/** Splits [rolls] into frames: a strike ends frames 1 to n-1; the last frame gets bonus balls. */
internal fun bowlingLine(rolls: List<Int>, frameCount: Int): BowlingLine {
    val frames = mutableListOf<MutableList<Int>>()
    for (pins in rolls) {
        val current = frames.lastOrNull()
        if (current == null || frameComplete(current, frames.size == frameCount)) {
            if (frames.size == frameCount) break
            frames += mutableListOf(pins)
        } else {
            current += pins
        }
    }
    val done = frames.withIndex().count { (i, f) -> frameComplete(f, i == frameCount - 1) }
    // Running totals: a strike adds the next two rolls, a spare the next one.
    val flat = frames.flatten()
    val totals = mutableListOf<Int?>()
    var index = 0
    var total = 0
    var known = true
    frames.forEachIndexed { i, f ->
        val last = i == frameCount - 1
        val value: Int? = when {
            last -> if (frameComplete(f, true)) f.sum() else null
            f.size == 1 && f[0] == PINS -> flat.getOrNull(index + 1)?.let { a -> flat.getOrNull(index + 2)?.let { b -> PINS + a + b } }
            f.size == 2 && f.sum() == PINS -> flat.getOrNull(index + 2)?.let { PINS + it }
            f.size == 2 -> f.sum()
            else -> null
        }
        index += f.size
        if (value == null) known = false
        if (known && value != null) total += value
        totals += if (known) total else null
    }
    val current = frames.lastOrNull()
    val standing = when {
        current == null || frameComplete(current, frames.size == frameCount) -> PINS
        frames.size < frameCount -> PINS - current[0]
        else -> lastFrameStanding(current)
    }
    return BowlingLine(frames, totals, done, standing)
}

/** Whether a frame is over: frames before the last end on a strike or after two balls. */
private fun frameComplete(f: List<Int>, last: Boolean): Boolean = when {
    !last -> f.size == 2 || (f.size == 1 && f[0] == PINS)
    f.size < 2 -> false
    f.size == 2 -> f[0] + f[1] < PINS && f[0] < PINS
    else -> true
}

/** Pins standing in the last frame: the pins reset after a strike or a spare. */
private fun lastFrameStanding(f: List<Int>): Int = when (f.size) {
    1 -> if (f[0] == PINS) PINS else PINS - f[0]
    2 -> when {
        f[0] == PINS -> if (f[1] == PINS) PINS else PINS - f[1]
        f[0] + f[1] == PINS -> PINS
        else -> 0
    }
    else -> 0
}

private fun replayBowling(session: GameSession, rules: BowlingRules): BowlingState {
    val frameCount = rules.frames.coerceIn(1, 10)
    val seats = session.players.sortedBy { it.seatIndex }
    val rolls = seats.associate { p -> p.id to session.plays.filter { it.playerId == p.id }.map { it.value } }
    val lines = seats.associate { p -> p.id to bowlingLine(rolls.getValue(p.id), frameCount) }
    val finished = seats.isNotEmpty() && lines.values.all { it.done >= frameCount }
    // A bowler finishes the frame they started; then the first seat with the fewest frames bowls.
    val inProgress = seats.firstOrNull { p -> lines.getValue(p.id).let { it.frames.size > it.done } }
    val fewest = lines.values.minOfOrNull { it.done } ?: 0
    val active = if (finished) null else (inProgress ?: seats.firstOrNull { lines.getValue(it.id).done == fewest })?.id
    val best = lines.values.maxOfOrNull { it.score }
    return BowlingState(
        lines = lines,
        activeId = active,
        frame = (fewest + 1).coerceAtMost(frameCount),
        winners = if (finished) seats.filter { lines.getValue(it.id).score == best }.map { it.id } else emptyList(),
        finished = finished,
    )
}

/** How a frame's rolls are marked: X for a strike, / for a spare, - for no pins. */
fun bowlingMarks(frame: List<Int>): List<String> {
    val marks = mutableListOf<String>()
    var standing = PINS
    frame.forEachIndexed { i, pins ->
        val fresh = standing == PINS
        marks += when {
            pins == PINS && fresh -> "X"
            !fresh && pins == standing -> "/"
            pins == 0 -> "-"
            else -> "$pins"
        }
        // The pins reset once all are down (only the last frame bowls on after that).
        standing = if (pins == standing) PINS else standing - pins
    }
    return marks
}

// Score sheets

/** One seat's sheet: its score in each category filled so far, the bonus and the total. */
data class SheetLine(
    val values: Map<String, Int>,
    val upperSum: Int,
    val bonus: Int,
    val total: Int,
) {
    fun filled(categoryId: String) = categoryId in values
}

data class SheetState(
    val lines: Map<String, SheetLine>,
    val winners: List<String>,
    val finished: Boolean,
    /** The most categories every seat has filled, plus one. */
    val round: Int,
)

fun GameSession.sheetState(): SheetState? = options.scoreSheet?.let { replaySheet(this, it) }

class SheetRuleset(private val sheet: ScoreSheet) : Ruleset {
    override fun replay(session: GameSession): RulesetState {
        val state = replaySheet(session, sheet)
        return RulesetState(state.lines.mapValues { it.value.total }, null, state.round, state.winners, state.finished)
    }

    override fun accepts(session: GameSession, play: Play): Boolean {
        val category = sheet.categories.firstOrNull { it.id == play.key } ?: return false
        if (session.player(play.playerId) == null) return false
        val filled = replaySheet(session, sheet).lines[play.playerId]?.filled(category.id) == true
        return when {
            play.cleared -> filled
            category.choices.isNotEmpty() -> play.value in category.choices
            else -> play.value in SHEET_MIN..SHEET_MAX
        }
    }
}

private const val SHEET_MIN = -9_999
private const val SHEET_MAX = 99_999

private fun replaySheet(session: GameSession, sheet: ScoreSheet): SheetState {
    val ids = sheet.categories.map { it.id }.toSet()
    val upper = sheet.categories.filter { it.upper }.map { it.id }.toSet()
    val values = session.players.associate { it.id to mutableMapOf<String, Int>() }
    for (play in session.plays) {
        val key = play.key?.takeIf { it in ids } ?: continue
        val seat = values[play.playerId] ?: continue
        if (play.cleared) seat -= key else seat[key] = play.value
    }
    val lines = values.mapValues { (_, v) ->
        val upperSum = v.filterKeys { it in upper }.values.sum()
        val bonus = sheet.bonusAt?.takeIf { upperSum >= it }?.let { sheet.bonus } ?: 0
        SheetLine(v.toMap(), upperSum, bonus, v.values.sum() + bonus)
    }
    val finished = ids.isNotEmpty() && lines.isNotEmpty() && lines.values.all { it.values.size == ids.size }
    val best = if (sheet.lowestWins) lines.values.minOfOrNull { it.total } else lines.values.maxOfOrNull { it.total }
    return SheetState(
        lines = lines,
        winners = if (finished) lines.filterValues { it.total == best }.keys.toList() else emptyList(),
        finished = finished,
        round = ((lines.values.minOfOrNull { it.values.size } ?: 0) + 1).coerceAtMost(ids.size.coerceAtLeast(1)),
    )
}
