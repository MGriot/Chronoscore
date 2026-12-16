package io.chronoscore.ui.board

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import io.chronoscore.model.SeatPattern

/**
 * Draws [pattern] faintly in [color] over the seat's fill, under its content. The pattern
 * stays upright whatever way the card is turned, so neighbouring seats line up.
 */
internal fun Modifier.seatPattern(pattern: SeatPattern, color: Color): Modifier =
    if (pattern == SeatPattern.NONE) this else drawBehind { drawPattern(pattern, color) }

internal fun DrawScope.drawPattern(pattern: SeatPattern, color: Color) {
    val gap = 18.dp.toPx()
    val line = 1.5.dp.toPx()
    when (pattern) {
        SeatPattern.NONE -> Unit
        SeatPattern.STRIPES -> {
            // Diagonals from the bottom-left to the top-right, across the whole cell.
            var x = -size.height
            while (x < size.width) {
                drawLine(color, Offset(x, size.height), Offset(x + size.height, 0f), strokeWidth = line)
                x += gap
            }
        }
        SeatPattern.DOTS -> {
            val r = 1.8.dp.toPx()
            var row = 0
            var y = gap / 2
            while (y < size.height) {
                // Every other row shifts by half a gap, so the dots sit on a diagonal lattice.
                var x = if (row % 2 == 0) gap / 2 else gap
                while (x < size.width) {
                    drawCircle(color, r, Offset(x, y))
                    x += gap
                }
                y += gap * 0.87f
                row++
            }
        }
        SeatPattern.GRID -> {
            var x = gap
            while (x < size.width) {
                drawLine(color, Offset(x, 0f), Offset(x, size.height), strokeWidth = line * 0.7f)
                x += gap
            }
            var y = gap
            while (y < size.height) {
                drawLine(color, Offset(0f, y), Offset(size.width, y), strokeWidth = line * 0.7f)
                y += gap
            }
        }
        SeatPattern.WAVES -> {
            val amp = gap / 4
            val wave = gap * 2
            var y = gap / 2
            while (y < size.height + amp) {
                val path = Path().apply {
                    moveTo(0f, y)
                    var x = 0f
                    var up = true
                    while (x < size.width) {
                        quadraticTo(x + wave / 4, y + if (up) -amp * 2 else amp * 2, x + wave / 2, y)
                        x += wave / 2
                        up = !up
                    }
                }
                drawPath(path, color, style = Stroke(width = line))
                y += gap
            }
        }
    }
}
