package io.chronoscore.ui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.chronoscore.engine.RecapRow
import io.chronoscore.engine.RecapRowKind
import io.chronoscore.engine.Series
import io.chronoscore.engine.SeriesMatch
import io.chronoscore.engine.SeriesSeat
import io.chronoscore.engine.recapRows
import io.chronoscore.model.GameSession
import io.chronoscore.model.Player
import io.chronoscore.resources.*
import io.chronoscore.ui.board.DartsStatsTable
import io.chronoscore.ui.board.ScoreChart
import io.chronoscore.ui.board.resultHeadline
import io.chronoscore.ui.builtInName
import io.chronoscore.ui.formatScore
import io.chronoscore.ui.theme.ChronoIcons
import io.chronoscore.ui.theme.ChronoTheme
import io.chronoscore.ui.theme.parseHex
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The end of a match: who won, the series so far and every round, then Home. Closing it goes
 * back to the table, where the result can still be undone or a rematch started.
 */
@Composable
fun RecapDialog(
    session: GameSession,
    series: Series,
    onHome: () -> Unit,
    onNewGame: () -> Unit,
    onShare: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = ChronoTheme.colors
    val game = session.gameName?.let { builtInName(it) + " · " }.orEmpty()
    DialogFrame(
        game + stringResource(Res.string.match_over), onDismiss, maxWidth = 480.dp,
        footer = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill(stringResource(Res.string.share_result), Modifier.weight(1f), onClick = onShare)
                Pill(stringResource(Res.string.new_game), Modifier.weight(1f), onClick = onNewGame)
            }
            Pill(stringResource(Res.string.back_to_home), Modifier.fillMaxWidth(), style = PillStyle.PRIMARY, onClick = onHome)
        },
    ) {
        val outcome = series.matches.first { it.session.id == session.id }.outcome
        if (outcome.finished) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(ChronoIcons.Trophy, null, Modifier.size(24.dp), tint = c.text)
                Text(resultHeadline(session, outcome), style = ChronoTheme.type.body.copy(fontSize = 20.sp, fontWeight = FontWeight.SemiBold), color = c.text)
            }
        }
        RecapContent(session, series)
    }
}

/**
 * The recap itself, also a tab of the match log: with rematches, the overall wins and every
 * match's scores; then the picked match line by line with its total and chart.
 */
