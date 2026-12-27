package com.izmuzic.app.data

import com.izmuzic.app.data.local.CovenantWarpDatabase
import com.izmuzic.app.data.local.ProtocolDao
import com.izmuzic.app.data.model.CovenantStatus
import com.izmuzic.app.data.model.FederatedCovenantEntity
import com.izmuzic.app.data.model.LedgerEventEntity
import com.izmuzic.app.data.model.LedgerEventType
import com.izmuzic.app.data.model.OperatorStateEntity
import com.izmuzic.app.data.model.RedemptionRecordEntity
import com.izmuzic.app.data.model.RedemptionStatus
import com.izmuzic.app.data.model.RewardCatalogEntity
import com.izmuzic.app.data.model.WarpTransferEntity
import com.izmuzic.app.data.protocol.DecryptionAuditResult
import com.izmuzic.app.data.protocol.MetadataPayloadType
import com.izmuzic.app.data.protocol.WarpMetadataEnvelope
import com.izmuzic.app.data.protocol.WarpPlusExchangeEngine
import kotlinx.coroutines.flow.Flow
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt

sealed interface RedemptionResult {
    data class Success(val record: RedemptionRecordEntity) : RedemptionResult
    data class InsufficientPoints(val missingPoints: Int) : RedemptionResult
    data class Error(val message: String) : RedemptionResult
}

class ProtocolRepository(private val dao: ProtocolDao) {

    val operatorState: Flow<OperatorStateEntity?> = dao.observeOperatorState()
    val covenants: Flow<List<FederatedCovenantEntity>> = dao.observeCovenants()
    val rewardCatalog: Flow<List<RewardCatalogEntity>> = dao.observeRewardCatalog()
    val redemptions: Flow<List<RedemptionRecordEntity>> = dao.observeRedemptionRecords()
    val ledgerEvents: Flow<List<LedgerEventEntity>> = dao.observeLedgerEvents()
    val warpTransfers: Flow<List<WarpTransferEntity>> = dao.observeWarpTransfers()

    suspend fun initializeSeedData() {
        CovenantWarpDatabase.seedIfEmpty(dao)
    }

    suspend fun recordTransitProof(
        packetsRelayed: Int,
        dataUsedDeltaGb: Double,
        pointsEarned: Int,
        relayEndpoint: String
    ) {
        val current = dao.getOperatorState() ?: return
        val adjustedPoints = (pointsEarned * current.activeYieldMultiplier).roundToInt().coerceAtLeast(1)
        val now = System.currentTimeMillis()
        val digest = sha256Hex("TRANSIT|$relayEndpoint|$packetsRelayed|$now")

        val updatedOperator = current.copy(
            pointsBalance = current.pointsBalance + adjustedPoints,
            totalEarnedPoints = current.totalEarnedPoints + adjustedPoints,
            dataUsedGb = (current.dataUsedGb + dataUsedDeltaGb).coerceAtMost(current.allocatedDataGb)
        )
        dao.upsertOperatorState(updatedOperator)
        dao.insertLedgerEvent(
            LedgerEventEntity(
                id = "evt_${UUID.randomUUID().toString().take(8)}",
                title = "WARP+ Proof-of-Transit",
                detail = "$packetsRelayed encrypted shards verified via $relayEndpoint",
                eventType = LedgerEventType.TRANSIT_PROOF,
                pointsDelta = adjustedPoints,
                timestamp = now,
                proofHash = digest
            )
        )
    }

    suspend fun contributeGradient(covenantId: String): Int {
        val operator = dao.getOperatorState() ?: return 0
        val covenant = dao.getCovenantById(covenantId) ?: return 0
        val now = System.currentTimeMillis()

        val nextEpoch = if (covenant.epochCurrent < covenant.epochTotal) {
            covenant.epochCurrent + 1
        } else {
            covenant.epochTotal
        }
        val newStatus = if (nextEpoch == covenant.epochTotal) {
            CovenantStatus.VERIFIED
        } else {
            CovenantStatus.ACTIVE
        }

        val addedReward = (covenant.rewardPerGradient * operator.activeYieldMultiplier).roundToInt()
        val newHash = sha256Hex("GRADIENT|${covenant.id}|${covenant.gradientCount + 1}|$now").take(18)

        val updatedCovenant = covenant.copy(
            epochCurrent = nextEpoch,
            status = newStatus,
            gradientCount = covenant.gradientCount + 1,
            unclaimedReward = covenant.unclaimedReward + addedReward,
            validationAccuracy = (covenant.validationAccuracy + 0.1).coerceAtMost(99.9),
            verificationHash = newHash
        )
        val updatedOperator = operator.copy(
            verifiedGradientsTotal = operator.verifiedGradientsTotal + 1
        )
        val event = LedgerEventEntity(
            id = "evt_${UUID.randomUUID().toString().take(8)}",
            title = covenant.modelName,
            detail = "Gradient #${updatedCovenant.gradientCount} attested (+$addedReward PTS pending)",
            eventType = LedgerEventType.GRADIENT_PROOF,
            pointsDelta = 0,
            timestamp = now,
            proofHash = sha256Hex("PROOF|${covenant.id}|$now")
        )

        dao.executeCovenantUpdateTransaction(
            updatedOperator = updatedOperator,
            updatedCovenants = listOf(updatedCovenant),
            ledgerEvent = event
        )
        return addedReward
    }

