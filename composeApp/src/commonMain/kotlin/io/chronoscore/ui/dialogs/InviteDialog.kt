package io.chronoscore.ui.dialogs

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.chronoscore.model.GameSession
import io.chronoscore.party.PartyFailure
import io.chronoscore.party.PartyHost
import io.chronoscore.party.PartyHosting
import io.chronoscore.party.PartyRoom
import io.chronoscore.party.PartyState
import io.chronoscore.party.PartyTransport
import io.chronoscore.party.qrModules
import io.chronoscore.resources.*
import io.chronoscore.ui.builtInName
import io.chronoscore.ui.theme.ChronoIcons
import io.chronoscore.ui.theme.ChronoShapes
import io.chronoscore.ui.theme.ChronoTheme
import org.jetbrains.compose.resources.stringResource

/**
 * Asks for what hosting over Bluetooth needs (on Android: the Nearby devices permission, then
 * Bluetooth on) and answers whether hosting can go ahead.
 */
fun interface BluetoothAccess {
    fun ask(onResult: (Boolean) -> Unit)
}

val LocalBluetoothAccess = staticCompositionLocalOf { BluetoothAccess { it(false) } }

/**
 * Invite players: hosts this table over Wi-Fi or Bluetooth and shows the QR code guests scan, who
 * is in, and the lock. Hosting goes on after the dialog closes, until Stop hosting.
 */
@Composable
fun InviteDialog(hosting: PartyHosting, session: GameSession, onDismiss: () -> Unit) {
    val host by hosting.current.collectAsState()
    val state by host.state.collectAsState()
    val room by host.room.collectAsState()
    val access = LocalBluetoothAccess.current
    // Opening the screen, or picking the other way to join, is the request to host.
    LaunchedEffect(host) {
        if (host.state.value is PartyState.Off || host.state.value is PartyState.Failed) host.start()
    }
    val live = state is PartyState.On || state is PartyState.Starting
    DialogFrame(
        stringResource(Res.string.invite_players), onDismiss, maxWidth = 440.dp,
        footer = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (live) {
                    Pill(stringResource(Res.string.stop_hosting), Modifier.weight(1f)) {
                        host.stop()
                        onDismiss()
                    }
                }
                Pill(stringResource(Res.string.done), Modifier.weight(1f), style = PillStyle.PRIMARY, onClick = onDismiss)
            }
        },
    ) {
        if (hosting.hosts.size > 1) {
            val ways = hosting.hosts.map { it.transport }
            Segmented(
                ways.map { transportName(it) },
                ways.indexOf(host.transport),
                onSelect = { hosting.use(ways[it]) },
                modifier = Modifier.padding(bottom = 12.dp),
            )
        }
        when (val s = state) {
            PartyState.Off, PartyState.Starting -> Note(stringResource(Res.string.invite_starting))
            is PartyState.Failed -> Failure(s.reason, hosting, host, access)
            is PartyState.On -> {
                Hosting(s, host, room, session)
            }
        }
    }
}

@Composable
private fun transportName(transport: PartyTransport): String = when (transport) {
    PartyTransport.WIFI -> stringResource(Res.string.transport_wifi)
    PartyTransport.BLUETOOTH -> stringResource(Res.string.transport_bluetooth)
}

