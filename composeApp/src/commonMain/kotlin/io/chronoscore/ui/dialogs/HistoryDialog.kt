package io.chronoscore.ui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.chronoscore.engine.Entry
import io.chronoscore.model.CounterTarget
import io.chronoscore.model.GameSession
import io.chronoscore.model.ScoreHistoryEntry
import io.chronoscore.ui.formatDateTime
import io.chronoscore.ui.formatScore
import io.chronoscore.ui.board.DartsStatsTable
import io.chronoscore.ui.board.ScoreChart
import io.chronoscore.ui.theme.ChronoIcons
import io.chronoscore.ui.theme.ChronoShapes
import io.chronoscore.ui.theme.ChronoTheme
import io.chronoscore.ui.theme.parseHex

/**
 * Match log (UI kit · Dialogs): round-by-round transactions with undo and redo. Outside darts,
 * tapping an entry opens it to correct or delete it ([onEditEntry]).
 */
@Composable
fun HistoryDialog(
    session: GameSession,
    onUndo: () -> Unit,
    onNextRound: () -> Unit,
    onDismiss: () -> Unit,
    onRedo: () -> Unit = {},
    onEditEntry: ((entryId: String) -> Unit)? = null,
) {
    val c = ChronoTheme.colors
    val o = session.options
    // Darts scores come from the darts thrown, so their entries can't be changed by hand.
    val editable = onEditEntry != null && o.darts == null
    DialogFrame("${session.gameName ?: "Match log"} · Round ${session.round}", onDismiss, maxWidth = 440.dp) {
        Note((if (session.gameName == null) "No game set" else "Match log") + " · started ${formatDateTime(session.timestamp)}")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("Undo", Modifier.weight(1f), enabled = session.canUndo, leadingIcon = ChronoIcons.Undo, onClick = onUndo)
            Pill("Redo", Modifier.weight(1f), enabled = session.canRedo, leadingIcon = ChronoIcons.Redo, onClick = onRedo)
        }
        // With the turn tracker, passing the last seat's turn advances the round.
        if (!o.turnTracking && !session.roundLimitReached) {
            Pill("Next round →", Modifier.fillMaxWidth(), style = PillStyle.PRIMARY, onClick = onNextRound)
        }
        if (editable && session.historyLog.isNotEmpty()) Note("Tap an entry to correct or delete it.")

        if (session.historyLog.isEmpty()) {
            Note(
                when {
                    o.darts != null -> "No score changes yet. Enter each dart on the board keypad."
                    o.sheetMode -> "No score changes yet. Tap a cell of the round sheet to enter points."
                    else -> "No score changes yet. Tap a seat's left or right half to count."
                },
            )
        }

        if (o.darts != null && session.darts.isNotEmpty()) {
            SectionLabel("Darts")
            DartsStatsTable(session)
        }
        // From round 2 on, how the scores moved; the log below is its table.
        if (o.darts == null && o.rally == null && session.historyLog.isNotEmpty() && session.round >= 2) {
            SectionLabel("Score by round")
            ScoreChart(session, Modifier.fillMaxWidth())
        }

        val players = session.players.associateBy { it.id }
        // Darts over several legs restart the rounds each leg, so the log groups by leg too.
        val legOf = session.darts.associate { it.id to it.leg }
        val legs = o.darts?.let { it.playsLegs && (it.legs > 1 || it.sets > 1) } == true
        session.historyLog
            .groupBy { (if (legs) legOf[it.batchId] ?: 1 else 1) to it.round }
            .entries
            .sortedWith(compareByDescending<Map.Entry<Pair<Int, Int>, *>> { it.key.first }.thenByDescending { it.key.second })
            .forEach { (key, entries) ->
                val (leg, round) = key
                SectionLabel(if (legs) "Leg $leg · Round $round" else "Round $round")
                Column {
                    entries.asReversed().forEachIndexed { i, e ->
                        if (i > 0) Hairline()
                        val player = players[e.playerId]
                        val counter = session.entryLabel(e)
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 44.dp)
                                .then(
                                    if (editable) Modifier.clickable(onClickLabel = "Correct ${player?.name ?: "entry"} · $counter") {
                                        onEditEntry?.invoke(e.id)
                                    } else Modifier,
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(width = 3.dp, height = 18.dp).background(player?.colorHex?.let(::parseHex) ?: c.outline))
                            Spacer(Modifier.width(10.dp))
                            Text(
                                player?.name ?: "?", style = ChronoTheme.type.body.copy(fontWeight = FontWeight.Medium),
                                color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                            )
                            Text(
                                counter, style = ChronoTheme.type.body.copy(fontSize = 13.sp), color = c.muted,
                                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                            )
                            Text(
                                (if (e.delta > 0) "+" else "−") + kotlin.math.abs(e.delta),
                                style = ChronoTheme.type.counter.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
                                color = if (e.delta > 0) c.positive else c.negative,
                                textAlign = TextAlign.End, modifier = Modifier.widthIn(min = 52.dp),
                            )
                            Text(
                                "${e.resultingValue}", style = ChronoTheme.type.counter.copy(fontSize = 15.sp),
                                color = c.text, textAlign = TextAlign.End, modifier = Modifier.widthIn(min = 52.dp),
                            )
                        }
                    }
                }
            }

    }
}

