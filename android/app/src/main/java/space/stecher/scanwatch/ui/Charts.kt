package space.stecher.scanwatch.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import space.stecher.scanwatch.data.Store

/** Minimal line chart: no library, no network. */
@Composable
fun LineChart(title: String, points: List<Store.Point>, unit: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        val last = points.lastOrNull()
        Text("$title" + (last?.let { "  ·  %.1f %s".format(it.value, unit) } ?: "  ·  keine Daten"),
            style = MaterialTheme.typography.titleSmall)
        if (points.size < 2) return@Column
        val color = MaterialTheme.colorScheme.primary
        val grid = MaterialTheme.colorScheme.outlineVariant
        val minV = points.minOf { it.value }; val maxV = points.maxOf { it.value }
        val span = (maxV - minV).takeIf { it > 0 } ?: 1.0
        val t0 = points.first().utc; val t1 = points.last().utc
        Canvas(Modifier.fillMaxWidth().height(120.dp)) {
            for (i in 0..2) { val y = size.height * i / 2; drawLine(grid, Offset(0f, y), Offset(size.width, y)) }
            val path = Path()
            points.forEachIndexed { i, p ->
                val x = if (t1 > t0) size.width * (p.utc - t0) / (t1 - t0).toFloat() else 0f
                val y = size.height * (1 - ((p.value - minV) / span)).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, color, style = Stroke(width = 2.dp.toPx()))
        }
        Text("%.1f – %.1f %s".format(minV, maxV, unit), style = MaterialTheme.typography.labelSmall)
    }
}

/** ECG strip with the usual 0.2 s / 0.5 mV grid. */
@Composable
fun EcgChart(samples: FloatArray, fs: Int, modifier: Modifier = Modifier) {
    val line = MaterialTheme.colorScheme.onSurface
    val major = Color(0x66E57373); val minor = Color(0x22E57373)
    Canvas(modifier.fillMaxWidth().height(200.dp)) {
        if (samples.isEmpty()) return@Canvas
        val skip = (fs * 0.2).toInt()          // first samples contain a start-up artefact
        val data = samples.copyOfRange(minOf(skip, samples.size - 1), samples.size)
        val minV = minOf(data.min(), -0.5f); val maxV = maxOf(data.max(), 1.0f)
        val span = maxV - minV
        val dur = data.size.toFloat() / fs
        var t = 0f
        while (t <= dur) {
            val x = size.width * t / dur
            drawLine(if ((t * 5).toInt() % 5 == 0) major else minor, Offset(x, 0f), Offset(x, size.height))
            t += 0.2f
        }
        var v = Math.floor(minV / 0.5).toFloat() * 0.5f
        while (v <= maxV) {
            val y = size.height * (1 - (v - minV) / span)
            drawLine(major, Offset(0f, y), Offset(size.width, y)); v += 0.5f
        }
        val path = Path()
        data.forEachIndexed { i, s ->
            val x = size.width * i / data.size
            val y = size.height * (1 - (s - minV) / span)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, line, style = Stroke(width = 1.dp.toPx()))
    }
}
