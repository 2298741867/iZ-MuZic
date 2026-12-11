package com.izmuzic.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.izmuzic.app.R
import com.izmuzic.app.data.model.TunnelTelemetry
import com.izmuzic.app.ui.theme.AbyssVoid
import com.izmuzic.app.ui.theme.CyberAmber
import com.izmuzic.app.ui.theme.CyberBorder
import com.izmuzic.app.ui.theme.CyberSlate
import com.izmuzic.app.ui.theme.ElectricCyan
import com.izmuzic.app.ui.theme.MatrixEmerald
import com.izmuzic.app.ui.theme.PulsarVioletGlow
import com.izmuzic.app.ui.theme.TextMuted
import com.izmuzic.app.ui.theme.TextPrimary
import com.izmuzic.app.ui.theme.TextSecondary
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun BandwidthVisualizerCard(
    telemetry: TunnelTelemetry,
    onSubmitTransitProof: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showDownlink by remember { mutableStateOf(true) }
    var showUplink by remember { mutableStateOf(true) }
    var selectedSampleIndex by remember { mutableStateOf<Int?>(null) }

    val combinedMbps = telemetry.downloadSpeedMbps + telemetry.uploadSpeedMbps
    val consumptionMbPerSec = combinedMbps / 8.0
    val peakMbps = remember(telemetry.downlinkHistoryMbps, telemetry.uplinkHistoryMbps) {
        val maxDl = telemetry.downlinkHistoryMbps.maxOrNull() ?: 0.0
        val maxUl = telemetry.uplinkHistoryMbps.maxOrNull() ?: 0.0
        maxOf(maxDl, maxUl, 100.0)
    }
    val chartCeilingMbps = remember(peakMbps) {
        ((peakMbps / 100.0).toInt() + 1) * 100.0
    }

    Card(
        modifier = modifier.testTag("bandwidth_visualizer_card"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = CyberSlate),
        border = BorderStroke(
            width = 1.dp,
            color = if (telemetry.isConnected) ElectricCyan.copy(alpha = 0.45f) else CyberBorder
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.ShowChart,
                        contentDescription = null,
                        tint = ElectricCyan
                    )
                    Column {
                        Text(
                            text = "Real-Time Bandwidth Visualizer",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = if (telemetry.isConnected) {
                                String.format(
                                    Locale.US,
                                    "%.1f MB/s · %.1f MB session",
                                    consumptionMbPerSec,
                                    telemetry.sessionConsumedMb
                                )
                            } else {
                                String.format(
                                    Locale.US,
                                    "Relay idle · %.1f MB session",
                                    telemetry.sessionConsumedMb
                                )
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (telemetry.isConnected) ElectricCyan else TextMuted
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = AbyssVoid,
                    border = BorderStroke(1.dp, CyberBorder)
                ) {
                    Text(
                        text = "${telemetry.sessionPacketsRelayed} shards",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            // Interactive Series Toggle Pills + Peak Indicator
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SeriesLegendPill(
                    label = "DL",
                    speedText = String.format(Locale.US, "%.0f Mbps", telemetry.downloadSpeedMbps),
                    color = ElectricCyan,
                    selected = showDownlink,
                    onClick = {
                        if (showDownlink && !showUplink) return@SeriesLegendPill
                        showDownlink = !showDownlink
                    },
                    modifier = Modifier.testTag("toggle_series_downlink")
                )
                SeriesLegendPill(
                    label = "UL",
                    speedText = String.format(Locale.US, "%.0f Mbps", telemetry.uploadSpeedMbps),
                    color = PulsarVioletGlow,
                    selected = showUplink,
                    onClick = {
                        if (showUplink && !showDownlink) return@SeriesLegendPill
                        showUplink = !showUplink
                    },
                    modifier = Modifier.testTag("toggle_series_uplink")
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = "Peak ${peakMbps.roundToInt()} Mbps",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }

            // Dual-Series Line Chart with Y-Axis Scale
            BandwidthLineChartCanvas(
                downlinkSeries = telemetry.downlinkHistoryMbps,
                uplinkSeries = telemetry.uplinkHistoryMbps,
                maxScaleMbps = chartCeilingMbps,
                showDownlink = showDownlink,
                showUplink = showUplink,
                isConnected = telemetry.isConnected,
                selectedIndex = selectedSampleIndex,
                onSelectIndex = { selectedSampleIndex = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(152.dp)
            )

            // Interactive Scrubbed Point Readout or Axis Footer
            val inspectedIdx = selectedSampleIndex
            if (inspectedIdx != null && inspectedIdx in telemetry.downlinkHistoryMbps.indices) {
                val dlVal = telemetry.downlinkHistoryMbps[inspectedIdx]
                val ulVal = telemetry.uplinkHistoryMbps.getOrElse(inspectedIdx) { 0.0 }
                val secondsAgo = ((telemetry.downlinkHistoryMbps.size - 1 - inspectedIdx) * 1.4).roundToInt()
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = AbyssVoid,
                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (secondsAgo == 0) "LIVE SAMPLE" else "-${secondsAgo}s AGO",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                        Text(
                            text = String.format(
                                Locale.US,
                                "DL %.1f · UL %.1f Mbps",
                                dlVal,
                                ulVal
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = ElectricCyan,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(text = "-24s", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    Text(text = "Tap or drag chart to inspect", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    Text(text = "Live", style = MaterialTheme.typography.labelSmall, color = ElectricCyan)
                }
            }

            HorizontalDivider(color = CyberBorder)

            // Transit Reward Settlement Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Unsettled Transit Rewards",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    Text(
                        text = "+${telemetry.pendingTransitPoints} PTS ready to verify",
                        style = MaterialTheme.typography.labelMedium,
                        color = CyberAmber
                    )
                }
                Button(
                    onClick = onSubmitTransitProof,
                    enabled = telemetry.isConnected,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MatrixEmerald,
                        contentColor = AbyssVoid
                    ),
                    modifier = Modifier.testTag("verify_transit_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Verified,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.telemetry_emit_packet),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Composable
private fun SeriesLegendPill(
    label: String,
    speedText: String,
    color: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = if (selected) color.copy(alpha = 0.14f) else AbyssVoid,
        border = BorderStroke(1.dp, if (selected) color.copy(alpha = 0.6f) else CyberBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (selected) color else TextMuted)
            )
            Text(
                text = "$label $speedText",
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) TextPrimary else TextMuted,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun BandwidthLineChartCanvas(
    downlinkSeries: List<Double>,
    uplinkSeries: List<Double>,
    maxScaleMbps: Double,
    showDownlink: Boolean,
    showUplink: Boolean,
    isConnected: Boolean,
    selectedIndex: Int?,
    onSelectIndex: (Int?) -> Unit,
    modifier: Modifier = Modifier
) {
    val pulseTransition = rememberInfiniteTransition(label = "endpoint_pulse")
    val endpointGlowRadius by pulseTransition.animateFloat(
        initialValue = 5f,
        targetValue = 11f,
        animationSpec = infiniteRepeatable(
            animation = tween(950, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glow_radius"
    )

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(AbyssVoid)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Y-Axis Labels
        Column(
            modifier = Modifier.fillMaxHeight(),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.End
        ) {
            Text(
                text = "${maxScaleMbps.roundToInt()}",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
            Text(
                text = "${(maxScaleMbps / 2.0).roundToInt()}",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
            Text(
                text = "0",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
        }

        val sampleCount = maxOf(downlinkSeries.size, uplinkSeries.size, 2)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .pointerInput(sampleCount) {
                    detectTapGestures(
                        onTap = { offset ->
                            val idx = ((offset.x / size.width.coerceAtLeast(1)) * (sampleCount - 1))
                                .roundToInt()
                                .coerceIn(0, sampleCount - 1)
                            onSelectIndex(if (selectedIndex == idx) null else idx)
                        }
                    )
                }
                .pointerInput(sampleCount) {
                    detectDragGestures(
                        onDragEnd = { },
                        onDragCancel = { onSelectIndex(null) },
                        onDrag = { change, _ ->
                            val idx = ((change.position.x / size.width.coerceAtLeast(1)) * (sampleCount - 1))
                                .roundToInt()
                                .coerceIn(0, sampleCount - 1)
                            onSelectIndex(idx)
                        }
                    )
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val safeMax = maxScaleMbps.coerceAtLeast(100.0)

                // Horizontal reference gridlines
                for (i in 0..2) {
                    val y = h * (i / 2f)
                    drawLine(
                        color = CyberBorder.copy(alpha = 0.5f),
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = if (i == 1) PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f) else null
                    )
                }

                // Vertical grid markers
                for (col in 1..3) {
                    val x = w * (col / 4f)
                    drawLine(
                        color = CyberBorder.copy(alpha = 0.25f),
                        start = Offset(x, 0f),
                        end = Offset(x, h),
                        strokeWidth = 1.dp.toPx()
                    )
                }

                fun buildSeriesCoordinates(series: List<Double>): List<Offset> {
                    if (series.isEmpty()) return emptyList()
                    val stepX = w / (series.size - 1).coerceAtLeast(1)
                    return series.mapIndexed { idx, mbps ->
                        val ratio = (mbps / safeMax).toFloat().coerceIn(0f, 1f)
                        val x = idx * stepX
                        val y = h - (ratio * (h - 6.dp.toPx())) - 3.dp.toPx()
                        Offset(x, y)
                    }
                }

                fun drawSmoothSeries(coords: List<Offset>, lineColor: Color, drawGlow: Boolean) {
                    if (coords.size < 2) return
                    val strokePath = Path().apply {
                        moveTo(coords.first().x, coords.first().y)
                        for (i in 0 until coords.size - 1) {
                            val p0 = coords[i]
                            val p1 = coords[i + 1]
                            val midX = (p0.x + p1.x) / 2f
                            cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
                        }
                    }

                    val fillPath = Path().apply {
                        addPath(strokePath)
                        lineTo(coords.last().x, h)
                        lineTo(coords.first().x, h)
                        close()
                    }

                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                lineColor.copy(alpha = if (isConnected) 0.28f else 0.08f),
                                Color.Transparent
                            )
                        )
                    )

                    drawPath(
                        path = strokePath,
                        color = if (isConnected) lineColor else TextMuted,
                        style = Stroke(
                            width = 2.5.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )

                    if (drawGlow && isConnected) {
                        val lastPt = coords.last()
                        drawCircle(
                            color = lineColor.copy(alpha = 0.28f),
                            radius = endpointGlowRadius.dp.toPx(),
                            center = lastPt
                        )
                        drawCircle(
                            color = lineColor,
                            radius = 3.5.dp.toPx(),
                            center = lastPt
                        )
                    }
                }

                val ulCoords = if (showUplink) buildSeriesCoordinates(uplinkSeries) else emptyList()
                val dlCoords = if (showDownlink) buildSeriesCoordinates(downlinkSeries) else emptyList()

                if (showUplink) {
                    drawSmoothSeries(ulCoords, PulsarVioletGlow, drawGlow = true)
                }
                if (showDownlink) {
                    drawSmoothSeries(dlCoords, ElectricCyan, drawGlow = true)
                }

                // Draw interactive crosshair at scrubbed sample index
                if (selectedIndex != null) {
                    val stepX = w / (sampleCount - 1).coerceAtLeast(1)
                    val selX = selectedIndex.coerceIn(0, sampleCount - 1) * stepX
                    drawLine(
                        color = TextPrimary.copy(alpha = 0.45f),
                        start = Offset(selX, 0f),
                        end = Offset(selX, h),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                    )
                    if (showDownlink && selectedIndex in dlCoords.indices) {
                        drawCircle(
                            color = ElectricCyan,
                            radius = 4.5.dp.toPx(),
                            center = dlCoords[selectedIndex]
                        )
                    }
                    if (showUplink && selectedIndex in ulCoords.indices) {
                        drawCircle(
                            color = PulsarVioletGlow,
                            radius = 4.5.dp.toPx(),
                            center = ulCoords[selectedIndex]
                        )
                    }
                }
            }
        }
    }
}