@Composable
internal fun RecapContent(session: GameSession, series: Series) {
    var pickedId by remember(session.id) { mutableStateOf(session.id) }
    val picked = series.matches.firstOrNull { it.session.id == pickedId } ?: series.matches.first { it.session.id == session.id }
    val several = series.matches.size > 1

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (several) {
            SectionLabel(stringResource(Res.string.overall), topGap = 0.dp)
            Column {
                series.seats.forEachIndexed { i, seat ->
                    if (i > 0) Hairline()
                    OverallRow(seat)
                }
            }
            SectionLabel(stringResource(Res.string.matches_head))
            MatchesTable(series, picked) { pickedId = it }
            Note(stringResource(Res.string.tap_match_note))
        }

        val shown = picked.session
        val label = stringResource(if (shown.options.darts != null) Res.string.darts else Res.string.round_by_round)
        SectionLabel(if (several) label + " · " + stringResource(Res.string.match_n, picked.number) else label)
        if (shown.options.darts != null) {
            if (shown.darts.isEmpty()) Note(stringResource(Res.string.nothing_scored_yet)) else DartsStatsTable(shown)
        } else {
            val rows = remember(shown) { shown.recapRows() }
            if (rows.isEmpty()) Note(stringResource(Res.string.nothing_scored_yet)) else RowsTable(shown, picked, rows)
            // Set sports count sets, too few to chart.
            if (shown.options.rally == null && shown.historyLog.isNotEmpty() && shown.round >= 2) {
                SectionLabel(stringResource(Res.string.score_by_round))
                ScoreChart(shown, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun OverallRow(seat: SeriesSeat) {
    val c = ChronoTheme.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = 44.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(width = 3.dp, height = 24.dp).background(parseHex(seat.player.colorHex)))
        Text(
            seat.player.name, style = ChronoTheme.type.body.copy(fontWeight = FontWeight.Medium), color = c.text,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
        )
        seat.points?.let {
            Text(stringResource(Res.string.points_in_all, formatScore(it)), style = ChronoTheme.type.body.copy(fontSize = 13.sp), color = c.muted, maxLines = 1)
        }
        Text(
            pluralStringResource(Res.plurals.wins_count, seat.wins, seat.wins),
            style = ChronoTheme.type.body.copy(fontWeight = FontWeight.SemiBold), color = c.text, maxLines = 1,
        )
    }
}

/** One row per match with every seat's final score; the winner's is bold. Tapping a row picks it. */
@Composable
private fun MatchesTable(series: Series, picked: SeriesMatch, onPick: (String) -> Unit) {
    val c = ChronoTheme.colors
    val seats = series.seats.map { it.player }.sortedBy { it.seatIndex }
    Column {
        HeaderRow(seats)
        series.matches.forEach { m ->
            Hairline()
            val name = stringResource(Res.string.match_n, m.number)
            TableRow(
                label = if (m.outcome.finished) name else name + " · " + stringResource(Res.string.in_progress),
                cells = seats.map { p -> m.session.player(p.id)?.let { formatScore(it.primaryScore) } ?: "–" },
                bold = seats.map { it.id in m.outcome.winners },
                modifier = Modifier
                    .then(if (m === picked) Modifier.background(c.raised) else Modifier)
                    .clickable(onClickLabel = stringResource(Res.string.show_rounds_of, name)) { onPick(m.session.id) },
            )
        }
    }
}

/** The match line by line, and the totals. */
@Composable
private fun RowsTable(session: GameSession, match: SeriesMatch, rows: List<RecapRow>) {
    val c = ChronoTheme.colors
    val seats = session.players.sortedBy { it.seatIndex }
    Column {
        HeaderRow(seats)
        rows.forEach { row ->
            Hairline()
            TableRow(
                label = row.label(),
                cells = seats.map { p -> row.points[p.id]?.let { formatScore(it, plus = row.kind == RecapRowKind.ROUND && it != 0) } ?: "–" },
            )
        }
        Box(Modifier.fillMaxWidth().height(2.dp).background(c.outline))
        TableRow(
            label = stringResource(if (session.options.rally != null) Res.string.sets else Res.string.total),
            cells = seats.map { formatScore(it.primaryScore) },
            bold = seats.map { true },
            marked = seats.map { it.id in match.outcome.winners },
        )
    }
}

@Composable
private fun RecapRow.label(): String = when (kind) {
    RecapRowKind.START -> stringResource(Res.string.starting_points)
    RecapRowKind.ROUND -> stringResource(Res.string.round_n, number)
    RecapRowKind.SET -> stringResource(Res.string.set_n, number)
    RecapRowKind.FRAME -> stringResource(Res.string.frame_n, number)
    RecapRowKind.CATEGORY, RecapRowKind.BONUS -> builtInName(name)
}

@Composable
private fun HeaderRow(seats: List<Player>) {
    val c = ChronoTheme.colors
    Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(LABEL_WIDTH))
        seats.forEach { p ->
            Column(Modifier.weight(1f).padding(horizontal = 2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth().height(3.dp).background(parseHex(p.colorHex)))
                Text(
                    p.name, style = ChronoTheme.type.body.copy(fontSize = 11.sp), color = c.text,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun TableRow(
    label: String,
    cells: List<String>,
    modifier: Modifier = Modifier,
    bold: List<Boolean> = emptyList(),
    /** Cells with the winner's trophy; the bold ones unless told apart. */
    marked: List<Boolean> = bold,
) {
    val c = ChronoTheme.colors
    Row(modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            label, style = ChronoTheme.type.body.copy(fontSize = 12.sp, lineHeight = 14.sp), color = c.muted,
            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(LABEL_WIDTH).padding(horizontal = 4.dp),
        )
        cells.forEachIndexed { i, text ->
            val strong = bold.getOrElse(i) { false }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                if (marked.getOrElse(i) { false }) {
                    Icon(ChronoIcons.Trophy, stringResource(Res.string.speech_winner), Modifier.size(12.dp), tint = c.text)
                }
                Text(
                    text,
                    style = ChronoTheme.type.counter.copy(fontSize = 14.sp, fontWeight = if (strong) FontWeight.Bold else FontWeight.Medium),
                    color = if (bold.isEmpty() || strong) c.text else c.muted, textAlign = TextAlign.Center, maxLines = 1,
                )
            }
        }
    }
}

private val LABEL_WIDTH = 76.dp
