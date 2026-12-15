package io.chronoscore.ui.board

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.chronoscore.engine.scoreByRound
import io.chronoscore.model.GameSession
import io.chronoscore.ui.formatScore
import io.chronoscore.ui.theme.ChronoTheme
import io.chronoscore.ui.theme.parseHex
import kotlin.math.roundToInt
import io.chronoscore.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * Each seat's score at the end of every round, one line per seat in its colour. Seat colours
 * alone don't separate for every reader, so the legend names each seat with its score, and a
 * tap or drag on the chart reads every seat's score in that round. The match log under it is
 * the table view.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScoreChart(session: GameSession, modifier: Modifier = Modifier) {
    val c = ChronoTheme.colors
    val series = remember(session) { session.scoreByRound() }
    val players = session.players.sortedBy { it.seatIndex }
    val rounds = series.values.firstOrNull()?.size ?: return
    if (rounds < 3) return
    var picked by remember(session.id) { mutableStateOf<Int?>(null) }
    val measurer = rememberTextMeasurer()
    val all = series.values.flatten()
    val lo = minOf(all.min(), 0)
    val hi = maxOf(all.max(), lo + 1)

    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // The legend reads the picked round, or the latest one.
        val at = picked ?: (rounds - 1)
        Text(
            if (at == 0) stringResource(Res.string.start) else stringResource(Res.string.after_round, at),
            style = ChronoTheme.type.label.copy(fontSize = 10.sp), color = c.muted,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            players.forEach { p ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(Modifier.size(width = 10.dp, height = 3.dp).background(parseHex(p.colorHex)))
                    Text(
                        "${p.name} ${formatScore(series[p.id]?.getOrNull(at) ?: 0)}",
                        style = ChronoTheme.type.body.copy(fontSize = 12.sp), color = c.text, maxLines = 1,
                    )
                }
            }
        }
        val description = stringResource(
            Res.string.score_by_round_desc,
            players.joinToString("; ") { p -> "${p.name}: " + series[p.id].orEmpty().joinToString(", ") },
        )
        Canvas(
            Modifier.fillMaxWidth().height(160.dp)
                .semantics { contentDescription = description }
                .pointerInput(rounds) {
                    fun pick(x: Float) {
                        val plot = size.width - AXIS_GUTTER.toPx()
                        picked = ((x / plot) * (rounds - 1)).roundToInt().coerceIn(0, rounds - 1)
                    }
                    detectTapGestures { pick(it.x) }
                }
                .pointerInput(rounds) {
                    detectDragGestures(onDragEnd = {}) { change, _ ->
                        val plot = size.width - AXIS_GUTTER.toPx()
                        picked = ((change.position.x / plot) * (rounds - 1)).roundToInt().coerceIn(0, rounds - 1)
                    }
                },
        ) {
            val gutter = AXIS_GUTTER.toPx()
            val w = size.width - gutter
            val h = size.height
            fun x(i: Int) = if (rounds == 1) 0f else w * i / (rounds - 1)
            fun y(v: Int) = h - (v - lo).toFloat() / (hi - lo) * h
            // Recessive guides: zero (when the scores cross it), and the top and bottom values.
            val guide = c.outline
            listOf(lo, hi).plus(if (lo < 0) listOf(0) else emptyList()).distinct().forEach { v ->
                drawLine(guide, Offset(0f, y(v)), Offset(w, y(v)), strokeWidth = 1f)
                axisLabel(measurer, formatScore(v), Offset(w + 10.dp.toPx(), y(v)), c.muted)
            }
            picked?.let { i -> drawLine(c.muted, Offset(x(i), 0f), Offset(x(i), h), strokeWidth = 1.dp.toPx()) }
            players.forEach { p ->
                val values = series[p.id] ?: return@forEach
                val color = parseHex(p.colorHex)
                val path = Path().apply {
                    values.forEachIndexed { i, v -> if (i == 0) moveTo(x(i), y(v)) else lineTo(x(i), y(v)) }
                }
                drawPath(path, color, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                // A 2px surface ring keeps overlapping markers apart.
                val i = picked ?: values.lastIndex
                val point = Offset(x(i), y(values[i]))
                drawCircle(c.surface, 5.dp.toPx(), point)
                drawCircle(color, 4.dp.toPx(), point)
            }
        }
        Text(stringResource(Res.string.chart_hint), style = ChronoTheme.type.body.copy(fontSize = 12.sp), color = c.muted)
    }
}

private val AXIS_GUTTER = 40.dp

private fun androidx.compose.ui.graphics.drawscope.DrawScope.axisLabel(
    measurer: TextMeasurer,
    text: String,
    at: Offset,
    color: androidx.compose.ui.graphics.Color,
) {
    val layout = measurer.measure(text, androidx.compose.ui.text.TextStyle(fontSize = 10.sp, color = color))
    val top = (at.y - layout.size.height / 2f).coerceIn(0f, size.height - layout.size.height)
    drawText(layout, topLeft = Offset(at.x, top))
}