    suspend fun claimCovenantReward(covenantId: String): Int {
        val operator = dao.getOperatorState() ?: return 0
        val covenant = dao.getCovenantById(covenantId) ?: return 0
        if (covenant.unclaimedReward <= 0) return 0

        val now = System.currentTimeMillis()
        val payout = covenant.unclaimedReward
        val updatedCovenant = covenant.copy(unclaimedReward = 0)
        val updatedOperator = operator.copy(
            pointsBalance = operator.pointsBalance + payout,
            totalEarnedPoints = operator.totalEarnedPoints + payout
        )
        val event = LedgerEventEntity(
            id = "evt_${UUID.randomUUID().toString().take(8)}",
            title = "Claimed: ${covenant.modelName}",
            detail = "Covenant epoch payout settled at ${operator.multiplierLabel}",
            eventType = LedgerEventType.COVENANT_CLAIM,
            pointsDelta = payout,
            timestamp = now,
            proofHash = sha256Hex("CLAIM|${covenant.id}|$payout|$now")
        )

        dao.executeCovenantUpdateTransaction(
            updatedOperator = updatedOperator,
            updatedCovenants = listOf(updatedCovenant),
            ledgerEvent = event
        )
        return payout
    }

    suspend fun claimAllCovenantRewards(): Int {
        val operator = dao.getOperatorState() ?: return 0
        val allCovenants = dao.getCovenants()
        val claimable = allCovenants.filter { it.unclaimedReward > 0 }
        if (claimable.isEmpty()) return 0

        val totalPayout = claimable.sumOf { it.unclaimedReward }
        val now = System.currentTimeMillis()
        val updatedCovenants = claimable.map { it.copy(unclaimedReward = 0) }
        val updatedOperator = operator.copy(
            pointsBalance = operator.pointsBalance + totalPayout,
            totalEarnedPoints = operator.totalEarnedPoints + totalPayout
        )
        val event = LedgerEventEntity(
            id = "evt_${UUID.randomUUID().toString().take(8)}",
            title = "Batch Covenant Settlement",
            detail = "Settled ${claimable.size} federated AI covenants",
            eventType = LedgerEventType.COVENANT_CLAIM,
            pointsDelta = totalPayout,
            timestamp = now,
            proofHash = sha256Hex("BATCH_CLAIM|$totalPayout|$now")
        )

        dao.executeCovenantUpdateTransaction(
            updatedOperator = updatedOperator,
            updatedCovenants = updatedCovenants,
            ledgerEvent = event
        )
        return totalPayout
    }

