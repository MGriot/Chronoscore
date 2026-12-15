package io.chronoscore.party

import io.chronoscore.engine.GameAction
import io.chronoscore.model.GameSession
import kotlinx.coroutines.flow.StateFlow

/** Where hosting a party table stands, as the Invite screen shows it. */
sealed interface PartyState {
    data object Off : PartyState
    data object Starting : PartyState

    /**
     * Open for guests at [url] (the address with the room key, for the QR code). [network] is the
     * one in use out of [networks], when this device is on more than one.
     */
    data class On(val url: String, val address: String, val network: String, val networks: List<String>) : PartyState

    data class Failed(val reason: PartyFailure) : PartyState
}

enum class PartyFailure {
    /** Not on Wi-Fi and no hotspot on: no address guests could reach. */
    NO_NETWORK,

    /** None of the ports could be opened. */
    NO_PORT,
}

/**
 * Hosts the table for guests' phones: a small web server on the local network that serves the
 * guest page and passes guest commands to [PartyRoom]. Nothing listens until [start], and [stop]
 * closes every connection.
 */
interface PartyHost {
    val state: StateFlow<PartyState>

    /** The room of the current hosting; a new one (with a new key) each time hosting starts. */
    val room: StateFlow<PartyRoom?>

    fun start()
    fun stop()

    /** Moves to the next network when this device is on more than one (Wi-Fi and hotspot). */
    fun nextNetwork()
}

/** The host for [session]; guest commands come back through [dispatch]. */
expect fun partyHost(session: StateFlow<GameSession>, dispatch: (GameAction) -> Unit): PartyHost

/** A QR code for [text], as rows of dark (true) and light modules, without the quiet zone. */
expect fun qrModules(text: String): List<BooleanArray>?
