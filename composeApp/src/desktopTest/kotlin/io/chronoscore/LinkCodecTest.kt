package io.chronoscore

import io.chronoscore.engine.GameAction
import io.chronoscore.engine.GameEngine
import io.chronoscore.party.Frames
import io.chronoscore.party.GuestCommand
import io.chronoscore.party.GuestLink
import io.chronoscore.party.GuestMessage
import io.chronoscore.party.HostMessage
import io.chronoscore.party.LinkCodec
import io.chronoscore.party.PartyRoom
import io.chronoscore.viewmodel.GameViewModel
import kotlinx.coroutines.Dispatchers
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The Bluetooth wire format: what the Android host sends and reads. */
class LinkCodecTest {
    private fun tableMessage(players: Int): HostMessage {
        val vm = GameViewModel(null, Dispatchers.Unconfined, GameEngine()).also { it.dispatch(GameAction.NewGame(players, 40)) }
        val room = PartyRoom({ vm.session.value }, vm::dispatch)
        val link = GuestLink(room)
        link.receive(GuestMessage.Join(room.key, "Ada"))
        return link.update(vm.session.value)!!
    }

    private fun join(frames: List<ByteArray>): Pair<ByteArray, Boolean> {
        val joiner = Frames.Joiner()
        return frames.map(joiner::add).last()!!
    }

    @Test
    fun aTableGoesOutCompressedAndComesBackWhole() {
        val table = tableMessage(8)
        val frames = LinkCodec.frames(table, frameSize = 20)
        assertTrue(frames.all { it.size <= 20 && it[0].toInt() and Frames.DEFLATED != 0 })
        val (bytes, deflated) = join(frames)
        assertEquals(table, LinkCodec.hostMessage(bytes, deflated))
        // Smaller than the JSON it carries.
        val json = io.chronoscore.party.PartyJson.encodeToString(HostMessage.serializer(), table)
        assertTrue(frames.sumOf { it.size - 1 } < json.length / 2, "compressed to ${frames.sumOf { it.size - 1 }} of ${json.length}")
    }

    @Test
    fun shortMessagesGoAsTheyAre() {
        val frames = LinkCodec.frames(HostMessage.Bye("closed"), frameSize = 185)
        assertEquals(1, frames.size)
        assertEquals(Frames.LAST, frames.single()[0].toInt())
    }

    @Test
    fun guestMessagesReadPlainOrCompressed() {
        val act = GuestMessage.Act(GuestCommand.Adjust(-3))
        val json = """{"type":"act","command":{"type":"adjust","delta":-3}}""".encodeToByteArray()
        assertEquals(act, LinkCodec.guestMessage(json, deflated = false))
        assertEquals(act, LinkCodec.guestMessage(LinkCodec.deflate(json), deflated = true))
        assertNull(LinkCodec.guestMessage("not json".encodeToByteArray(), deflated = false))
        assertNull(LinkCodec.guestMessage(byteArrayOf(1, 2, 3, 4), deflated = true))
    }

    @Test
    fun aMessageThatWouldUnpackPastTheLimitIsDropped() {
        // A few hundred bytes that would unpack to megabytes.
        val bomb = LinkCodec.deflate(ByteArray(4 * 1024 * 1024))
        assertTrue(bomb.size < 10_000)
        assertNull(LinkCodec.inflate(bomb))
    }
}
