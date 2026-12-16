package io.chronoscore

import io.chronoscore.data.sanitized
import io.chronoscore.engine.GameAction
import io.chronoscore.engine.outcome
import io.chronoscore.engine.sheetState
import io.chronoscore.model.GameSession
import io.chronoscore.model.MatchOptions
import io.chronoscore.model.ScoreSheet
import io.chronoscore.model.ScoreSheets
import io.chronoscore.model.SheetCategory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Score sheets by category: Yahtzee, 7 Wonders and sheets of your own. */
class ScoreSheetTest : EngineTest() {

    private fun sheet(s: ScoreSheet, players: Int = 2) = engine.newSession(players, 40, options = MatchOptions(scoreSheet = s))

    private fun GameSession.score(seat: Int, key: String, value: Int) = apply(GameAction.Play(id(seat), value, key = key))

    private fun GameSession.line(seat: Int) = sheetState()!!.lines.getValue(id(seat))

    @Test
    fun startsAtZeroWithoutTurns() {
        val g = sheet(ScoreSheets.yahtzee)
        assertEquals(listOf(0, 0), g.players.map { it.primaryScore })
        assertFalse(g.options.turnTracking)
        assertTrue(g.scoredByPlays)
    }

    @Test
    fun upperBonusAtSixtyThree() {
        // Three of each face: 3 + 6 + 9 + 12 + 15 + 18 = 63.
        val g = (1..6).fold(sheet(ScoreSheets.yahtzee)) { s, face -> s.score(0, "up$face", face * 3) }
        assertEquals(63, g.line(0).upperSum)
        assertEquals(35, g.line(0).bonus)
        assertEquals(98, g.players[0].primaryScore)
        // One short of 63 loses it.
        val short = g.score(0, "up1", 2)
        assertEquals(0, short.line(0).bonus)
        assertEquals(62, short.players[0].primaryScore)
    }

    @Test
    fun fixedBoxesTakeOnlyTheirValues() {
        val g = sheet(ScoreSheets.yahtzee)
        assertTrue(g.score(0, "full", 20).plays.isEmpty())
        assertEquals(25, g.score(0, "full", 25).players[0].primaryScore)
        // Ones count in ones: 7 isn't a possible score.
        assertTrue(g.score(0, "up1", 7).plays.isEmpty())
        // An unknown box is refused.
        assertTrue(g.score(0, "nope", 3).plays.isEmpty())
    }

    @Test
    fun clearAndUndo() {
        val g = sheet(ScoreSheets.sevenWonders).score(0, "science", 18)
        val cleared = g.apply(GameAction.Play(g.id(0), 0, key = "science", cleared = true))
        assertNull(cleared.line(0).values["science"])
        assertEquals(0, cleared.players[0].primaryScore)
        assertEquals(18, cleared.apply(GameAction.Undo).players[0].primaryScore)
        // Clearing an empty box does nothing.
        assertEquals(cleared.plays.size, cleared.apply(GameAction.Play(g.id(0), 0, key = "science", cleared = true)).plays.size)
    }

    @Test
    fun militaryCanBeNegative() {
        val g = sheet(ScoreSheets.sevenWonders).score(0, "military", -6)
        assertEquals(-6, g.players[0].primaryScore)
    }

    @Test
    fun aFullSheetEndsTheMatch() {
        val small = ScoreSheet("Quick", listOf(SheetCategory("a", "A"), SheetCategory("b", "B")))
        val g = sheet(small).score(0, "a", 5).score(0, "b", 5).score(1, "a", 3)
        assertFalse(g.outcome().finished)
        assertEquals(2, g.round)
        val done = g.score(1, "b", 9)
        assertTrue(done.outcome().finished)
        assertEquals(listOf(done.id(1)), done.outcome().winners)
        // A full sheet can still be corrected.
        val fixed = done.score(0, "b", 8)
        assertEquals(listOf(done.id(0)), fixed.outcome().winners)
    }

    @Test
    fun lowestTotalWins() {
        val golf = ScoreSheet("Golf", listOf(SheetCategory("h1", "Hole 1")), lowestWins = true)
        val g = sheet(golf).score(0, "h1", 4).score(1, "h1", 3)
        assertEquals(listOf(g.id(1)), g.outcome().winners)
    }

    @Test
    fun editingTheSheetKeepsTheBoxes() {
        val mine = ScoreSheets.custom()
        val g = sheet(mine).score(0, "c1", 10).score(0, "c2", 4)
        // Rename the first category and remove the second: c1's box stays, c2's goes.
        val edited = mine.copy(categories = listOf(mine.categories[0].copy(name = "Opening"), mine.categories[2]))
        val after = g.apply(GameAction.SetOptions(g.options.copy(scoreSheet = edited)))
        assertEquals(10, after.players[0].primaryScore)
        assertEquals(setOf("c1"), after.line(0).values.keys)
    }

    @Test
    fun sheetSurvivesABackup() {
        val g = sheet(ScoreSheets.yahtzee).score(0, "chance", 22)
        val restored = g.sanitized()!!
        assertEquals(g.plays, restored.plays)
        assertEquals(ScoreSheets.yahtzee, restored.options.scoreSheet)
    }

    @Test
    fun aSportTakesPrecedence() {
        val o = MatchOptions(scoreSheet = ScoreSheets.yahtzee, bowling = io.chronoscore.model.BowlingRules())
        assertNull(engine.newSession(2, 0, options = o).options.scoreSheet)
    }
}
