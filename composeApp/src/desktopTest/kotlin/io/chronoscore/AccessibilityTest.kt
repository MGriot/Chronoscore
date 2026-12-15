package io.chronoscore

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.test.isHeading
import io.chronoscore.engine.GameAction
import io.chronoscore.engine.GameEngine
import io.chronoscore.model.DartsGame
import io.chronoscore.model.DartsRules
import io.chronoscore.model.MatchOptions
import io.chronoscore.ui.App
import io.chronoscore.ui.dialogs.OptionsDialog
import io.chronoscore.ui.theme.ChronoscoreTheme
import io.chronoscore.viewmodel.ThemeMode
import io.chronoscore.viewmodel.GameViewModel
import kotlinx.coroutines.Dispatchers
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What a screen reader (TalkBack) finds on the table and in the dialogs. */
@OptIn(ExperimentalTestApi::class)
class AccessibilityTest {

    private fun table(players: Int = 2, options: MatchOptions = MatchOptions()) =
        GameViewModel(null, Dispatchers.Unconfined, GameEngine()).also { vm ->
            vm.dispatch(GameAction.NewGame(players, 40, options = options))
            val ids = vm.session.value.players.map { it.id }
            listOf("Mara", "Theo", "Priya", "Jonas").take(players).forEachIndexed { i, n -> vm.dispatch(GameAction.RenamePlayer(ids[i], n)) }
        }

    private val customActions = SemanticsMatcher.keyIsDefined(SemanticsActions.CustomActions)

    @Test
    fun iconButtonsShowTheirLabelOnLongPress() = runComposeUiTest {
        setContent { App(table()) }
        onNodeWithContentDescription("Match log").performTouchInput { longClick() }
        waitForIdle()
        // The label shows as text next to the icon, not only to screen readers.
        onNodeWithText("Match log").assertExists()
    }

    @Test
    fun iconButtonsStillActOnATap() = runComposeUiTest {
        val vm = table()
        setContent { App(vm) }
        vm.dispatch(GameAction.Adjust(vm.session.value.players[0].id, io.chronoscore.model.CounterTarget.Primary, 5))
        waitForIdle()
        onNodeWithContentDescription("Undo").performClick()
        waitForIdle()
        assertEquals(40, vm.session.value.players[0].primaryScore)
    }

    @Test
    fun seatReadsAsOneLineWithActions() = runComposeUiTest {
        val vm = table()
        setContent { App(vm) }
        val seat = onNodeWithContentDescription("Mara, 40", substring = true)
        val actions = seat.fetchSemanticsNode().config[SemanticsActions.CustomActions]
        assertEquals(listOf("Add 1", "Subtract 1", "Enter a value", "Edit Mara"), actions.map { it.label })
        // The "Add 1" action changes the score like a tap on the right half.
        actions.first().action()
        waitForIdle()
        assertEquals(41, vm.session.value.players[0].primaryScore)
        onNodeWithContentDescription("Mara, 41", substring = true).assertExists()
    }

    @Test
    fun scoreHalvesAreNamedButtons() = runComposeUiTest {
        val vm = table()
        setContent { App(vm) }
        onNodeWithContentDescription("Subtract 1 from Theo").performSemanticsAction(SemanticsActions.OnClick)
        waitForIdle()
        assertEquals(39, vm.session.value.players[1].primaryScore)
        onNodeWithContentDescription("Add 1 to Theo").assertExists()
    }

    @Test
    fun turnAndDealerAreSpoken() = runComposeUiTest {
        val vm = table(options = MatchOptions(turnTracking = true, rotateDealer = true))
        setContent { App(vm) }
        // The dealer deals and the seat after them opens the round.
        onNodeWithContentDescription("Mara, 40, their turn").assertExists()
        onNodeWithContentDescription("Theo, 40, deals this round").assertExists()
    }

    @Test
    fun dartKeysSayTheRing() = runComposeUiTest {
        val vm = table(options = MatchOptions(darts = DartsRules(DartsGame.X01, start = 501)))
        setContent { App(vm) }
        onNodeWithContentDescription("Single 20", substring = true).assertExists()
        onNodeWithText("Treble").performClick()
        onNodeWithText("Treble").assertIsSelected()
        onNodeWithContentDescription("Treble 20", substring = true).performSemanticsAction(SemanticsActions.OnClick)
        waitForIdle()
        assertEquals(441, vm.session.value.players[0].primaryScore)
    }

    @Test
    fun dialogsHaveHeadingsAndSwitches() = runComposeUiTest {
        setContent { ChronoscoreTheme(ThemeMode.DARK) { OptionsDialog(MatchOptions(), {}, {}) } }
        assertTrue(onAllNodes(isHeading()).fetchSemanticsNodes().size >= 2, "title and section labels are headings")
        // A switch row is one toggle that carries its title.
        val toggles = onAllNodes(isToggleable()).fetchSemanticsNodes()
        assertTrue(toggles.isNotEmpty())
        val named = toggles.map { node ->
            node.config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }.orEmpty()
        }
        assertTrue(named.any { "Turn tracker" in it }, "toggles: $named")
    }
}
