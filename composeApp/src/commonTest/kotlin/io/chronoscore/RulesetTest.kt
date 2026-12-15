package io.chronoscore

import io.chronoscore.engine.Callout
import io.chronoscore.data.sanitized
import io.chronoscore.engine.GameAction
import io.chronoscore.engine.bowlingMarks
import io.chronoscore.engine.bowlingState
import io.chronoscore.engine.callout
import io.chronoscore.engine.outcome
import io.chronoscore.engine.pointLabel
import io.chronoscore.engine.rallyState
import io.chronoscore.model.BowlingRules
import io.chronoscore.model.GameSession
import io.chronoscore.model.MatchOptions
import io.chronoscore.model.RallyRules
import io.chronoscore.model.RallySport
import io.chronoscore.model.WinMode
import io.chronoscore.model.WinRule
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Set sports (tennis, padel, table tennis, badminton, volleyball) and ten-pin bowling. */
class RulesetTest : EngineTest() {

    // Set sports

    private fun match(rules: RallyRules, players: Int = 2) = engine.newSession(players, 20, options = MatchOptions(rally = rules))

    /** Points to the sides in turn: "AABA" gives two to A, one to B, one to A. */
    private fun GameSession.points(sequence: String): GameSession =
        sequence.fold(this) { s, c -> engine.reduce(s, GameAction.Play(s.id(if (c == 'A') 0 else 1))) }

    private fun GameSession.games(a: Int, b: Int): GameSession {
        // Alternate games so neither side runs away: A then B, until each has its count.
        var s = this
        var left = intArrayOf(a, b)
        while (left[0] + left[1] > 0) {
            val side = if (left[0] >= left[1]) 0 else 1
            s = s.points(if (side == 0) "AAAA" else "BBBB")
            left[side]--
        }
        return s
    }

    private val GameSession.rally get() = rallyState()!!

    @Test
    fun aSetSportIsTwoSidesScoringFromZero() {
        val g = match(RallyRules(), players = 4)
        assertEquals(2, g.players.size)
        assertEquals(listOf(0, 0), g.players.map { it.primaryScore })
        assertFalse(g.options.turnTracking)
        assertEquals(WinMode.NONE, g.options.winRule.mode)
        // A third seat can't join.
        assertEquals(2, g.apply(GameAction.AddPlayer).players.size)
    }

    @Test
    fun tennisGameCallsAndDeuce() {
        val rules = RallyRules()
        val g = match(rules)
        val s = g.points("AAB")
        assertEquals("30", s.rally.pointLabel(0, rules))
        assertEquals("15", s.rally.pointLabel(1, rules))
        val deuce = g.points("AAABBB")
        assertEquals(Callout.DEUCE, deuce.rally.callout(rules))
        val adv = deuce.points("B")
        assertEquals("AD", adv.rally.pointLabel(1, rules))
        assertEquals("40", adv.rally.pointLabel(0, rules))
        // Back to deuce, then two in a row take the game.
        val game = adv.points("AAA")
        assertEquals(listOf(1, 0), game.rally.games)
        assertEquals(listOf(0, 0), game.rally.points)
    }

    @Test
    fun goldenPointDecidesAtDeuce() {
        val rules = RallyRules(RallySport.PADEL, goldenPoint = true)
        val g = match(rules).points("AAABBB")
        assertEquals(Callout.GOLDEN_POINT, g.rally.callout(rules))
        assertEquals(listOf(0, 1), g.points("B").rally.games)
    }

    @Test
    fun aSetNeedsSixGamesAndTwoClear() {
        val g = match(RallyRules()).games(5, 5).games(1, 0)
        assertEquals(listOf(6, 5), g.rally.games)
        assertTrue(g.rally.sets.isEmpty())
        val won = g.games(1, 0)
        assertEquals(1, won.rally.sets.size)
        assertEquals(7, won.rally.sets[0].first)
        assertEquals(1, won.players[0].primaryScore)
        assertEquals(2, won.rally.set)
    }

    @Test
    fun tieBreakAtSixAllWithItsServes() {
        val rules = RallyRules()
        val g = match(rules).games(6, 6)
        assertTrue(g.rally.tieBreak)
        assertEquals(Callout.TIE_BREAK, g.rally.callout(rules))
        // Twelve games played: the first server is due again; then two serves each.
        val servers = (0 until 6).runningFold(g) { s, i -> s.points(if (i % 2 == 0) "A" else "B") }.map { it.rally.server }
        assertEquals(listOf(0, 1, 1, 0, 0, 1, 1), servers)
        // 7-5 in points takes the set 7-6, with the loser's points noted.
        val set = g.points("AAAAAABBBBBA")
        assertEquals(1, set.rally.sets.size)
        assertEquals(7, set.rally.sets[0].first)
        assertEquals(6, set.rally.sets[0].second)
        assertEquals(5, set.rally.sets[0].tieBreakLoser)
        // The side that served first in the tie-break receives first in the next set.
        assertEquals(1, set.rally.server)
    }

