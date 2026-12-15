package io.chronoscore

import io.chronoscore.engine.RecordKind
import io.chronoscore.engine.GameAction
import io.chronoscore.engine.dartsState
import io.chronoscore.engine.headToHead
import io.chronoscore.engine.outcome
import io.chronoscore.engine.records
import io.chronoscore.engine.scoreByRound
import io.chronoscore.engine.statsFor
import io.chronoscore.model.CounterTarget
import io.chronoscore.model.DartsGame
import io.chronoscore.model.DartsRules
import io.chronoscore.model.GameSession
import io.chronoscore.model.MatchOptions
import io.chronoscore.model.WinMode
import io.chronoscore.model.WinRule
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Darts legs, sets and figures; the round chart; head to head and records. */
class LegsStatsTest : EngineTest() {

    private fun GameSession.score(seat: Int) = players[seat].primaryScore
    private fun t(n: Int) = GameAction.ThrowDart(n, 3)
    private fun d(n: Int) = GameAction.ThrowDart(n, 2)
    private val miss = GameAction.ThrowDart(0)

    /** 101 with double out: T20, then a missed visit for the other seat, then D... */
    private fun legOf101(): DartsRules = DartsRules(DartsGame.X01, start = 101, legs = 2)

    /** Seat [winner] takes a 101 leg in two visits (T20 S1 D20), the other seat misses once. */
    private fun GameSession.winLeg(winner: Int): GameSession {
        val opener = players.indexOfFirst { it.id == activePlayerId }
        var s = this
        if (opener != winner) s = s.apply(miss, miss, miss)
        return s.apply(t(20), GameAction.ThrowDart(1), d(20))
    }

    // Legs and sets

    @Test
    fun aLegWonStartsTheNextWithTheOtherSeat() {
        val g = engine.newSession(2, 0, options = MatchOptions(darts = legOf101()))
        val one = g.winLeg(0)
        val state = one.dartsState()
        assertFalse(one.outcome().finished)
        assertEquals(2, state.leg)
        assertEquals(1, state.legsWon[g.id(0)])
        // Scores start over, and the second leg opens with the second seat.
        assertEquals(listOf(101, 101), listOf(one.score(0), one.score(1)))
        assertEquals(g.id(1), one.activePlayerId)
        assertEquals(1, one.round)
        // The winning dart is logged down to 0; the new leg starting over isn't logged.
        val last = one.historyLog.last()
        assertEquals(g.id(0), last.playerId)
        assertEquals(0, last.resultingValue)
        assertEquals(-40, last.delta)
    }

    @Test
    fun enoughLegsWinTheMatch() {
        val g = engine.newSession(2, 0, options = MatchOptions(darts = legOf101()))
        val done = g.winLeg(0).winLeg(0)
        assertTrue(done.outcome().finished)
        assertEquals(listOf(g.id(0)), done.outcome().winners)
    }

    @Test
    fun undoTakesBackAWonLeg() {
        val g = engine.newSession(2, 0, options = MatchOptions(darts = legOf101()))
        val one = g.winLeg(0)
        val back = one.apply(GameAction.Undo)
        assertEquals(1, back.dartsState().leg)
        assertEquals(40, back.score(0))
        assertEquals(g.id(0), back.activePlayerId)
        // Redo wins it again.
        assertEquals(2, back.apply(GameAction.Redo).dartsState().leg)
    }

    @Test
    fun setsNeedTheirLegs() {
        val g = engine.newSession(2, 0, options = MatchOptions(darts = DartsRules(DartsGame.X01, start = 101, legs = 1, sets = 2)))
        val one = g.winLeg(0)
        assertEquals(1, one.dartsState().setsWon[g.id(0)])
        assertFalse(one.outcome().finished)
        assertTrue(one.winLeg(0).outcome().finished)
    }

    @Test
    fun changingLegsKeepsTheDarts() {
        val g = engine.newSession(2, 0, options = MatchOptions(darts = DartsRules(DartsGame.X01, start = 101)))
        val thrown = g.apply(t(20))
        val more = thrown.apply(GameAction.SetOptions(thrown.options.copy(darts = thrown.options.darts!!.copy(legs = 3))))
        assertEquals(41, more.score(0))
        assertEquals(1, more.darts.size)
        // Another start is another game: the darts go.
        val other = thrown.apply(GameAction.SetOptions(thrown.options.copy(darts = thrown.options.darts!!.copy(start = 301))))
        assertTrue(other.darts.isEmpty())
    }

