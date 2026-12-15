package io.chronoscore

import io.chronoscore.engine.GameAction
import io.chronoscore.engine.GameEngine
import io.chronoscore.party.LanPartyHost
import io.chronoscore.party.NetworkAddress
import io.chronoscore.party.PartyFailure
import io.chronoscore.party.PartyJson
import io.chronoscore.party.PartyState
import io.chronoscore.party.JoinReply
import io.chronoscore.party.qrModules
import io.chronoscore.viewmodel.GameViewModel
import kotlinx.coroutines.Dispatchers
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.Socket
import java.net.URI
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.test.fail

/** The Wi-Fi host end to end, over real sockets on this machine. */
class LanPartyHostTest {
    private val vm = GameViewModel(null, Dispatchers.Unconfined, GameEngine()).also { it.dispatch(GameAction.NewGame(3, 40)) }
    private val host = LanPartyHost(
        session = vm.session,
        dispatch = vm::dispatch,
        page = { "<!doctype html><title>guest page</title>".toByteArray() },
        ports = listOf(0),
        bindTo = InetAddress.getLoopbackAddress(),
        findAddresses = { listOf(NetworkAddress("Wi-Fi", "127.0.0.1")) },
    )

    @AfterTest
    fun stop() = host.stop()

    private fun started(): PartyState.On {
        host.start()
        repeat(100) {
            (host.state.value as? PartyState.On)?.let { return it }
            Thread.sleep(20)
        }
        fail("Hosting didn't start: ${host.state.value}")
    }

    private fun request(base: String, method: String, path: String, body: String? = null): Pair<Int, String> {
        val c = URI(base + path).toURL().openConnection() as HttpURLConnection
        c.requestMethod = method
        if (body != null) {
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            c.outputStream.use { it.write(body.toByteArray()) }
        }
        val code = c.responseCode
        val text = (if (code < 400) c.inputStream else c.errorStream)?.bufferedReader()?.readText().orEmpty()
        return code to text
    }

    /** Reads a guest's event stream on its own thread: one entry per event, "name|data". */
    private fun events(base: String, token: String): LinkedBlockingQueue<String> {
        val queue = LinkedBlockingQueue<String>()
        Thread {
            runCatching {
                val c = URI("$base/api/events?token=$token").toURL().openConnection() as HttpURLConnection
                val reader = BufferedReader(InputStreamReader(c.inputStream))
                var name = ""
                while (true) {
                    val line = reader.readLine() ?: break
                    when {
                        line.startsWith("event: ") -> name = line.removePrefix("event: ")
                        line.startsWith("data: ") -> queue.put(name + "|" + line.removePrefix("data: "))
                    }
                }
            }
            queue.put("closed|")
        }.apply { isDaemon = true }.start()
        return queue
    }

    private fun LinkedBlockingQueue<String>.awaitEvent(what: String, matching: (String) -> Boolean = { true }): String {
        val deadline = System.currentTimeMillis() + 5_000
        while (System.currentTimeMillis() < deadline) {
            val next = poll(100, TimeUnit.MILLISECONDS) ?: continue
            if (next.startsWith("$what|") && matching(next)) return next
        }
        fail("No $what event")
    }

    @Test
    fun aGuestJoinsPlaysAndIsSentAway() {
        val on = started()
        val base = on.address
        val key = on.url.substringAfter("#k=")
        assertTrue(on.url.startsWith("http://127.0.0.1:"))

        assertEquals(200, request(base, "GET", "/").first)
        assertEquals(403, request(base, "POST", "/api/join", """{"key":"wrong","name":"Mara"}""").first)

        val (code, body) = request(base, "POST", "/api/join", """{"key":"$key","name":"Mara"}""")
        assertEquals(200, code)
        val token = PartyJson.decodeFromString(JoinReply.serializer(), body).token
        val stream = events(base, token)
        stream.awaitEvent("table")

        val seat = vm.session.value.players[1].id
        assertEquals(200, request(base, "POST", "/api/claim", """{"token":"$token","seat":"$seat"}""").first)
        assertEquals(200, request(base, "POST", "/api/act", """{"token":"$token","command":{"type":"adjust","delta":-5}}""").first)
        assertEquals(35, vm.session.value.players[1].primaryScore)
        // The change comes back on the stream, with the seat now the guest's.
        stream.awaitEvent("table") { it.contains("\"score\":35") && it.contains("\"seat\":\"$seat\"") }

        // Another guest can't take the seat.
        val other = PartyJson.decodeFromString(JoinReply.serializer(), request(base, "POST", "/api/join", """{"key":"$key"}""").second).token
        assertEquals(409, request(base, "POST", "/api/claim", """{"token":"$other","seat":"$seat"}""").first)

        host.room.value!!.remove(host.room.value!!.guests.value.first { it.token == token }.id)
        assertTrue(stream.awaitEvent("bye").contains("removed"))
        assertEquals(410, request(base, "POST", "/api/act", """{"token":"$token","command":{"type":"adjust","delta":1}}""").first)
    }

    @Test
    fun stoppingClosesTheTableForEveryone() {
        val on = started()
        val key = on.url.substringAfter("#k=")
        val token = PartyJson.decodeFromString(JoinReply.serializer(), request(on.address, "POST", "/api/join", """{"key":"$key"}""").second).token
        val stream = events(on.address, token)
        stream.awaitEvent("table")
        host.stop()
        assertTrue(stream.awaitEvent("bye").contains("closed"))
        assertEquals(PartyState.Off, host.state.value)
        assertTrue(runCatching { request(on.address, "GET", "/") }.isFailure, "Nothing listens after Stop")
    }

    @Test
    fun oversizedAndUnknownRequestsAreTurnedAway() {
        val on = started()
        val port = URI(on.address).port
        Socket(InetAddress.getLoopbackAddress(), port).use { s ->
            s.getOutputStream().write("POST /api/join HTTP/1.1\r\nContent-Length: 999999\r\n\r\n".toByteArray())
            val reply = s.getInputStream().bufferedReader().readLine()
            assertTrue(reply.startsWith("HTTP/1.1 400"), reply)
        }
        assertEquals(404, request(on.address, "GET", "/../../etc/passwd").first)
        assertEquals(400, request(on.address, "POST", "/api/act", "not json").first)
    }

    @Test
    fun noNetworkSaysSo() {
        val offline = LanPartyHost(vm.session, vm::dispatch, page = { ByteArray(0) }, findAddresses = { emptyList() })
        offline.start()
        repeat(100) { if (offline.state.value is PartyState.Failed) return@repeat; Thread.sleep(20) }
        assertEquals(PartyState.Failed(PartyFailure.NO_NETWORK), offline.state.value)
    }

    @Test
    fun theQrCodeHoldsTheAddress() {
        val modules = assertNotNull(qrModules("http://192.168.1.23:8765/#k=0123456789abcdef0123456789abcdef"))
        assertTrue(modules.size >= 21 && modules.all { it.size == modules.size })
    }
}
