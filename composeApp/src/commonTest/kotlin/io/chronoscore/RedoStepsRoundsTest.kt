package io.chronoscore

import io.chronoscore.data.Backup
import io.chronoscore.data.BackupCodec
import io.chronoscore.engine.BulkMode
import io.chronoscore.engine.GameAction
import io.chronoscore.engine.outcome
import io.chronoscore.engine.pointsIn
import io.chronoscore.model.CounterTarget
import io.chronoscore.model.DartsRules
import io.chronoscore.model.GameSession
import io.chronoscore.model.Limits
import io.chronoscore.model.MatchOptions
import io.chronoscore.model.WinMode
import io.chronoscore.model.WinRule
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** 1.5: redo, corrections to the match log, tap steps and a round limit. */
class RedoStepsRoundsTest : EngineTest() {

    private fun GameSession.score(seat: Int) = players[seat].primaryScore
    private fun up(s: GameSession, seat: Int, delta: Int) = GameAction.Adjust(s.id(seat), CounterTarget.Primary, delta)

    // Redo

    @Test
    fun redoPutsBackWhatUndoTookBack() {
        val s = engine.newSession(2, 20)
        val played = s.apply(up(s, 0, 5))
        val undone = played.apply(GameAction.Undo)
        assertEquals(20, undone.score(0))
        assertTrue(undone.canRedo)

        val redone = undone.apply(GameAction.Redo)
        assertEquals(25, redone.score(0))
        assertEquals(played.historyLog, redone.historyLog)
        assertFalse(redone.canRedo)
    }

    @Test
    fun redoStepsBackInOrderAndKeepsBatchesTogether() {
        val s = engine.newSession(3, 0)
        val first = s.apply(up(s, 0, 1))
        now += 2_000
        val played = first.apply(GameAction.BulkEdit(s.players.map { it.id }, null, BulkMode.ADD, 10))
        val undone = played.apply(GameAction.Undo, GameAction.Undo)
        assertEquals(listOf(0, 0, 0), undone.players.map { it.primaryScore })

        val one = undone.apply(GameAction.Redo)
        assertEquals(listOf(1, 0, 0), one.players.map { it.primaryScore })
        val both = one.apply(GameAction.Redo)
        assertEquals(listOf(11, 10, 10), both.players.map { it.primaryScore })
        assertEquals(played.historyLog, both.historyLog)
    }

    @Test
    fun aNewChangeClearsRedoButOtherActionsKeepIt() {
        val s = engine.newSession(2, 20)
        val undone = s.apply(up(s, 0, 5), GameAction.Undo)
        // Rotating a seat or renaming it doesn't touch the log, so Redo still applies.
        val kept = undone.apply(GameAction.RotateSeat(s.id(1), 30), GameAction.RenamePlayer(s.id(0), "Mara"))
        assertTrue(kept.canRedo)
        assertEquals(25, kept.apply(GameAction.Redo).score(0))

        val changed = undone.apply(up(s, 1, 1))
        assertFalse(changed.canRedo)
        assertEquals(changed, changed.apply(GameAction.Redo))
        assertFalse(undone.apply(GameAction.ResetScores).canRedo)
    }

    @Test
    fun redoSkipsCountersThatAreGone() {
        val s = engine.newSession(1, 0).let { it.apply(GameAction.AddSubCounter(it.id(0), "VP")) }
        val vp = s.players[0].subCounters.single().id
        val undone = s.apply(GameAction.Adjust(s.id(0), CounterTarget.Sub(vp), 3), GameAction.Undo)
        val removed = undone.apply(GameAction.RemoveSubCounter(s.id(0), vp))
        val redone = removed.apply(GameAction.Redo)
        assertTrue(redone.historyLog.isEmpty())
        assertFalse(redone.canRedo)
    }

    @Test
    fun dartsRedoThrowsTheDartAgain() {
        val g = engine.newSession(2, 0, options = MatchOptions(darts = DartsRules(start = 501)))
        val treble = GameAction.ThrowDart(20, 3)
        val visit = g.apply(treble, treble, treble)
        assertEquals(321, visit.score(0))
        assertEquals(g.id(1), visit.activePlayerId)

        val undone = visit.apply(GameAction.Undo)
        assertEquals(381, undone.score(0))
        assertEquals(g.id(0), undone.activePlayerId)

        val redone = undone.apply(GameAction.Redo)
        assertEquals(321, redone.score(0))
        assertEquals(g.id(1), redone.activePlayerId)
        assertEquals(visit.darts.map { it.segment to it.multiplier }, redone.darts.map { it.segment to it.multiplier })
        assertFalse(redone.canRedo)
        assertFalse(undone.apply(GameAction.ThrowDart(1)).canRedo)
    }