    @Test
    fun serveAlternatesEveryGame() {
        val g = match(RallyRules(firstServer = 1))
        assertEquals(1, g.rally.server)
        assertEquals(0, g.games(1, 0).rally.server)
        assertEquals(1, g.games(1, 1).rally.server)
    }

    @Test
    fun superTieBreakDecidesTheMatch() {
        val g = match(RallyRules(superTieBreak = true)).games(6, 0).games(0, 6)
        assertEquals(listOf(1, 1), g.rally.setsWon)
        assertTrue(g.rally.superTieBreak)
        val nine = g.points("AAAAAAAAABBBBBBBBB")
        assertFalse(nine.outcome().finished)
        val done = nine.points("AA")
        assertTrue(done.outcome().finished)
        assertEquals(listOf(done.id(0)), done.outcome().winners)
        assertTrue(done.rally.sets.last().matchTieBreak)
        assertEquals(11, done.rally.sets.last().first)
        // No more points once the match is won.
        assertEquals(done.plays.size, done.points("B").plays.size)
    }

    @Test
    fun tableTennisToElevenWithTwoServesEach() {
        val rules = RallyRules(RallySport.TABLE_TENNIS, setsToWin = 3)
        val g = match(rules)
        val servers = (0 until 5).runningFold(g) { s, _ -> s.points("A") }.map { it.rally.server }
        assertEquals(listOf(0, 0, 1, 1, 0, 0), servers)
        val ten = g.points("ABABABABABABABABABAB")
        assertEquals(listOf(10, 10), ten.rally.points)
        // From 10-10 the serve changes every point, and it takes two clear.
        assertEquals(0, ten.rally.server)
        assertEquals(1, ten.points("A").rally.server)
        val game = ten.points("AA")
        assertEquals(listOf(12, 10), listOf(game.rally.sets[0].first, game.rally.sets[0].second))
        // The other side serves first in the next game.
        assertEquals(1, game.rally.server)
    }

    @Test
    fun badmintonCapsAtThirty() {
        val g = match(RallyRules(RallySport.BADMINTON)).points("AB".repeat(29))
        assertEquals(listOf(29, 29), g.rally.points)
        val game = g.points("B")
        assertEquals(listOf(29, 30), listOf(game.rally.sets[0].first, game.rally.sets[0].second))
        // The winner of the rally (and the game) serves.
        assertEquals(1, game.rally.server)
    }

    @Test
    fun volleyballDecidingSetToFifteen() {
        val rules = RallyRules(RallySport.VOLLEYBALL, setsToWin = 3)
        val g = match(rules).points("A".repeat(25)).points("B".repeat(25)).points("A".repeat(25)).points("B".repeat(25))
        assertEquals(listOf(2, 2), g.rally.setsWon)
        val done = g.points("A".repeat(15))
        assertTrue(done.outcome().finished)
        assertEquals(listOf(done.id(0)), done.outcome().winners)
        assertEquals(3, done.players[0].primaryScore)
    }

    @Test
    fun undoAndRedoAPoint() {
        val g = match(RallyRules()).points("AAAA")
        assertEquals(listOf(1, 0), g.rally.games)
        val back = g.apply(GameAction.Undo)
        assertEquals(listOf(0, 0), back.rally.games)
        assertEquals("40", back.rally.pointLabel(0, RallyRules()))
        assertEquals(listOf(1, 0), back.apply(GameAction.Redo).rally.games)
    }

    @Test
    fun aSetWonIsLogged() {
        val g = match(RallyRules(RallySport.TABLE_TENNIS)).points("A".repeat(11))
        val entry = g.historyLog.single()
        assertEquals(g.id(0), entry.playerId)
        assertEquals(1, entry.resultingValue)
    }

    @Test
    fun newRulesOfTheSameSportKeepThePoints() {
        val g = match(RallyRules()).points("AAABBB")
        val golden = g.apply(GameAction.SetOptions(g.options.copy(rally = RallyRules(goldenPoint = true))))
        assertEquals(6, golden.plays.size)
        assertEquals(Callout.GOLDEN_POINT, golden.rally.callout(golden.options.rally!!))
        val other = g.apply(GameAction.SetOptions(g.options.copy(rally = RallyRules(RallySport.BADMINTON))))
        assertTrue(other.plays.isEmpty())
    }

    // Bowling

    private fun lane(players: Int = 1, frames: Int = 10) = engine.newSession(players, 0, options = MatchOptions(bowling = BowlingRules(frames)))

    private fun GameSession.roll(vararg pins: Int) = pins.fold(this) { s, p -> engine.reduce(s, GameAction.Play(null, p)) }

    private fun GameSession.total(seat: Int = 0) = players[seat].primaryScore

    @Test
    fun perfectGameIsThreeHundred() {
        val g = lane().roll(*IntArray(12) { 10 })
        assertEquals(300, g.total())
        assertTrue(g.outcome().finished)
        assertEquals(10, g.bowlingState()!!.lines.values.single().done)
    }

