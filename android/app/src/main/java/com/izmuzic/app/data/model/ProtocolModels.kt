package com.izmuzic.app.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class RewardCategory(val label: String) {
    BANDWIDTH("WARP+ Data"),
    BOOST("Yield Boost"),
    SECURITY("ZK Security"),
    PROTOCOL("Governance")
}

enum class CovenantStatus(val label: String) {
    ACTIVE("ACTIVE"),
    SYNCING("SYNCING"),
    VERIFIED("VERIFIED")
}

enum class LedgerEventType(val label: String) {
    TRANSIT_PROOF("Transit Proof"),
    COVENANT_CLAIM("Covenant Claim"),
    GRADIENT_PROOF("Gradient Proof"),
    REWARD_REDEEM("Redemption")
}

enum class RedemptionStatus {
    ACTIVE,
    APPLIED
}

@Entity(tableName = "operator_state")
data class OperatorStateEntity(
    @PrimaryKey val id: Int = 1,
    val nodeId: String = "NODE #8821-COV",
    val pointsBalance: Int = 3250,
    val totalEarnedPoints: Int = 14890,
    val allocatedDataGb: Double = 14.80,
    val dataUsedGb: Double = 2.34,
    val activeYieldMultiplier: Double = 1.0,
    val multiplierLabel: String = "1.0x Base",
    val zkPassTier: String = "WireGuard · ChaCha20",
    val activeRelayNode: String = "warp.plus/nQB8n · Edge-US1",
    val verifiedGradientsTotal: Int = 418,
    val governanceWeight: Int = 1
)

@Entity(tableName = "federated_covenants")
data class FederatedCovenantEntity(
    @PrimaryKey val id: String,
    val modelName: String,
    val covenantUri: String,
    val framework: String,
    val status: CovenantStatus,
    val epochCurrent: Int,
    val epochTotal: Int,
    val gradientCount: Int,
    val validationAccuracy: Double,
    val unclaimedReward: Int,
    val rewardPerGradient: Int,
    val verificationHash: String
)

@Entity(tableName = "reward_catalog")
data class RewardCatalogEntity(
    @PrimaryKey val id: String,
    val title: String,
    val description: String,
    val costPoints: Int,
    val category: RewardCategory,
    val badgeText: String,
    val perkSummary: String,
    val dataQuotaBonusGb: Double = 0.0,
    val yieldMultiplierBonus: Double = 0.0,
    val multiplierBadge: String? = null,
    val zkTierUpgrade: String? = null,
    val governanceWeightBonus: Int = 0,
    val redemptionCount: Int = 0
)

@Entity(tableName = "redemption_records")
data class RedemptionRecordEntity(
    @PrimaryKey val id: String,
    val rewardId: String,
    val rewardTitle: String,
    val category: RewardCategory,
    val perkSummary: String,
    val pointsPaid: Int,
    val timestamp: Long,
    val redemptionCode: String,
    val proofHash: String,
    val status: RedemptionStatus
)

@Entity(tableName = "ledger_events")
data class LedgerEventEntity(
    @PrimaryKey val id: String,
    val title: String,
    val detail: String,
    val eventType: LedgerEventType,
    val pointsDelta: Int,
    val timestamp: Long,
    val proofHash: String,
    val redemptionCode: String? = null
)

@Entity(tableName = "warp_transfers")
data class WarpTransferEntity(
    @PrimaryKey val envelopeId: String,
    val warpRelayUri: String,
    val payloadType: String,
    val privacyMasked: Boolean,
    val senderCommitment: String,
    val cipherSuite: String,
    val ivBase64: String,
    val encryptedPayloadBase64: String,
    val sessionKeyFingerprint: String,
    val merkleProofHash: String,
    val timestamp: Long
)

enum class TunnelHealthStatus(val label: String) {
    OPTIMAL("OPTIMAL"),
    DEGRADED("DEGRADED"),
    STANDBY("STANDBY")
}

data class TunnelTelemetry(
    val isConnected: Boolean = true,
    val uploadSpeedMbps: Double = 148.2,
    val downloadSpeedMbps: Double = 492.4,
    val pingMs: Int = 18,
    val jitterMs: Int = 2,
    val packetLossPct: Double = 0.01,
    val handshakeAgeSec: Int = 4,
    val sessionUptimeSec: Long = 18L,
    val mtuBytes: Int = 1280,
    val transportLabel: String = "Wi-Fi",
    val hasValidatedNetwork: Boolean = true,
    val dnsZeroLeakVerified: Boolean = true,
    val lastProbeTimestampMs: Long = 0L,
    val isProbing: Boolean = false,
    val activePeers: Int = 14,
    val sessionPacketsRelayed: Long = 8420L,
    val sessionConsumedMb: Double = 412.6,
    val pendingTransitPoints: Int = 65,
    val downlinkHistoryMbps: List<Double> = listOf(
        340.0, 368.5, 392.0, 378.4, 415.2, 442.8, 429.0, 468.5, 452.1,
        486.0, 474.3, 512.8, 496.4, 528.0, 504.2, 478.9, 510.5, 492.4
    ),
    val uplinkHistoryMbps: List<Double> = listOf(
        108.0, 114.2, 122.5, 118.0, 129.4, 138.6, 132.1, 144.8, 139.5,
        151.2, 146.0, 158.4, 152.0, 164.2, 156.8, 143.5, 154.0, 148.2
    )
) {
    val healthStatus: TunnelHealthStatus
        get() = when {
            !isConnected -> TunnelHealthStatus.STANDBY
            !hasValidatedNetwork || packetLossPct >= 1.0 || pingMs > 80 || jitterMs > 18 ->
                TunnelHealthStatus.DEGRADED
            else -> TunnelHealthStatus.OPTIMAL
        }
}
