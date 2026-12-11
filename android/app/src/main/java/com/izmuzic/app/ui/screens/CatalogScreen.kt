package com.izmuzic.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.HowToVote
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Redeem
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Toll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.izmuzic.app.R
import com.izmuzic.app.data.model.OperatorStateEntity
import com.izmuzic.app.data.model.RedemptionRecordEntity
import com.izmuzic.app.data.model.RewardCatalogEntity
import com.izmuzic.app.data.model.RewardCategory
import com.izmuzic.app.ui.RedemptionSheetState
import com.izmuzic.app.ui.components.formatPoints
import com.izmuzic.app.ui.theme.AbyssVoid
import com.izmuzic.app.ui.theme.CyberAmber
import com.izmuzic.app.ui.theme.CyberBorder
import com.izmuzic.app.ui.theme.CyberSlate
import com.izmuzic.app.ui.theme.CyberSlateElevated
import com.izmuzic.app.ui.theme.DeepSlate
import com.izmuzic.app.ui.theme.ElectricCyan
import com.izmuzic.app.ui.theme.MatrixEmerald
import com.izmuzic.app.ui.theme.PulsarViolet
import com.izmuzic.app.ui.theme.PulsarVioletGlow
import com.izmuzic.app.ui.theme.TextMuted
import com.izmuzic.app.ui.theme.TextPrimary
import com.izmuzic.app.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CatalogScreen(
    operator: OperatorStateEntity,
    catalogItems: List<RewardCatalogEntity>,
    selectedCategory: RewardCategory?,
    showOnlyAffordable: Boolean,
    redemptionCount: Int,
    onSelectCategory: (RewardCategory?) -> Unit,
    onToggleAffordable: () -> Unit,
    onRedeemClick: (RewardCatalogEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Header
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = stringResource(R.string.catalog_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = TextPrimary
                )
                Text(
                    text = stringResource(R.string.catalog_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }
        }

        // Active Node Perks & Balance Banner
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = CyberSlate),
                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f))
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
                        Column {
                            Text(
                                text = "REDEEMABLE BALANCE",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                            Text(
                                text = "${formatPoints(operator.pointsBalance)} PTS",
                                style = MaterialTheme.typography.headlineMedium,
                                color = CyberAmber,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MatrixEmerald.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, MatrixEmerald.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = "$redemptionCount Redeemed",
                                style = MaterialTheme.typography.labelSmall,
                                color = MatrixEmerald,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    HorizontalDivider(color = CyberBorder)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ActivePerkMiniPill(
                            label = "Quota",
                            value = String.format(Locale.US, "%.1f GB", operator.allocatedDataGb),
                            tint = ElectricCyan,
                            modifier = Modifier.weight(1f)
                        )
                        ActivePerkMiniPill(
                            label = "Multiplier",
                            value = operator.multiplierLabel,
                            tint = PulsarVioletGlow,
                            modifier = Modifier.weight(1f)
                        )
                        ActivePerkMiniPill(
                            label = "Quorum",
                            value = "${operator.governanceWeight}x Vote",
                            tint = CyberAmber,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Category Filter Chips
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedCategory == null,
                    onClick = { onSelectCategory(null) },
                    label = { Text("All Perks") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ElectricCyan.copy(alpha = 0.18f),
                        selectedLabelColor = ElectricCyan
                    ),
                    modifier = Modifier.testTag("filter_category_all")
                )
                RewardCategory.entries.forEach { category ->
                    FilterChip(
                        selected = selectedCategory == category,
                        onClick = {
                            onSelectCategory(if (selectedCategory == category) null else category)
                        },
                        label = { Text(category.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ElectricCyan.copy(alpha = 0.18f),
                            selectedLabelColor = ElectricCyan
                        ),
                        modifier = Modifier.testTag("filter_category_${category.name}")
                    )
                }
                FilterChip(
                    selected = showOnlyAffordable,
                    onClick = onToggleAffordable,
                    label = { Text("Affordable") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CyberAmber.copy(alpha = 0.18f),
                        selectedLabelColor = CyberAmber
                    ),
                    modifier = Modifier.testTag("filter_affordable")
                )
            }
        }

        // Empty state if filtered to zero items
        if (catalogItems.isEmpty()) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 640.dp),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = CyberSlate),
                    border = BorderStroke(1.dp, CyberBorder)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Redeem,
                            contentDescription = null,
                            tint = TextMuted,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = "No matching rewards in this filter",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = "Claim Federated AI Covenant epochs or clear filters to browse all protocol rewards.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }
            }
        } else {
            items(catalogItems, key = { it.id }) { item ->
                RewardCatalogCard(
                    item = item,
                    userPoints = operator.pointsBalance,
                    onRedeemClick = { onRedeemClick(item) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 640.dp)
                )
            }
        }
    }
}

