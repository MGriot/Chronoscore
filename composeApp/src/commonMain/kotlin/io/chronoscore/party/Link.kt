package io.chronoscore.party

import io.chronoscore.model.GameSession
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * A guest's own connection to the table (Bluetooth): one message stream each way instead of
 * HTTP requests. The guest page speaks the same messages, see party.html.
 */

/** What a guest sends over their own connection. */
@Serializable
sealed interface GuestMessage {
    /** Joins with the room [key], or comes back with the [token] of an earlier join. */
    @Serializable
    @SerialName("join")
    data class Join(val key: String, val name: String = "", val token: String? = null) : GuestMessage

    @Serializable
    @SerialName("claim")
    data class Claim(val seat: String? = null, val name: String = "") : GuestMessage

    @Serializable
    @SerialName("act")
    data class Act(val command: GuestCommand) : GuestMessage

    @Serializable
    @SerialName("leave")
    data object Leave : GuestMessage
}

/** What the host sends back. */
@Serializable
sealed interface HostMessage {
    @Serializable
    @SerialName("joined")
    data class Joined(val guest: String, val token: String) : HostMessage

    /** The table after a change, as [GuestUpdate] carries it over Wi-Fi. */
    @Serializable
    @SerialName("table")
    data class Table(val table: TableView, val you: GuestView) : HostMessage

    /** The request [to] ("join", "claim" or "act") was turned down for [error] ([Refusal.code]). */
    @Serializable
    @SerialName("refused")
    data class Refused(val error: String, val to: String) : HostMessage

    @Serializable
    @SerialName("bye")
    data class Bye(val reason: String) : HostMessage
}

/** One guest's connection: turns their messages into room calls and the table into updates. */
class GuestLink(private val room: PartyRoom) {
    /** Set once the guest has joined. */
    var token: String? = null
        private set

    /** Handles one message; the answer to send back, if any. Table updates follow on their own. */
    fun receive(message: GuestMessage): HostMessage? = when (message) {
        is GuestMessage.Join -> {
            val back = message.token?.let(room::guest)
            if (back != null) {
                token = back.token
                HostMessage.Joined(back.id, back.token)
            } else {
                when (val result = room.join(message.key, message.name)) {
                    is JoinResult.Joined -> {
                        token = result.guest.token
                        HostMessage.Joined(result.guest.id, result.guest.token)
                    }
                    is JoinResult.Refused -> HostMessage.Refused(result.refusal.code, "join")
                }
            }
        }
        is GuestMessage.Claim -> {
            val mine = token
            refused(if (mine == null) Refusal.UNKNOWN_GUEST else room.claim(mine, message.seat, message.name), "claim")
        }
        is GuestMessage.Act -> {
            val mine = token
            refused(if (mine == null) Refusal.UNKNOWN_GUEST else room.act(mine, message.command), "act")
        }
        GuestMessage.Leave -> {
            token?.let(room::leave)
            token = null
            null
        }
    }

    /** What this guest should see of [table] now; a goodbye once the host removed them. */
    fun update(table: GameSession): HostMessage? {
        val mine = token ?: return null
        val update = room.updateFor(mine, table) ?: return HostMessage.Bye("removed")
        return HostMessage.Table(update.table, update.you)
    }

    private fun refused(refusal: Refusal?, to: String): HostMessage? = refusal?.let { HostMessage.Refused(it.code, to) }
}

/**
 * Messages cut to fit Bluetooth packets. Each frame starts with one flags byte: [LAST] on the
 * final frame of a message, [DEFLATED] on every frame of a compressed one (zlib).
 */
object Frames {
    const val LAST = 0x01
    const val DEFLATED = 0x02

    /** The largest message a guest or host accepts, reassembled. */
    const val MAX_MESSAGE = 64 * 1024

    fun split(message: ByteArray, frameSize: Int, deflated: Boolean = false): List<ByteArray> {
        val room = (frameSize - 1).coerceAtLeast(1)
        val flags = if (deflated) DEFLATED else 0
        if (message.isEmpty()) return listOf(byteArrayOf((flags or LAST).toByte()))
        return message.indices.step(room).map { start ->
            val end = minOf(start + room, message.size)
            val last = if (end == message.size) LAST else 0
            byteArrayOf((flags or last).toByte()) + message.copyOfRange(start, end)
        }
    }

    /** Puts frames back together; [add] returns each whole message, with whether it is deflated. */
    class Joiner {
        private var buffer = ByteArray(0)

        fun add(frame: ByteArray): Pair<ByteArray, Boolean>? {
            if (frame.isEmpty()) return null
            val flags = frame[0].toInt()
            buffer += frame.copyOfRange(1, frame.size)
            if (buffer.size > MAX_MESSAGE) {
                buffer = ByteArray(0)
                return null
            }
            if (flags and LAST == 0) return null
            val whole = buffer
            buffer = ByteArray(0)
            return whole to (flags and DEFLATED != 0)
        }
    }
}

/** The Bluetooth service of a hosted table: its UUID carries the room id, so a scan finds only this table. */
object PartyBluetooth {
    private const val TAIL = "-6368-726f-6e6f-73636f726521"

    fun serviceUuid(roomId: String): String = roomId.lowercase().padStart(8, '0').take(8) + TAIL

    /** Guests write their messages here. */
    const val TO_HOST = "c5c00001$TAIL"

    /** The host notifies its messages here. */
    const val TO_GUEST = "c5c00002$TAIL"

    /** The join page for browser guests: Web Bluetooth needs HTTPS, so it lives on the project's site. */
    const val JOIN_PAGE = "https://mgriot.github.io/Chronoscore/join/"

    fun joinUrl(room: PartyRoom): String = "$JOIN_PAGE#r=${room.roomId}&k=${room.key}"
}