    @Test
    fun allSparesAndAllMisses() {
        assertEquals(150, lane().roll(*IntArray(21) { 5 }).total())
        val gutter = lane().roll(*IntArray(20) { 0 })
        assertEquals(0, gutter.total())
        assertTrue(gutter.outcome().finished)
    }

    @Test
    fun strikeWaitsForItsBonus() {
        val g = lane().roll(10)
        assertEquals(0, g.total())
        assertNull(g.bowlingState()!!.lines.values.single().totals[0])
        val after = g.roll(3, 4)
        assertEquals(listOf(17, 24), after.bowlingState()!!.lines.values.single().totals)
        assertEquals(24, after.total())
    }

    @Test
    fun noMorePinsThanAreStanding() {
        val g = lane().roll(7)
        assertEquals(g.plays.size, g.roll(4).plays.size)
        // A spare in frame 1, then a fresh rack.
        assertEquals(10, g.roll(3).bowlingState()!!.lines.values.single().standing)
    }

    @Test
    fun bowlersTakeTurnsByFrame() {
        val g = lane(players = 2)
        assertEquals(g.id(0), g.activePlayerId)
        val a = g.roll(7)
        assertEquals(g.id(0), a.activePlayerId)
        val b = a.roll(2)
        assertEquals(g.id(1), b.activePlayerId)
        val c = b.roll(10)
        assertEquals(g.id(0), c.activePlayerId)
        assertEquals(2, c.round)
        // Undo gives the frame back.
        assertEquals(g.id(1), c.apply(GameAction.Undo).activePlayerId)
        // Next and Previous don't move the turn in bowling.
        assertEquals(g.id(0), c.apply(GameAction.NextTurn).activePlayerId)
    }

    @Test
    fun highestGameWins() {
        val g = lane(players = 2, frames = 1).roll(10, 10, 10).roll(9, 0)
        assertTrue(g.outcome().finished)
        assertEquals(listOf(g.id(0)), g.outcome().winners)
    }

    /** Every legal tenth frame after nine open frames: counted, finished and closed to more rolls. */
    @Test
    fun everyTenthFrame() {
        val nine = lane().roll(*IntArray(18) { 0 })
        var checked = 0
        for (first in 0..10) {
            val second = if (first == 10) 0..10 else 0..(10 - first)
            for (r2 in second) {
                val bonus = first == 10 || first + r2 == 10
                val thirds = when {
                    !bonus -> listOf<Int?>(null)
                    first == 10 && r2 < 10 -> (0..(10 - r2)).toList()
                    else -> (0..10).toList()
                }
                for (r3 in thirds) {
                    val rolls = listOfNotNull(first, r2, r3)
                    val done = nine.roll(*rolls.toIntArray())
                    assertTrue(done.outcome().finished, "finished after $rolls")
                    assertEquals(rolls.sum(), done.total(), "score of $rolls")
                    assertEquals(done.plays.size, done.roll(0).plays.size, "no roll after $rolls")
                    // Before the last roll the frame was still open.
                    assertFalse(nine.roll(*rolls.dropLast(1).toIntArray()).outcome().finished, "open before the end of $rolls")
                    checked++
                }
            }
        }
        // 55 open frames; 10 spares with 11 fill balls each; a strike then 0-9 with what's left
        // standing; a double with 11 fill balls.
        assertEquals(55 + 10 * 11 + (0..9).sumOf { 11 - it } + 11, checked)
    }

    @Test
    fun strikeInTheNinthCountsTheTenthsFirstTwoBalls() {
        val g = lane().roll(*IntArray(16) { 0 }).roll(10).roll(10, 3, 4)
        assertEquals(10 + 10 + 3 + (10 + 3 + 4), g.total())
    }

    @Test
    fun marksForAFrame() {
        assertEquals(listOf("X"), bowlingMarks(listOf(10)))
        assertEquals(listOf("7", "/"), bowlingMarks(listOf(7, 3)))
        assertEquals(listOf("-", "9"), bowlingMarks(listOf(0, 9)))
        assertEquals(listOf("X", "X", "X"), bowlingMarks(listOf(10, 10, 10)))
        assertEquals(listOf("X", "7", "/"), bowlingMarks(listOf(10, 7, 3)))
        assertEquals(listOf("8", "/", "X"), bowlingMarks(listOf(8, 2, 10)))
    }

    @Test
    fun playsSurviveABackup() {
        val g = lane(players = 2).roll(7, 2, 10)
        val restored = g.sanitized()!!
        assertEquals(g.plays, restored.plays)
        // Plays without a ruleset are dropped.
        assertTrue(g.copy(options = MatchOptions()).sanitized()!!.plays.isEmpty())
    }

    @Test
    fun rulesetsSetAsideOtherModes() {
        val o = MatchOptions(sheetMode = true, winRule = WinRule(WinMode.TARGET_SCORE, 10), bowling = BowlingRules(), rally = RallyRules())
        val g = engine.newSession(3, 0, options = o)
        assertNull(g.options.bowling)
        assertFalse(g.options.sheetMode)
        assertEquals(WinMode.NONE, g.options.winRule.mode)
    }
}