    suspend fun redeemReward(rewardId: String): RedemptionResult {
        val operator = dao.getOperatorState()
            ?: return RedemptionResult.Error("Operator state unavailable")
        val reward = dao.getRewardById(rewardId)
            ?: return RedemptionResult.Error("Reward item not found")

        if (operator.pointsBalance < reward.costPoints) {
            return RedemptionResult.InsufficientPoints(reward.costPoints - operator.pointsBalance)
        }

        val now = System.currentTimeMillis()
        val proofHash = sha256Hex("REDEEM|${operator.nodeId}|${reward.id}|${reward.costPoints}|$now")
        val codeSuffix = proofHash.removePrefix("0x").take(8).uppercase()
        val redemptionCode = "WARP-${codeSuffix.take(4)}-${codeSuffix.drop(4)}"

        val newMultiplier = if (reward.yieldMultiplierBonus > 0.0) {
            (operator.activeYieldMultiplier + reward.yieldMultiplierBonus).coerceAtMost(2.5)
        } else {
            operator.activeYieldMultiplier
        }
        val newMultiplierLabel = if (reward.yieldMultiplierBonus > 0.0) {
            String.format("%.2fx Boosted", newMultiplier)
        } else {
            operator.multiplierLabel
        }

        val updatedOperator = operator.copy(
            pointsBalance = operator.pointsBalance - reward.costPoints,
            allocatedDataGb = operator.allocatedDataGb + reward.dataQuotaBonusGb,
            activeYieldMultiplier = newMultiplier,
            multiplierLabel = newMultiplierLabel,
            zkPassTier = reward.zkTierUpgrade ?: operator.zkPassTier,
            governanceWeight = operator.governanceWeight + reward.governanceWeightBonus
        )

        val updatedReward = reward.copy(redemptionCount = reward.redemptionCount + 1)

        val record = RedemptionRecordEntity(
            id = "red_${UUID.randomUUID().toString().take(8)}",
            rewardId = reward.id,
            rewardTitle = reward.title,
            category = reward.category,
            perkSummary = reward.perkSummary,
            pointsPaid = reward.costPoints,
            timestamp = now,
            redemptionCode = redemptionCode,
            proofHash = proofHash,
            status = RedemptionStatus.ACTIVE
        )

        val ledgerEvent = LedgerEventEntity(
            id = "evt_${UUID.randomUUID().toString().take(8)}",
            title = "Redeemed: ${reward.title}",
            detail = "${reward.perkSummary} · Code $redemptionCode",
            eventType = LedgerEventType.REWARD_REDEEM,
            pointsDelta = -reward.costPoints,
            timestamp = now,
            proofHash = proofHash,
            redemptionCode = redemptionCode
        )

        dao.executeRedemptionTransaction(
            updatedOperator = updatedOperator,
            updatedReward = updatedReward,
            redemptionRecord = record,
            ledgerEvent = ledgerEvent
        )

        return RedemptionResult.Success(record)
    }

    suspend fun sendSecureWarpMetadata(
        payloadType: MetadataPayloadType,
        metadataNote: String,
        targetRelayUri: String,
        privacyMasked: Boolean
    ): WarpMetadataEnvelope? {
        val operator = dao.getOperatorState() ?: return null
        val envelope = WarpPlusExchangeEngine.sealMetadataEnvelope(
            nodeId = operator.nodeId,
            pointsBalance = operator.pointsBalance,
            payloadType = payloadType,
            metadataNote = metadataNote.ifBlank { payloadType.summary },
            targetRelayUri = targetRelayUri,
            privacyMasked = privacyMasked
        )

        val rewardBonus = (25 * operator.activeYieldMultiplier).roundToInt()
        val updatedOperator = operator.copy(
            pointsBalance = operator.pointsBalance + rewardBonus,
            totalEarnedPoints = operator.totalEarnedPoints + rewardBonus,
            dataUsedGb = (operator.dataUsedGb + 0.02).coerceAtMost(operator.allocatedDataGb)
        )

        val transferEntity = WarpTransferEntity(
            envelopeId = envelope.envelopeId,
            warpRelayUri = envelope.warpRelayUri,
            payloadType = envelope.payloadType.label,
            privacyMasked = envelope.privacyMasked,
            senderCommitment = envelope.senderCommitment,
            cipherSuite = envelope.cipherSuite,
            ivBase64 = envelope.ivBase64,
            encryptedPayloadBase64 = envelope.encryptedPayloadBase64,
            sessionKeyFingerprint = envelope.sessionKeyFingerprint,
            merkleProofHash = envelope.merkleProofHash,
            timestamp = envelope.timestamp
        )

        val ledgerEvent = LedgerEventEntity(
            id = "evt_${UUID.randomUUID().toString().take(8)}",
            title = "Warp.plus Exchange: ${envelope.envelopeId}",
            detail = "${payloadType.label} sealed (${if (privacyMasked) "Privacy-Masked" else "Node-Signed"}) · ${envelope.warpRelayUri}",
            eventType = LedgerEventType.TRANSIT_PROOF,
            pointsDelta = rewardBonus,
            timestamp = envelope.timestamp,
            proofHash = envelope.merkleProofHash
        )

        dao.executeWarpTransferTransaction(
            updatedOperator = updatedOperator,
            transfer = transferEntity,
            ledgerEvent = ledgerEvent
        )
        return envelope
    }

    fun verifyWarpTransfer(transfer: WarpTransferEntity): DecryptionAuditResult {
        return WarpPlusExchangeEngine.verifyAndDecryptEnvelope(
            envelopeId = transfer.envelopeId,
            ivBase64 = transfer.ivBase64,
            encryptedPayloadBase64 = transfer.encryptedPayloadBase64,
            expectedMerkleHash = transfer.merkleProofHash,
            warpRelayUri = transfer.warpRelayUri,
            timestamp = transfer.timestamp
        )
    }

    private fun sha256Hex(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return "0x" + bytes.take(16).joinToString("") { "%02x".format(it) }
    }
}