    @Test
    fun legsOnlyForX01AndCricket() {
        val clock = engine.newSession(2, 0, options = MatchOptions(darts = DartsRules(DartsGame.AROUND_THE_CLOCK, legs = 3, sets = 2)))
        assertEquals(1, clock.options.darts!!.legs)
        assertEquals(1, clock.options.darts!!.sets)
    }

    // Darts figures

    @Test
    fun x01FiguresFromTheDarts() {
        val g = engine.newSession(2, 0, options = MatchOptions(darts = DartsRules(DartsGame.X01, start = 501)))
        // 180, then the other seat, then 60 and two misses.
        val r = g.apply(t(20), t(20), t(20), miss, miss, miss, t(20), miss, miss)
        val stats = r.dartsState().statsFor(g.id(0), r.options.darts!!)
        assertEquals(6, stats.darts)
        assertEquals(120.0, stats.average)
        assertEquals(180, stats.bestVisit)
        assertEquals(1, stats.tons)
        assertEquals(1, stats.maxes)
        assertNull(stats.checkoutRate)
    }

    @Test
    fun checkoutRateCountsDartsAtAFinish() {
        val g = engine.newSession(2, 0, options = MatchOptions(darts = DartsRules(DartsGame.X01, start = 40)))
        // D19 misses the 40 (38 thrown, 2 left), D1 finishes: two darts at a finish, one leg.
        val r = g.apply(d(19), d(1))
        val stats = r.dartsState().statsFor(g.id(0), r.options.darts!!)
        assertTrue(r.outcome().finished)
        assertEquals(0.5, stats.checkoutRate)
        assertEquals(2, stats.bestLeg)
    }

    // Score by round

    @Test
    fun scoreByRoundFollowsTheLog() {
        val g = engine.newSession(2, 10)
        val r = g.apply(
            GameAction.Adjust(g.id(0), CounterTarget.Primary, 5),
            GameAction.NextRound,
            GameAction.Adjust(g.id(1), CounterTarget.Primary, -3),
            GameAction.NextRound,
        )
        val series = r.scoreByRound()
        assertEquals(listOf(10, 15, 15, 15), series.getValue(g.id(0)))
        assertEquals(listOf(10, 10, 7, 7), series.getValue(g.id(1)))
    }

    @Test
    fun scoreByRoundOnASheetUsesEachRoundsPoints() {
        val g = engine.newSession(2, 0, options = MatchOptions(sheetMode = true))
        val r = g.apply(
            GameAction.SetRoundPoints(g.id(0), 1, 10),
            GameAction.NextRound,
            GameAction.SetRoundPoints(g.id(0), 2, 4),
            // A late correction to round 1 lands in round 1.
            GameAction.SetRoundPoints(g.id(0), 1, 12),
        )
        assertEquals(listOf(0, 12, 16), r.scoreByRound().getValue(g.id(0)))
    }

    // Head to head and records

    private fun decided(winner: Int, scores: List<Int>, game: String = "Catan"): GameSession {
        val g = engine.newSession(scores.size, 0, gameName = game, options = MatchOptions(winRule = WinRule(WinMode.TARGET_SCORE, 10)))
        val names = listOf("Mara", "Theo", "Priya")
        return g.apply(
            *g.players.mapIndexed { i, p -> GameAction.RenamePlayer(p.id, names[i]) }.toTypedArray(),
            *scores.mapIndexed { i, v -> GameAction.SetValue(g.id(i), CounterTarget.Primary, if (i == winner) 10 else v) }.toTypedArray(),
        ).also { now += 60_000 }
    }

    @Test
    fun headToHeadCountsMatchesBothPlayed() {
        val sessions = listOf(decided(0, listOf(10, 4)), decided(0, listOf(10, 6)), decided(1, listOf(3, 10)), decided(2, listOf(1, 2, 10)))
        val h = headToHead(sessions, emptyList(), "name:mara", "name:theo")
        assertEquals(4, h.decided)
        assertEquals(2, h.firstWins)
        assertEquals(1, h.secondWins)
        assertEquals(1, h.level)
    }

    @Test
    fun recordsFindTheBestFigures() {
        val sessions = listOf(decided(0, listOf(10, 4)), decided(0, listOf(10, 9)), decided(1, listOf(2, 10)))
        val found = records(sessions, emptyList(), "Catan").associateBy { it.kind }
        assertEquals(10, found.getValue(RecordKind.HIGHEST_SCORE).amount)
        assertEquals(8, found.getValue(RecordKind.WIDEST_WIN).amount)
        assertEquals("Theo", found.getValue(RecordKind.WIDEST_WIN).holder)
        assertEquals(2, found.getValue(RecordKind.WIN_STREAK).amount)
    }
}
