package io.chronoscore.party

import io.chronoscore.engine.GameAction
import io.chronoscore.model.GameSession
import io.chronoscore.resources.Res
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.ExperimentalResourceApi
import java.io.BufferedInputStream
import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/** One address this device can be reached at: the network's name and the IPv4 address on it. */
data class NetworkAddress(val name: String, val address: String)

@OptIn(ExperimentalResourceApi::class)
actual fun partyHost(session: StateFlow<GameSession>, dispatch: (GameAction) -> Unit): PartyHost =
    LanPartyHost(session, dispatch, page = { runBlocking { Res.readBytes("files/party.html") } })

/**
 * Hosts the table over the local network: plain HTTP with server-sent events, see
 * docs/multi-device.md. Each connection gets a thread; a guest's event stream keeps its thread
 * while the guest stays. Requests are size-capped and only the fixed routes below answer.
 */
class LanPartyHost(
    private val session: StateFlow<GameSession>,
    private val dispatch: (GameAction) -> Unit,
    private val page: () -> ByteArray,
    private val ports: List<Int> = DEFAULT_PORTS,
    /** Where to listen; null for every network (tests listen on loopback only). */
    private val bindTo: InetAddress? = null,
    private val findAddresses: () -> List<NetworkAddress> = ::localAddresses,
) : PartyHost {

    private val _state = MutableStateFlow<PartyState>(PartyState.Off)
    override val state: StateFlow<PartyState> = _state.asStateFlow()

    private val _room = MutableStateFlow<PartyRoom?>(null)
    override val room: StateFlow<PartyRoom?> = _room.asStateFlow()

    private val lock = Any()
    private var server: ServerSocket? = null
    private var workers: ThreadPoolExecutor? = null
    private var scope: CoroutineScope? = null
    private var addresses: List<NetworkAddress> = emptyList()
    private var addressIndex = 0
    private val streams = ConcurrentHashMap.newKeySet<EventStream>()
    private var pageBytes: ByteArray? = null

    override fun start() {
        synchronized(lock) {
            if (_state.value is PartyState.On || _state.value is PartyState.Starting) return
            _state.value = PartyState.Starting
        }
        Thread({ open() }, "party-start").apply { isDaemon = true }.start()
    }

    private fun open() {
        val found = runCatching(findAddresses).getOrDefault(emptyList())
        if (found.isEmpty()) {
            _state.value = PartyState.Failed(PartyFailure.NO_NETWORK)
            return
        }
        val socket = ports.firstNotNullOfOrNull { port ->
            runCatching {
                ServerSocket().apply {
                    reuseAddress = true
                    bind(InetSocketAddress(bindTo, port), BACKLOG)
                }
            }.getOrNull()
        }
        if (socket == null) {
            _state.value = PartyState.Failed(PartyFailure.NO_PORT)
            return
        }
        pageBytes = runCatching(page).getOrElse { "<!doctype html><title>Chronoscore</title>".toByteArray() }
        val room = PartyRoom({ session.value }, dispatch)
        val pool = ThreadPoolExecutor(0, MAX_CONNECTIONS, 30, TimeUnit.SECONDS, SynchronousQueue()) { r ->
            Thread(r, "party-connection").apply { isDaemon = true }
        }
        val watch = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        synchronized(lock) {
            // Stopped while starting: don't open after all.
            if (_state.value != PartyState.Starting) {
                runCatching { socket.close() }
                pool.shutdown()
                return
            }
            server = socket
            workers = pool
            scope = watch
            addresses = found
            addressIndex = 0
            _room.value = room
            publish(socket.localPort, room)
        }
        // Every change to the match or the guests goes to every open event stream.
        watch.launch {
            combine(session, room.guests) { table, _ -> table }.collect { table -> streams.forEach { it.push(table) } }
        }
        Thread({ accept(socket, pool) }, "party-accept").apply { isDaemon = true }.start()
    }

    private fun publish(port: Int, room: PartyRoom) {
        val at = addresses[addressIndex]
        _state.value = PartyState.On(
            url = "http://${at.address}:$port/#k=${room.key}",
            address = "http://${at.address}:$port",
            network = at.name,
            networks = addresses.map { it.name },
        )
    }

    override fun nextNetwork() {
        synchronized(lock) {
            val socket = server ?: return
            val room = _room.value ?: return
            if (addresses.size < 2) return
            addressIndex = (addressIndex + 1) % addresses.size
            publish(socket.localPort, room)
        }
    }

    override fun stop() {
        val closing: List<EventStream>
        synchronized(lock) {
            if (server == null && _state.value !is PartyState.Failed) {
                _state.value = PartyState.Off
                return
            }
            runCatching { server?.close() }
            server = null
            scope?.cancel()
            scope = null
            closing = streams.toList()
            streams.clear()
            workers?.shutdown()
            workers = null
            _room.value = null
            _state.value = PartyState.Off
        }
        closing.forEach { it.close(Bye("closed")) }
    }

    private fun accept(socket: ServerSocket, pool: ThreadPoolExecutor) {
        while (!socket.isClosed) {
            val client = try {
                socket.accept()
            } catch (_: IOException) {
                break
            }
            try {
                pool.execute { serve(client) }
            } catch (_: RejectedExecutionException) {
                runCatching { client.close() }
            }
        }
    }

    private fun serve(client: Socket) {
        try {
            val room = _room.value ?: return
            client.soTimeout = READ_TIMEOUT_MS
            val request = HttpRequest.read(BufferedInputStream(client.getInputStream()))
            when {
                request == null -> HttpResponse.error(400, "bad_request").writeTo(client)
                // An event stream holds the connection until the guest leaves.
                request.method == "GET" && request.path == "/api/events" -> openStream(client, room, request.query["token"].orEmpty())
                else -> route(request, room).writeTo(client)
            }
        } catch (_: IOException) {
            // The guest went away mid-request.
        } finally {
            runCatching { client.close() }
        }
    }

    private fun route(request: HttpRequest, room: PartyRoom): HttpResponse = when {
        request.method == "GET" && (request.path == "/" || request.path == "/index.html") ->
            HttpResponse(200, "text/html; charset=utf-8", pageBytes ?: ByteArray(0), page = true)
        request.method != "POST" -> HttpResponse.error(404, "not_found")
        else -> runCatching { post(request, room) }.getOrElse { HttpResponse.error(400, "bad_request") }
    }

    private fun post(request: HttpRequest, room: PartyRoom): HttpResponse {
        val body = request.body.decodeToString()
        return when (request.path) {
            "/api/join" -> {
                val join = PartyJson.decodeFromString(JoinRequest.serializer(), body)
                when (val result = room.join(join.key, join.name)) {
                    is JoinResult.Joined -> HttpResponse.json(200, PartyJson.encodeToString(JoinReply.serializer(), JoinReply(result.guest.id, result.guest.token)))
                    is JoinResult.Refused -> HttpResponse.error(403, result.refusal.code)
                }
            }
            "/api/claim" -> {
                val claim = PartyJson.decodeFromString(ClaimRequest.serializer(), body)
                answer(room.claim(claim.token, claim.seat, claim.name))
            }
            "/api/act" -> {
                val act = PartyJson.decodeFromString(ActRequest.serializer(), body)
                answer(room.act(act.token, act.command))
            }
            "/api/leave" -> {
                room.leave(PartyJson.decodeFromString(TokenRequest.serializer(), body).token)
                HttpResponse.json(200, "{}")
            }
            else -> HttpResponse.error(404, "not_found")
        }
    }

    private fun answer(refusal: Refusal?): HttpResponse = when (refusal) {
        null -> HttpResponse.json(200, "{}")
        Refusal.UNKNOWN_GUEST -> HttpResponse.error(410, refusal.code)
        else -> HttpResponse.error(409, refusal.code)
    }

    private fun openStream(client: Socket, room: PartyRoom, token: String) {
        if (room.guest(token) == null) {
            HttpResponse.error(410, Refusal.UNKNOWN_GUEST.code).writeTo(client)
            return
        }
        val stream = EventStream(client, room, token)
        streams += stream
        try {
            stream.run(session.value)
        } finally {
            streams -= stream
        }
    }

    /** One guest's open stream of table updates (server-sent events). */
    private class EventStream(private val socket: Socket, private val room: PartyRoom, private val token: String) {
        private val queue = LinkedBlockingQueue<String>()
        @Volatile private var open = true

        fun push(table: GameSession) {
            val update = room.updateFor(token, table)
            if (update == null) {
                close(Bye("removed"))
            } else {
                queue.offer(event("table", PartyJson.encodeToString(GuestUpdate.serializer(), update)))
            }
        }

        fun close(bye: Bye) {
            if (!open) return
            queue.offer(event("bye", PartyJson.encodeToString(Bye.serializer(), bye)))
            queue.offer(END)
        }

        fun run(first: GameSession) {
            val out = socket.getOutputStream()
            out.write(
                ("HTTP/1.1 200 OK\r\nContent-Type: text/event-stream; charset=utf-8\r\nCache-Control: no-store\r\n" +
                    "Connection: keep-alive\r\nX-Content-Type-Options: nosniff\r\n\r\nretry: 2000\n\n").toByteArray(),
            )
            out.flush()
            push(first)
            try {
                while (open) {
                    val next = queue.poll(HEARTBEAT_MS, TimeUnit.MILLISECONDS) ?: ": ping\n\n"
                    if (next === END) break
                    out.write(next.toByteArray())
                    out.flush()
                }
            } catch (_: IOException) {
                // The guest's page closed or the phone went out of range.
            } catch (_: InterruptedException) {
            } finally {
                open = false
            }
        }

        private fun event(name: String, data: String) = "event: $name\ndata: $data\n\n"

        private companion object {
            val END = String(charArrayOf('\u0000'))
        }
    }

    companion object {
        val DEFAULT_PORTS = (8765..8774).toList()
        private const val BACKLOG = 50
        private const val MAX_CONNECTIONS = 64
        private const val READ_TIMEOUT_MS = 10_000
        private const val HEARTBEAT_MS = 15_000L
    }
}

