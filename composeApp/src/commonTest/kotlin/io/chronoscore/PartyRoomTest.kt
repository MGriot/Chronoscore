package io.chronoscore

import io.chronoscore.engine.GameAction
import io.chronoscore.engine.GameEngine
import io.chronoscore.model.DartsGame
import io.chronoscore.model.DartsRules
import io.chronoscore.model.MatchOptions
import io.chronoscore.party.GuestCommand
import io.chronoscore.party.JoinResult
import io.chronoscore.party.PartyJson
import io.chronoscore.party.PartyRoom
import io.chronoscore.party.Refusal
import io.chronoscore.viewmodel.GameViewModel
import kotlinx.coroutines.Dispatchers
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PartyRoomTest {

    private fun table(players: Int = 3, options: MatchOptions = MatchOptions()) =
        GameViewModel(null, Dispatchers.Unconfined, GameEngine()).also { it.dispatch(GameAction.NewGame(players, 40, options = options)) }

    private fun room(vm: GameViewModel) = PartyRoom({ vm.session.value }, vm::dispatch)

    private fun PartyRoom.joined(name: String = "Mara"): PartyRoom.Guest =
        assertIs<JoinResult.Joined>(join(key, name)).guest

    private val GameViewModel.seats get() = session.value.players.map { it.id }

    @Test
    fun joiningNeedsTheKeyAndAnOpenRoom() {
        val room = room(table())
        assertEquals(JoinResult.Refused(Refusal.WRONG_KEY), room.join("not-the-key", "Mara"))
        room.joined()
        room.setLocked(true)
        assertEquals(JoinResult.Refused(Refusal.LOCKED), room.join(room.key, "Theo"))
        assertEquals(1, room.guests.value.size)
    }

    @Test
    fun theRoomFillsUp() {
        val room = room(table())
        repeat(PartyRoom.MAX_GUESTS) { room.joined("G$it") }
        assertEquals(JoinResult.Refused(Refusal.FULL), room.join(room.key, "One more"))
    }

    @Test
    fun aGuestChangesOnlyTheSeatTheyClaimed() {
        val vm = table()
        val room = room(vm)
        val mara = room.joined(name = "")
        // Watching: nothing to change yet.
        assertEquals(Refusal.NO_SEAT, room.act(mara.token, GuestCommand.Adjust(5)))
        assertNull(room.claim(mara.token, vm.seats[1]))
        assertNull(room.act(mara.token, GuestCommand.Adjust(-7)))
        assertNull(room.act(mara.token, GuestCommand.Rename("  Mara\n")))
        val players = vm.session.value.players
        assertEquals(listOf(40, 33, 40), players.map { it.primaryScore })
        assertEquals("Mara", players[1].name)
        assertEquals("Mara", room.guests.value.single().name)
        // It went through the host's log, so the host can undo it.
        vm.dispatch(GameAction.Undo)
        assertEquals(40, vm.session.value.players[1].primaryScore)
    }

    @Test
    fun oneGuestPerSeat() {
        val vm = table()
        val room = room(vm)
        val mara = room.joined("Mara")
        val theo = room.joined("Theo")
        assertNull(room.claim(mara.token, vm.seats[0]))
        assertEquals(Refusal.SEAT_TAKEN, room.claim(theo.token, vm.seats[0]))
        assertEquals(Refusal.NO_SUCH_SEAT, room.claim(theo.token, "nope"))
        assertEquals(listOf(vm.seats[0]), room.updateFor(theo.token)!!.you.taken)
        // Mara goes back to watching and the seat is free again.
        assertNull(room.claim(mara.token, null))
        assertNull(room.claim(theo.token, vm.seats[0]))
    }

    @Test
    fun countersAreTheSeatsOwn() {
        val vm = table()
        val room = room(vm)
        vm.dispatch(GameAction.AddSubCounter(vm.seats[0], "Poison"))
        vm.dispatch(GameAction.AddSubCounter(vm.seats[1], "Poison"))
        val theirs = vm.session.value.players[1].subCounters.single().id
        val mine = vm.session.value.players[0].subCounters.single().id
        val mara = room.joined()
        room.claim(mara.token, vm.seats[0])
        assertEquals(Refusal.NO_SUCH_COUNTER, room.act(mara.token, GuestCommand.Adjust(1, counter = theirs)))
        assertNull(room.act(mara.token, GuestCommand.SetValue(3, counter = mine)))
        assertEquals(listOf(3, 0), vm.session.value.players.take(2).map { it.subCounters.single().value })
    }

    @Test
    fun endTurnOnlyOnYourTurnAndOnlyOnce() {
        val vm = table(options = MatchOptions(turnTracking = true))
        val room = room(vm)
        val first = vm.session.value.activePlayerId!!
        val second = vm.seats.first { it != first }
        val mara = room.joined()
        room.claim(mara.token, second)
        assertEquals(Refusal.NOT_YOUR_TURN, room.act(mara.token, GuestCommand.EndTurn))
        val theo = room.joined("Theo")
        room.claim(theo.token, first)
        assertNull(room.act(theo.token, GuestCommand.EndTurn))
        val after = vm.session.value.activePlayerId
        // A second tap that arrives late can't pass Mara's turn on.
        vm.dispatch(GameAction.EndTurnOf(first))
        assertEquals(after, vm.session.value.activePlayerId)
        assertTrue(after != first)
    }

    @Test
    fun gamesScoredByPlaysAreScoredOnTheHost() {
        val vm = table(players = 2, options = MatchOptions(turnTracking = true, darts = DartsRules(DartsGame.X01)))
        val room = room(vm)
        val mara = room.joined()
        room.claim(mara.token, vm.seats[0])
        assertEquals(Refusal.HOST_SCORES, room.act(mara.token, GuestCommand.Adjust(-60)))
        assertEquals(false, room.updateFor(mara.token)!!.table.guestsScore)
        // A name is still theirs to set.
        assertNull(room.act(mara.token, GuestCommand.Rename("Mara")))
    }

    @Test
    fun removedGuestsAndRemovedSeats() {
        val vm = table()
        val room = room(vm)
        val mara = room.joined()
        room.claim(mara.token, vm.seats[2])
        vm.dispatch(GameAction.RemovePlayer(vm.seats[2]))
        // The seat left the table: Mara watches again.
        assertNull(room.updateFor(mara.token)!!.you.seat)
        assertEquals(Refusal.NO_SEAT, room.act(mara.token, GuestCommand.Adjust(1)))
        room.remove(mara.id)
        assertNull(room.updateFor(mara.token))
        assertEquals(Refusal.UNKNOWN_GUEST, room.act(mara.token, GuestCommand.Adjust(1)))
    }

    @Test
    fun commandsReadFromTheGuestPage() {
        // The exact JSON the guest page sends.
        val adjust = PartyJson.decodeFromString(GuestCommand.serializer(), """{"type":"adjust","delta":-3}""")
        assertEquals(GuestCommand.Adjust(-3), adjust)
        assertEquals(GuestCommand.EndTurn, PartyJson.decodeFromString(GuestCommand.serializer(), """{"type":"end_turn"}"""))
        assertEquals(GuestCommand.SetValue(7, "c1"), PartyJson.decodeFromString(GuestCommand.serializer(), """{"type":"set","value":7,"counter":"c1"}"""))
    }

    @Test
    fun namesFromPhonesAreCleaned() {
        assertEquals("Mara", PartyRoom.cleanName("  Mara\u0007 "))
        assertEquals(20, PartyRoom.cleanName("x".repeat(50)).length)
        assertTrue(PartyRoom.sameSecret("abc", "abc"))
        assertTrue(!PartyRoom.sameSecret("abc", "abd"))
    }
}
