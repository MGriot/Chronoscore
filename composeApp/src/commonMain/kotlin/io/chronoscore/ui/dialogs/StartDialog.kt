package io.chronoscore.ui.dialogs

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.chronoscore.engine.GameAction
import io.chronoscore.engine.outcome
import io.chronoscore.model.GamePreset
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

/** One quick-start tile: tap starts it, long-press opens it in the setup. */
private class QuickStart(val title: String, val detail: String, val start: () -> Unit, val customize: () -> Unit)

/**
 * Home, shown once at launch: continue the last match, start a recent game or preset in one
 * tap with the same players, set up a custom game, or pick a saved match.
 */
@Composable
fun StartDialog(
    session: GameSession,
    summary: SessionSummary?,
    onContinue: () -> Unit,
    onNewGame: () -> Unit,
    onSavedMatches: () -> Unit,
    quickStarts: List<GamePreset> = emptyList(),
    onQuickStart: (GameAction.NewGame) -> Unit = {},
    onCustomize: (GamePreset?) -> Unit = { onNewGame() },
    /** The last match is decided: there is nothing to continue, only its recap to look at. */
    onViewResult: () -> Unit = onContinue,
) {
    val over = session.outcome().finished
    val openMatch = if (over) onViewResult else onContinue
    val c = ChronoTheme.colors
    // Dismissing keeps the match on the table, same as Continue.
    DialogFrame("Chronoscore", onContinue, maxWidth = 420.dp) {
        SectionLabel(stringResource(Res.string.last_match), topGap = 0.dp)
        Column(
            Modifier
                .fillMaxWidth()
                .clip(ChronoShapes.dialog)
                .background(c.raised)
                .border(1.dp, c.outline, ChronoShapes.dialog)
                .clickable(onClick = openMatch)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(session.gameName?.let { builtInName(it) } ?: stringResource(Res.string.no_game), style = ChronoTheme.type.body, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Note(session.players.joinToString(", ") { it.name })
            Note(
                (if (over) stringResource(Res.string.match_over) else stringResource(Res.string.round_n, session.round)) +
                    (summary?.let { (" " + stringResource(Res.string.last_played_suffix, formatDateTime(it.updatedAt))) } ?: ""),
            )
        }
        Pill(
            stringResource(if (over) Res.string.view_result else Res.string.continue_action), Modifier.fillMaxWidth(), style = PillStyle.PRIMARY,
            leadingIcon = if (over) ChronoIcons.Trophy else ChronoIcons.Play, trailingIcon = ChronoIcons.ArrowRight, textAlign = TextAlign.Start,
            onClick = openMatch,
        )

        SectionLabel(stringResource(Res.string.quick_start))
        val seats = session.players.size
        val tiles = listOf(
            QuickStart(
                session.gameName?.let { stringResource(Res.string.game_again, builtInName(it)) } ?: stringResource(Res.string.same_game_again),
                pluralStringResource(Res.plurals.players_count, seats, seats) + " · " + stringResource(Res.string.same_setup),
                start = { onQuickStart(session.rematch()) },
                customize = { onCustomize(null) },
            ),
        ) + quickStarts.map { preset ->
            QuickStart(builtInName(preset.name), presetLine(preset), { onQuickStart(preset.newGameAction()) }, { onCustomize(preset) })
        }
        tiles.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { QuickTile(it, Modifier.weight(1f)) }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        Note(stringResource(Res.string.quick_start_note))

        NavRow(stringResource(Res.string.custom_game), ChronoIcons.Plus, onClick = onNewGame)
        NavRow(stringResource(Res.string.saved_matches), ChronoIcons.Library, onClick = onSavedMatches)
        Note(stringResource(Res.string.new_game_keeps_short))
    }
}

@Composable
private fun presetLine(preset: GamePreset): String =
    preset.seatsLabel() + if (preset.options.darts == null) (" " + stringResource(Res.string.start_score_suffix, preset.startingScore)) else ""

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun QuickTile(tile: QuickStart, modifier: Modifier) {
    val c = ChronoTheme.colors
    Column(
        modifier
            .heightIn(min = 64.dp)
            .clip(ChronoShapes.control)
            .background(c.surface)
            .border(1.dp, c.outline, ChronoShapes.control)
            .combinedClickable(
                onClickLabel = stringResource(Res.string.start_named, tile.title), onLongClickLabel = stringResource(Res.string.change_setup),
                onLongClick = tile.customize, onClick = tile.start,
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            tile.title, style = ChronoTheme.type.body.copy(fontWeight = FontWeight.SemiBold, fontSize = 15.sp), color = c.text,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Text(tile.detail, style = ChronoTheme.type.body.copy(fontSize = 12.sp), color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
