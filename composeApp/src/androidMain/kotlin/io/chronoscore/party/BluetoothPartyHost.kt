package io.chronoscore.party

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.BluetoothLeAdvertiser
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelUuid
import androidx.core.content.ContextCompat
import io.chronoscore.engine.GameAction
import io.chronoscore.model.GameSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Hosts the table over Bluetooth LE: a GATT service that guests reach with Web Bluetooth. A guest
 * writes [GuestMessage]s to [PartyBluetooth.TO_HOST] and hears [HostMessage]s as notifications
 * on [PartyBluetooth.TO_GUEST], both cut into [Frames]. Every Bluetooth call and callback runs on
 * one thread, in order. See docs/multi-device.md.
 */
@SuppressLint("MissingPermission") // open() checks the permissions before any Bluetooth call.
class BluetoothPartyHost(
    context: Context,
    private val session: StateFlow<GameSession>,
    private val dispatch: (GameAction) -> Unit,
) : PartyHost {
    private val context: Context = context.applicationContext

    override val transport = PartyTransport.BLUETOOTH

    private val _state = MutableStateFlow<PartyState>(PartyState.Off)
    override val state: StateFlow<PartyState> = _state.asStateFlow()

    private val _room = MutableStateFlow<PartyRoom?>(null)
    override val room: StateFlow<PartyRoom?> = _room.asStateFlow()

    private val worker = Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "party-bluetooth").apply { isDaemon = true }
    }

    /** The hosting under way; touched on [worker] only. */
    private var hosting: Hosting? = null

    override fun start() {
        val now = _state.value
        if (now is PartyState.On || now is PartyState.Starting) return
        _state.value = PartyState.Starting
        worker.execute(::open)
    }

    override fun stop() {
        if (_state.value == PartyState.Off) return
        _state.value = PartyState.Off
        _room.value = null
        worker.execute {
            hosting?.close(sayBye = true)
            hosting = null
        }
    }

    override fun nextNetwork() {}

    private fun open() {
        if (_state.value != PartyState.Starting) return
        if (missingPermissions(context).isNotEmpty()) return fail(PartyFailure.NEEDS_PERMISSION)
        val manager = context.getSystemService(BluetoothManager::class.java)
        val adapter = manager?.adapter
        if (adapter == null || !context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)) {
            return fail(PartyFailure.NO_BLUETOOTH)
        }
        if (!adapter.isEnabled) return fail(PartyFailure.BLUETOOTH_OFF)
        val advertiser = adapter.bluetoothLeAdvertiser
        if (advertiser == null || !adapter.isMultipleAdvertisementSupported) return fail(PartyFailure.NO_BLUETOOTH)
        val next = Hosting(manager, adapter, advertiser, PartyRoom({ session.value }, dispatch))
        hosting = next
        // Advertising starts once the service is in place: onServiceAdded.
        if (!next.open()) fail(PartyFailure.NO_BLUETOOTH)
    }

    /** Ends the hosting under way with [reason], unless it was stopped meanwhile. */
    private fun fail(reason: PartyFailure) {
        hosting?.close(sayBye = false)
        hosting = null
        val now = _state.value
        if (now == PartyState.Starting || now is PartyState.On) {
            _room.value = null
            _state.value = PartyState.Failed(reason)
        }
    }

    private inner class Hosting(
        private val manager: BluetoothManager,
        private val adapter: BluetoothAdapter,
        private val advertiser: BluetoothLeAdvertiser,
        val room: PartyRoom,
    ) {
        private val serviceId = UUID.fromString(PartyBluetooth.serviceUuid(room.roomId))
        private var server: BluetoothGattServer? = null
        private val toGuest = BluetoothGattCharacteristic(
            TO_GUEST, BluetoothGattCharacteristic.PROPERTY_NOTIFY, BluetoothGattCharacteristic.PERMISSION_READ,
        ).apply {
            addDescriptor(BluetoothGattDescriptor(CCCD, BluetoothGattDescriptor.PERMISSION_READ or BluetoothGattDescriptor.PERMISSION_WRITE))
        }
        private val guests = HashMap<String, Guest>()
        private var open = true
        private var named = true
        private var watch: CoroutineScope? = null
        private var listening = false

        private val current get() = hosting === this && open

        fun open(): Boolean {
            val server = manager.openGattServer(context, callbacks) ?: return false
            this.server = server
            val toHost = BluetoothGattCharacteristic(
                TO_HOST, BluetoothGattCharacteristic.PROPERTY_WRITE, BluetoothGattCharacteristic.PERMISSION_WRITE,
            )
            val service = BluetoothGattService(serviceId, BluetoothGattService.SERVICE_TYPE_PRIMARY)
            service.addCharacteristic(toHost)
            service.addCharacteristic(toGuest)
            return runCatching { server.addService(service) }.getOrDefault(false)
        }

        private fun advertise() {
            val settings = AdvertiseSettings.Builder()
                .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
                .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_MEDIUM)
                .setConnectable(true)
                .setTimeout(0)
                .build()
            // The table's id goes in the advertisement; the name guests pick goes in the scan response.
            val data = AdvertiseData.Builder().addServiceUuid(ParcelUuid(serviceId)).setIncludeDeviceName(false).build()
            val response = AdvertiseData.Builder().setIncludeDeviceName(named).build()
            runCatching { advertiser.startAdvertising(settings, data, response, advertising) }
                .onFailure { fail(PartyFailure.ADVERTISE_FAILED) }
        }

        private fun on() {
            if (_state.value != PartyState.Starting) return
            _room.value = room
            _state.value = PartyState.On(
                url = PartyBluetooth.joinUrl(room),
                address = adapter.name?.takeIf { it.isNotBlank() } ?: "Chronoscore",
                network = "Bluetooth",
                networks = emptyList(),
            )
            // Every change to the match or the guests goes to every guest.
            watch = CoroutineScope(SupervisorJob() + Dispatchers.Default).also { scope ->
                scope.launch {
                    combine(session, room.guests) { table, _ -> table }.collect { table ->
                        worker.execute { if (current) guests.values.forEach { it.update(table) } }
                    }
                }
            }
            // Bluetooth turned off under the table: say so instead of showing it as open.
            listening = listenForBluetoothOff()
        }

        @SuppressLint("UnspecifiedRegisterReceiverFlag") // a protected system broadcast only
        private fun listenForBluetoothOff(): Boolean = runCatching {
            val filter = IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(bluetoothOff, filter, Context.RECEIVER_EXPORTED)
            } else {
                context.registerReceiver(bluetoothOff, filter)
            }
        }.isSuccess

        fun close(sayBye: Boolean) {
            if (!open) return
            open = false
            watch?.cancel()
            watch = null
            if (listening) runCatching { context.unregisterReceiver(bluetoothOff) }
            listening = false
            runCatching { advertiser.stopAdvertising(advertising) }
            val server = server ?: return
            if (sayBye && guests.values.any { it.joined }) {
                guests.values.forEach { it.send(HostMessage.Bye("closed")) }
                // A moment for the goodbyes to go out before the connections drop.
                worker.schedule({ shutDown(server) }, BYE_GRACE_MS, TimeUnit.MILLISECONDS)
            } else {
                shutDown(server)
            }
        }

        private fun shutDown(server: BluetoothGattServer) {
            guests.values.forEach { runCatching { server.cancelConnection(it.device) } }
            guests.clear()
            runCatching {
                server.clearServices()
                server.close()
            }
            this.server = null
        }

        private fun respond(device: BluetoothDevice, requestId: Int, status: Int, offset: Int, value: ByteArray?) {
            runCatching { server?.sendResponse(device, requestId, status, offset, value) }
        }

        private fun notify(device: BluetoothDevice, value: ByteArray): Boolean {
            val server = server ?: return false
            return runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    server.notifyCharacteristicChanged(device, toGuest, false, value) == BluetoothStatusCodes.SUCCESS
                } else {
                    @Suppress("DEPRECATION")
                    toGuest.setValue(value)
                    @Suppress("DEPRECATION")
                    server.notifyCharacteristicChanged(device, toGuest, false)
                }
            }.getOrDefault(false)
        }

        private val bluetoothOff = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                val now = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
                if (now == BluetoothAdapter.STATE_TURNING_OFF || now == BluetoothAdapter.STATE_OFF) {
                    worker.execute { if (current) fail(PartyFailure.BLUETOOTH_OFF) }
                }
            }
        }

        private val advertising = object : AdvertiseCallback() {
            override fun onStartSuccess(settingsInEffect: AdvertiseSettings) {
                worker.execute { if (current) on() }
            }

            override fun onStartFailure(errorCode: Int) {
                worker.execute {
                    if (!current) return@execute
                    // A long device name doesn't fit beside the table's id: go without it.
                    if (errorCode == ADVERTISE_FAILED_DATA_TOO_LARGE && named) {
                        named = false
                        advertise()
                    } else {
                        fail(PartyFailure.ADVERTISE_FAILED)
                    }
                }
            }
        }

        private val callbacks = object : BluetoothGattServerCallback() {
            override fun onServiceAdded(status: Int, service: BluetoothGattService) {
                worker.execute {
                    if (!current) return@execute
                    if (status == BluetoothGatt.GATT_SUCCESS) advertise() else fail(PartyFailure.ADVERTISE_FAILED)
                }
            }

            override fun onConnectionStateChange(device: BluetoothDevice, status: Int, newState: Int) {
                worker.execute {
                    if (newState == BluetoothProfile.STATE_CONNECTED) {
                        if (open && guests.size < MAX_LINKS) guests.getOrPut(device.address) { Guest(device) }
                        else runCatching { server?.cancelConnection(device) }
                    } else {
                        // The guest stays in the room: back in range, they come back with their token.
                        guests.remove(device.address)
                    }
                }
            }

            override fun onMtuChanged(device: BluetoothDevice, mtu: Int) {
                worker.execute { guests[device.address]?.mtu = mtu }
            }

            override fun onCharacteristicWriteRequest(
                device: BluetoothDevice, requestId: Int, characteristic: BluetoothGattCharacteristic,
                preparedWrite: Boolean, responseNeeded: Boolean, offset: Int, value: ByteArray?,
            ) {
                worker.execute {
                    val guest = guests[device.address]
                    if (guest == null || !open || characteristic.uuid != TO_HOST) {
                        if (responseNeeded) respond(device, requestId, BluetoothGatt.GATT_WRITE_NOT_PERMITTED, offset, null)
                        return@execute
                    }
                    val bytes = value ?: ByteArray(0)
                    if (preparedWrite) {
                        // A long write comes in pieces and is applied on execute.
                        val ok = guest.prepare(offset, bytes)
                        val status = if (ok) BluetoothGatt.GATT_SUCCESS else BluetoothGatt.GATT_INVALID_OFFSET
                        if (responseNeeded) respond(device, requestId, status, offset, bytes)
                    } else {
                        if (responseNeeded) respond(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, null)
                        guest.received(bytes)
                    }
                }
            }

            override fun onExecuteWrite(device: BluetoothDevice, requestId: Int, execute: Boolean) {
                worker.execute {
                    val guest = guests[device.address]
                    val bytes = guest?.takePrepared()
                    respond(device, requestId, BluetoothGatt.GATT_SUCCESS, 0, null)
                    if (execute && guest != null && bytes != null && open) guest.received(bytes)
                }
            }

            override fun onDescriptorWriteRequest(
                device: BluetoothDevice, requestId: Int, descriptor: BluetoothGattDescriptor,
                preparedWrite: Boolean, responseNeeded: Boolean, offset: Int, value: ByteArray?,
            ) {
                worker.execute {
                    val guest = guests[device.address]
                    if (guest != null && descriptor.uuid == CCCD) {
                        guest.subscribed = value != null && value.isNotEmpty() && (value[0].toInt() and 0x01) != 0
                        if (responseNeeded) respond(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, null)
                        guest.pump()
                    } else if (responseNeeded) {
                        respond(device, requestId, BluetoothGatt.GATT_WRITE_NOT_PERMITTED, offset, null)
                    }
                }
            }

            override fun onDescriptorReadRequest(device: BluetoothDevice, requestId: Int, offset: Int, descriptor: BluetoothGattDescriptor) {
                worker.execute {
                    val on = guests[device.address]?.subscribed == true
                    val value = if (on) BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE else BluetoothGattDescriptor.DISABLE_NOTIFICATION_VALUE
                    respond(device, requestId, BluetoothGatt.GATT_SUCCESS, 0, value)
                }
            }

            override fun onCharacteristicReadRequest(device: BluetoothDevice, requestId: Int, offset: Int, characteristic: BluetoothGattCharacteristic) {
                worker.execute { respond(device, requestId, BluetoothGatt.GATT_READ_NOT_PERMITTED, offset, null) }
            }

            override fun onNotificationSent(device: BluetoothDevice, status: Int) {
                worker.execute { guests[device.address]?.sent() }
            }
        }

        /** One connected guest: their messages in, the table out, one notification at a time. */
        private inner class Guest(val device: BluetoothDevice) {
            private val link = GuestLink(room)
            private val joiner = Frames.Joiner()
            private val prepared = ByteArrayOutputStream()
            var mtu = DEFAULT_MTU
            var subscribed = false
            val joined get() = link.token != null

            private val frames = ArrayDeque<ByteArray>()
            private val waiting = ArrayDeque<HostMessage>()
            private var inFlight = 0
            private var sequence = 0
            private var retrying = false
            private var failures = 0
            private var saidBye = false

            fun prepare(offset: Int, bytes: ByteArray): Boolean {
                if (offset != prepared.size() || prepared.size() + bytes.size > Frames.MAX_MESSAGE) {
                    prepared.reset()
                    return false
                }
                prepared.write(bytes)
                return true
            }

            fun takePrepared(): ByteArray = prepared.toByteArray().also { prepared.reset() }

            fun received(frame: ByteArray) {
                val (bytes, deflated) = joiner.add(frame) ?: return
                val message = LinkCodec.guestMessage(bytes, deflated) ?: return
                val reply = link.receive(message)
                reply?.let(::send)
                // A new guest sees the table at once; a refused change is put back on their screen.
                if (reply is HostMessage.Joined || reply is HostMessage.Refused) update(session.value)
            }

            fun update(table: GameSession) {
                if (saidBye) return
                val message = link.update(table) ?: return
                send(message)
                if (message is HostMessage.Bye) {
                    // Removed by the host: say so, then hang up.
                    saidBye = true
                    worker.schedule({ runCatching { server?.cancelConnection(device) } }, BYE_GRACE_MS, TimeUnit.MILLISECONDS)
                }
            }

            fun send(message: HostMessage) {
                // Only the latest table matters: drop one still waiting to go out.
                if (message is HostMessage.Table) waiting.removeAll { it is HostMessage.Table }
                waiting.addLast(message)
                pump()
            }

            fun pump() {
                if (inFlight != 0 || !subscribed) return
                if (frames.isEmpty()) {
                    val next = waiting.removeFirstOrNull() ?: return
                    frames.addAll(LinkCodec.frames(next, (mtu - 3).coerceIn(MIN_FRAME, MAX_FRAME)))
                }
                if (notify(device, frames.first())) {
                    frames.removeFirst()
                    failures = 0
                    val id = ++sequence
                    inFlight = id
                    // Some phones never confirm a notification: don't wait for ever.
                    worker.schedule({ if (inFlight == id) sent() }, CONFIRM_TIMEOUT_MS, TimeUnit.MILLISECONDS)
                } else if (++failures > MAX_FAILURES) {
                    // Gone without a goodbye: stop trying until they're back.
                    frames.clear()
                    waiting.clear()
                    failures = 0
                } else if (!retrying) {
                    retrying = true
                    worker.schedule({
                        retrying = false
                        pump()
                    }, RETRY_MS, TimeUnit.MILLISECONDS)
                }
            }

            fun sent() {
                inFlight = 0
                pump()
            }
        }
    }

    companion object {
        private val TO_HOST: UUID = UUID.fromString(PartyBluetooth.TO_HOST)
        private val TO_GUEST: UUID = UUID.fromString(PartyBluetooth.TO_GUEST)

        /** Client Characteristic Configuration: where a guest turns notifications on. */
        private val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

        private const val DEFAULT_MTU = 23
        private const val MIN_FRAME = 20
        private const val MAX_FRAME = 512
        private const val MAX_LINKS = 24
        private const val BYE_GRACE_MS = 600L
        private const val CONFIRM_TIMEOUT_MS = 500L
        private const val RETRY_MS = 30L
        private const val MAX_FAILURES = 100

        /** Android 12 and later ask for Nearby devices before an app may advertise or take connections. */
        fun missingPermissions(context: Context): List<String> =
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                emptyList()
            } else {
                listOf(Manifest.permission.BLUETOOTH_ADVERTISE, Manifest.permission.BLUETOOTH_CONNECT)
                    .filter { ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED }
            }
    }
}