@Composable
private fun ActivePerkMiniPill(
    label: String,
    value: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = AbyssVoid.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, CyberBorder)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                color = tint,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun RewardCatalogCard(
    item: RewardCatalogEntity,
    userPoints: Int,
    onRedeemClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val canAfford = userPoints >= item.costPoints
    val missing = (item.costPoints - userPoints).coerceAtLeast(0)
    val (categoryIcon, categoryTint) = categoryStyle(item.category)

    Card(
        modifier = modifier.testTag("reward_card_${item.id}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = CyberSlate),
        border = BorderStroke(
            width = 1.dp,
            color = if (canAfford) categoryTint.copy(alpha = 0.45f) else CyberBorder
        )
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
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        modifier = Modifier.size(42.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = categoryTint.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, categoryTint.copy(alpha = 0.4f))
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = categoryIcon,
                                contentDescription = item.category.label,
                                tint = categoryTint,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    Column {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = item.category.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = categoryTint
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = CyberSlateElevated,
                    border = BorderStroke(1.dp, categoryTint.copy(alpha = 0.4f))
                ) {
                    Text(
                        text = item.badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = categoryTint,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Text(
                text = item.description,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = AbyssVoid.copy(alpha = 0.65f),
                border = BorderStroke(1.dp, CyberBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = item.perkSummary,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextPrimary,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (item.redemptionCount > 0) {
                        Text(
                            text = "Claimed x${item.redemptionCount}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MatrixEmerald
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Toll,
                        contentDescription = null,
                        tint = CyberAmber,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "${formatPoints(item.costPoints)} PTS",
                        style = MaterialTheme.typography.titleMedium,
                        color = CyberAmber,
                        fontWeight = FontWeight.Bold
                    )
                }

                Button(
                    onClick = onRedeemClick,
                    enabled = canAfford,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (canAfford) ElectricCyan else CyberSlateElevated,
                        contentColor = if (canAfford) AbyssVoid else TextMuted,
                        disabledContainerColor = CyberSlateElevated,
                        disabledContentColor = TextMuted
                    ),
                    modifier = Modifier.testTag("redeem_button_${item.id}")
                ) {
                    Text(
                        text = if (canAfford) {
                            stringResource(R.string.catalog_redeem)
                        } else {
                            stringResource(R.string.catalog_insufficient, missing)
                        },
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RedemptionBottomSheetHost(
    sheetState: RedemptionSheetState,
    operatorBalance: Int,
    onConfirmRedeem: (String) -> Unit,
    onDismiss: () -> Unit,
    onViewInLedger: () -> Unit
) {
    if (sheetState is RedemptionSheetState.Hidden) return

    val modalState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = modalState,
        containerColor = DeepSlate,
        contentColor = TextPrimary
    ) {
        when (sheetState) {
            is RedemptionSheetState.Confirming -> {
                val item = sheetState.item
                val remaining = (operatorBalance - item.costPoints).coerceAtLeast(0)
                val (icon, tint) = categoryStyle(item.category)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            modifier = Modifier.size(44.dp),
                            shape = RoundedCornerShape(12.dp),
                            color = tint.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, tint.copy(alpha = 0.5f))
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(imageVector = icon, contentDescription = null, tint = tint)
                            }
                        }
                        Column {
                            Text(
                                text = stringResource(R.string.catalog_confirm_title),
                                style = MaterialTheme.typography.titleLarge,
                                color = TextPrimary
                            )
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.labelMedium,
                                color = tint
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = CyberSlate,
                        border = BorderStroke(1.dp, CyberBorder)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SheetSummaryRow("Protocol Perk", item.perkSummary, TextPrimary)
                            HorizontalDivider(color = CyberBorder)
                            SheetSummaryRow("Current Balance", "${formatPoints(operatorBalance)} PTS", TextSecondary)
                            SheetSummaryRow("Point Deduction", "-${formatPoints(item.costPoints)} PTS", CyberAmber)
                            HorizontalDivider(color = CyberBorder)
                            SheetSummaryRow("Balance After", "${formatPoints(remaining)} PTS", ElectricCyan)
                        }
                    }

                    Text(
                        text = "Executing this redemption settles a cryptographic voucher hash onto your decentralized exchange ledger and applies the perk immediately to NODE #8821-COV.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, CyberBorder)
                        ) {
                            Text("Cancel", color = TextSecondary)
                        }
                        Button(
                            onClick = { onConfirmRedeem(item.id) },
                            modifier = Modifier
                                .weight(1.4f)
                                .testTag("confirm_redeem_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ElectricCyan,
                                contentColor = AbyssVoid
                            )
                        ) {
                            Text(
                                text = stringResource(R.string.catalog_confirm_cta),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }

            is RedemptionSheetState.Receipt -> {
                val record = sheetState.record
                val clipboard = LocalClipboardManager.current
                var copied by remember(record.id) { mutableStateOf(false) }
                val formattedTime = remember(record.timestamp) {
                    SimpleDateFormat("MMM dd, HH:mm:ss", Locale.US).format(Date(record.timestamp))
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(
                        modifier = Modifier.size(56.dp),
                        shape = CircleShape,
                        color = MatrixEmerald.copy(alpha = 0.18f),
                        border = BorderStroke(1.5.dp, MatrixEmerald)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = "Verified Redemption",
                                tint = MatrixEmerald,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }

                    Text(
                        text = stringResource(R.string.catalog_receipt_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary
                    )
                    Text(
                        text = "${record.rewardTitle} · ${record.perkSummary}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ElectricCyan
                    )

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = CyberSlate,
                        border = BorderStroke(1.dp, MatrixEmerald.copy(alpha = 0.45f))
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "VOUCHER CODE",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextMuted
                                    )
                                    Text(
                                        text = record.redemptionCode,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = ElectricCyan,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(record.redemptionCode))
                                        copied = true
                                    },
                                    modifier = Modifier.testTag("copy_voucher_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ContentCopy,
                                        contentDescription = "Copy voucher code",
                                        tint = if (copied) MatrixEmerald else TextSecondary
                                    )
                                }
                            }
                            if (copied) {
                                Text(
                                    text = "Voucher code copied to clipboard",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MatrixEmerald
                                )
                            }
                            HorizontalDivider(color = CyberBorder)
                            SheetSummaryRow("Points Settled", "-${formatPoints(record.pointsPaid)} PTS", CyberAmber)
                            SheetSummaryRow("Timestamp", formattedTime, TextSecondary)
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "SHA-256 PROTOCOL PROOF",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted
                                )
                                Text(
                                    text = record.proofHash,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onViewInLedger,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("receipt_view_ledger_button"),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.6f))
                        ) {
                            Text(
                                text = stringResource(R.string.catalog_view_ledger),
                                color = ElectricCyan
                            )
                        }
                        Button(
                            onClick = onDismiss,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("receipt_done_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MatrixEmerald,
                                contentColor = AbyssVoid
                            )
                        ) {
                            Text(
                                text = stringResource(R.string.catalog_done),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }

            RedemptionSheetState.Hidden -> Unit
        }
    }
}

@Composable
private fun SheetSummaryRow(label: String, value: String, valueColor: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = valueColor,
            fontWeight = FontWeight.SemiBold
        )
    }
}

fun categoryStyle(category: RewardCategory): Pair<ImageVector, Color> = when (category) {
    RewardCategory.BANDWIDTH -> Icons.Filled.CloudQueue to ElectricCyan
    RewardCategory.BOOST -> Icons.Filled.Bolt to CyberAmber
    RewardCategory.SECURITY -> Icons.Filled.Lock to MatrixEmerald
    RewardCategory.PROTOCOL -> Icons.Filled.HowToVote to PulsarVioletGlow
}