/**
 * Interface names of virtual adapters, VPNs and mobile data, which guests can't reach. Windows'
 * own hotspot runs on a "Wi-Fi Direct Virtual Adapter", so that one stays.
 */
private val UnreachableNetworks = listOf(
    "virtual", "vmware", "vbox", "hyper-v", "vethernet", "docker", "wsl", "tun", "tap", "utun",
    "rmnet", "ccmni", "pdp", "clat", "dummy", "zerotier", "tailscale", "wireguard", "loopback",
)

/** The IPv4 addresses guests on the same Wi-Fi or hotspot could reach, Wi-Fi and hotspot first. */
fun localAddresses(): List<NetworkAddress> =
    NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
        .filter { runCatching { it.isUp && !it.isLoopback && !it.isVirtual }.getOrDefault(false) }
        .filterNot { net ->
            val display = net.displayName.orEmpty()
            !display.contains("Wi-Fi Direct", ignoreCase = true) &&
                UnreachableNetworks.any { net.name.contains(it, ignoreCase = true) || display.contains(it, ignoreCase = true) }
        }
        .flatMap { net ->
            net.inetAddresses.toList().filterIsInstance<Inet4Address>().filter { it.isSiteLocalAddress }
                .map { NetworkAddress(networkName(net), it.hostAddress) }
        }
        .sortedBy { if (it.name.startsWith("Wi-Fi") || it.name.startsWith("Hotspot")) 0 else 1 }