    // Log corrections

    @Test
    fun editingAnEntryMovesTheCounterAndLaterEntries() {
        val s = engine.newSession(2, 20)
        val first = s.apply(up(s, 0, 5))
        now += 2_000
        val played = first.apply(up(s, 1, 4))
        now += 2_000
        val log = played.apply(up(s, 0, 3))
        val a = log.historyLog[0]
        assertEquals(28, log.score(0))

        val edited = log.apply(GameAction.EditEntry(a.id, 2))
        assertEquals(25, edited.score(0))
        assertEquals(listOf(2, 4, 3), edited.historyLog.map { it.delta })
        // Seat 0's later entry ends 3 lower; seat 1's is untouched.
        assertEquals(listOf(22, 24, 25), edited.historyLog.map { it.resultingValue })
    }

    @Test
    fun editingToZeroDeletesTheEntry() {
        val s = engine.newSession(1, 20)
        val first = s.apply(up(s, 0, 5))
        now += 2_000
        val log = first.apply(up(s, 0, 3))

        val deleted = log.apply(GameAction.EditEntry(log.historyLog[0].id, 0))
        assertEquals(23, deleted.score(0))
        assertEquals(listOf(3), deleted.historyLog.map { it.delta })
        assertEquals(23, deleted.historyLog.single().resultingValue)
        // An unknown entry changes nothing.
        assertEquals(deleted, deleted.apply(GameAction.EditEntry("nope", 7)))
    }

    @Test
    fun correctingCommanderDamageKeepsTheLifeLossInStep() {
        val s = engine.newSession(2, 40, options = MatchOptions(mtgExtras = true))
        val hit = s.apply(GameAction.Adjust(s.id(0), CounterTarget.Commander(s.id(1)), 6))
        assertEquals(34, hit.score(0))
        val damage = hit.historyLog.first { it.target is CounterTarget.Commander }

        val fixed = hit.apply(GameAction.EditEntry(damage.id, 4))
        assertEquals(36, fixed.score(0))
        assertEquals(4, fixed.players[0].commanderDamage[s.id(1)])
        assertEquals(listOf(4, -4), fixed.historyLog.map { it.delta })

        val gone = hit.apply(GameAction.EditEntry(damage.id, 0))
        assertEquals(40, gone.score(0))
        assertTrue(gone.historyLog.isEmpty())
        assertTrue(gone.players[0].commanderDamage.isEmpty())
    }

    @Test
    fun roundPointsFollowAnEditedEntry() {
        val s = engine.newSession(2, 0, options = MatchOptions(sheetMode = true))
            .let { it.apply(GameAction.SetRoundPoints(it.id(0), 1, 10)) }
        val edited = s.apply(GameAction.EditEntry(s.historyLog.single().id, 7))
        assertEquals(7, edited.pointsIn(1, s.id(0)))
        assertEquals(7, edited.score(0))
    }

    @Test
    fun dartsEntriesCantBeEdited() {
        val g = engine.newSession(2, 0, options = MatchOptions(darts = DartsRules(start = 501)))
            .apply(GameAction.ThrowDart(20, 3))
        assertEquals(g, g.apply(GameAction.EditEntry(g.historyLog.single().id, 1)))
    }

    @Test
    fun anEditClearsRedo() {
        val s = engine.newSession(1, 0)
        val first = s.apply(up(s, 0, 5))
        now += 2_000
        val undone = first.apply(up(s, 0, 1), GameAction.Undo)
        assertTrue(undone.canRedo)
        assertFalse(undone.apply(GameAction.EditEntry(first.historyLog.single().id, 2)).canRedo)
    }

    // Tap steps

