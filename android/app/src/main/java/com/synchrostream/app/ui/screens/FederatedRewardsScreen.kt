package com.synchrostream.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.LockReset
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Stars
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.catch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.synchrostream.app.data.model.EcosystemContributionEntity
import com.synchrostream.app.data.model.RedemptionEntity
import com.synchrostream.app.data.model.RewardSummaryEntity
import com.synchrostream.app.data.repository.RewardsRepository
import com.synchrostream.app.ui.theme.AmazonMusicTeal
import com.synchrostream.app.ui.theme.CyberCyan
import com.synchrostream.app.ui.theme.DarkBackground
import com.synchrostream.app.ui.theme.DarkSurface
import com.synchrostream.app.ui.theme.DarkSurfaceBorder
import com.synchrostream.app.ui.theme.DarkSurfaceElevated
import com.synchrostream.app.ui.theme.ElectricIndigo
import com.synchrostream.app.ui.theme.NeonAmber
import com.synchrostream.app.ui.theme.NeonEmerald
import com.synchrostream.app.ui.theme.SpotifyGreen
import com.synchrostream.app.ui.theme.YouTubeRed
import kotlinx.coroutines.launch

data class SubscriptionCatalogItem(
    val title: String,
    val serviceName: String,
    val pointsCost: Long,
    val description: String,
    val brandColor: Color
)

