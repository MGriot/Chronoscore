package io.chronoscore.engine

import io.chronoscore.model.Dart
import io.chronoscore.model.DartsGame
import io.chronoscore.model.DartsRules
import io.chronoscore.model.GameSession

/** The bull's segment number; a single bull scores 25, the bull's eye (double) 50. */
const val BULL = 25

/** Darts per visit. */
const val DARTS_PER_VISIT = 3

/** Cricket numbers, in board order for display. */
val CricketTargets = listOf(20, 19, 18, 17, 16, 15, BULL)

/** Marks that close a cricket number. */
const val CRICKET_CLOSED = 3

/** One player's visit to the board: up to three darts. */
data class DartVisit(
    val number: Int,
    val playerId: String,
    val darts: List<Dart>,
    /** X01: the visit went bust, so the score went back to where it started. */
    val bust: Boolean,
    /** No more darts in this visit: three thrown, bust, or the leg was won. */
    val closed: Boolean,
    val leg: Int = 1,
    /** Points the visit scored: taken off in X01 (0 on a bust), added in the other games. */
    val scored: Int = 0,
    /** The visit won its leg. */
    val won: Boolean = false,
)

/** What a seat has reached in the current leg, derived from its darts. */
data class DartsSeat(
    /** X01 score left, cricket or Shanghai points, or Around the Clock numbers done. */
    val score: Int,
    /** X01 with double-in: whether scoring has started. */
    val opened: Boolean = true,
    /** Cricket: marks per number (may pass 3; only 3 count toward closing). */
    val marks: Map<Int, Int> = emptyMap(),
    /** Around the Clock: the number to hit next (1–20, then [BULL]); null once done. */
    val next: Int? = 1,
    /** Visits this seat has started in this leg. */
    val visits: Int = 0,
) {
    fun closed(number: Int) = (marks[number] ?: 0) >= CRICKET_CLOSED
}

data class DartsState(
    /** Every seat in the leg being played (a fresh leg once the last one was won). */
    val seats: Map<String, DartsSeat>,
    /** Every visit of the match, all legs. */
    val visits: List<DartVisit>,
    /** The match's winners: whoever took the sets (or legs) needed. */
    val winners: List<String>,
    val finished: Boolean,
    /** The leg being played, counted across sets from 1. */
    val leg: Int = 1,
    /** Legs won in the set being played. */
    val legsWon: Map<String, Int> = emptyMap(),
    val setsWon: Map<String, Int> = emptyMap(),
    /** X01 with double out: darts thrown at a one-dart finish, per seat (for checkout %). */
    val checkoutAttempts: Map<String, Int> = emptyMap(),
    /** Every seat's score as the last finished leg ended (before the next one started over). */
    val lastLegScores: Map<String, Int> = emptyMap(),
) {
    /** The visit still taking darts, if any. */
    val openVisit: DartVisit? get() = visits.lastOrNull()?.takeUnless { it.closed }

    /** The visits of the leg being played. */
    val legVisits: List<DartVisit> get() = visits.filter { it.leg == leg }
}

/**
 * Replays every dart of the match, leg by leg. Like [outcome] it is derived and never stored,
 * so Undo (which just drops the last dart) reverses busts, closed numbers and won legs.
 */
