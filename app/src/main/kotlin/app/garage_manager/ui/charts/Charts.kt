package app.garage_manager.ui.charts

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** One value of a chart: its axis label, the value to plot, and the value as text for the selection line. */
data class ChartPoint(val label: String, val value: Double, val text: String)

/**
 * Vertical bars, one series, in the primary colour. Bars are thin with rounded data ends, separated by a gap; the
 * baseline and a faint mid-line are the only grid. Tapping a bar shows its label and value above the chart, so values
 * are readable without colour; [description] is read by screen readers.
 */
@Composable
fun BarChart(points: List<ChartPoint>, description: String, modifier: Modifier = Modifier, height: Int = 160) {
    if (points.isEmpty()) return
    var selected by remember(points) { mutableStateOf(points.indices.maxBy { points[it].value }) }
    val bar = MaterialTheme.colorScheme.primary
    val dim = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
    val grid = MaterialTheme.colorScheme.outlineVariant
    val max = points.maxOf { it.value }.coerceAtLeast(1e-9)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SelectionLine(points[selected])
        Canvas(
            Modifier.fillMaxWidth().height(height.dp)
                .semantics { contentDescription = description }
                .pointerInput(points) {
                    detectTapGestures { offset -> selected = (offset.x / (size.width.toFloat() / points.size)).toInt().coerceIn(points.indices) }
                },
        ) {
            val slot = size.width / points.size
            val gap = 2.dp.toPx()
            val width = (slot - gap).coerceAtMost(28.dp.toPx())
            val radius = 4.dp.toPx().coerceAtMost(width / 2)
            drawLine(grid, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), strokeWidth = 1f)
            points.forEachIndexed { index, point ->
                val h = (point.value / max * size.height).toFloat()
                if (h <= 0f) return@forEachIndexed
                val left = slot * index + (slot - width) / 2
                // Rounded at the data end only: a rounded rect, with its lower corners covered by a square base.
                drawRoundRect(if (index == selected) bar else dim, Offset(left, size.height - h), Size(width, h), CornerRadius(radius))
                if (h > radius) drawRect(if (index == selected) bar else dim, Offset(left, size.height - radius), Size(width, radius))
            }
            drawLine(grid, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 1.dp.toPx())
        }
        AxisLabels(points)
    }
}

/** One series as a 2dp line with 8dp markers; tapping picks the nearest point. Same reading aids as [BarChart]. */
@Composable
fun LineChart(points: List<ChartPoint>, description: String, modifier: Modifier = Modifier, height: Int = 140) {
    if (points.isEmpty()) return
    var selected by remember(points) { mutableStateOf(points.lastIndex) }
    val line = MaterialTheme.colorScheme.primary
    val surface = MaterialTheme.colorScheme.surfaceContainer
    val grid = MaterialTheme.colorScheme.outlineVariant
    val min = points.minOf { it.value }
    val max = points.maxOf { it.value }
    // Some headroom so a flat series sits in the middle and the extremes are not on the edges.
    val span = (max - min).takeIf { it > 0 } ?: (max.coerceAtLeast(1.0) * 0.2)
    val low = min - span * 0.15
    val high = max + span * 0.15
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SelectionLine(points[selected])
        Canvas(
            Modifier.fillMaxWidth().height(height.dp)
                .semantics { contentDescription = description }
                .pointerInput(points) {
                    detectTapGestures { offset ->
                        val step = if (points.size > 1) size.width.toFloat() / (points.size - 1) else 1f
                        selected = (offset.x / step + 0.5f).toInt().coerceIn(points.indices)
                    }
                },
        ) {
            val pad = 6.dp.toPx()
            val w = size.width - 2 * pad
            fun x(i: Int) = pad + if (points.size > 1) w * i / (points.size - 1) else w / 2
            fun y(v: Double) = (size.height - (v - low) / (high - low) * size.height).toFloat()
            drawLine(grid, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 1.dp.toPx())
            val path = Path()
            points.forEachIndexed { i, p -> if (i == 0) path.moveTo(x(i), y(p.value)) else path.lineTo(x(i), y(p.value)) }
            drawPath(path, line, style = Stroke(width = 2.dp.toPx()))
            drawLine(grid, Offset(x(selected), 0f), Offset(x(selected), size.height), strokeWidth = 1f)
            points.forEachIndexed { i, p ->
                val r = if (i == selected) 5.dp.toPx() else 4.dp.toPx()
                // A surface ring keeps markers readable where they overlap the line.
                drawCircle(surface, r + 2.dp.toPx(), Offset(x(i), y(p.value)))
                drawCircle(line, r, Offset(x(i), y(p.value)))
            }
        }
        AxisLabels(points)
    }
}

/** The selected value, in text colours (never the series colour). */
@Composable
private fun SelectionLine(point: ChartPoint) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(point.label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(point.text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
    }
}

/** First, middle and last labels only, so they never collide. */
@Composable
private fun AxisLabels(points: List<ChartPoint>) {
    val style = MaterialTheme.typography.labelSmall
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Row(Modifier.fillMaxWidth()) {
        Text(points.first().label, style = style, color = color, modifier = Modifier.weight(1f))
        if (points.size > 2) Text(points[points.size / 2].label, style = style, color = color, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
        if (points.size > 1) Text(points.last().label, style = style, color = color, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
    }
}
