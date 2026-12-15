package io.chronoscore.engine

import io.chronoscore.model.GameSession
import io.chronoscore.model.Limits
import io.chronoscore.model.Mark
import io.chronoscore.model.Player
import io.chronoscore.model.ResultRule
import io.chronoscore.model.WinMode

/**
 * Result of applying the match's win rule to the current state. It is derived, never
 * stored, so Undo and manual corrections reverse eliminations and wins automatically.
 */
data class Outcome(
    /** Player ids that are out, by concession or by the rule. */
    val eliminated: Set<String>,
    /** Player ids that won; empty while the match is open, or for a draw. */
    val winners: List<String>,
    val finished: Boolean,
) {
    companion object {
        val Open = Outcome(emptySet(), emptyList(), finished = false)
    }
}

fun GameSession.outcome(): Outcome {
    val rule = options.winRule
    val timedOut = options.timeControl?.outOnTimeout == true
    val eliminated = players.filter { p ->
        p.conceded || p.resultMark(options.resultRules) == Mark.LOSER ||
            (timedOut && (p.clockMillis ?: 1) <= 0) || when (rule.mode) {
            WinMode.ELIMINATION -> p.primaryScore <= rule.target || (options.mtgExtras && p.isMtgDead())
            WinMode.ELIMINATION_ABOVE -> p.primaryScore >= rule.target
            else -> false
        }
    }.map { it.id }.toSet()
    val alive = players.filter { it.id !in eliminated }

    // A seat marked winner (by hand or by a result rule) ends the match.
    val marked = alive.filter { it.resultMark(options.resultRules) == Mark.WINNER }
    if (marked.isNotEmpty()) return Outcome(eliminated, marked.map { it.id }, finished = true)

    // Every round has been played: the best score left standing wins.
    if (roundLimitReached) {
        val best = if (rule.lowerIsBetter) alive.minOfOrNull { it.primaryScore } else alive.maxOfOrNull { it.primaryScore }
        return Outcome(eliminated, alive.filter { it.primaryScore == best }.map { it.id }, finished = true)
    }

    // Darts mode: the darts decide; the win rule is not used.
    val rules = options.ruleset
    if (options.darts != null) {
        val darts = dartsState()
        if (darts.finished) return Outcome(eliminated, darts.winners, finished = true)
    } else if (rules != null) {
        // Set sports and bowling: the plays decide.
        val state = rules.replay(this)
        return if (state.finished) Outcome(eliminated, state.winners, finished = true) else Outcome(eliminated, emptyList(), finished = false)
    } else if (rule.mode == WinMode.TARGET_SCORE) {
        // A target equal to the starting score can't be "reached": every seat starts on it.
        val reached = when {
            rule.target > startingScore -> alive.any { it.primaryScore >= rule.target }
            rule.target < startingScore -> alive.any { it.primaryScore <= rule.target }
            else -> false
        }
        if (reached || (players.size > 1 && alive.size <= 1)) {
            val best = if (rule.lowestWins) alive.minOfOrNull { it.primaryScore } else alive.maxOfOrNull { it.primaryScore }
            return Outcome(eliminated, alive.filter { it.primaryScore == best }.map { it.id }, finished = true)
        }
        return Outcome(eliminated, emptyList(), finished = false)
    }

    // Last seat standing; with one seat there is nobody to outlast.
    if (players.size > 1 && alive.size <= 1) return Outcome(eliminated, alive.map { it.id }, finished = true)
    return Outcome(eliminated, emptyList(), finished = false)
}

/** The seat's result: a hand-set mark first, then the first [rules] entry its score matches. */
fun Player.resultMark(rules: List<ResultRule>): Mark {
    if (mark != Mark.NONE) return mark
    return rules.firstOrNull { it.compare.test(primaryScore, it.value) }?.mark ?: Mark.NONE
}

/** One person's result in a team seat: their own mark, else the seat's. */
fun Player.memberMark(index: Int, rules: List<ResultRule>): Mark =
    members.getOrNull(index)?.mark?.takeIf { it != Mark.NONE } ?: resultMark(rules)

/** MTG state-based losses: 21 damage from one commander, or 10 poison. */
private fun Player.isMtgDead(): Boolean =
    commanderDamage.values.any { it >= Limits.COMMANDER_LETHAL } ||
        subCounters.any { it.name.equals("Poison", ignoreCase = true) && it.value >= Limits.POISON_LETHAL }