    @Test
    fun stepsAreSetPerCounterAndClamped() {
        val s = engine.newSession(2, 0).let { it.apply(GameAction.AddSubCounter(it.id(0), "VP")) }
        val r = s.apply(
            GameAction.SetStep(s.players.map { it.id }, null, 10),
            GameAction.SetStep(s.players.map { it.id }, "vp", 5),
        )
        assertEquals(listOf(10, 10), r.players.map { it.scoreStep })
        // Only the seat with a VP counter gets the VP step.
        assertEquals(5, r.players[0].subCounters.single().step)
        assertTrue(r.players[1].subCounters.isEmpty())
        assertEquals(5, r.players[0].stepOf(CounterTarget.Sub(r.players[0].subCounters.single().id)))

        val clamped = r.apply(GameAction.SetStep(listOf(s.id(0)), null, 0), GameAction.SetStep(listOf(s.id(1)), null, 5_000))
        assertEquals(listOf(1, Limits.MAX_STEP), clamped.players.map { it.scoreStep })
    }

    @Test
    fun stepsCarryOverIntoTheSameGameOnly() {
        val s = engine.newSession(2, 0, gameName = "Uno").let { it.apply(GameAction.SetStep(it.players.map { p -> p.id }, null, 10)) }
        val rematch = s.apply(GameAction.NewGame(2, 0, gameName = "uno"))
        assertEquals(listOf(10, 10), rematch.players.map { it.scoreStep })
        val other = s.apply(GameAction.NewGame(2, 0, gameName = "Catan"))
        assertEquals(listOf(1, 1), other.players.map { it.scoreStep })
    }

    @Test
    fun backupImportClampsSteps() {
        val s = engine.newSession(1, 0).let { it.copy(players = it.players.map { p -> p.copy(scoreStep = 50_000) }) }
        val back = BackupCodec.decode(BackupCodec.encode(Backup(sessions = listOf(s))))
        assertEquals(Limits.MAX_STEP, back.sessions.single().players.single().scoreStep)
    }

    // Round limit

    @Test
    fun roundLimitEndsTheMatchOnceTheLastRoundIsPlayed() {
        val options = MatchOptions(turnTracking = true, winRule = WinRule(roundLimit = 2))
        val s = engine.newSession(2, 0, options = options)
        val scored = s.apply(up(s, 0, 5), up(s, 1, 3))
        // Round 1: seats 0, 1; round 2: seats 0, 1.
        val lastTurn = scored.apply(GameAction.NextTurn, GameAction.NextTurn, GameAction.NextTurn)
        assertEquals(2, lastTurn.round)
        assertFalse(lastTurn.outcome().finished)

        val over = lastTurn.apply(GameAction.NextTurn)
        assertTrue(over.roundLimitReached)
        assertEquals(listOf(s.id(0)), over.outcome().winners)

        // Going back a turn reopens the last round.
        assertFalse(over.apply(GameAction.PreviousTurn).outcome().finished)
    }

    @Test
    fun roundLimitCanCrownTheLowestScore() {
        val options = MatchOptions(sheetMode = true, winRule = WinRule(WinMode.NONE, lowestWins = true, roundLimit = 1))
        val s = engine.newSession(3, 0, options = options).let {
            it.apply(GameAction.SetRoundPoints(it.id(0), 1, 9), GameAction.SetRoundPoints(it.id(1), 1, 2), GameAction.SetRoundPoints(it.id(2), 1, 4))
        }
        assertFalse(s.outcome().finished)
        assertEquals(listOf(s.id(1)), s.apply(GameAction.NextRound).outcome().winners)
    }

    @Test
    fun aTargetReachedBeforeTheRoundLimitStillEndsTheMatch() {
        val options = MatchOptions(winRule = WinRule(WinMode.TARGET_SCORE, 10, roundLimit = 5))
        val s = engine.newSession(2, 0, options = options)
        val won = s.apply(up(s, 1, 10))
        assertTrue(won.outcome().finished)
        assertEquals(listOf(s.id(1)), won.outcome().winners)
    }

    @Test
    fun roundLimitIsClampedAndDartsIgnoreIt() {
        val s = engine.newSession(2, 0, options = MatchOptions(winRule = WinRule(roundLimit = 0)))
        assertEquals(1, s.options.winRule.roundLimit)
        val darts = engine.newSession(2, 0, options = MatchOptions(winRule = WinRule(roundLimit = 3), darts = DartsRules()))
        assertNull(darts.options.winRule.roundLimit)
        assertFalse(darts.copy(round = 9).roundLimitReached)
    }
}
