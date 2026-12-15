package io.chronoscore

import io.chronoscore.data.Backup
import io.chronoscore.data.BackupCodec
import io.chronoscore.engine.GameAction
import io.chronoscore.engine.outcome
import io.chronoscore.engine.resultText
import io.chronoscore.engine.standings
import io.chronoscore.model.CounterTarget
import io.chronoscore.model.DartsRules
import io.chronoscore.model.GameSession
import io.chronoscore.model.MatchOptions
import io.chronoscore.model.SeatPattern
import io.chronoscore.model.WinMode
import io.chronoscore.model.WinRule
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Dealer rotation, hidden counters, seat patterns and the shared result. */
class DealerShareTest : EngineTest() {

    private fun GameSession.active() = players.indexOfFirst { it.id == activePlayerId }
    private fun GameSession.dealer() = players.indexOfFirst { it.id == dealerId }
    private fun GameSession.next(times: Int = 1) = (1..times).fold(this) { s, _ -> s.apply(GameAction.NextTurn) }

    // Dealer rotation

    @Test
    fun dealerMovesOneSeatEachRoundWithoutTurns() {
        val s = engine.newSession(3, 0, options = MatchOptions(rotateDealer = true))
        // Round 1 opens with seat 0, so the last seat deals.
        assertEquals(2, s.dealer())
        assertEquals(0, s.apply(GameAction.NextRound).dealer())
        assertEquals(1, s.apply(GameAction.NextRound, GameAction.NextRound).dealer())
        assertNull(engine.newSession(3, 0).dealerId)
    }

    @Test
    fun eachRoundOpensWithTheSeatAfterTheDealer() {
        val s = engine.newSession(3, 0, options = MatchOptions(turnTracking = true, rotateDealer = true))
        assertEquals(0, s.active())
        // Round 1: 0, 1, 2. Round 2 opens one seat on: 1, 2, 0. Round 3: 2, 0, 1.
        val r2 = s.next(3)
        assertEquals(2, r2.round)
        assertEquals(1, r2.active())
        assertEquals(0, r2.dealer())
        assertEquals(listOf(2, 0), listOf(r2.next(1).active(), r2.next(2).active()))
        val r3 = r2.next(3)
        assertEquals(3, r3.round)
        assertEquals(2, r3.active())
    }

    @Test
    fun goingBackCrossesTheRoundToItsLastSeat() {
        val r2 = engine.newSession(3, 0, options = MatchOptions(turnTracking = true, rotateDealer = true)).next(3)
        val back = r2.apply(GameAction.PreviousTurn)
        assertEquals(1, back.round)
        // Round 1 ended with seat 2, its dealer.
        assertEquals(2, back.active())
    }

    @Test
    fun withoutRotationRoundsStillOpenWithTheFirstSeat() {
        val r2 = engine.newSession(3, 0, options = MatchOptions(turnTracking = true)).next(3)
        assertEquals(2, r2.round)
        assertEquals(0, r2.active())
    }

    @Test
    fun setDealerMovesTheDealAndTheOpener() {
        val s = engine.newSession(4, 0, options = MatchOptions(turnTracking = true, rotateDealer = true))
        val moved = s.apply(GameAction.SetDealer(s.id(1)))
        assertEquals(1, moved.dealer())
        // Nobody had played yet, so the turn follows the deal to the seat after the dealer.
        assertEquals(2, moved.active())
        assertEquals(2, moved.dealer().let { moved.apply(GameAction.NextRound).dealer() })
    }

    @Test
    fun turningRotationOnKeepsTheSeatOnTurnAsOpener() {
        val s = engine.newSession(3, 0, options = MatchOptions(turnTracking = true)).next(4)
        assertEquals(2, s.round)
        assertEquals(1, s.active())
        val on = s.apply(GameAction.SetOptions(s.options.copy(rotateDealer = true)))
        assertEquals(1, on.firstSeatIndex())
        assertEquals(0, on.dealer())
        assertEquals(1, on.active())
    }

    @Test
    fun outSeatsAreSkippedWhenARoundOpens() {
        val s = engine.newSession(3, 20, options = MatchOptions(turnTracking = true, rotateDealer = true, winRule = WinRule(WinMode.ELIMINATION, 0)))
        // Seat 1 is out; round 2 would open with it, so seat 2 opens instead.
        val out = s.apply(GameAction.SetConceded(s.id(1), true))
        val r2 = out.next(2)
        assertEquals(2, r2.round)
        assertEquals(2, r2.active())
    }

