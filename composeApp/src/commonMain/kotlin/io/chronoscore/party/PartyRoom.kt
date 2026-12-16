package io.chronoscore.party

import io.chronoscore.engine.GameAction
import io.chronoscore.model.CounterTarget
import io.chronoscore.model.GameSession
import io.chronoscore.model.Limits
import io.chronoscore.model.Player
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** Why the host turned a guest's request down; [code] is what goes over the wire. */
enum class Refusal(val code: String) {
    WRONG_KEY("wrong_key"),
    LOCKED("locked"),
    FULL("full"),
    UNKNOWN_GUEST("unknown_guest"),
    NO_SUCH_SEAT("no_such_seat"),
    SEAT_TAKEN("seat_taken"),
    NO_SEAT("no_seat"),
    NO_SUCH_COUNTER("no_such_counter"),
    NOT_YOUR_TURN("not_your_turn"),
    HOST_SCORES("host_scores"),
    BAD_NAME("bad_name"),
}

sealed interface JoinResult {
    data class Joined(val guest: PartyRoom.Guest) : JoinResult
    data class Refused(val refusal: Refusal) : JoinResult
}

/**
 * The guests of a hosted table and what each may do. The host stays the only one that changes
 * the match: an accepted guest command becomes a [GameAction] sent through [dispatch], exactly
 * like a tap on the host's screen, so the log, Undo, saving and stats all stay on the host.
 *
 * Safe to call from several threads: the guest list only changes through atomic updates.
 */
