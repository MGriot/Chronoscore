package io.chronoscore.engine

import io.chronoscore.model.GameSession
import io.chronoscore.model.Mark
import io.chronoscore.model.Profile

/** One player's record across saved matches. */
data class PlayerStats(
    /** Profile id, or "name:<lowercased name>" for seats not linked to a profile. */
    val key: String,
    val name: String,
    val colorHex: String,
    val isProfile: Boolean,
    val played: Int,
    /** Matches with a decided result (a win rule or concessions); wins count only these. */
    val decided: Int,
    val wins: Int,
    val averageScore: Double,
    val bestScore: Int,
    val timeMillis: Long,
) {
    val winRate: Double? get() = if (decided == 0) null else wins.toDouble() / decided
}

/**
 * Aggregates [sessions] per player: linked seats by profile, others by name (so 1.0 matches
 * count too). [game] limits it to one game name (case-insensitive); null for all games.
 * Sorted by wins, then matches played.
 */
fun computeStats(sessions: List<GameSession>, profiles: List<Profile>, game: String? = null): List<PlayerStats> {
    val byId = profiles.associateBy { it.id }
    val rows = sessions
        .filter { game == null || it.gameName.equals(game, ignoreCase = true) }
        .flatMap { it.people(byId) }

    return rows.groupBy { it.key }.map { (key, list) ->
        val latest = list.first()
        PlayerStats(
            key = key,
            name = latest.name,
            colorHex = latest.color,
            isProfile = latest.isProfile,
            played = list.size,
            decided = list.count { it.won != null },
            wins = list.count { it.won == true },
            averageScore = list.map { it.score }.average(),
            bestScore = if (list.all { it.lowerIsBetter }) list.minOf { it.score } else list.maxOf { it.score },
            timeMillis = list.sumOf { it.time },
        )
    }.sortedWith(compareByDescending<PlayerStats> { it.wins }.thenByDescending { it.played }.thenBy { it.name.lowercase() })
}

/** One person's part in one match, the unit stats are counted in. */
internal data class Person(
    val key: String,
    val name: String,
    val color: String,
    val isProfile: Boolean,
    val score: Int,
    /** Won or lost; null when the match has no result. */
    val won: Boolean?,
    val time: Long,
    val lowerIsBetter: Boolean,
)

/**
 * Everyone who played in this match: linked seats by profile, others by name (so 1.0 matches
 * count too). A team seat counts once for each member, with the team's score and result; a
 * member's own Winner/Loser mark overrides the seat's result.
 */
internal fun GameSession.people(byId: Map<String, Profile>): List<Person> {
    val outcome = outcome()
    // Penalty games (Hearts, Scala 40, Skyjo): the best score is the lowest.
    val lowerIsBetter = options.winRule.lowerIsBetter
    return players.flatMap { p ->
        val won = if (outcome.finished) p.id in outcome.winners else null
        val people = if (p.isTeam) {
            p.members.map { m ->
                Triple(m.name, m.profileId, when (m.mark) {
                    Mark.WINNER -> true
                    Mark.LOSER -> false
                    Mark.NONE -> won
                })
            }
        } else listOf(Triple(p.name, p.profileId, won))
        people.map { (name, profileId, personWon) ->
            val profile = profileId?.let(byId::get)
            Person(
                key = profile?.id ?: ("name:" + name.lowercase()),
                name = profile?.name ?: name,
                color = profile?.colorHex ?: p.colorHex,
                isProfile = profile != null,
                score = p.primaryScore,
                won = personWon,
                time = p.timeMillis,
                lowerIsBetter = lowerIsBetter,
            )
        }
    }
}