/** What a log entry changed, e.g. "Score", "Poison" or "Cmdr · Mara". */
internal fun GameSession.entryLabel(entry: ScoreHistoryEntry): String {
    val player = player(entry.playerId)
    return when (val t = entry.target) {
        CounterTarget.Primary -> "Score"
        is CounterTarget.Sub -> player?.subCounters?.firstOrNull { it.id == t.subCounterId }?.name ?: "Counter"
        is CounterTarget.Commander -> "Cmdr · " + (player(t.fromPlayerId)?.name ?: "?")
    }
}

/**
 * Corrects one log entry: the keypad gives the entry's new change ("+5", "−3" or "12"), and the
 * counter moves by the difference. Delete takes the change out of the log altogether.
 */
@Composable
fun EntryDialog(
    session: GameSession,
    entry: ScoreHistoryEntry,
    onApply: (delta: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = ChronoTheme.colors
    var text by remember(entry.id) { mutableStateOf("") }
    var confirmDelete by remember(entry.id) { mutableStateOf(false) }
    val typed = Entry.parse(text)
    // Here a leading sign is part of the change itself, not a change to it.
    val preview = typed?.value
    val player = session.player(entry.playerId)
    val title = "${player?.name ?: "?"} · ${session.entryLabel(entry)} · Round ${entry.round}"

    DialogFrame(title, onDismiss, maxWidth = 400.dp) {
        Note("Logged at ${formatDateTime(entry.timestamp)}. Later changes to this counter move with it.")
        EquationLine(text, hint = "The new change, e.g. +5 or −3")
        Row(
            Modifier.fillMaxWidth().heightIn(min = 72.dp).clip(ChronoShapes.control).background(c.surface)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(formatScore(entry.delta, plus = true), style = ChronoTheme.type.counter.copy(fontSize = 22.sp), color = c.muted)
            Icon(ChronoIcons.ArrowRight, null, Modifier.padding(horizontal = 10.dp).size(18.dp), tint = c.muted)
            Text(
                preview?.let { if (it == 0) "deleted" else formatScore(it, plus = true) } ?: "no result yet",
                style = if (preview != null && preview != 0) ChronoTheme.type.score.copy(fontSize = 48.sp, lineHeight = 52.sp)
                else ChronoTheme.type.body,
                color = if (preview == null) c.muted.copy(alpha = 0.7f) else c.text,
                textAlign = TextAlign.End, maxLines = 1, modifier = Modifier.weight(1f),
            )
        }
        EquationKeys(text, typed) { text = it }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(
                if (confirmDelete) "Tap to confirm" else "Delete entry", Modifier.weight(1f),
                style = if (confirmDelete) PillStyle.DESTRUCTIVE else PillStyle.SECONDARY,
                leadingIcon = ChronoIcons.Trash,
            ) {
                if (confirmDelete) {
                    onApply(0)
                    onDismiss()
                } else confirmDelete = true
            }
            Pill("Apply", Modifier.weight(1f), style = PillStyle.PRIMARY, enabled = preview != null) {
                onApply(preview ?: return@Pill)
                onDismiss()
            }
        }
    }
}
