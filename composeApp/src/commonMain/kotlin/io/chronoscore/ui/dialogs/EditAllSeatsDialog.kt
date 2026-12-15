package io.chronoscore.ui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.chronoscore.engine.BulkMode
import io.chronoscore.engine.Entry
import io.chronoscore.engine.GameAction
import io.chronoscore.model.GameSession
import io.chronoscore.model.Limits
import io.chronoscore.model.Player
import io.chronoscore.ui.formatScore
import io.chronoscore.ui.theme.ChronoShapes
import io.chronoscore.ui.theme.ChronoTheme
import io.chronoscore.ui.theme.MinTouch
import io.chronoscore.ui.theme.parseHex
import io.chronoscore.resources.*
import org.jetbrains.compose.resources.pluralStringResource
import io.chronoscore.ui.builtInName
import org.jetbrains.compose.resources.stringResource

/**
 * Edit all seats (UI kit · Menu & all seats): one score or counter for many seats in one step,
 * with a per-seat preview. Logged as one entry per seat; a single Undo reverts the whole change.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditAllSeatsDialog(
    session: GameSession,
    dispatch: (GameAction) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = ChronoTheme.colors
    var selected by remember { mutableStateOf(session.players.map { it.id }.toSet()) }
    var counter by remember { mutableStateOf<String?>(null) }
    var text by remember { mutableStateOf("") }

    val counterNames = session.players.flatMap { p -> p.subCounters.map { it.name } }
        .distinctBy { it.lowercase() }
    val entry = Entry.parse(text)

    fun Player.currentValue(): Int? =
        if (counter == null) primaryScore
        else subCounters.firstOrNull { it.name.equals(counter, ignoreCase = true) }?.value

    // Nothing typed yet: every seat stays as it is.
    fun next(current: Int) = entry?.next(current) ?: current

    val targets = session.players.filter { it.id in selected }
    val affected = targets.count { p -> p.currentValue()?.let { next(it) != it } == true }

    DialogFrame(stringResource(Res.string.edit_all_seats), onDismiss, maxWidth = 440.dp, closeOnOutsideTap = false) {
        SectionLabel(stringResource(Res.string.seats), topGap = 0.dp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val all = selected.size == session.players.size
            Pill(stringResource(Res.string.all), selected = all) { selected = if (all) emptySet() else session.players.map { it.id }.toSet() }
            session.players.forEach { p ->
                val on = p.id in selected
                Pill(p.name, selected = on, accent = parseHex(p.colorHex)) {
                    selected = if (on) selected - p.id else selected + p.id
                }
            }
        }

        SectionLabel(stringResource(Res.string.what))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(stringResource(Res.string.score), selected = counter == null) { counter = null }
            counterNames.forEach { name ->
                Pill(builtInName(name), selected = counter.equals(name, ignoreCase = true)) { counter = name }
            }
        }

        EquationLine(text)
        EquationKeys(text, entry) { text = it }
        Note(stringResource(Res.string.edit_all_note))

        Column {
            targets.forEachIndexed { i, p ->
                if (i > 0) Hairline()
                val current = p.currentValue()
                // Rows the change leaves as they are are dimmed, which is why they aren't counted in "Apply to n seats".
                val unchanged = current == null || next(current) == current
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 42.dp).alpha(if (unchanged) 0.45f else 1f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(width = 3.dp, height = 18.dp).background(parseHex(p.colorHex)))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        p.name, style = ChronoTheme.type.body.copy(fontWeight = FontWeight.Medium), color = c.text,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                    )
                    if (current == null) {
                        Text(stringResource(Res.string.no_counter, builtInName(counter!!)), style = ChronoTheme.type.body.copy(fontSize = 13.sp), color = c.muted)
                    } else {
                        Text("$current  →", style = ChronoTheme.type.body.copy(fontSize = 14.sp), color = c.muted)
                        Text(
                            "${next(current)}", style = ChronoTheme.type.counter.copy(fontSize = 17.sp), color = c.text,
                            textAlign = TextAlign.End, modifier = Modifier.widthIn(min = 52.dp),
                        )
                    }
                }
            }
        }

        Pill(
            pluralStringResource(Res.plurals.apply_to_seats, affected, affected),
            Modifier.fillMaxWidth(), style = PillStyle.PRIMARY, enabled = entry != null && affected > 0,
        ) {
            dispatch(
                GameAction.BulkEdit(
                    playerIds = targets.map { it.id },
                    counterName = counter,
                    mode = if (entry?.relative == true) BulkMode.ADD else BulkMode.SET,
                    value = entry?.value ?: 0,
                ),
            )
            onDismiss()
        }
        Note(stringResource(Res.string.edit_all_log_note))
    }
}