private fun networkName(net: NetworkInterface): String {
    val name = net.name.lowercase()
    return when {
        name.startsWith("ap") || name.startsWith("swlan") || name.startsWith("softap") ||
            net.displayName.orEmpty().contains("Wi-Fi Direct", ignoreCase = true) -> "Hotspot"
        name.startsWith("wlan") && name != "wlan0" && net.displayName.orEmpty().lowercase().let { "wi-fi" !in it && "wireless" !in it } -> "Hotspot (${net.name})"
        name.startsWith("wlan") || name.startsWith("wl") -> "Wi-Fi"
        else -> net.displayName?.takeIf { it.isNotBlank() } ?: net.name
    }
}

/** A request as read off the socket; null when it isn't one we take. */
internal class HttpRequest(
    val method: String,
    val path: String,
    val query: Map<String, String>,
    val body: ByteArray,
) {
    companion object {
        private const val MAX_HEAD = 8 * 1024
        private const val MAX_BODY = 4 * 1024

        fun read(input: java.io.InputStream): HttpRequest? {
            val head = StringBuilder()
            var last4 = 0
            while (true) {
                val b = input.read()
                if (b < 0 || head.length >= MAX_HEAD) return null
                head.append(b.toChar())
                last4 = (last4 shl 8) or b
                if (last4 == 0x0D0A0D0A) break
            }
            val lines = head.split("\r\n")
            val parts = lines.first().split(' ')
            if (parts.size != 3 || !parts[2].startsWith("HTTP/1.")) return null
            val headers = lines.drop(1).mapNotNull { line ->
                val colon = line.indexOf(':')
                if (colon <= 0) null else line.substring(0, colon).trim().lowercase() to line.substring(colon + 1).trim()
            }.toMap()
            val length = headers["content-length"]?.toIntOrNull() ?: 0
            if (length !in 0..MAX_BODY) return null
            val body = input.readNBytesCompat(length) ?: return null
            val target = parts[1]
            val path = target.substringBefore('?')
            val query = target.substringAfter('?', "").split('&').filter { it.isNotEmpty() }.associate { pair ->
                decode(pair.substringBefore('=')) to decode(pair.substringAfter('=', ""))
            }
            return HttpRequest(parts[0], path, query, body)
        }

        private fun decode(s: String) = runCatching { java.net.URLDecoder.decode(s, "UTF-8") }.getOrDefault("")

        private fun java.io.InputStream.readNBytesCompat(n: Int): ByteArray? {
            val out = ByteArray(n)
            var read = 0
            while (read < n) {
                val r = read(out, read, n - read)
                if (r < 0) return null
                read += r
            }
            return out
        }
    }
}

