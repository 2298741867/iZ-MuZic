package com.izmuzic.app.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.EnhancedEncryption
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.izmuzic.app.R
import com.izmuzic.app.data.model.OperatorStateEntity
import com.izmuzic.app.data.model.TunnelTelemetry
import com.izmuzic.app.data.model.WarpTransferEntity
import com.izmuzic.app.ui.components.BandwidthVisualizerCard
import com.izmuzic.app.ui.components.TunnelDiagnosticCard
import com.izmuzic.app.ui.theme.AbyssVoid
import com.izmuzic.app.ui.theme.CyberAmber
import com.izmuzic.app.ui.theme.CyberBorder
import com.izmuzic.app.ui.theme.CyberSlate
import com.izmuzic.app.ui.theme.ElectricCyan
import com.izmuzic.app.ui.theme.MatrixEmerald
import com.izmuzic.app.ui.theme.PulsarViolet
import com.izmuzic.app.ui.theme.PulsarVioletGlow
import com.izmuzic.app.ui.theme.TextMuted
import com.izmuzic.app.ui.theme.TextPrimary
import com.izmuzic.app.ui.theme.TextSecondary
import java.util.Locale

@Composable
fun TelemetryScreen(
    operator: OperatorStateEntity,
    telemetry: TunnelTelemetry,
    warpTransfers: List<WarpTransferEntity>,
    onToggleTunnel: () -> Unit,
    onRunTunnelDiagnostic: () -> Unit = {},
    onSubmitTransitProof: () -> Unit,
    onOpenWarpExchange: () -> Unit,
    onInspectWarpTransfer: (WarpTransferEntity) -> Unit,
    onNavigateToCatalog: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accentColor by animateColorAsState(
        targetValue = if (telemetry.isConnected) ElectricCyan else TextMuted,
        label = "tunnel_accent"
    )

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 1. Hero WARP+ Tunnel Control Card
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = CyberSlate),
                border = BorderStroke(
                    width = 1.dp,
                    color = if (telemetry.isConnected) ElectricCyan.copy(alpha = 0.55f) else CyberBorder
                )
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Image(
                        painter = painterResource(id = R.drawable.img_covenant_hero),
                        contentDescription = "WARP+ decentralized relay telemetry backdrop",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .matchParentSize()
                            .alpha(if (telemetry.isConnected) 0.34f else 0.14f)
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        AbyssVoid.copy(alpha = 0.55f),
                                        CyberSlate.copy(alpha = 0.92f)
                                    )
                                )
                            )
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.telemetry_hero_title),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = TextPrimary
                                )
                                Text(
                                    text = operator.activeRelayNode,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = accentColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (telemetry.isConnected) {
                                    MatrixEmerald.copy(alpha = 0.16f)
                                } else {
                                    CyberBorder.copy(alpha = 0.4f)
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (telemetry.isConnected) MatrixEmerald.copy(alpha = 0.6f) else CyberBorder
                                )
                            ) {
                                Text(
                                    text = if (telemetry.isConnected) "TUNNEL LIVE" else "STANDBY",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (telemetry.isConnected) MatrixEmerald else TextSecondary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        // Live Download / Upload Readouts
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SpeedReadoutChip(
                                icon = Icons.Filled.ArrowDownward,
                                label = "DOWNLINK",
                                value = if (telemetry.isConnected) {
                                    String.format(Locale.US, "%.1f Mbps", telemetry.downloadSpeedMbps)
                                } else "0.0 Mbps",
                                tint = ElectricCyan,
                                modifier = Modifier.weight(1f)
                            )
                            SpeedReadoutChip(
                                icon = Icons.Filled.ArrowUpward,
                                label = "UPLINK",
                                value = if (telemetry.isConnected) {
                                    String.format(Locale.US, "%.1f Mbps", telemetry.uploadSpeedMbps)
                                } else "0.0 Mbps",
                                tint = PulsarVioletGlow,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Button(
                            onClick = onToggleTunnel,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("toggle_tunnel_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (telemetry.isConnected) CyberSlate else ElectricCyan,
                                contentColor = if (telemetry.isConnected) ElectricCyan else AbyssVoid
                            ),
                            border = if (telemetry.isConnected) {
                                BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.7f))
                            } else null
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PowerSettingsNew,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (telemetry.isConnected) {
                                    stringResource(R.string.telemetry_disconnect)
                                } else {
                                    stringResource(R.string.telemetry_engage)
                                },
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }

        // 1b. Real-Time WARP+ Encrypted Tunnel Diagnostic Status Card
        item {
            TunnelDiagnosticCard(
                operator = operator,
                telemetry = telemetry,
                onRunProbe = onRunTunnelDiagnostic,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp)
            )
        }

        // 2. Real-Time Bandwidth Consumption Visualizer (Dual-Series Line Chart)
        item {
            BandwidthVisualizerCard(
                telemetry = telemetry,
                onSubmitTransitProof = onSubmitTransitProof,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp)
            )
        }

        // 2b. Warp.plus Secure Metadata Exchange Module Card
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = CyberSlate),
                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.4f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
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
                                imageVector = Icons.Filled.EnhancedEncryption,
                                contentDescription = null,
                                tint = ElectricCyan
                            )
                            Column {
                                Text(
                                    text = "Warp.plus Secure Data Exchange",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "AES-256-GCM encrypted metadata · Zero-PII",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = ElectricCyan.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.4f))
                        ) {
                            Text(
                                text = "${warpTransfers.size} Sent",
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricCyan,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Button(
                        onClick = onOpenWarpExchange,
                        enabled = telemetry.isConnected,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("open_warp_exchange_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricCyan,
                            contentColor = AbyssVoid
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Transfer Reward Metadata (Warp.plus)",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    if (warpTransfers.isNotEmpty()) {
                        warpTransfers.take(2).forEach { transfer ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onInspectWarpTransfer(transfer) }
                                    .testTag("inspect_warp_${transfer.envelopeId}"),
                                shape = RoundedCornerShape(10.dp),
                                color = AbyssVoid.copy(alpha = 0.7f),
                                border = BorderStroke(1.dp, CyberBorder)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${transfer.envelopeId} · ${transfer.payloadType}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${transfer.senderCommitment} · ${transfer.merkleProofHash.take(14)}…",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Filled.VerifiedUser,
                                        contentDescription = "Verify Envelope",
                                        tint = MatrixEmerald,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. WARP+ Data Allocation Card (linked to Reward Catalog!)
        item {
            val remainingGb = (operator.allocatedDataGb - operator.dataUsedGb).coerceAtLeast(0.0)
            val usageRatio = if (operator.allocatedDataGb > 0.0) {
                (remainingGb / operator.allocatedDataGb).toFloat().coerceIn(0f, 1f)
            } else 0f

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = CyberSlate),
                border = BorderStroke(1.dp, PulsarViolet.copy(alpha = 0.45f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CloudQueue,
                                contentDescription = null,
                                tint = PulsarVioletGlow
                            )
                            Text(
                                text = stringResource(R.string.telemetry_quota_label),
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                        }
                        Text(
                            text = String.format(Locale.US, "%.2f / %.2f GB", remainingGb, operator.allocatedDataGb),
                            style = MaterialTheme.typography.labelMedium,
                            color = ElectricCyan
                        )
                    }

                    LinearProgressIndicator(
                        progress = { usageRatio },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = ElectricCyan,
                        trackColor = AbyssVoid
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Redeem points in Catalog for instant WARP+ GB boosts",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        OutlinedButton(
                            onClick = onNavigateToCatalog,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.6f)),
                            modifier = Modifier.testTag("telemetry_to_catalog_button")
                        ) {
                            Text(
                                text = "Add Quota",
                                style = MaterialTheme.typography.labelLarge,
                                color = ElectricCyan
                            )
                        }
                    }
                }
            }
        }

        // 4. 2x2 Telemetry Grid
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TelemetryStatTile(
                        icon = Icons.Filled.Speed,
                        label = stringResource(R.string.telemetry_latency_label),
                        value = if (telemetry.isConnected) "${telemetry.pingMs} ms · ${telemetry.activePeers} Peers" else "Offline",
                        tint = MatrixEmerald,
                        modifier = Modifier.weight(1f)
                    )
                    TelemetryStatTile(
                        icon = Icons.Filled.Lock,
                        label = stringResource(R.string.telemetry_cipher_label),
                        value = operator.zkPassTier,
                        tint = ElectricCyan,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TelemetryStatTile(
                        icon = Icons.Filled.Hub,
                        label = "Verified Gradients",
                        value = "${operator.verifiedGradientsTotal} Batches",
                        tint = PulsarVioletGlow,
                        modifier = Modifier.weight(1f)
                    )
                    TelemetryStatTile(
                        icon = Icons.Filled.Dns,
                        label = "Governance Weight",
                        value = "${operator.governanceWeight}x Quorum",
                        tint = CyberAmber,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun SpeedReadoutChip(
    icon: ImageVector,
    label: String,
    value: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = AbyssVoid.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, CyberBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(18.dp)
            )
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.labelMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun TelemetryStatTile(
    icon: ImageVector,
    label: String,
    value: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = CyberSlate,
        border = BorderStroke(1.dp, CyberBorder)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                color = TextPrimary,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
