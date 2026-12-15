package io.chronoscore

import io.chronoscore.engine.GameAction
import io.chronoscore.engine.GameEngine
import io.chronoscore.party.Frames
import io.chronoscore.party.GuestCommand
import io.chronoscore.party.GuestLink
import io.chronoscore.party.GuestMessage
import io.chronoscore.party.HostMessage
import io.chronoscore.party.PartyBluetooth
import io.chronoscore.party.PartyJson
import io.chronoscore.party.PartyRoom
import io.chronoscore.viewmodel.GameViewModel
import kotlinx.coroutines.Dispatchers
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A guest's own connection (Bluetooth): messages, reconnecting, and frames. */
class GuestLinkTest {
    private val vm = GameViewModel(null, Dispatchers.Unconfined, GameEngine()).also { it.dispatch(GameAction.NewGame(3, 40)) }
    private val room = PartyRoom({ vm.session.value }, vm::dispatch)
    private val seat get() = vm.session.value.players[0]

    @Test
    fun joinClaimWithANameAndPlay() {
        val link = GuestLink(room)
        assertEquals(HostMessage.Refused("unknown_guest", "act"), link.receive(GuestMessage.Act(GuestCommand.Adjust(1))))
        assertEquals(HostMessage.Refused("wrong_key", "join"), link.receive(GuestMessage.Join("nope")))
        val joined = assertIs<HostMessage.Joined>(link.receive(GuestMessage.Join(room.key, "")))
        assertNull(link.receive(GuestMessage.Claim(seat.id, name = " Priya ")))
        assertEquals("Priya", seat.name)
        assertEquals("Priya", room.guests.value.single().name)
        assertNull(link.receive(GuestMessage.Act(GuestCommand.Adjust(-4))))
        assertEquals(36, seat.primaryScore)
        val update = assertIs<HostMessage.Table>(link.update(vm.session.value))
        assertEquals(seat.id, update.you.seat)
        assertEquals(joined.guest, update.you.guest)
    }

    @Test
    fun aDroppedConnectionComesBackToTheSameSeat() {
        val first = GuestLink(room)
        val token = assertIs<HostMessage.Joined>(first.receive(GuestMessage.Join(room.key))).token
        first.receive(GuestMessage.Claim(seat.id))
        // Out of range and back: a new connection with the old token, and the key no longer needed.
        val again = GuestLink(room)
        assertEquals(token, assertIs<HostMessage.Joined>(again.receive(GuestMessage.Join("", token = token))).token)
        assertEquals(1, room.guests.value.size)
        assertEquals(seat.id, assertIs<HostMessage.Table>(again.update(vm.session.value)).you.seat)
    }

    @Test
    fun removedGuestsHearGoodbye() {
        val link = GuestLink(room)
        link.receive(GuestMessage.Join(room.key))
        room.remove(room.guests.value.single().id)
        assertEquals(HostMessage.Bye("removed"), link.update(vm.session.value))
        assertEquals(HostMessage.Refused("unknown_guest", "claim"), link.receive(GuestMessage.Claim(seat.id)))
    }

    @Test
    fun theMessagesThePageSends() {
        val claim = PartyJson.decodeFromString(GuestMessage.serializer(), """{"type":"claim","seat":"s1","name":"Mara"}""")
        assertEquals(GuestMessage.Claim("s1", "Mara"), claim)
        val act = PartyJson.decodeFromString(GuestMessage.serializer(), """{"type":"act","command":{"type":"adjust","delta":2}}""")
        assertEquals(GuestMessage.Act(GuestCommand.Adjust(2)), act)
        val bye = PartyJson.encodeToString(HostMessage.serializer(), HostMessage.Bye("closed"))
        assertEquals("""{"type":"bye","reason":"closed"}""", bye)
    }

    @Test
    fun framesSplitAndJoin() {
        val message = ByteArray(1000) { (it % 251).toByte() }
        val frames = Frames.split(message, frameSize = 20)
        assertEquals(53, frames.size)
        assertTrue(frames.all { it.size <= 20 })
        val joiner = Frames.Joiner()
        val whole = frames.map(joiner::add)
        assertTrue(whole.dropLast(1).all { it == null })
        assertContentEquals(message, whole.last()!!.first)
        assertEquals(false, whole.last()!!.second)
        // A compressed message says so, and an empty one still arrives.
        val deflated = Frames.split(byteArrayOf(1, 2, 3), frameSize = 185, deflated = true)
        assertEquals(true, joiner.add(deflated.single())!!.second)
        assertContentEquals(ByteArray(0), joiner.add(Frames.split(ByteArray(0), 20).single())!!.first)
    }

    @Test
    fun oneHostingAtATime() {
        val wifi = FakeHost(io.chronoscore.party.PartyTransport.WIFI)
        val bluetooth = FakeHost(io.chronoscore.party.PartyTransport.BLUETOOTH)
        val hosting = io.chronoscore.party.PartyHosting(listOf(wifi, bluetooth))
        assertEquals(wifi, hosting.current.value)
        hosting.use(io.chronoscore.party.PartyTransport.BLUETOOTH)
        assertEquals(bluetooth, hosting.current.value)
        assertEquals(1, wifi.stops)
        // Already on it: nothing stops.
        hosting.use(io.chronoscore.party.PartyTransport.BLUETOOTH)
        assertEquals(0, bluetooth.stops)
        hosting.stop()
        assertEquals(1, bluetooth.stops)
        assertTrue(hosting.has(io.chronoscore.party.PartyTransport.WIFI))
    }

    private class FakeHost(override val transport: io.chronoscore.party.PartyTransport) : io.chronoscore.party.PartyHost {
        var stops = 0
        override val state = kotlinx.coroutines.flow.MutableStateFlow<io.chronoscore.party.PartyState>(io.chronoscore.party.PartyState.Off)
        override val room = kotlinx.coroutines.flow.MutableStateFlow<PartyRoom?>(null)
        override fun start() {}
        override fun stop() {
            stops++
        }
        override fun nextNetwork() {}
    }

    @Test
    fun theServiceIdCarriesTheRoom() {
        val uuid = PartyBluetooth.serviceUuid("1a2B3c4D")
        assertEquals("1a2b3c4d-6368-726f-6e6f-73636f726521", uuid)
        assertTrue(Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}").matches(PartyBluetooth.TO_HOST))
        assertTrue(PartyBluetooth.joinUrl(room).startsWith("https://"))
        assertTrue(PartyBluetooth.joinUrl(room).contains("#r=${room.roomId}&k=${room.key}"))
    }
}
