package io.chronoscore.engine

import io.chronoscore.model.CounterTarget
import io.chronoscore.model.GameSession
import io.chronoscore.model.Profile

/** Two players' results in the matches they both played. */
data class HeadToHead(
    /** Matches both played that have a result. */
    val decided: Int,
    val firstWins: Int,
    val secondWins: Int,
    /** Both won (a tie) or neither did. */
    val level: Int,
)

/**
 * How [first] and [second] (stat keys, see [PlayerStats.key]) fared against each other, in
 * [game] or in every game. A match counts when both played in it and it has a result; seats
 * on the same team count too.
 */
fun headToHead(sessions: List<GameSession>, profiles: List<Profile>, first: String, second: String, game: String? = null): HeadToHead {
    val byId = profiles.associateBy { it.id }
    var decided = 0
    var a = 0
    var b = 0
    sessions.filter { game == null || it.gameName.equals(game, ignoreCase = true) }.forEach { s ->
        val people = s.people(byId)
        val one = people.firstOrNull { it.key == first } ?: return@forEach
        val two = people.firstOrNull { it.key == second } ?: return@forEach
        if (one.won == null || two.won == null) return@forEach
        decided++
        if (one.won && !two.won) a++
        if (two.won && !one.won) b++
    }
    return HeadToHead(decided, a, b, decided - a - b)
}

/** A best-ever figure: who set it, the value as shown, and when. */
/** The records kept; the UI names them and words [StatRecord.amount]. */
enum class RecordKind { LOWEST_SCORE, HIGHEST_SCORE, WIDEST_WIN, WIN_STREAK, LONGEST_MATCH, MOST_ROUNDS }

/**
 * One record: who holds it ([holder] is a player, or the game for match records) and the figure:
 * a score, a margin, a number of wins in a row, milliseconds or rounds, depending on [kind].
 */
data class StatRecord(val kind: RecordKind, val holder: String, val amount: Long, val colorHex: String, val timestamp: Long)

/**
 * Records across [sessions] (in [game], or every game): the best score where the matches
 * agree on what "best" means, the widest winning margin, the longest win streak, and the
 * longest match by time and by rounds.
 */
fun records(sessions: List<GameSession>, profiles: List<Profile>, game: String? = null): List<StatRecord> {
    val byId = profiles.associateBy { it.id }
    val scope = sessions.filter { game == null || it.gameName.equals(game, ignoreCase = true) }
    if (scope.isEmpty()) return emptyList()
    val out = mutableListOf<StatRecord>()

    // Best score only means something when every match counts the same way up or down.
    val lower = scope.map { it.options.winRule.lowerIsBetter }.distinct().singleOrNull()
    if (lower != null && scope.any { it.historyLog.isNotEmpty() || it.darts.isNotEmpty() }) {
        val rows = scope.filter { it.historyLog.isNotEmpty() || it.darts.isNotEmpty() }.flatMap { s -> s.people(byId).map { it to s } }
        val best = if (lower) rows.minByOrNull { it.first.score } else rows.maxByOrNull { it.first.score }
        best?.let { (p, s) -> out += StatRecord(if (lower) RecordKind.LOWEST_SCORE else RecordKind.HIGHEST_SCORE, p.name, p.score.toLong(), p.color, s.timestamp) }
    }

    // Widest margin: the winner's score against the runner-up's, in matches with one winner.
    scope.mapNotNull { s ->
        val outcome = s.outcome()
        val winner = outcome.winners.singleOrNull()?.let(s::player) ?: return@mapNotNull null
        val others = s.players.filter { it.id != winner.id }.map { it.primaryScore }
        if (others.isEmpty()) return@mapNotNull null
        val lowerHere = s.lowerIsBetter
        val margin = if (lowerHere) others.min() - winner.primaryScore else winner.primaryScore - others.max()
        Triple(s, winner, margin).takeIf { margin > 0 }
    }.maxByOrNull { it.third }?.let { (s, w, m) ->
        out += StatRecord(RecordKind.WIDEST_WIN, w.name, m.toLong(), w.colorHex, s.timestamp)
    }

    // Longest run of wins, in the order the matches were played.
    val streaks = mutableMapOf<String, Int>()
    val bestStreak = mutableMapOf<String, Pair<Int, Person>>()
    scope.sortedBy { it.timestamp }.forEach { s ->
        s.people(byId).filter { it.won != null }.forEach { p ->
            val run = if (p.won == true) (streaks[p.key] ?: 0) + 1 else 0
            streaks[p.key] = run
            if (run > (bestStreak[p.key]?.first ?: 0)) bestStreak[p.key] = run to p
        }
    }
    bestStreak.values.filter { it.first >= 2 }.maxByOrNull { it.first }?.let { (run, p) ->
        out += StatRecord(RecordKind.WIN_STREAK, p.name, run.toLong(), p.color, 0)
    }

    scope.filter { it.timing.matchMillis > 0 }.maxByOrNull { it.timing.matchMillis }?.let { s ->
        out += StatRecord(RecordKind.LONGEST_MATCH, s.title, s.timing.matchMillis, "", s.timestamp)
    }
    scope.filter { it.options.darts == null && it.historyLog.isNotEmpty() }.maxByOrNull { it.round }?.takeIf { it.round > 1 }?.let { s ->
        out += StatRecord(RecordKind.MOST_ROUNDS, s.title, s.round.toLong(), "", s.timestamp)
    }
    return out
}

/**
 * Each seat's score at the end of every round so far, for the match chart: index 0 is the
 * start, index r the end of round r; a round without changes carries the score on.
 */
fun GameSession.scoreByRound(): Map<String, List<Int>> {
    val last = maxOf(round, historyLog.maxOfOrNull { it.round } ?: 1)
    return players.associate { p ->
        val entries = historyLog.filter { it.playerId == p.id && it.target == CounterTarget.Primary }
        // Every change is logged in its round (round sheet corrections too), so the score after
        // round r is the start plus the changes logged up to r.
        val start = p.primaryScore - entries.sumOf { it.delta }
        val byRound = entries.groupBy { it.round }.mapValues { (_, e) -> e.sumOf { it.delta } }
        var value = start
        p.id to (listOf(start) + (1..last).map { r ->
            value += byRound[r] ?: 0
            value
        })
    }
}
