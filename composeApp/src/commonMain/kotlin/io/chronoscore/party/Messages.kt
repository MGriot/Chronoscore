package io.chronoscore.party

import io.chronoscore.engine.outcome
import io.chronoscore.model.GameSession
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/*
 * What a party table sends to its guests and what guests send back. The same messages go over
 * every connection (Wi-Fi now, Bluetooth later), as JSON.
 */

/** JSON for party messages: guest commands are told apart by their "type" field. */
val PartyJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    classDiscriminator = "type"
}

/** The table as guests see it: seats, scores and turn, no history. Names are the stored ones. */
@Serializable
data class TableView(
    /** The game this match is filed under; null for a plain "Match". */
    val game: String? = null,
    val round: Int = 1,
    val seats: List<SeatView> = emptyList(),
    /** The seat whose turn it is, when turns are tracked. */
    val activeSeat: String? = null,
    val turns: Boolean = false,
    val finished: Boolean = false,
    val winners: List<String> = emptyList(),
    /** False in games scored by plays (darts, set sports, bowling, score sheets): guests watch. */
    val guestsScore: Boolean = true,
)

@Serializable
data class SeatView(
    val id: String,
    val name: String,
    val color: String,
    val score: Int,
    /** How much one tap on the score adds or takes away. */
    val step: Int = 1,
    val counters: List<CounterView> = emptyList(),
    /** Team seat: the people sharing it. */
    val members: List<String> = emptyList(),
    /** Out of the match, by concession or by the rules. */
    val out: Boolean = false,
)

@Serializable
data class CounterView(val id: String, val name: String, val value: Int, val step: Int = 1)

fun GameSession.tableView(): TableView {
    val outcome = outcome()
    return TableView(
        game = gameName,
        round = round,
        seats = players.sortedBy { it.seatIndex }.map { p ->
            SeatView(
                id = p.id,
                name = p.name,
                color = p.colorHex,
                score = p.primaryScore,
                step = p.scoreStep,
                counters = p.shownCounters.map { CounterView(it.id, it.name, it.value, it.step) },
                members = p.members.map { it.name },
                out = p.id in outcome.eliminated,
            )
        },
        activeSeat = activePlayerId,
        turns = options.turnTracking,
        finished = outcome.finished,
        winners = outcome.winners,
        guestsScore = !scoredByPlays,
    )
}

/**
 * One change a guest asks for. Commands name no seat: the host applies them to the seat that
 * guest claimed, so no command can reach another seat.
 */
@Serializable
sealed interface GuestCommand {
    /** Adds [delta] to the guest's score, or to the counter [counter] on their seat. */
    @Serializable
    @SerialName("adjust")
    data class Adjust(val delta: Int, val counter: String? = null) : GuestCommand

    /** Sets the guest's score, or the counter [counter] on their seat, to [value]. */
    @Serializable
    @SerialName("set")
    data class SetValue(val value: Int, val counter: String? = null) : GuestCommand

    /** Passes the turn on, while it is the guest's turn. */
    @Serializable
    @SerialName("end_turn")
    data object EndTurn : GuestCommand

    /** Renames the guest's seat. */
    @Serializable
    @SerialName("rename")
    data class Rename(val name: String) : GuestCommand
}

@Serializable
data class JoinRequest(val key: String, val name: String = "")

@Serializable
data class JoinReply(val guest: String, val token: String)

@Serializable
data class ClaimRequest(val token: String, val seat: String? = null, val name: String = "")

@Serializable
data class ActRequest(val token: String, val command: GuestCommand)

@Serializable
data class TokenRequest(val token: String)

@Serializable
data class ErrorReply(val error: String)

/** What one guest receives after every change: the table and their own place at it. */
@Serializable
data class GuestUpdate(val table: TableView, val you: GuestView)

@Serializable
data class GuestView(
    val guest: String,
    val name: String,
    /** The seat this guest plays, or null while watching. */
    val seat: String? = null,
    /** Seats other guests play. */
    val taken: List<String> = emptyList(),
)

@Serializable
data class Bye(val reason: String)