/** Why hosting didn't start, and the way out. */
@Composable
private fun Failure(reason: PartyFailure, hosting: PartyHosting, host: PartyHost, access: BluetoothAccess) {
    // Whatever the answer, try again: the screen then shows where things stand.
    val askThenStart = { access.ask { host.start() } }
    Note(
        when (reason) {
            PartyFailure.NO_NETWORK -> stringResource(Res.string.invite_no_network)
            PartyFailure.NO_PORT -> stringResource(Res.string.invite_no_port)
            PartyFailure.NO_BLUETOOTH -> stringResource(Res.string.invite_no_bluetooth)
            PartyFailure.BLUETOOTH_OFF -> stringResource(Res.string.invite_bluetooth_off)
            PartyFailure.NEEDS_PERMISSION -> stringResource(Res.string.invite_needs_permission)
            PartyFailure.ADVERTISE_FAILED -> stringResource(Res.string.invite_advertise_failed)
        },
    )
    val action = Modifier.fillMaxWidth().padding(top = 8.dp)
    when (reason) {
        PartyFailure.NEEDS_PERMISSION -> Pill(stringResource(Res.string.allow_bluetooth), action, style = PillStyle.PRIMARY, onClick = askThenStart)
        PartyFailure.BLUETOOTH_OFF -> Pill(stringResource(Res.string.turn_on_bluetooth), action, style = PillStyle.PRIMARY, onClick = askThenStart)
        PartyFailure.NO_BLUETOOTH -> Pill(stringResource(Res.string.use_wifi), action) { hosting.use(PartyTransport.WIFI) }
        else -> Pill(stringResource(Res.string.try_again), action) { host.start() }
    }
    // No Wi-Fi around: Bluetooth needs none.
    if (reason == PartyFailure.NO_NETWORK && hosting.has(PartyTransport.BLUETOOTH)) {
        Pill(stringResource(Res.string.use_bluetooth), action) { hosting.use(PartyTransport.BLUETOOTH) }
    }
}

@Composable
private fun Hosting(state: PartyState.On, host: PartyHost, room: PartyRoom?, session: GameSession) {
    val c = ChronoTheme.colors
    val scanHint = stringResource(Res.string.invite_qr_description)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        QrCode(state.url, Modifier.size(232.dp).semantics { contentDescription = scanHint })
        if (host.transport == PartyTransport.BLUETOOTH) {
            Text(
                stringResource(Res.string.shown_as, state.address), style = ChronoTheme.type.body, color = c.text,
                textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.dp),
            )
        } else {
            SelectionContainer {
                Text(
                    state.address, style = ChronoTheme.type.body, color = c.text, textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 10.dp),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(Res.string.network_named, state.network), style = ChronoTheme.type.label, color = c.muted)
                if (state.networks.size > 1) TextAction(stringResource(Res.string.change_network)) { host.nextNetwork() }
            }
        }
    }
    val bluetooth = host.transport == PartyTransport.BLUETOOTH
    Note(stringResource(if (bluetooth) Res.string.invite_scan_bluetooth else Res.string.invite_scan))

    if (room != null) {
        val guests by room.guests.collectAsState()
        val locked by room.locked.collectAsState()
        SectionLabel(stringResource(Res.string.guests_count, guests.size))
        if (guests.isEmpty()) Note(stringResource(Res.string.no_guests))
        guests.forEach { guest -> GuestRow(guest, session, onRemove = { room.remove(guest.id) }) }
        SwitchRow(stringResource(Res.string.lock_table), stringResource(Res.string.lock_table_note), locked) { room.setLocked(it) }
    }
    Note(stringResource(if (bluetooth) Res.string.invite_help_bluetooth else Res.string.invite_help))
}

@Composable
private fun GuestRow(guest: PartyRoom.Guest, session: GameSession, onRemove: () -> Unit) {
    val c = ChronoTheme.colors
    val name = guest.name.ifEmpty { stringResource(Res.string.guest_unnamed) }
    val seat = guest.seatId?.let(session::player)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(name, style = ChronoTheme.type.body, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                if (seat != null) stringResource(Res.string.guest_plays, builtInName(seat.name)) else stringResource(Res.string.guest_watches),
                style = ChronoTheme.type.label, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        IconTap(ChronoIcons.Close, stringResource(Res.string.remove_named, name), tint = c.muted, onClick = onRemove)
    }
}

/** The QR code, dark on a white card with its quiet zone, whatever the theme. */
@Composable
private fun QrCode(text: String, modifier: Modifier = Modifier) {
    val modules = remember(text) { qrModules(text) } ?: return
    // A quiet zone of about four modules round the code, which scanners need.
    Box(modifier.clip(ChronoShapes.control).background(Color.White).padding(20.dp)) {
        Canvas(Modifier.size(192.dp)) {
            val cell = size.minDimension / modules.size
            modules.forEachIndexed { y, row ->
                row.forEachIndexed { x, dark ->
                    if (dark) drawRect(Color.Black, Offset(x * cell, y * cell), Size(cell + 0.5f, cell + 0.5f))
                }
            }
        }
    }
}