internal class HttpResponse(
    private val status: Int,
    private val type: String,
    private val body: ByteArray,
    /** The guest page: allows its own inline script and style, nothing from elsewhere. */
    private val page: Boolean = false,
) {
    fun writeTo(socket: Socket) {
        val head = buildString {
            append("HTTP/1.1 ").append(status).append(' ').append(reason(status)).append("\r\n")
            append("Content-Type: ").append(type).append("\r\n")
            append("Content-Length: ").append(body.size).append("\r\n")
            append("Cache-Control: no-store\r\nConnection: close\r\nX-Content-Type-Options: nosniff\r\nReferrer-Policy: no-referrer\r\n")
            if (page) append("Content-Security-Policy: default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; connect-src 'self'; img-src data:\r\n")
            append("\r\n")
        }
        try {
            val out = socket.getOutputStream()
            out.write(head.toByteArray())
            out.write(body)
            out.flush()
        } catch (_: SocketException) {
        }
    }

    companion object {
        fun json(status: Int, text: String) = HttpResponse(status, "application/json; charset=utf-8", text.toByteArray())
        fun error(status: Int, code: String) = json(status, PartyJson.encodeToString(ErrorReply.serializer(), ErrorReply(code)))

        private fun reason(status: Int) = when (status) {
            200 -> "OK"
            400 -> "Bad Request"
            403 -> "Forbidden"
            404 -> "Not Found"
            409 -> "Conflict"
            410 -> "Gone"
            else -> "Error"
        }
    }
}