fun GameSession.dartsState(): DartsState {
    val rules = options.darts ?: DartsRules()
    val order = players.sortedBy { it.seatIndex }.map { it.id }
    // Seats marked out stop throwing, so they neither hold up nor take part in the result.
    val conceded = players.filter { it.conceded }.map { it.id }.toSet()
    val playing = order.filterNot { it in conceded }
    val fresh = { order.associateWith { initialSeat(rules) }.toMutableMap() }
    var seats = fresh()
    val visits = mutableListOf<DartVisit>()
    var winners = emptyList<String>()
    var leg = 1
    val legsWon = mutableMapOf<String, Int>()
    val setsWon = mutableMapOf<String, Int>()
    val attempts = mutableMapOf<String, Int>()
    var lastLegScores = emptyMap<String, Int>()
    val legs = if (rules.playsLegs) rules.legs.coerceAtLeast(1) else 1
    val sets = if (rules.playsLegs) rules.sets.coerceAtLeast(1) else 1

    darts.groupBy { it.visit }.toSortedMap().forEach { (number, thrown) ->
        if (winners.isNotEmpty()) return@forEach
        // Darts belong to the leg they were thrown in; any left from a leg that is no longer won are dropped.
        if (thrown.first().leg != leg) return@forEach
        val playerId = thrown.first().playerId
        val start = seats[playerId] ?: return@forEach
        var seat = start.copy(visits = start.visits + 1)
        var bust = false
        var won = false
        val taken = mutableListOf<Dart>()
        for (dart in thrown.take(DARTS_PER_VISIT)) {
            taken += dart
            when (rules.game) {
                DartsGame.X01 -> {
                    if (rules.doubleOut && seat.opened && isOneDartFinish(seat.score)) attempts[playerId] = (attempts[playerId] ?: 0) + 1
                    val result = x01(seat, dart, rules)
                    if (result == null) {
                        bust = true
                        seat = start.copy(visits = seat.visits)
                    } else {
                        seat = result
                        won = seat.score == 0
                    }
                }
                DartsGame.CRICKET -> {
                    seat = cricket(seat, dart, seats.filterKeys { it != playerId && it !in conceded }.values)
                    seats[playerId] = seat
                    val others = seats.filterKeys { it != playerId && it !in conceded }.values
                    won = CricketTargets.all(seat::closed) && others.all { seat.score >= it.score }
                }
                DartsGame.AROUND_THE_CLOCK -> {
                    seat = aroundTheClock(seat, dart)
                    won = seat.next == null
                }
                DartsGame.SHANGHAI -> {
                    val target = seat.visits
                    if (dart.segment == target) seat = seat.copy(score = seat.score + dart.points)
                    // Single, double and treble of the number in one visit wins outright.
                    won = target in 1..20 && taken.filter { it.segment == target }.map { it.multiplier }.toSet() == setOf(1, 2, 3)
                }
            }
            if (bust || won) break
        }
        seats[playerId] = seat
        val scored = if (rules.game == DartsGame.X01) start.score - seat.score else seat.score - start.score
        visits += DartVisit(number, playerId, taken, bust, closed = bust || won || taken.size >= DARTS_PER_VISIT, leg, scored, won)
        if (won) {
            // The leg goes to the thrower; enough legs win the set, enough sets the match.
            val inSet = (legsWon[playerId] ?: 0) + 1
            legsWon[playerId] = inSet
            if (inSet >= legs) {
                val setTotal = (setsWon[playerId] ?: 0) + 1
                setsWon[playerId] = setTotal
                if (setTotal >= sets) winners = listOf(playerId) else legsWon.clear()
            }
            if (winners.isEmpty()) {
                lastLegScores = seats.mapValues { it.value.score }
                leg++
                seats = fresh()
            }
        }
    }

    // Shanghai without a knockout: highest score after the last round, ties shared.
    if (winners.isEmpty() && rules.game == DartsGame.SHANGHAI && playing.isNotEmpty() &&
        playing.all { (seats.getValue(it).visits) >= rules.rounds } && visits.lastOrNull()?.closed != false
    ) {
        val best = playing.maxOf { seats.getValue(it).score }
        winners = playing.filter { seats.getValue(it).score == best }
        return DartsState(seats, visits, winners, finished = true, leg, legsWon, setsWon, attempts, lastLegScores)
    }
    return DartsState(seats, visits, winners, finished = winners.isNotEmpty(), leg, legsWon, setsWon, attempts, lastLegScores)
}

/** X01: a score one double (or the bull's eye) can finish. */
private fun isOneDartFinish(score: Int) = score == 50 || (score in 2..40 && score % 2 == 0)

/** One seat's darts over the match. */
data class DartsStats(
    val darts: Int,
    /** Points per three darts (X01), or per visit in the other games; null before the first dart. */
    val average: Double?,
    val bestVisit: Int,
    /** Visits of 100 or more, and of 180. */
    val tons: Int,
    val maxes: Int,
    /** X01 with double out: legs won over darts thrown at a finish; null before any such dart. */
    val checkoutRate: Double?,
    val legsWon: Int,
    /** Fewest darts in a won leg; null before one is won. */
    val bestLeg: Int?,
)

fun DartsState.statsFor(playerId: String, rules: DartsRules): DartsStats {
    val own = visits.filter { it.playerId == playerId }
    val darts = own.sumOf { it.darts.size }
    val points = own.sumOf { it.scored }
    val x01 = rules.game == DartsGame.X01
    val legWins = own.filter { it.won }
    val bestLeg = legWins.minOfOrNull { win -> own.filter { it.leg == win.leg }.sumOf { it.darts.size } }
    val attempts = checkoutAttempts[playerId] ?: 0
    return DartsStats(
        darts = darts,
        average = when {
            darts == 0 -> null
            x01 -> points * 3.0 / darts
            else -> points.toDouble() / own.size
        },
        bestVisit = own.maxOfOrNull { it.scored } ?: 0,
        tons = if (x01) own.count { it.scored >= 100 } else 0,
        maxes = if (x01) own.count { it.scored == 180 } else 0,
        checkoutRate = if (x01 && rules.doubleOut && attempts > 0) legWins.size.toDouble() / attempts else null,
        legsWon = legWins.size,
        bestLeg = bestLeg,
    )
}

