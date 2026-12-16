package io.chronoscore.ui.board

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.chronoscore.engine.Outcome
import io.chronoscore.engine.sheetState
import io.chronoscore.model.GameSession
import io.chronoscore.model.Player
import io.chronoscore.ui.formatScore
import io.chronoscore.ui.theme.ChronoTheme
import io.chronoscore.ui.theme.parseHex
import io.chronoscore.resources.*
import io.chronoscore.ui.builtInName
import org.jetbrains.compose.resources.stringResource

private val CATEGORY_COLUMN = 128.dp
private val MIN_SEAT_COLUMN = 52.dp
private val ROW_HEIGHT = 40.dp

/**
 * A score sheet by category: one row per category, one column per seat. Tap a box to score
 * it; the bonus (when the sheet has one) and the totals add up below.
 */
@Composable
fun CategorySheetBoard(
    session: GameSession,
    outcome: Outcome,
    onCell: (playerId: String, categoryId: String) -> Unit,
    onEditSeat: (playerId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = ChronoTheme.colors
    val sheet = session.options.scoreSheet ?: return
    val state = session.sheetState() ?: return
    val players = session.players.sortedBy { it.seatIndex }
    val shape = RoundedCornerShape(10.dp)
    BoxWithConstraints(modifier.clip(shape).background(c.surface).border(1.dp, c.outline, shape)) {
        // Seats share the width (the names give some up on a phone); when even narrow columns
        // don't fit, the sheet scrolls sideways.
        val nameWidth = minOf(CATEGORY_COLUMN, maxWidth * 0.36f)
        val seatWidth = ((maxWidth - nameWidth - 8.dp) / players.size.coerceAtLeast(1)).coerceAtLeast(MIN_SEAT_COLUMN)
        val tableWidth = nameWidth + seatWidth * players.size
        val wide = tableWidth + 8.dp > maxWidth
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .then(if (wide) Modifier.horizontalScroll(rememberScrollState()) else Modifier)
                .padding(4.dp),
        ) {
            Row(Modifier.heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    builtInName(sheet.name).ifBlank { stringResource(Res.string.score_sheet) }.uppercase(), style = ChronoTheme.type.label, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.width(nameWidth).padding(start = 6.dp).semantics { heading() },
                )
                players.forEach { p -> SeatHead(p, seatWidth, winner = p.id in outcome.winners) { onEditSeat(p.id) } }
            }
            Hairline(tableWidth)
            val lastUpper = sheet.categories.indexOfLast { it.upper }
            sheet.categories.forEachIndexed { i, category ->
                Row(Modifier.height(ROW_HEIGHT), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        builtInName(category.name).ifBlank { stringResource(Res.string.category) }, style = ChronoTheme.type.body.copy(fontSize = 14.sp, lineHeight = 16.sp), color = c.text,
                        maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(nameWidth).padding(start = 6.dp),
                    )
                    players.forEach { p ->
                        val value = state.lines[p.id]?.values?.get(category.id)
                        SheetBox(
                            text = value?.let(::formatScore) ?: "",
                            spoken = "${p.name}, ${builtInName(category.name)}, " + (value?.toString() ?: stringResource(Res.string.empty_box)),
                            action = stringResource(Res.string.score_category_for, builtInName(category.name), p.name),
                            width = seatWidth,
                        ) { onCell(p.id, category.id) }
                    }
                }
                // Yahtzee's upper section ends with its sum and bonus.
                if (i == lastUpper && sheet.bonusAt != null) {
                    Hairline(tableWidth)
                    SumRow(stringResource(Res.string.upper_sum), nameWidth, players, seatWidth) { state.lines[it]?.upperSum ?: 0 }
                    SumRow("${sheet.bonusName} (${sheet.bonusAt}+)", nameWidth, players, seatWidth) { state.lines[it]?.bonus ?: 0 }
                }
                Hairline(tableWidth)
            }
            SumRow(stringResource(Res.string.total), nameWidth, players, seatWidth, bold = true) { state.lines[it]?.total ?: 0 }
            if (sheet.lowestWins) {
                Text(stringResource(Res.string.lowest_total_wins_dot), style = ChronoTheme.type.body.copy(fontSize = 12.sp), color = c.muted, modifier = Modifier.padding(6.dp))
            }
        }
    }
}

@Composable
private fun SeatHead(player: Player, width: Dp, winner: Boolean, onEdit: () -> Unit) {
    val c = ChronoTheme.colors
    Column(
        Modifier.width(width).clickable(onClickLabel = stringResource(Res.string.edit_named, player.name), onClick = onEdit).padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().height(3.dp).background(parseHex(player.colorHex)))
        Text(
            player.name + if (winner) " ✓" else "", style = ChronoTheme.type.label.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
            color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp),
        )
    }
}

@Composable
private fun SheetBox(text: String, spoken: String, action: String, width: Dp, onClick: () -> Unit) {
    val c = ChronoTheme.colors
    val shape = RoundedCornerShape(6.dp)
    Box(
        Modifier.width(width).fillMaxHeight().padding(2.dp).clip(shape)
            .background(if (text.isEmpty()) c.background else c.raised)
            .clickable(onClickLabel = action, role = Role.Button, onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = spoken
                role = Role.Button
                onClick(action) { onClick(); true }
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = ChronoTheme.type.counter.copy(fontSize = 16.sp), color = c.text, maxLines = 1)
    }
}

@Composable
private fun SumRow(label: String, nameWidth: Dp, players: List<Player>, width: Dp, bold: Boolean = false, value: (String) -> Int) {
    val c = ChronoTheme.colors
    val weight = if (bold) FontWeight.Bold else FontWeight.Normal
    Row(Modifier.height(ROW_HEIGHT), verticalAlignment = Alignment.CenterVertically) {
        Text(
            label, style = ChronoTheme.type.body.copy(fontSize = 14.sp, fontWeight = weight), color = if (bold) c.text else c.muted,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(nameWidth).padding(start = 6.dp),
        )
        players.forEach { p ->
            Text(
                formatScore(value(p.id)), style = ChronoTheme.type.counter.copy(fontSize = if (bold) 18.sp else 15.sp, fontWeight = weight),
                color = if (bold) c.text else c.muted, textAlign = TextAlign.Center, modifier = Modifier.width(width),
            )
        }
    }
}

/** A rule under a row; sized to the table, since a sideways-scrolling sheet has no width to fill. */
@Composable
private fun Hairline(width: Dp) {
    Box(Modifier.width(width).height(1.dp).background(ChronoTheme.colors.outline))
}
