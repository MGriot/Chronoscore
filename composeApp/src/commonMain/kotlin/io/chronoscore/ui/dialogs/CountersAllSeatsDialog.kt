package io.chronoscore.ui.dialogs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.chronoscore.engine.GameAction
import io.chronoscore.model.GameSession
import io.chronoscore.model.Limits
import io.chronoscore.model.SubCounterPresets
import io.chronoscore.ui.theme.ChronoTheme
import io.chronoscore.resources.*
import io.chronoscore.ui.builtInName
import org.jetbrains.compose.resources.stringResource

/**
 * Counters on every seat (UI kit · Menu & all seats). Turning a counter on adds it to every
 * seat at 0; seats already holding four counters are skipped and named.
 */
@Composable
fun CountersAllSeatsDialog(
    session: GameSession,
    dispatch: (GameAction) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = ChronoTheme.colors
    var custom by remember { mutableStateOf("") }
    var skippedNote by remember { mutableStateOf<(@Composable () -> String)?>(null) }
    val seats = session.players.size

    val names = (SubCounterPresets + session.players.flatMap { p -> p.subCounters.map { it.name } })
        .distinctBy { it.lowercase() }

    fun seatsWith(name: String) = session.players.count { p -> p.subCounters.any { it.name.equals(name, ignoreCase = true) } }

    fun enable(name: String) {
        val skipped = session.players.filter { p ->
            p.subCounters.none { it.name.equals(name, ignoreCase = true) } && p.subCounters.size >= Limits.MAX_SUB_COUNTERS
        }
        skippedNote = if (skipped.isEmpty()) null
        else ({ stringResource(Res.string.counters_skipped, builtInName(name), skipped.joinToString { it.name }, Limits.MAX_SUB_COUNTERS) })
        dispatch(GameAction.SetCounterOnAllSeats(name, enabled = true))
    }

    DialogFrame(stringResource(Res.string.counters_every_seat), onDismiss, maxWidth = 420.dp) {
        Note(stringResource(Res.string.counters_all_note))

        Column {
            names.forEachIndexed { i, name ->
                if (i > 0) Hairline()
                val on = seatsWith(name)
                val state = when (on) {
                    0 -> SwitchState.OFF
                    seats -> SwitchState.ON
                    else -> SwitchState.PARTIAL
                }
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(builtInName(name), style = ChronoTheme.type.body, color = c.text)
                        Text(
                            if (on == 0) stringResource(Res.string.off) else stringResource(Res.string.on_n_of_seats, on, seats),
                            style = ChronoTheme.type.body.copy(fontSize = 12.sp), color = c.muted,
                        )
                    }
                    ChronoSwitch(state, description = stringResource(Res.string.toggle_every_seat, builtInName(name)), onToggle = {
                        if (state == SwitchState.ON) {
                            skippedNote = null
                            dispatch(GameAction.SetCounterOnAllSeats(name, enabled = false))
                        } else enable(name)
                    })
                }
            }
        }

        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChronoTextField(
                value = custom,
                onValueChange = { custom = it },
                label = stringResource(Res.string.custom_counter_all),
                placeholder = stringResource(Res.string.counter_example_hint),
                maxLength = Limits.MAX_NAME_LENGTH,
                showCounter = false,
                modifier = Modifier.weight(1f),
            )
            Pill(stringResource(Res.string.add), enabled = custom.isNotBlank()) {
                enable(custom.trim())
                custom = ""
            }
        }
        skippedNote?.let { Text(it(), style = ChronoTheme.type.body.copy(fontSize = 13.sp), color = c.negative) }
        Note(stringResource(Res.string.counters_limit_note, Limits.MAX_SUB_COUNTERS))
    }
}
