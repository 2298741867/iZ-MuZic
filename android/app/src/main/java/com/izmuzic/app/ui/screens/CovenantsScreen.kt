package com.izmuzic.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Toll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.izmuzic.app.R
import com.izmuzic.app.data.model.CovenantStatus
import com.izmuzic.app.data.model.FederatedCovenantEntity
import com.izmuzic.app.data.model.OperatorStateEntity
import com.izmuzic.app.data.protocol.CovenantDashboardSnapshot
import com.izmuzic.app.data.protocol.EarningsHistoryPoint
import com.izmuzic.app.data.protocol.EarningsTimeframe
import com.izmuzic.app.data.protocol.FederatedCovenantApi
import com.izmuzic.app.ui.components.formatPoints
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
fun CovenantsScreen(
    operator: OperatorStateEntity,
    covenants: List<FederatedCovenantEntity>,
    dashboardSnapshot: CovenantDashboardSnapshot,
    selectedTimeframe: EarningsTimeframe,
    onSelectTimeframe: (EarningsTimeframe) -> Unit,
    onSyncApi: () -> Unit,
    onContributeGradient: (String) -> Unit,
    onClaimCovenant: (String) -> Unit,
    onClaimAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = stringResource(R.string.covenants_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = TextPrimary
                )
                Text(
                    text = stringResource(R.string.covenants_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }
        }

        // Federated AI Rewards Covenant API Real-Time & Historical Earnings Dashboard
        item {
            CovenantApiDashboardCard(
                snapshot = dashboardSnapshot,
                selectedTimeframe = selectedTimeframe,
                onSelectTimeframe = onSelectTimeframe,
                onSyncApi = onSyncApi,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp)
            )
        }

        // Summary Claim Pool Banner
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = CyberSlate),
                border = BorderStroke(1.dp, PulsarViolet.copy(alpha = 0.55f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "CLAIMABLE COVENANT POOL",
                            style = MaterialTheme.typography.labelSmall,
                            color = PulsarVioletGlow
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Toll,
                                contentDescription = null,
                                tint = CyberAmber,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "${formatPoints(dashboardSnapshot.pendingPoolPts)} PTS",
                                style = MaterialTheme.typography.headlineSmall,
                                color = CyberAmber,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = "Active Multiplier: ${operator.multiplierLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }

                    Button(
                        onClick = onClaimAll,
                        enabled = dashboardSnapshot.pendingPoolPts > 0,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricCyan,
                            contentColor = AbyssVoid
                        ),
                        modifier = Modifier.testTag("claim_all_covenants_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.covenants_claim_all),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }

        items(covenants, key = { it.id }) { covenant ->
            CovenantCard(
                covenant = covenant,
                onContributeGradient = { onContributeGradient(covenant.id) },
                onClaimEpoch = { onClaimCovenant(covenant.id) },
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp)
            )
        }
    }
}

