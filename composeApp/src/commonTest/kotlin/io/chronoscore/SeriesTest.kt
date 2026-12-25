package io.chronoscore

import io.chronoscore.engine.GameAction
import io.chronoscore.engine.RecapRowKind
import io.chronoscore.engine.recapRows
import io.chronoscore.engine.seriesOf
import io.chronoscore.model.BowlingRules
import io.chronoscore.model.CounterTarget
import io.chronoscore.model.MatchOptions
import io.chronoscore.model.RallyRules
import io.chronoscore.model.RallySport
import io.chronoscore.model.ScoreSheets
import io.chronoscore.model.WinMode
import io.chronoscore.model.WinRule
import io.chronoscore.ui.dialogs.rematch
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

/** A match with its rematches, and the recap of each match. */
class SeriesTest : EngineTest() {

    private val toTen = MatchOptions(turnTracking = true, winRule = WinRule(WinMode.TARGET_SCORE, 10))

    @Test
    fun rematchStaysInTheSeriesAndKeepsSeatIds() {
        val first = engine.newSession(2, 0, "Catan", toTen)
        val second = first.apply(first.rematch(sameSeries = true))
        val third = second.apply(second.rematch(sameSeries = true))
        assertNotEquals(first.id, second.id)
        assertEquals(first.id, third.seriesId)
        assertEquals(first.players.map { it.id }, third.players.map { it.id })
        assertEquals(first.id(0), third.activePlayerId)
        // The same game from Home starts a series of its own.
        val fresh = third.apply(third.rematch())
        assertNull(fresh.seriesId)
        assertEquals(fresh.players[0].id, fresh.activePlayerId)
    }

    @Test
    fun winsAndPointsAddUpAcrossRematches() {
        val fresh = engine.newSession(2, 0, "Catan", toTen)
        val (a, b) = fresh.players.map { it.id }
        fun win(winner: String, loser: String, points: Int) = arrayOf<GameAction>(
            GameAction.SetValue(loser, CounterTarget.Primary, points), GameAction.SetValue(winner, CounterTarget.Primary, 10),
        )
        val first = fresh.apply(*win(a, b, 7)).copy(timestamp = 1)
        val second = first.apply(first.rematch(sameSeries = true), *win(b, a, 3)).copy(timestamp = 2)
        val third = second.apply(second.rematch(sameSeries = true), *win(b, a, 1), GameAction.RenamePlayer(b, "Theo")).copy(timestamp = 3)
        val other = fresh.copy(id = "other", timestamp = 4)

        // The table's own state wins over its saved copy.
        val series = seriesOf(third, listOf(second, first, other, third.copy(round = 99)))
        assertEquals(listOf(first.id, second.id, third.id), series.matches.map { it.session.id })
        assertEquals(1, series.matches.last().session.round)
        assertEquals(listOf(b, a), series.seats.map { it.player.id })
        assertEquals("Theo", series.seats[0].player.name)
        assertEquals(listOf(2, 1), series.seats.map { it.wins })
        assertEquals(listOf<Int?>(27, 14), series.seats.map { it.points })
    }

    @Test
    fun lifeTotalsAreNotAddedUp() {
        val s = engine.newSession(2, 40)
        assertEquals(listOf(null, null), seriesOf(s, emptyList()).seats.map { it.points })
    }

    @Test
    fun roundRowsAddUpToTheScore() {
        val fresh = engine.newSession(2, 20)
        val a = fresh.id(0)
        val s = fresh.apply(
            GameAction.Adjust(a, CounterTarget.Primary, -5), GameAction.NextRound, GameAction.NextRound,
            GameAction.Adjust(a, CounterTarget.Primary, 3),
        )
        val rows = s.recapRows()
        assertEquals(listOf(RecapRowKind.START, RecapRowKind.ROUND, RecapRowKind.ROUND, RecapRowKind.ROUND), rows.map { it.kind })
        assertEquals(listOf<Int?>(20, -5, 0, 3), rows.map { it.points[a] })
        assertEquals(s.players[0].primaryScore, rows.sumOf { it.points.getValue(a) })
        assertEquals(emptyList(), fresh.recapRows())
    }

    @Test
    fun setsFramesAndCategoriesHaveTheirOwnRows() {
        val tt = engine.newSession(2, 0, options = MatchOptions(rally = RallyRules(RallySport.TABLE_TENNIS)))
        val set = tt.apply(*Array(11) { GameAction.Play(tt.id(1)) }).recapRows().single()
        assertEquals(RecapRowKind.SET, set.kind)
        assertEquals(mapOf(tt.id(0) to 0, tt.id(1) to 11), set.points)

        val bowling = engine.newSession(1, 0, options = MatchOptions(bowling = BowlingRules()))
        val seat = bowling.id(0)
        val rolled = bowling.apply(*listOf(10, 3, 4, 5).map { GameAction.Play(null, it) }.toTypedArray())
        assertEquals(listOf<Int?>(17, 7, null), rolled.recapRows().map { it.points[seat] })

        val sheet = engine.newSession(2, 0, options = MatchOptions(scoreSheet = ScoreSheets.yahtzee))
        val row = sheet.apply(GameAction.Play(sheet.id(0), 25, key = "full")).recapRows().single()
        assertEquals(RecapRowKind.CATEGORY, row.kind)
        assertEquals(mapOf(sheet.id(0) to 25), row.points)
    }
}