    @Test
    fun dartsNeverRotateTheDealer() {
        val s = engine.newSession(2, 0, options = MatchOptions(rotateDealer = true, darts = DartsRules()))
        assertFalse(s.options.rotateDealer)
        assertNull(s.dealerId)
    }

    // Hidden counters and patterns

    @Test
    fun hiddenCountersKeepCounting() {
        val s = engine.newSession(2, 20, counters = listOf("Energy", "Poison"))
        val energy = s.players[0].subCounters[0]
        val hidden = s.apply(
            GameAction.SetCounterHidden(s.id(0), energy.id, true),
            GameAction.Adjust(s.id(0), CounterTarget.Sub(energy.id), 3),
        )
        assertEquals(listOf("Poison"), hidden.players[0].shownCounters.map { it.name })
        assertEquals(3, hidden.players[0].subCounters[0].value)
        val shown = hidden.apply(GameAction.SetCounterHidden(s.id(0), energy.id, false))
        assertEquals(2, shown.players[0].shownCounters.size)
    }

    @Test
    fun backupKeepsPatternHiddenCountersAndDealer() {
        val s = engine.newSession(3, 0, counters = listOf("Energy"), options = MatchOptions(rotateDealer = true))
        val changed = s.apply(
            GameAction.SetPattern(s.id(1), SeatPattern.DOTS),
            GameAction.SetCounterHidden(s.id(0), s.players[0].subCounters[0].id, true),
            GameAction.SetDealer(s.id(1)),
        )
        val back = BackupCodec.decode(BackupCodec.encode(Backup(sessions = listOf(changed)))).sessions.single()
        assertEquals(SeatPattern.DOTS, back.players[1].pattern)
        assertTrue(back.players[0].subCounters[0].hidden)
        assertEquals(1, back.dealer())
    }

    // Standings and the shared text

    @Test
    fun standingsPutWinnersFirstThenScoreThenOut() {
        val s = engine.newSession(4, 0, options = MatchOptions(winRule = WinRule(WinMode.TARGET_SCORE, 10)))
        val played = s.apply(
            GameAction.SetValue(s.id(0), CounterTarget.Primary, 4),
            GameAction.SetValue(s.id(1), CounterTarget.Primary, 7),
            GameAction.SetValue(s.id(2), CounterTarget.Primary, 4),
            GameAction.SetConceded(s.id(3), true),
            GameAction.SetValue(s.id(1), CounterTarget.Primary, 10),
        )
        val ranked = played.standings()
        assertEquals(listOf(1, 0, 2, 3), ranked.map { r -> played.players.indexOf(r.player) })
        assertEquals(listOf(1, 2, 2, 4), ranked.map { it.place })
        assertTrue(ranked[0].winner)
        assertTrue(ranked[3].out)
    }

    @Test
    fun penaltyGamesRankTheLowestFirst() {
        val s = engine.newSession(2, 0, options = MatchOptions(winRule = WinRule(WinMode.TARGET_SCORE, 100, lowestWins = true)))
        val played = s.apply(GameAction.SetValue(s.id(0), CounterTarget.Primary, 30), GameAction.SetValue(s.id(1), CounterTarget.Primary, 12))
        assertEquals(s.id(1), played.standings().first().player.id)
    }

    @Test
    fun resultTextNamesTheWinnerAndEverySeat() {
        val s = engine.newSession(2, 0, gameName = "Catan", options = MatchOptions(winRule = WinRule(WinMode.TARGET_SCORE, 10)))
        val won = s.apply(GameAction.SetValue(s.id(0), CounterTarget.Primary, 10), GameAction.SetValue(s.id(1), CounterTarget.Primary, 6))
        assertTrue(won.outcome().finished)
        val text = won.resultText("15 Dec 2026", "42:10")
        assertTrue(text.startsWith("Catan · 15 Dec 2026\nPlayer 1 wins\n"), text)
        assertTrue("1. Player 1: 10 · winner" in text, text)
        assertTrue("2. Player 2: 6" in text, text)
        assertTrue("Round 1 · 42:10" in text, text)
    }
}
