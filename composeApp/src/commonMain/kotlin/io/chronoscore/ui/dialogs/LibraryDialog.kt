package io.chronoscore.ui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.chronoscore.model.GameSession
import io.chronoscore.model.SessionSummary
import io.chronoscore.ui.formatDateTime
import io.chronoscore.ui.theme.ChronoIcons
import io.chronoscore.ui.theme.ChronoShapes
import io.chronoscore.ui.theme.ChronoTheme
import io.chronoscore.resources.*
import org.jetbrains.compose.resources.pluralStringResource
import io.chronoscore.ui.builtInName
import org.jetbrains.compose.resources.stringResource

/** Distinct game names, most recently played first. */
fun knownGames(summaries: List<SessionSummary>): List<String> =
    summaries.mapNotNull { it.gameName }.distinctBy { it.lowercase() }

/**
 * Saved matches grouped by game. Each match keeps its own players, counters and log;
 * Continue switches the table to it. The current match can be filed under a game here.
 */
@Composable
fun LibraryDialog(
    current: GameSession,
    summaries: List<SessionSummary>,
    onSetGame: (String?) -> Unit,
    onOpen: (String) -> Unit,
    onDelete: (String) -> Unit,
    onDismiss: () -> Unit,
    filesAvailable: Boolean = false,
    onExportBackup: () -> Unit = {},
    onImportBackup: () -> Unit = {},
    onExportCsv: () -> Unit = {},
    /** Result of the last export or import, shown under the buttons. */
    notice: String? = null,
    onStats: () -> Unit = {},
    /** Deletes every match of the named game, the current one included. */
    onDeleteGame: (String) -> Unit = {},
) {
    val c = ChronoTheme.colors
    // Keyed on the match: deleting its game replaces the current match.
    var game by remember(current.id) { mutableStateOf(current.gameName.orEmpty()) }
    var confirmDelete by remember { mutableStateOf<String?>(null) }
    var confirmGame by remember { mutableStateOf<String?>(null) }
    val games = knownGames(summaries)

    DialogFrame(stringResource(Res.string.saved_matches), onDismiss, maxWidth = 460.dp) {
        GamePicker(
            value = game,
            onValueChange = { game = it; onSetGame(it.ifBlank { null }) },
            knownGames = games,
            label = stringResource(Res.string.match_belongs_to),
        )
        NavRow(stringResource(Res.string.players_stats), ChronoIcons.Person, onClick = onStats)
        if (filesAvailable) {
            SectionLabel(stringResource(Res.string.backup))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill(stringResource(Res.string.export_all), Modifier.weight(1f), leadingIcon = ChronoIcons.Export, onClick = onExportBackup)
                Pill(stringResource(Res.string.import), Modifier.weight(1f), leadingIcon = ChronoIcons.Import, onClick = onImportBackup)
            }
            Pill(stringResource(Res.string.match_as_csv), Modifier.fillMaxWidth(), leadingIcon = ChronoIcons.Sheet, onClick = onExportCsv)
            Note(notice ?: stringResource(Res.string.backup_note))
        }

        // Show the current match under its (possibly just edited) game.
        val rows = summaries.map { if (it.id == current.id) it.copy(gameName = game.trim().ifEmpty { null }) else it }
        val groups = rows.groupBy { it.gameName?.lowercase() }.values
            .sortedByDescending { group -> group.maxOf { it.updatedAt } }

        if (rows.isEmpty()) Note(stringResource(Res.string.no_saved_matches))

        groups.forEach { group ->
            val name = group.first().gameName
            val key = name?.lowercase()
            val confirmingGame = key != null && confirmGame == key
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SectionLabel(
                    (name?.let { builtInName(it) } ?: stringResource(Res.string.no_game)) + "  ·  " + pluralStringResource(Res.plurals.matches_count, group.size, group.size),
                    Modifier.weight(1f),
                    topGap = 0.dp,
                )
                if (name != null) {
                    // Deleting the whole game sits behind a ⋯ menu, apart from each match's own trash icon.
                    IconTap(ChronoIcons.More, stringResource(Res.string.more_for, name), tint = c.muted) {
                        confirmGame = if (confirmingGame) null else key
                        confirmDelete = null
                    }
                }
            }
            if (name != null && confirmingGame) {
                val matches = pluralStringResource(Res.plurals.matches_count, group.size, group.size)
                Note(stringResource(if (group.any { it.id == current.id }) Res.string.delete_game_note_current else Res.string.delete_game_note, matches))
                Pill(stringResource(Res.string.delete_all_named, name), Modifier.fillMaxWidth(), style = PillStyle.DESTRUCTIVE) {
                    onDeleteGame(name)
                    confirmGame = null
                }
            }
            group.forEach { s ->
                MatchRow(
                    summary = s,
                    isCurrent = s.id == current.id,
                    confirming = confirmDelete == s.id,
                    onOpen = { onOpen(s.id); onDismiss() },
                    onDelete = {
                        if (confirmDelete == s.id) {
                            onDelete(s.id)
                            confirmDelete = null
                        } else {
                            confirmDelete = s.id
                            confirmGame = null
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun MatchRow(
    summary: SessionSummary,
    isCurrent: Boolean,
    confirming: Boolean,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
) {
    val c = ChronoTheme.colors
    // The whole card opens the match; the chevron says so.
    Row(
        Modifier
            .fillMaxWidth()
            .clip(ChronoShapes.control)
            .background(c.surface)
            .border(if (isCurrent) 1.5.dp else 1.dp, if (isCurrent) c.text else c.outline, ChronoShapes.control)
            .clickable(enabled = !isCurrent, onClickLabel = stringResource(Res.string.continue_match), onClick = onOpen)
            .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                formatDateTime(summary.createdAt),
                style = ChronoTheme.type.body.copy(fontWeight = FontWeight.Medium), color = c.text,
            )
            val players = summary.playerNames.size
            Text(
                listOf(
                    pluralStringResource(Res.plurals.players_count, players, players),
                    stringResource(Res.string.round_n, summary.round),
                    pluralStringResource(Res.plurals.changes_count, summary.entryCount, summary.entryCount),
                ).joinToString(" · "),
                style = ChronoTheme.type.body.copy(fontSize = 13.sp), color = c.muted,
            )
            Text(
                summary.playerNames.map { builtInName(it) }.joinToString(" · "),
                style = ChronoTheme.type.body.copy(fontSize = 13.sp), color = c.muted,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (isCurrent) {
            Text(
                stringResource(Res.string.current_caps), style = ChronoTheme.type.label.copy(fontSize = 11.sp), color = c.onPrimary,
                modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(c.primary).padding(horizontal = 8.dp, vertical = 4.dp),
            )
        } else {
            if (confirming) Pill(stringResource(Res.string.delete), style = PillStyle.DESTRUCTIVE, onClick = onDelete)
            else IconTap(ChronoIcons.Trash, stringResource(Res.string.delete_match), tint = c.muted, onClick = onDelete)
            Icon(ChronoIcons.ChevronRight, null, Modifier.size(20.dp), tint = c.muted)
        }
    }
}
