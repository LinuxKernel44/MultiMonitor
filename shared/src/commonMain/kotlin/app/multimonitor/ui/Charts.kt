package app.multimonitor.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Filled line chart. [maxValue] null = auto-scale. */
@Composable
fun LineChart(
    series: List<List<Double>>,
    colors: List<Color>,
    modifier: Modifier = Modifier,
    maxValue: Double? = 100.0,
    height: Dp = 90.dp,
) {
    Canvas(modifier.fillMaxWidth().height(height)) {
        val all = series.flatten()
        val top = maxValue ?: (all.maxOrNull() ?: 1.0).coerceAtLeast(1.0) * 1.15
        val grid = Color.Gray.copy(alpha = 0.18f)
        for (i in 0..2) {
            val y = size.height * i / 2f
            drawLine(grid, Offset(0f, y), Offset(size.width, y), 1f)
        }
        series.forEachIndexed { idx, pts ->
            if (pts.size < 2) return@forEachIndexed
            val c = colors[idx % colors.size]
            val path = Path()
            pts.forEachIndexed { i, v ->
                val x = size.width * i / (pts.size - 1)
                val y = size.height - (size.height * (v / top).coerceIn(0.0, 1.0)).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            val fill = Path().apply { addPath(path); lineTo(size.width, size.height); lineTo(0f, size.height); close() }
            drawPath(fill, Brush.verticalGradient(listOf(c.copy(alpha = 0.35f), Color.Transparent)))
            drawPath(path, c, style = Stroke(width = 2.5f, cap = StrokeCap.Round))
        }
    }
}

/** Horizontal usage bar with color that warns as it fills. */
@Composable
fun UsageBar(percent: Double, modifier: Modifier = Modifier, height: Dp = 8.dp) {
    val p = (percent / 100.0).coerceIn(0.0, 1.0).toFloat()
    val c = when { percent >= 90 -> Color(0xFFFF5252); percent >= 75 -> Color(0xFFFFB300); else -> Color(0xFF00C896) }
    Canvas(modifier.fillMaxWidth().height(height)) {
        val r = size.height / 2
        drawRoundRect(Color.Gray.copy(alpha = 0.25f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r))
        drawRoundRect(c, size = androidx.compose.ui.geometry.Size(size.width * p, size.height), cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r))
    }
}