@Composable
fun FederatedRewardsScreen(
    userId: String
) {
    val context = LocalContext.current
    val repository = remember { RewardsRepository(context) }
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val isGuest = userId == "guest_preview_user"
    var guestSummary by remember {
        mutableStateOf(RewardSummaryEntity(userId = userId, pointsBalance = 450, totalEarned = 1250, totalRedeemed = 800, tier = "SILVER"))
    }
    var guestRedemptions by remember {
        mutableStateOf<List<RedemptionEntity>>(
            listOf(
                RedemptionEntity(
                    id = "guest_red_1",
                    userId = userId,
                    subscriptionTitle = "Spotify Premium (1-Month Pass)",
                    serviceName = "SPOTIFY_PREMIUM",
                    pointsCost = 300,
                    voucherCode = "SPOT-PREM-A98F-21BC-GUEST",
                    status = "ACTIVATED"
                )
            )
        )
    }
    var guestContributions by remember {
        mutableStateOf<List<EcosystemContributionEntity>>(
            listOf(
                EcosystemContributionEntity(
                    id = "guest_contrib_1",
                    userId = userId,
                    contributionType = "KEY_ROTATION_AUDIT",
                    details = "Verified multi-cloud key compliance & hash consistency",
                    pointsAwarded = 50
                )
            )
        )
    }

    var liveRewardSummary by remember(userId) {
        mutableStateOf(RewardSummaryEntity(userId = userId, pointsBalance = 0, tier = "BRONZE"))
    }
    var liveRedemptions by remember(userId) { mutableStateOf<List<RedemptionEntity>>(emptyList()) }
    var liveContributions by remember(userId) { mutableStateOf<List<EcosystemContributionEntity>>(emptyList()) }
    var backendStatusNote by remember(userId) { mutableStateOf<String?>(null) }
    val backendConfigured = remember { repository.isBackendConfigured() }

    suspend fun refreshBackendState() {
        if (!isGuest && backendConfigured) {
            repository.fetchRewardsState(userId)
                .onSuccess { state ->
                    liveRewardSummary = state.summary
                    liveRedemptions = state.redemptions
                    liveContributions = state.contributions
                    backendStatusNote = null
                }
                .onFailure { err ->
                    backendStatusNote = err.localizedMessage ?: "Unable to reach rewards backend."
                }
        }
    }

    LaunchedEffect(userId, isGuest, backendConfigured) {
        if (isGuest) return@LaunchedEffect
        if (backendConfigured) {
            refreshBackendState()
        } else {
            backendStatusNote =
                "Server-only rules active. Deploy workers/rewards (free tier) and set REWARDS_BACKEND_URL in android/.env to earn and redeem points."
            launch {
                repository.observeRewardSummary(userId)
                    .catch { err ->
                        backendStatusNote = err.localizedMessage ?: "Unable to read reward summary."
                    }
                    .collect { liveRewardSummary = it }
            }
            launch {
                repository.observeRedemptions(userId)
                    .catch { err ->
                        backendStatusNote = err.localizedMessage ?: "Unable to read redemptions."
                    }
                    .collect { liveRedemptions = it }
            }
            launch {
                repository.observeContributions(userId)
                    .catch { err ->
                        backendStatusNote = err.localizedMessage ?: "Unable to read contributions."
                    }
                    .collect { liveContributions = it }
            }
        }
    }

    val rewardSummary = if (isGuest) guestSummary else liveRewardSummary
    val redemptions = if (isGuest) guestRedemptions else liveRedemptions
    val contributions = if (isGuest) guestContributions else liveContributions

    var selectedCatalogItem by remember { mutableStateOf<SubscriptionCatalogItem?>(null) }
    var redeemedVoucherResult by remember { mutableStateOf<String?>(null) }

    val catalogItems = remember {
        listOf(
            SubscriptionCatalogItem(
                title = "Spotify Premium (1-Month Pass)",
                serviceName = "SPOTIFY_PREMIUM",
                pointsCost = 300,
                description = "Ad-free music streaming & offline listening pass",
                brandColor = SpotifyGreen
            ),
            SubscriptionCatalogItem(
                title = "YouTube Premium (1-Month Pass)",
                serviceName = "YOUTUBE_PREMIUM",
                pointsCost = 350,
                description = "Ad-free videos, background playback & YT Music",
                brandColor = YouTubeRed
            ),
            SubscriptionCatalogItem(
                title = "Amazon Music Unlimited (1-Month)",
                serviceName = "AMAZON_MUSIC_UNLIMITED",
                pointsCost = 300,
                description = "HD audio streaming across 100M+ songs",
                brandColor = AmazonMusicTeal
            ),
            SubscriptionCatalogItem(
                title = "Cloud Compute Voucher ($10)",
                serviceName = "CLOUD_CREDITS",
                pointsCost = 200,
                description = "Credits for AWS, GCP, or Cloudflare infrastructure",
                brandColor = CyberCyan
            ),
            SubscriptionCatalogItem(
                title = "Netflix Standard (1-Month Pass)",
                serviceName = "NETFLIX",
                pointsCost = 500,
                description = "Unlimited entertainment and movie streaming",
                brandColor = Color(0xFFE50914)
            )
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = DarkBackground
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Spacer(modifier = Modifier.height(16.dp))
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Federated Rewards",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Earn studio points from streams and ecosystem activity. Catalog codes are demo vouchers, not real subscriptions.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(NeonAmber.copy(alpha = 0.15f))
                            .padding(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Stars,
                            contentDescription = null,
                            tint = NeonAmber,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }

            // Reward Balance Hero Card
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rewards_hero_card"),
                    colors = CardDefaults.cardColors(containerColor = DarkSurface),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Available Reward Balance",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            // Contributor Tier Badge
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(ElectricIndigo.copy(alpha = 0.25f))
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.Diamond,
                                        contentDescription = null,
                                        tint = CyberCyan,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "${rewardSummary.tier} TIER",
                                        color = CyberCyan,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = "${rewardSummary.pointsBalance}",
                                style = MaterialTheme.typography.displayMedium,
                                fontWeight = FontWeight.Bold,
                                color = CyberCyan
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "POINTS",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 8.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // Tier Progress
                        val nextTierThreshold = when (rewardSummary.tier) {
                            "BRONZE" -> 750L
                            "SILVER" -> 2000L
                            "GOLD" -> 5000L
                            else -> 10000L
                        }
                        val tierProgress = (rewardSummary.totalEarned.toFloat() / nextTierThreshold).coerceIn(0f, 1f)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Next tier progress",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${rewardSummary.totalEarned}/$nextTierThreshold pts",
                                style = MaterialTheme.typography.labelSmall,
                                color = CyberCyan
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { tierProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = NeonEmerald,
                            trackColor = DarkSurfaceElevated
                        )
                    }
                }
            }

            // Backend status notice when live user is not connected to workers/rewards
            if (!isGuest && backendStatusNote != null) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = DarkSurfaceElevated),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = backendStatusNote ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = CyberCyan,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            // Ecosystem Contribution Station
            item {
                Text(
                    text = "Contribute to Ecosystem (Earn Points)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ContributionActionCard(
                        title = "Key Audit",
                        pts = "+50",
                        icon = Icons.Default.LockReset,
                        onClick = {
                            if (isGuest) {
                                guestSummary = guestSummary.copy(
                                    pointsBalance = guestSummary.pointsBalance + 50,
                                    totalEarned = guestSummary.totalEarned + 50
                                )
                                guestContributions = listOf(
                                    EcosystemContributionEntity(
                                        id = "guest_${System.currentTimeMillis()}",
                                        userId = userId,
                                        contributionType = "KEY_ROTATION_AUDIT",
                                        details = "Verified multi-cloud key compliance & hash consistency",
                                        pointsAwarded = 50
                                    )
                                ) + guestContributions
                                scope.launch {
                                    snackbarHostState.showSnackbar("Earned +50 points for Key Rotation Audit!")
                                }
                            } else {
                                scope.launch {
                                    val result = repository.recordContribution(
                                        userId = userId,
                                        contributionType = "KEY_ROTATION_AUDIT",
                                        details = "Verified multi-cloud key compliance & hash consistency",
                                        pointsAwarded = 50
                                    )
                                    if (result.isSuccess) {
                                        refreshBackendState()
                                        snackbarHostState.showSnackbar("Earned +50 points for Key Rotation Audit!")
                                    } else {
                                        snackbarHostState.showSnackbar(
                                            "Contribution failed: ${result.exceptionOrNull()?.localizedMessage ?: "server error"}"
                                        )
                                    }
                                }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )

                    ContributionActionCard(
                        title = "Sync Node",
                        pts = "+75",
                        icon = Icons.Default.Hub,
                        onClick = {
                            if (isGuest) {
                                guestSummary = guestSummary.copy(
                                    pointsBalance = guestSummary.pointsBalance + 75,
                                    totalEarned = guestSummary.totalEarned + 75
                                )
                                guestContributions = listOf(
                                    EcosystemContributionEntity(
                                        id = "guest_${System.currentTimeMillis()}",
                                        userId = userId,
                                        contributionType = "CROSS_CLOUD_SYNC",
                                        details = "Verified edge sync node state across Cloudflare & AWS",
                                        pointsAwarded = 75
                                    )
                                ) + guestContributions
                                scope.launch {
                                    snackbarHostState.showSnackbar("Earned +75 points for Cross-Cloud Sync Node!")
                                }
                            } else {
                                scope.launch {
                                    val result = repository.recordContribution(
                                        userId = userId,
                                        contributionType = "CROSS_CLOUD_SYNC",
                                        details = "Verified edge sync node state across Cloudflare & AWS",
                                        pointsAwarded = 75
                                    )
                                    if (result.isSuccess) {
                                        refreshBackendState()
                                        snackbarHostState.showSnackbar("Earned +75 points for Cross-Cloud Sync Node!")
                                    } else {
                                        snackbarHostState.showSnackbar(
                                            "Contribution failed: ${result.exceptionOrNull()?.localizedMessage ?: "server error"}"
                                        )
                                    }
                                }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )

                    ContributionActionCard(
                        title = "Curate Playlist",
                        pts = "+30",
                        icon = Icons.AutoMirrored.Filled.QueueMusic,
                        onClick = {
                            if (isGuest) {
                                guestSummary = guestSummary.copy(
                                    pointsBalance = guestSummary.pointsBalance + 30,
                                    totalEarned = guestSummary.totalEarned + 30
                                )
                                guestContributions = listOf(
                                    EcosystemContributionEntity(
                                        id = "guest_${System.currentTimeMillis()}",
                                        userId = userId,
                                        contributionType = "PLAYLIST_CURATION",
                                        details = "Shared cross-platform high-engagement playlist telemetry",
                                        pointsAwarded = 30
                                    )
                                ) + guestContributions
                                scope.launch {
                                    snackbarHostState.showSnackbar("Earned +30 points for Playlist Curation!")
                                }
                            } else {
                                scope.launch {
                                    val result = repository.recordContribution(
                                        userId = userId,
                                        contributionType = "PLAYLIST_CURATION",
                                        details = "Shared cross-platform high-engagement playlist telemetry",
                                        pointsAwarded = 30
                                    )
                                    if (result.isSuccess) {
                                        refreshBackendState()
                                        snackbarHostState.showSnackbar("Earned +30 points for Playlist Curation!")
                                    } else {
                                        snackbarHostState.showSnackbar(
                                            "Contribution failed: ${result.exceptionOrNull()?.localizedMessage ?: "server error"}"
                                        )
                                    }
                                }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Subscription Redemption Catalog
            item {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Redeem Online Subscriptions",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Use your federated points to unlock monthly passes",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            items(catalogItems) { item ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("catalog_item_${item.serviceName}"),
                    colors = CardDefaults.cardColors(containerColor = DarkSurface),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(item.brandColor)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = item.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Button(
                            onClick = { selectedCatalogItem = item },
                            enabled = rewardSummary.pointsBalance >= item.pointsCost,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (rewardSummary.pointsBalance >= item.pointsCost) CyberCyan else DarkSurfaceElevated,
                                contentColor = Color.Black
                            ),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = "${item.pointsCost} pts",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }

            // Active Redemptions History
            if (redemptions.isNotEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Your Redeemed Subscriptions & Vouchers",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                items(redemptions, key = { it.id }) { red ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = DarkSurfaceElevated),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = red.subscriptionTitle,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 14.sp
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Voucher: ${red.voucherCode}",
                                    fontFamily = FontFamily.Monospace,
                                    color = CyberCyan,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(NeonEmerald.copy(alpha = 0.2f))
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = red.status,
                                    color = NeonEmerald,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(80.dp))
            }
        }

        // Confirmation Dialog for Redemption
        selectedCatalogItem?.let { item ->
            AlertDialog(
                onDismissRequest = { selectedCatalogItem = null },
                title = { Text("Confirm demo voucher redemption") },
                text = {
                    Column {
                        Text("You are redeeming ${item.title} for ${item.pointsCost} points.")
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            "This issues a local demo voucher for your account history. It is not a real Spotify, YouTube, Amazon Music, or Netflix subscription.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            if (isGuest) {
                                val generatedVoucher = "PASS-${item.serviceName.take(4)}-${java.util.UUID.randomUUID().toString().take(8).uppercase()}"
                                guestSummary = guestSummary.copy(
                                    pointsBalance = (guestSummary.pointsBalance - item.pointsCost).coerceAtLeast(0),
                                    totalRedeemed = guestSummary.totalRedeemed + item.pointsCost
                                )
                                guestRedemptions = listOf(
                                    RedemptionEntity(
                                        id = "guest_red_${System.currentTimeMillis()}",
                                        userId = userId,
                                        subscriptionTitle = item.title,
                                        serviceName = item.serviceName,
                                        pointsCost = item.pointsCost,
                                        voucherCode = generatedVoucher,
                                        status = "ACTIVATED"
                                    )
                                ) + guestRedemptions
                                redeemedVoucherResult = generatedVoucher
                                selectedCatalogItem = null
                            } else {
                                scope.launch {
                                    val result = repository.redeemSubscription(
                                        userId = userId,
                                        subscriptionTitle = item.title,
                                        serviceName = item.serviceName,
                                        pointsCost = item.pointsCost
                                    )
                                    if (result.isSuccess) {
                                        redeemedVoucherResult = result.getOrNull()
                                        refreshBackendState()
                                    } else {
                                        snackbarHostState.showSnackbar("Redemption failed: ${result.exceptionOrNull()?.localizedMessage ?: "server error"}")
                                    }
                                    selectedCatalogItem = null
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CyberCyan, contentColor = Color.Black)
                    ) {
                        Text("Redeem Pass")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { selectedCatalogItem = null }) {
                        Text("Cancel")
                    }
                },
                containerColor = DarkSurface
            )
        }

        // Voucher Success Dialog
        redeemedVoucherResult?.let { voucher ->
            AlertDialog(
                onDismissRequest = { redeemedVoucherResult = null },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = NeonEmerald)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Voucher Activated!")
                    }
                },
                text = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Your subscription redemption pass is ready:")
                        Spacer(modifier = Modifier.height(14.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(DarkSurfaceElevated)
                                .padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = voucher,
                                style = MaterialTheme.typography.headlineSmall,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = CyberCyan
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            "Apply this code directly in the service billing portal to activate your subscription.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { redeemedVoucherResult = null },
                        colors = ButtonDefaults.buttonColors(containerColor = CyberCyan, contentColor = Color.Black)
                    ) {
                        Text("Done")
                    }
                },
                containerColor = DarkSurface
            )
        }
    }
}

@Composable
private fun ContributionActionCard(
    title: String,
    pts: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.clickable { onClick() },
        colors = CardDefaults.cardColors(containerColor = DarkSurface),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(ElectricIndigo.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = CyberCyan,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = pts,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = NeonEmerald
            )
        }
    }
}
