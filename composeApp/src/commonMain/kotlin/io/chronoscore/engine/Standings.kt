package io.chronoscore.engine

import io.chronoscore.model.DartsGame
import io.chronoscore.model.GameSession
import io.chronoscore.model.Player

/** One seat's place in the match: winners first, then by score, seats that are out last. */
data class Standing(
    val player: Player,
    /** 1-based; seats level on score (and in the same group) share a place. */
    val place: Int,
    val winner: Boolean,
    val out: Boolean,
)

/** The best score is the lowest: X01 darts count down, penalty games count up. */
val GameSession.lowerIsBetter: Boolean
    get() = options.darts?.let { it.game == DartsGame.X01 } ?: options.winRule.lowerIsBetter

/** The table ranked: winners, then seats still in by score, then seats that are out by score. */
fun GameSession.standings(outcome: Outcome = outcome()): List<Standing> {
    fun group(p: Player) = when (p.id) {
        in outcome.winners -> 0
        in outcome.eliminated -> 2
        else -> 1
    }
    val byScore = if (lowerIsBetter) compareBy<Player> { it.primaryScore } else compareByDescending { it.primaryScore }
    val ranked = players.sortedWith(compareBy<Player>(::group).then(byScore).thenBy { it.seatIndex })
    var place = 0
    return ranked.mapIndexed { i, p ->
        val prev = ranked.getOrNull(i - 1)
        if (prev == null || group(prev) != group(p) || prev.primaryScore != p.primaryScore) place = i + 1
        Standing(p, place, winner = p.id in outcome.winners, out = p.id in outcome.eliminated)
    }
}

/**
 * The result as plain text for messages: the game and date, one line per seat, and the
 * round and time played. [date] is the match's date as the platform formats it.
 */
fun GameSession.resultText(date: String, durationLabel: String?, outcome: Outcome = outcome()): String = buildString {
    appendLine("$title · $date")
    appendLine(
        when {
            !outcome.finished -> "Standings so far"
            outcome.winners.isEmpty() -> "Draw"
            else -> outcome.winners.mapNotNull(::player).joinToString(" & ") { it.name } +
                if (outcome.winners.size > 1) " tie" else " wins"
        },
    )
    appendLine()
    standings(outcome).forEach { s ->
        val team = if (s.player.isTeam) " (" + s.player.members.joinToString(", ") { it.name } + ")" else ""
        val tag = when {
            s.winner -> " · winner"
            s.out -> " · out"
            else -> ""
        }
        appendLine("${s.place}. ${s.player.name}$team: ${s.player.primaryScore}$tag")
    }
    appendLine()
    val played = if (options.darts == null) "Round $round" else null
    listOfNotNull(played, durationLabel).takeIf { it.isNotEmpty() }?.let { appendLine(it.joinToString(" · ")) }
    append("Kept with Chronoscore")
}
