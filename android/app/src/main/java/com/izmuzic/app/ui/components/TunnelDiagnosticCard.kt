package com.izmuzic.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.izmuzic.app.R
import com.izmuzic.app.data.model.OperatorStateEntity
import com.izmuzic.app.data.model.TunnelHealthStatus
import com.izmuzic.app.data.model.TunnelTelemetry
import com.izmuzic.app.ui.theme.AbyssVoid
import com.izmuzic.app.ui.theme.CyberAmber
import com.izmuzic.app.ui.theme.CyberBorder
import com.izmuzic.app.ui.theme.CyberSlate
import com.izmuzic.app.ui.theme.ElectricCyan
import com.izmuzic.app.ui.theme.MatrixEmerald
import com.izmuzic.app.ui.theme.PulsarVioletGlow
import com.izmuzic.app.ui.theme.SignalCrimson
import com.izmuzic.app.ui.theme.TextMuted
import com.izmuzic.app.ui.theme.TextPrimary
import com.izmuzic.app.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun TunnelDiagnosticCard(
    operator: OperatorStateEntity,
    telemetry: TunnelTelemetry,
    onRunProbe: () -> Unit,
    modifier: Modifier = Modifier
) {
    val healthStatus = telemetry.healthStatus
    val statusColor by animateColorAsState(
        targetValue = when (healthStatus) {
            TunnelHealthStatus.OPTIMAL -> MatrixEmerald
            TunnelHealthStatus.DEGRADED -> CyberAmber
            TunnelHealthStatus.STANDBY -> TextMuted
        },
        label = "diagnostic_status_color"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "diagnostic_pulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "diagnostic_pulse_alpha"
    )

    Card(
        modifier = modifier.testTag("tunnel_diagnostic_card"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = CyberSlate),
        border = BorderStroke(
            width = 1.dp,
            color = when (healthStatus) {
                TunnelHealthStatus.OPTIMAL -> MatrixEmerald.copy(alpha = 0.45f)
                TunnelHealthStatus.DEGRADED -> CyberAmber.copy(alpha = 0.55f)
                TunnelHealthStatus.STANDBY -> CyberBorder
            }
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = statusColor.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.4f))
                    ) {
                        Icon(
                            imageVector = Icons.Filled.NetworkCheck,
                            contentDescription = stringResource(R.string.diagnostic_card_title),
                            tint = statusColor,
                            modifier = Modifier
                                .padding(8.dp)
                                .size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.diagnostic_card_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${operator.zkPassTier} · ${telemetry.transportLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = statusColor.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.5f)),
                    modifier = Modifier.testTag("tunnel_diagnostic_status_badge")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(
                                    if (telemetry.isConnected) statusColor.copy(alpha = pulseAlpha)
                                    else statusColor
                                )
                        )
                        Text(
                            text = healthStatus.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = statusColor,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Real-time 3x2 encrypted tunnel metrics grid
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DiagnosticMetricCell(
                        icon = Icons.Filled.Speed,
                        label = stringResource(R.string.diagnostic_latency_label),
                        value = if (telemetry.isConnected) "${telemetry.pingMs} ms" else "-- ms",
                        accent = if (telemetry.isConnected && telemetry.pingMs <= 50) ElectricCyan else CyberAmber,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("diagnostic_metric_latency")
                    )
                    DiagnosticMetricCell(
                        icon = Icons.Filled.Timeline,
                        label = stringResource(R.string.diagnostic_jitter_label),
                        value = if (telemetry.isConnected) "${telemetry.jitterMs} ms" else "-- ms",
                        accent = if (telemetry.isConnected) MatrixEmerald else TextMuted,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("diagnostic_metric_jitter")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DiagnosticMetricCell(
                        icon = Icons.Filled.Warning,
                        label = stringResource(R.string.diagnostic_loss_label),
                        value = String.format(Locale.US, "%.2f%%", telemetry.packetLossPct),
                        accent = when {
                            !telemetry.isConnected -> TextMuted
                            telemetry.packetLossPct < 0.5 -> MatrixEmerald
                            telemetry.packetLossPct < 1.0 -> CyberAmber
                            else -> SignalCrimson
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("diagnostic_metric_loss")
                    )
                    DiagnosticMetricCell(
                        icon = Icons.Filled.Key,
                        label = stringResource(R.string.diagnostic_handshake_label),
                        value = if (telemetry.isConnected) "${telemetry.handshakeAgeSec}s ago" else "Idle",
                        accent = if (telemetry.isConnected) PulsarVioletGlow else TextMuted,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("diagnostic_metric_handshake")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DiagnosticMetricCell(
                        icon = Icons.Filled.Security,
                        label = stringResource(R.string.diagnostic_mtu_label),
                        value = "${telemetry.mtuBytes} B · AEAD",
                        accent = ElectricCyan,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("diagnostic_metric_mtu")
                    )
                    DiagnosticMetricCell(
                        icon = Icons.Filled.Schedule,
                        label = stringResource(R.string.diagnostic_uptime_label),
                        value = if (telemetry.isConnected) {
                            formatSessionUptime(telemetry.sessionUptimeSec)
                        } else {
                            "00:00"
                        },
                        accent = if (telemetry.isConnected) MatrixEmerald else TextMuted,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("diagnostic_metric_uptime")
                    )
                }
            }

            // Tunnel Integrity Checklist Strip
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = AbyssVoid.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, CyberBorder)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DiagnosticCheckRow(
                        icon = Icons.Filled.CheckCircle,
                        label = "Encrypted Relay Keys",
                        detail = if (telemetry.isConnected) "ChaCha20-Poly1305 Active" else "Keys Parked",
                        passed = telemetry.isConnected
                    )
                    DiagnosticCheckRow(
                        icon = Icons.Filled.Dns,
                        label = "Zero-Leak DNS Routing",
                        detail = if (telemetry.isConnected && telemetry.dnsZeroLeakVerified) {
                            "1.1.1.1 Tunnel Forced"
                        } else {
                            "Direct Carrier DNS"
                        },
                        passed = telemetry.isConnected && telemetry.dnsZeroLeakVerified
                    )
                    DiagnosticCheckRow(
                        icon = Icons.Filled.Router,
                        label = "Upstream Link",
                        detail = if (telemetry.hasValidatedNetwork) {
                            "${telemetry.transportLabel} · ${telemetry.activePeers} Edge Peers"
                        } else {
                            "${telemetry.transportLabel} · Unvalidated"
                        },
                        passed = telemetry.hasValidatedNetwork
                    )
                }
            }

            HorizontalDivider(color = CyberBorder.copy(alpha = 0.7f))

            // Footer with probe timestamp and interactive Run Probe CTA
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (telemetry.lastProbeTimestampMs > 0L) {
                            "Last probe · ${formatProbeTime(telemetry.lastProbeTimestampMs)}"
                        } else {
                            "Endpoint · ${operator.activeRelayNode}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${telemetry.sessionPacketsRelayed} packets relayed",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                OutlinedButton(
                    onClick = onRunProbe,
                    enabled = !telemetry.isProbing,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.65f)),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("run_tunnel_diagnostic_button")
                ) {
                    if (telemetry.isProbing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = ElectricCyan
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.diagnostic_probing),
                            style = MaterialTheme.typography.labelLarge,
                            color = ElectricCyan
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.diagnostic_run_probe),
                            style = MaterialTheme.typography.labelLarge,
                            color = ElectricCyan
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagnosticMetricCell(
    icon: ImageVector,
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = AbyssVoid.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, CyberBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(17.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.labelMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun DiagnosticCheckRow(
    icon: ImageVector,
    label: String,
    detail: String,
    passed: Boolean
) {
    val indicatorTint = if (passed) MatrixEmerald else CyberAmber
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = indicatorTint,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = detail,
            style = MaterialTheme.typography.labelSmall,
            color = indicatorTint,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun formatSessionUptime(totalSeconds: Long): String {
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}

private fun formatProbeTime(timestampMs: Long): String {
    val formatter = SimpleDateFormat("HH:mm:ss", Locale.US)
    return formatter.format(Date(timestampMs))
}