class PartyRoom(
    private val session: () -> GameSession,
    private val dispatch: (GameAction) -> Unit,
    /** The secret in the QR code; joining needs it. */
    val key: String = newSecret(),
    /** Short public id of this hosting (8 hex digits): picks the table out of a Bluetooth scan. */
    val roomId: String = newSecret().take(8),
) {
    data class Guest(
        val id: String,
        /** The guest's secret for later requests; never shown on the host. */
        val token: String,
        val name: String,
        /** The seat this guest plays, or null while watching. */
        val seatId: String? = null,
    )

    private val _guests = MutableStateFlow<List<Guest>>(emptyList())
    val guests: StateFlow<List<Guest>> = _guests.asStateFlow()

    private val _locked = MutableStateFlow(false)

    /** A locked room lets nobody new in; guests already in stay. */
    val locked: StateFlow<Boolean> = _locked.asStateFlow()

    fun setLocked(locked: Boolean) {
        _locked.value = locked
    }

    fun join(key: String, name: String): JoinResult {
        if (!sameSecret(key, this.key)) return JoinResult.Refused(Refusal.WRONG_KEY)
        if (_locked.value) return JoinResult.Refused(Refusal.LOCKED)
        val guest = Guest(id = newSecret().take(12), token = newSecret(), name = cleanName(name))
        var added = false
        _guests.update { list ->
            added = list.size < MAX_GUESTS
            if (added) list + guest else list
        }
        return if (added) JoinResult.Joined(guest) else JoinResult.Refused(Refusal.FULL)
    }

    fun guest(token: String): Guest? = _guests.value.firstOrNull { it.token == token }

    /** The seat [guest] plays, if it is still at the table. */
    fun seatOf(guest: Guest, at: GameSession = session()): Player? = guest.seatId?.let(at::player)

    /**
     * Takes [seatId] for the guest, or with null goes back to watching. A [name] typed on the
     * guest's phone also renames the seat and the guest.
     */
    fun claim(token: String, seatId: String?, name: String = ""): Refusal? {
        val table = session()
        if (seatId != null && table.player(seatId) == null) return Refusal.NO_SUCH_SEAT
        var refusal: Refusal? = null
        _guests.update { list ->
            refusal = when {
                list.none { it.token == token } -> Refusal.UNKNOWN_GUEST
                seatId != null && list.any { it.token != token && it.seatId == seatId } -> Refusal.SEAT_TAKEN
                else -> null
            }
            if (refusal != null) list else list.map { if (it.token == token) it.copy(seatId = seatId) else it }
        }
        val typed = cleanName(name)
        if (refusal == null && seatId != null && typed.isNotEmpty() && session().player(seatId)?.name != typed) {
            act(token, GuestCommand.Rename(typed))
        }
        return refusal
    }

    /** Checks [command] against the guest's seat and, if allowed, applies it. */
    fun act(token: String, command: GuestCommand): Refusal? {
        val guest = guest(token) ?: return Refusal.UNKNOWN_GUEST
        val table = session()
        val seat = seatOf(guest, table) ?: return Refusal.NO_SEAT
        val action = when (command) {
            is GuestCommand.Adjust -> {
                if (table.scoredByPlays) return Refusal.HOST_SCORES
                val target = target(seat, command.counter) ?: return Refusal.NO_SUCH_COUNTER
                GameAction.Adjust(seat.id, target, command.delta.coerceIn(-Limits.MAX_VALUE, Limits.MAX_VALUE))
            }
            is GuestCommand.SetValue -> {
                if (table.scoredByPlays) return Refusal.HOST_SCORES
                val target = target(seat, command.counter) ?: return Refusal.NO_SUCH_COUNTER
                GameAction.SetValue(seat.id, target, command.value.coerceIn(Limits.MIN_VALUE, Limits.MAX_VALUE))
            }
            GuestCommand.EndTurn -> {
                if (table.options.darts != null || !table.options.turnTracking || table.activePlayerId != seat.id) {
                    return Refusal.NOT_YOUR_TURN
                }
                // Checked again inside the engine, so two quick taps pass the turn only once.
                GameAction.EndTurnOf(seat.id)
            }
            is GuestCommand.Rename -> {
                val name = cleanName(command.name).ifEmpty { return Refusal.BAD_NAME }
                // The host's guest list goes by the same name.
                _guests.update { list -> list.map { if (it.token == token) it.copy(name = name) else it } }
                GameAction.RenamePlayer(seat.id, name)
            }
        }
        dispatch(action)
        return null
    }

    fun leave(token: String) {
        _guests.update { list -> list.filterNot { it.token == token } }
    }

    /** The host sends a guest away; their page says so and stops. */
    fun remove(guestId: String) {
        _guests.update { list -> list.filterNot { it.id == guestId } }
    }

    /** What [token]'s guest sees now, or null if they are no longer in the room. */
    fun updateFor(token: String, table: GameSession = session()): GuestUpdate? {
        val all = _guests.value
        val me = all.firstOrNull { it.token == token } ?: return null
        val seat = seatOf(me, table)?.id
        return GuestUpdate(
            table = table.tableView(),
            you = GuestView(
                guest = me.id,
                name = me.name,
                seat = seat,
                taken = all.filter { it.token != token }.mapNotNull { it.seatId }.filter { table.player(it) != null },
            ),
        )
    }

    /** A visible seat counter, or the score for null. */
    private fun target(seat: Player, counter: String?): CounterTarget? =
        if (counter == null) CounterTarget.Primary
        else seat.shownCounters.firstOrNull { it.id == counter }?.let { CounterTarget.Sub(it.id) }

    companion object {
        /** Guests one table takes: every seat plus a crowd watching. */
        const val MAX_GUESTS = 24

        /** A name as typed on a guest's phone: no control characters, at most a seat name long. */
        fun cleanName(name: String): String =
            name.filterNot { it.isISOControl() }.trim().take(Limits.MAX_NAME_LENGTH).trim()

        /** 128 random bits from the platform's secure generator, as hex. */
        @OptIn(ExperimentalUuidApi::class)
        fun newSecret(): String = Uuid.random().toHexString()

        /** Compares secrets in the same time whatever they hold, so timing tells nothing. */
        fun sameSecret(a: String, b: String): Boolean {
            if (a.length != b.length) return false
            var diff = 0
            for (i in a.indices) diff = diff or (a[i].code xor b[i].code)
            return diff == 0
        }
    }
}
