package io.chronoscore.engine

import io.chronoscore.model.GameSession
import io.chronoscore.model.Player

/** One match of a [Series], numbered from 1. */
data class SeriesMatch(val number: Int, val session: GameSession, val outcome: Outcome)

/** One player across a [Series]; [player] is as in the latest match they played. */
data class SeriesSeat(
    val player: Player,
    /** Matches won; a tie counts for everyone who tied. */
    val wins: Int,
    /** Points over every match, or null where adding scores up means nothing (life totals, X01, sets). */
    val points: Int?,
)

/** A match and its rematches, in the order played. */
data class Series(val matches: List<SeriesMatch>, val seats: List<SeriesSeat>)

/**
 * The series [current] belongs to: [saved] matches with the same key, with [current] itself as it
 * is on the table rather than as it was last saved. Seats are ranked by wins, then points.
 */
fun seriesOf(current: GameSession, saved: List<GameSession>): Series {
    val matches = (saved.filter { it.seriesKey == current.seriesKey && it.id != current.id } + current)
        .sortedBy { it.timestamp }
        .mapIndexed { i, s -> SeriesMatch(i + 1, s, s.outcome()) }
    val addsUp = matches.all { it.session.startingScore == 0 && it.session.options.darts == null && it.session.options.rally == null }
    val lower = current.options.scoreSheet?.lowestWins ?: current.lowerIsBetter
    val seats = matches.asReversed().flatMap { it.session.players }.distinctBy { it.id }.map { p ->
        SeriesSeat(
            player = p,
            wins = matches.count { p.id in it.outcome.winners },
            points = if (addsUp) matches.sumOf { it.session.player(p.id)?.primaryScore ?: 0 } else null,
        )
    }
    return Series(
        matches,
        seats.sortedWith(
            compareByDescending<SeriesSeat> { it.wins }
                .thenBy { (it.points ?: 0) * if (lower) 1 else -1 }
                .thenBy { it.player.seatIndex },
        ),
    )
}

enum class RecapRowKind { START, ROUND, SET, FRAME, CATEGORY, BONUS }

/** One line of a match's recap: what each seat (by id) scored in a round, set, frame or category. */
data class RecapRow(
    val kind: RecapRowKind,
    /** The round, set or frame. */
    val number: Int = 0,
    /** The category or bonus, as stored. */
    val name: String = "",
    val points: Map<String, Int>,
)

/** The match line by line, as its game counts it. Empty for darts, which have their own figures. */
fun GameSession.recapRows(): List<RecapRow> {
    val o = options
    if (o.darts != null) return emptyList()
    rallyState()?.let { state ->
        return state.sets.mapIndexed { i, set ->
            RecapRow(RecapRowKind.SET, i + 1, points = state.sides.zip(listOf(set.first, set.second)).toMap())
        }
    }
    bowlingState()?.let { state ->
        return (0 until state.lines.values.maxOf { it.frames.size }).map { i ->
            RecapRow(RecapRowKind.FRAME, i + 1, points = state.lines.mapNotNull { (id, line) ->
                // A strike or spare still waiting for its bonus has no points yet.
                line.totals.getOrNull(i)?.let { id to it - (line.totals.getOrNull(i - 1) ?: 0) }
            }.toMap())
        }
    }
    val sheet = o.scoreSheet
    if (sheet != null) {
        val lines = sheetState()?.lines.orEmpty()
        val rows = sheet.categories.map { cat ->
            RecapRow(RecapRowKind.CATEGORY, name = cat.name, points = lines.mapNotNull { (id, l) -> l.values[cat.id]?.let { id to it } }.toMap())
        }.filter { it.points.isNotEmpty() }
        val bonus = lines.filterValues { it.bonus != 0 }.mapValues { it.value.bonus }
        return if (bonus.isEmpty()) rows else rows + RecapRow(RecapRowKind.BONUS, name = sheet.bonusName, points = bonus)
    }
    val scored = roundPoints()
    val last = scored.keys.maxOfOrNull { it.first } ?: return emptyList()
    val start = scoreByRound().mapValues { it.value.first() }
    val rounds = (1..last).map { r ->
        RecapRow(RecapRowKind.ROUND, r, points = players.associate { it.id to (scored[r to it.id] ?: 0) })
    }
    // Where seats don't start from 0, the rounds only add up to the total with the start.
    return if (start.values.all { it == 0 }) rounds else listOf(RecapRow(RecapRowKind.START, points = start)) + rounds
}
