package io.chronoscore.party

import io.chronoscore.engine.GameAction
import io.chronoscore.model.GameSession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** How guests reach the table. */
enum class PartyTransport {
    /** A web page served on the local network: any phone's browser. */
    WIFI,

    /** Bluetooth LE: Web Bluetooth browsers (Chrome, Edge, Samsung Internet), no network needed. */
    BLUETOOTH,
}

/** Where hosting a party table stands, as the Invite screen shows it. */
sealed interface PartyState {
    data object Off : PartyState
    data object Starting : PartyState

    /**
     * Open for guests at [url] (the address with the room key, for the QR code). Over Wi-Fi,
     * [address] is the page's address and [network] the one in use out of [networks]; over
     * Bluetooth, [address] is the name guests pick in their browser's list.
     */
    data class On(val url: String, val address: String, val network: String, val networks: List<String>) : PartyState

    data class Failed(val reason: PartyFailure) : PartyState
}

enum class PartyFailure {
    /** Not on Wi-Fi and no hotspot on: no address guests could reach. */
    NO_NETWORK,

    /** None of the ports could be opened. */
    NO_PORT,

    /** No Bluetooth LE, or it can't advertise (some older or budget phones). */
    NO_BLUETOOTH,

    BLUETOOTH_OFF,

    /** Android's Nearby devices permission isn't granted. */
    NEEDS_PERMISSION,

    /** Bluetooth refused to advertise the table. */
    ADVERTISE_FAILED,
}

/**
 * Hosts the table for guests' phones and passes their commands to [PartyRoom]: a small web server
 * on the local network, or a Bluetooth service. Nothing listens until [start], and [stop] closes
 * every connection.
 */
interface PartyHost {
    val transport: PartyTransport get() = PartyTransport.WIFI

    val state: StateFlow<PartyState>

    /** The room of the current hosting; a new one (with a new key) each time hosting starts. */
    val room: StateFlow<PartyRoom?>

    fun start()
    fun stop()

    /** Moves to the next network when this device is on more than one (Wi-Fi and hotspot). */
    fun nextNetwork()
}

/** The ways this device can host, and the one in use: one hosting at a time. */
class PartyHosting(val hosts: List<PartyHost>) {
    init {
        require(hosts.isNotEmpty())
    }

    private val _current = MutableStateFlow(hosts.first())
    val current: StateFlow<PartyHost> = _current.asStateFlow()

    fun has(transport: PartyTransport): Boolean = hosts.any { it.transport == transport }

    /** Switches to [transport], ending the hosting of the other one. */
    fun use(transport: PartyTransport) {
        val next = hosts.firstOrNull { it.transport == transport } ?: return
        val now = _current.value
        if (next === now) return
        now.stop()
        _current.value = next
    }

    fun stop() = hosts.forEach { it.stop() }
}

/** The Wi-Fi host for [session]; guest commands come back through [dispatch]. */
expect fun partyHost(session: StateFlow<GameSession>, dispatch: (GameAction) -> Unit): PartyHost

/** A QR code for [text], as rows of dark (true) and light modules, without the quiet zone. */
expect fun qrModules(text: String): List<BooleanArray>?