@Composable
private fun CovenantApiDashboardCard(
    snapshot: CovenantDashboardSnapshot,
    selectedTimeframe: EarningsTimeframe,
    onSelectTimeframe: (EarningsTimeframe) -> Unit,
    onSyncApi: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.testTag("covenant_api_dashboard"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = CyberSlate),
        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // API Sync Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "COVENANT API TELEMETRY",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan
                    )
                    Text(
                        text = "Synced ${FederatedCovenantApi.formatSyncTimestamp(snapshot.lastSyncedAtMs)} · federated-ai-rewards-covenant.ai.studio",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onSyncApi,
                    enabled = !snapshot.isSyncing,
                    modifier = Modifier.testTag("sync_covenant_api_button")
                ) {
                    if (snapshot.isSyncing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = ElectricCyan
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Sync,
                            contentDescription = "Sync Covenant API",
                            tint = ElectricCyan
                        )
                    }
                }
            }

            // Real-Time Balance + Period Gain
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column {
                    Text(
                        text = "Real-Time Balance",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                    Text(
                        text = "${formatPoints(snapshot.realTimeBalancePts)} PTS",
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Lifetime Earned: ${formatPoints(snapshot.lifetimeEarnedPts)} PTS",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MatrixEmerald.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, MatrixEmerald.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.TrendingUp,
                            contentDescription = null,
                            tint = MatrixEmerald,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "+${formatPoints(snapshot.periodGainPts)} (${String.format(Locale.US, "%.1f", snapshot.growthPercent)}%)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MatrixEmerald,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            HorizontalDivider(color = CyberBorder)

            // Timeframe selector + Legend
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    EarningsTimeframe.entries.forEach { tf ->
                        FilterChip(
                            selected = selectedTimeframe == tf,
                            onClick = { onSelectTimeframe(tf) },
                            label = { Text(tf.label, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ElectricCyan.copy(alpha = 0.18f),
                                selectedLabelColor = ElectricCyan
                            ),
                            modifier = Modifier.testTag("timeframe_${tf.name}")
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LegendDot("Covenant", ElectricCyan)
                    LegendDot("Warp.plus", PulsarVioletGlow)
                }
            }

            // Historical Earnings Chart
            HistoricalEarningsChart(
                series = snapshot.historySeries,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
            )
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
    }
}

@Composable
private fun HistoricalEarningsChart(
    series: List<EarningsHistoryPoint>,
    modifier: Modifier = Modifier
) {
    val maxVal = (series.maxOfOrNull { it.totalPoints } ?: 1).coerceAtLeast(1)

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(AbyssVoid)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            if (series.isEmpty()) return@Canvas
            val count = series.size
            val slotWidth = size.width / count
            val barWidth = (slotWidth * 0.44f).coerceAtMost(28.dp.toPx())

            // Horizontal reference lines
            for (step in 1..2) {
                val y = size.height * (step / 3f)
                drawLine(
                    color = CyberBorder.copy(alpha = 0.45f),
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx()
                )
            }

            series.forEachIndexed { index, point ->
                val centerX = slotWidth * index + slotWidth / 2f
                val left = centerX - barWidth / 2f

                val totalHeight = (point.totalPoints.toFloat() / maxVal.toFloat()) * (size.height * 0.92f)
                val covHeight = (point.covenantPoints.toFloat() / maxVal.toFloat()) * (size.height * 0.92f)
                val warpHeight = (totalHeight - covHeight).coerceAtLeast(0f)

                val covTop = size.height - covHeight
                drawRoundRect(
                    color = ElectricCyan,
                    topLeft = Offset(left, covTop),
                    size = Size(barWidth, covHeight),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
                if (warpHeight > 2f) {
                    val warpTop = (covTop - warpHeight).coerceAtLeast(0f)
                    drawRoundRect(
                        color = PulsarVioletGlow,
                        topLeft = Offset(left, warpTop),
                        size = Size(barWidth, (warpHeight - 2.dp.toPx()).coerceAtLeast(2f)),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceAround
        ) {
            series.forEach { point ->
                Text(
                    text = point.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }
        }
    }
}

@Composable
private fun CovenantCard(
    covenant: FederatedCovenantEntity,
    onContributeGradient: () -> Unit,
    onClaimEpoch: () -> Unit,
    modifier: Modifier = Modifier
) {
    val statusColor = when (covenant.status) {
        CovenantStatus.ACTIVE -> ElectricCyan
        CovenantStatus.SYNCING -> CyberAmber
        CovenantStatus.VERIFIED -> MatrixEmerald
    }
    val progress = (covenant.epochCurrent.toFloat() / covenant.epochTotal.coerceAtLeast(1)).coerceIn(0f, 1f)

    Card(
        modifier = modifier.testTag("covenant_card_${covenant.id}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = CyberSlate),
        border = BorderStroke(1.dp, CyberBorder)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = covenant.modelName,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = covenant.covenantUri,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = statusColor.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.5f))
                ) {
                    Text(
                        text = covenant.status.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Memory,
                        contentDescription = null,
                        tint = PulsarVioletGlow,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = covenant.framework,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Hub,
                        contentDescription = null,
                        tint = ElectricCyan,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "${covenant.gradientCount} gradients · ${String.format(Locale.US, "%.1f", covenant.validationAccuracy)}% acc",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Epoch ${covenant.epochCurrent}/${covenant.epochTotal}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                    Text(
                        text = "Proof ${covenant.verificationHash}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = PulsarVioletGlow,
                    trackColor = AbyssVoid
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onContributeGradient,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("contribute_gradient_${covenant.id}"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, PulsarVioletGlow.copy(alpha = 0.6f))
                ) {
                    Text(
                        text = stringResource(R.string.covenants_contribute),
                        style = MaterialTheme.typography.labelLarge,
                        color = PulsarVioletGlow,
                        maxLines = 1
                    )
                }

                Button(
                    onClick = onClaimEpoch,
                    enabled = covenant.unclaimedReward > 0,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("claim_covenant_${covenant.id}"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MatrixEmerald,
                        contentColor = AbyssVoid
                    )
                ) {
                    Text(
                        text = if (covenant.unclaimedReward > 0) {
                            "Claim +${covenant.unclaimedReward}"
                        } else {
                            "Settled"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
