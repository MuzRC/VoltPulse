package com.muzrc.voltpulse.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.muzrc.voltpulse.R
import com.muzrc.voltpulse.data.local.entity.BatteryLogEntity
import com.muzrc.voltpulse.ui.theme.DarkOutline
import com.muzrc.voltpulse.ui.theme.DarkSurface
import com.muzrc.voltpulse.ui.theme.ElectricCyan
import com.muzrc.voltpulse.ui.theme.OverheatRed
import com.muzrc.voltpulse.ui.theme.TextSecondary
import java.util.Locale

private data class ChartPoint(
    val normalizedX: Float,
    val level: Float,
    val temperatureC: Float
)

private data class PreparedChartData(
    val points: List<ChartPoint>,
    val minTempText: String,
    val maxTempText: String
)

private const val MAX_RENDERED_POINTS = 180

@Composable
fun TelemetryChartCanvas(
    logs: List<BatteryLogEntity>,
    modifier: Modifier = Modifier
) {
    val prepared = remember(logs) { prepareChartData(logs) }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = DarkSurface),
        border = BorderStroke(1.dp, DarkOutline)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.chart_title),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
                Text(
                    text = stringResource(R.string.chart_points_count, logs.size),
                    style = MaterialTheme.typography.labelSmall,
                    color = ElectricCyan
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (prepared.points.size < 2) {
                Text(
                    text = stringResource(R.string.chart_collecting_data),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            } else {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp)
                ) {
                    val width = size.width
                    val height = size.height

                    // Garis grid mendatar (25%, 50%, 75%)
                    for (step in 1..3) {
                        val y = height * (step / 4f)
                        drawLine(
                            color = DarkOutline,
                            start = Offset(0f, y),
                            end = Offset(width, y),
                            strokeWidth = 1.dp.toPx()
                        )
                    }

                    val points = prepared.points

                    // 1. Lukis lengkung peratus bateri mengikut skala masa sebenar (0..100%)
                    val levelPath = Path()
                    val fillPath = Path()

                    points.forEachIndexed { index, pt ->
                        val x = pt.normalizedX * width
                        val normalizedY = 1f - (pt.level.coerceIn(0f, 100f) / 100f)
                        val y = normalizedY * height

                        if (index == 0) {
                            levelPath.moveTo(x, y)
                            fillPath.moveTo(x, height)
                            fillPath.lineTo(x, y)
                        } else {
                            levelPath.lineTo(x, y)
                            fillPath.lineTo(x, y)
                        }
                    }

                    val lastX = points.last().normalizedX * width
                    fillPath.lineTo(lastX, height)
                    fillPath.close()

                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                ElectricCyan.copy(alpha = 0.25f),
                                Color.Transparent
                            )
                        )
                    )

                    drawPath(
                        path = levelPath,
                        color = ElectricCyan,
                        style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                    )

                    // 2. Lukis lengkung suhu (skala 20°C hingga 50°C)
                    val tempPath = Path()
                    points.forEachIndexed { index, pt ->
                        val x = pt.normalizedX * width
                        val normTemp = ((pt.temperatureC - 20f) / 30f).coerceIn(0f, 1f)
                        val y = (1f - normTemp) * height
                        if (index == 0) tempPath.moveTo(x, y) else tempPath.lineTo(x, y)
                    }

                    drawPath(
                        path = tempPath,
                        color = OverheatRed.copy(alpha = 0.85f),
                        style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.chart_legend_battery),
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan
                    )
                    Text(
                        text = stringResource(
                            R.string.chart_legend_temp,
                            prepared.minTempText,
                            prepared.maxTempText
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = OverheatRed
                    )
                }
            }
        }
    }
}

private fun prepareChartData(logs: List<BatteryLogEntity>): PreparedChartData {
    if (logs.size < 2) {
        return PreparedChartData(emptyList(), "0.0", "0.0")
    }

    var minTemp = Float.MAX_VALUE
    var maxTemp = Float.MIN_VALUE
    var minTs = Long.MAX_VALUE
    var maxTs = Long.MIN_VALUE

    for (log in logs) {
        if (log.temperatureC < minTemp) minTemp = log.temperatureC
        if (log.temperatureC > maxTemp) maxTemp = log.temperatureC
        if (log.timestamp < minTs) minTs = log.timestamp
        if (log.timestamp > maxTs) maxTs = log.timestamp
    }

    val spanMs = (maxTs - minTs).coerceAtLeast(1L).toFloat()
    val minTempText = String.format(Locale.US, "%.1f", minTemp)
    val maxTempText = String.format(Locale.US, "%.1f", maxTemp)

    if (logs.size <= MAX_RENDERED_POINTS) {
        val directPoints = logs.map { log ->
            ChartPoint(
                normalizedX = ((log.timestamp - minTs) / spanMs).coerceIn(0f, 1f),
                level = log.level.toFloat(),
                temperatureC = log.temperatureC
            )
        }
        return PreparedChartData(directPoints, minTempText, maxTempText)
    }

    // Downsampling mengikut baldi masa sebenar supaya graf lancar walaupun > 10,000 titik
    val bucketCount = MAX_RENDERED_POINTS
    val levelSums = FloatArray(bucketCount)
    val tempMaxs = FloatArray(bucketCount) { Float.NEGATIVE_INFINITY }
    val tsSums = DoubleArray(bucketCount)
    val counts = IntArray(bucketCount)

    for (log in logs) {
        val ratio = ((log.timestamp - minTs) / spanMs).coerceIn(0f, 1f)
        val bucket = (ratio * (bucketCount - 1)).toInt().coerceIn(0, bucketCount - 1)
        levelSums[bucket] += log.level.toFloat()
        if (log.temperatureC > tempMaxs[bucket]) tempMaxs[bucket] = log.temperatureC
        tsSums[bucket] += (log.timestamp - minTs).toDouble()
        counts[bucket] += 1
    }

    val reduced = ArrayList<ChartPoint>(bucketCount)
    for (b in 0 until bucketCount) {
        val c = counts[b]
        if (c > 0) {
            val avgOffset = (tsSums[b] / c).toFloat()
            reduced.add(
                ChartPoint(
                    normalizedX = (avgOffset / spanMs).coerceIn(0f, 1f),
                    level = levelSums[b] / c,
                    temperatureC = tempMaxs[b]
                )
            )
        }
    }

    return PreparedChartData(reduced, minTempText, maxTempText)
}
