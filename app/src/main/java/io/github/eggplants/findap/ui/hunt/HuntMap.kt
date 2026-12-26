package io.github.eggplants.findap.ui.hunt

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.eggplants.findap.R
import io.github.eggplants.findap.locate.Estimate
import io.github.eggplants.findap.locate.Measurement
import io.github.eggplants.findap.locate.Point
import io.github.eggplants.findap.ui.list.signalColor
import kotlin.math.max
import kotlin.math.min

/**
 * The walk seen from above, up being the way the user faced at the start: the likelihood of the
 * access point's place as a haze, the path, the readings coloured by strength, the user as an arrow
 * and the estimate as a ring of its spread.
 */
@Composable
fun HuntMap(
    path: List<Point>,
    heading: Double,
    measurements: List<Measurement>,
    estimate: Estimate?,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val view =
        MapView.fit(path + measurements.map { it.position } + listOfNotNull(estimate?.position))
    Box(modifier) {
        Canvas(Modifier.matchParentSize()) {
            val scale = min(size.width, size.height) / view.span.toFloat()

            fun toScreen(p: Point) =
                Offset(
                    size.width / 2 + ((p.x - view.center.x) * scale).toFloat(),
                    size.height / 2 - ((p.y - view.center.y) * scale).toFloat(),
                )

            drawGrid(view, scale, view.gridStep.toDouble(), ::toScreen, colors.outlineVariant)

            estimate?.grid?.let { grid ->
                val cell = (grid.step * scale).toFloat()
                for (row in 0 until grid.rows) {
                    for (column in 0 until grid.columns) {
                        val l = grid[column, row]
                        if (l < 0.02f) continue
                        val c = toScreen(grid.center(column, row))
                        drawRect(
                            colors.tertiary.copy(alpha = 0.45f * l),
                            Offset(c.x - cell / 2, c.y - cell / 2),
                            Size(cell + 1, cell + 1),
                        )
                    }
                }
            }

            if (path.size > 1) {
                val line = Path()
                path.forEachIndexed { i, p ->
                    val o = toScreen(p)
                    if (i == 0) line.moveTo(o.x, o.y) else line.lineTo(o.x, o.y)
                }
                drawPath(
                    line,
                    colors.primary.copy(alpha = 0.6f),
                    style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
            drawCircle(
                colors.primary,
                4.dp.toPx(),
                toScreen(Point.ORIGIN),
                style = Stroke(2.dp.toPx()),
            )

            for (m in measurements) {
                drawCircle(signalColor(m.rssi), 5.dp.toPx(), toScreen(m.position))
            }

            estimate?.let { e ->
                val c = toScreen(e.position)
                drawCircle(
                    colors.tertiary,
                    max((e.spread * scale).toFloat(), 8.dp.toPx()),
                    c,
                    style = Stroke(2.dp.toPx()),
                )
                drawCircle(colors.tertiary, 6.dp.toPx(), c)
            }

            drawUser(toScreen(path.last()), heading, colors.primary)
        }
        Text(
            stringResource(R.string.hunt_scale, view.gridStep),
            Modifier.align(Alignment.BottomStart).padding(8.dp),
            style = MaterialTheme.typography.labelSmall,
            color = colors.onSurfaceVariant,
        )
    }
}

/** The square of world the map shows: everything to draw with some room, at least 10 m wide. */
internal data class MapView(val center: Point, val span: Double) {
    /** A line every metre, or every 5 m once metres get too close together. */
    val gridStep: Int
        get() = if (span <= 30) 1 else 5

    companion object {
        fun fit(points: List<Point>): MapView {
            if (points.isEmpty()) return MapView(Point.ORIGIN, MIN_SPAN)
            val minX = points.minOf { it.x }
            val maxX = points.maxOf { it.x }
            val minY = points.minOf { it.y }
            val maxY = points.maxOf { it.y }
            val span = max(MIN_SPAN, max(maxX - minX, maxY - minY) + 2 * MARGIN)
            return MapView(Point((minX + maxX) / 2, (minY + maxY) / 2), span)
        }

        private const val MIN_SPAN = 10.0
        private const val MARGIN = 2.0
    }
}

private fun DrawScope.drawGrid(
    view: MapView,
    scale: Float,
    step: Double,
    toScreen: (Point) -> Offset,
    color: Color,
) {
    // Enough lines to cover the canvas in its longer direction.
    val half = max(size.width, size.height) / scale / 2 + step
    val startX = Math.floorDiv((view.center.x - half).toLong(), step.toLong()) * step
    val startY = Math.floorDiv((view.center.y - half).toLong(), step.toLong()) * step
    var x = startX
    while (x <= view.center.x + half) {
        val a = toScreen(Point(x, 0.0))
        drawLine(color, Offset(a.x, 0f), Offset(a.x, size.height), 1f)
        x += step
    }
    var y = startY
    while (y <= view.center.y + half) {
        val a = toScreen(Point(0.0, y))
        drawLine(color, Offset(0f, a.y), Offset(size.width, a.y), 1f)
        y += step
    }
}

/** An arrowhead at [at] pointing [heading] radians clockwise from up. */
private fun DrawScope.drawUser(at: Offset, heading: Double, color: Color) {
    val r = 12.dp.toPx()
    val arrow =
        Path().apply {
            moveTo(at.x, at.y - r)
            lineTo(at.x + r * 0.7f, at.y + r * 0.7f)
            lineTo(at.x, at.y + r * 0.3f)
            lineTo(at.x - r * 0.7f, at.y + r * 0.7f)
            close()
        }
    rotate(Math.toDegrees(heading).toFloat(), at) { drawPath(arrow, color) }
}
