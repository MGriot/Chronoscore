package io.chronoscore

import io.chronoscore.engine.GameAction
import io.chronoscore.model.TeamMember
import io.chronoscore.ui.SeatNames
import io.chronoscore.ui.withStoredNames
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

class SeatNamesTest {
    private val italian = SeatNames("Giocatore \u0000", "Squadra \u0000")

    @Test
    fun defaultNamesShowInTheLanguageAndGoBack() {
        assertEquals("Giocatore 3", italian.shown("Player 3"))
        assertEquals("Squadra 12", italian.shown("Team 12"))
        assertEquals("Player 3", italian.stored("Giocatore 3"))
        assertEquals("Team 12", italian.stored("Squadra 12"))
    }

    @Test
    fun typedNamesStayAsTheyAre() {
        assertEquals("Mara", italian.shown("Mara"))
        assertEquals("Player Three", italian.shown("Player Three"))
        assertEquals("Giocatore tre", italian.stored("Giocatore tre"))
        assertEquals("Mara", italian.stored("Mara"))
    }

    @Test
    fun actionsCarryTheStoredNames() {
        assertEquals(GameAction.RenamePlayer("p", "Player 2"), GameAction.RenamePlayer("p", "Giocatore 2 ").withStoredNames(italian))
        val members = GameAction.SetTeamMembers("t", listOf(TeamMember("Giocatore 1"), TeamMember("Ana"))).withStoredNames(italian)
        assertEquals(listOf("Player 1", "Ana"), (members as GameAction.SetTeamMembers).members.map { it.name })
        val other = GameAction.NextRound
        assertSame(other, other.withStoredNames(italian))
    }

    @Test
    fun englishChangesNothing() {
        val english = SeatNames("Player \u0000", "Team \u0000")
        assertTrue(english.isEnglish)
        val action = GameAction.RenamePlayer("p", "Player 2 ")
        assertSame(action, action.withStoredNames(english))
    }
}