private fun initialSeat(rules: DartsRules) = when (rules.game) {
    DartsGame.X01 -> DartsSeat(score = rules.start, opened = !rules.doubleIn)
    DartsGame.AROUND_THE_CLOCK -> DartsSeat(score = 0, next = 1)
    else -> DartsSeat(score = 0)
}

/** The seat after an X01 dart, or null for a bust. */
private fun x01(seat: DartsSeat, dart: Dart, rules: DartsRules): DartsSeat? {
    if (!seat.opened) {
        if (!dart.isDouble) return seat
        val left = seat.score - dart.points
        return if (left < 0 || (rules.doubleOut && left == 1)) null else seat.copy(score = left, opened = true)
    }
    val left = seat.score - dart.points
    return when {
        left < 0 -> null
        rules.doubleOut && left == 1 -> null
        left == 0 && rules.doubleOut && !dart.isDouble -> null
        else -> seat.copy(score = left)
    }
}

/** Marks past three score the number, while at least one other seat still has it open. */
private fun cricket(seat: DartsSeat, dart: Dart, others: Collection<DartsSeat>): DartsSeat {
    if (dart.segment !in CricketTargets) return seat
    val before = seat.marks[dart.segment] ?: 0
    val after = before + dart.multiplier
    val scoring = after.coerceAtLeast(CRICKET_CLOSED) - before.coerceAtLeast(CRICKET_CLOSED)
    val points = if (scoring > 0 && others.any { !it.closed(dart.segment) }) scoring * dart.segment else 0
    return seat.copy(marks = seat.marks + (dart.segment to after), score = seat.score + points)
}

/** Any hit on the current number counts once, whatever the ring. */
private fun aroundTheClock(seat: DartsSeat, dart: Dart): DartsSeat {
    val target = seat.next ?: return seat
    if (dart.segment != target) return seat
    val next = when (target) {
        20 -> BULL
        BULL -> null
        else -> target + 1
    }
    return seat.copy(next = next, score = seat.score + 1)
}

/** The number a seat aims at next, for the board's header ("T20", "Bull"…); null when not one number. */
fun DartsState.targetFor(playerId: String, rules: DartsRules): Int? {
    val seat = seats[playerId] ?: return null
    return when (rules.game) {
        DartsGame.AROUND_THE_CLOCK -> seat.next
        DartsGame.SHANGHAI -> {
            val open = openVisit?.takeIf { it.playerId == playerId }
            (if (open != null) seat.visits else seat.visits + 1).takeIf { it <= rules.rounds }
        }
        else -> null
    }
}

/** Short label for a dart: "T20", "D16", "Bull", "Miss". */
fun Dart.label(): String = when {
    segment == 0 -> "Miss"
    segment == BULL -> if (multiplier == 2) "Bull" else "25"
    else -> listOf("", "", "D", "T")[multiplier] + segment
}

/**
 * A way to finish [score] in at most [dartsLeft] darts (fewest darts first, big trebles
 * first), e.g. 170 → T20 T20 Bull; null when there is none. With [doubleOut] the last
 * dart must be a double.
 */
fun checkout(score: Int, dartsLeft: Int = DARTS_PER_VISIT, doubleOut: Boolean = true): List<String>? {
    if (score <= 0 || dartsLeft <= 0) return null
    val finishers = if (doubleOut) Doubles else Throws
    for (n in 1..dartsLeft) {
        search(score, n, finishers)?.let { return it.map(Dart::label) }
    }
    return null
}

private fun search(score: Int, darts: Int, finishers: List<Dart>): List<Dart>? {
    if (darts == 1) return finishers.firstOrNull { it.points == score }?.let(::listOf)
    for (first in Throws) {
        if (first.points >= score) continue
        search(score - first.points, darts - 1, finishers)?.let { return listOf(first) + it }
    }
    return null
}

private fun d(segment: Int, multiplier: Int) = Dart("", "", 0, 0, segment, multiplier)

/** Every scoring dart, in the order a checkout prefers them for setting up. */
private val Throws: List<Dart> =
    (20 downTo 1).map { d(it, 3) } + d(BULL, 2) + d(BULL, 1) + (20 downTo 1).map { d(it, 1) } + (20 downTo 1).map { d(it, 2) }

/** Finishing doubles, the classic ones first. */
private val Doubles: List<Dart> = (listOf(20, 16, 18, 12, 10, 8) + (19 downTo 1).filter { it !in listOf(16, 18, 12, 10, 8) })
    .map { d(it, 2) } + d(BULL, 2)
