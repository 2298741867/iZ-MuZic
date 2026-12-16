package com.synchrostream.app.data.repository

import android.content.Context
import com.izmuzic.app.R
import com.synchrostream.app.data.model.EcosystemContributionEntity
import com.synchrostream.app.data.model.RedemptionEntity
import com.synchrostream.app.data.model.RewardSummaryEntity
import com.synchrostream.app.security.CryptoUtils
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class RewardsRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))
    )

    fun observeRewardSummary(userId: String): Flow<RewardSummaryEntity> {
        return db.collection("users")
            .document(userId)
            .collection("rewards")
            .document("summary")
            .snapshots()
            .map { snapshot ->
                snapshot.toObject(RewardSummaryEntity::class.java)
                    ?: RewardSummaryEntity(
                        id = "summary",
                        userId = userId,
                        pointsBalance = 250L,
                        tier = "BRONZE",
                        totalEarned = 250L,
                        totalRedeemed = 0L
                    )
            }
    }

    fun observeRedemptions(userId: String): Flow<List<RedemptionEntity>> {
        return db.collection("users")
            .document(userId)
            .collection("redemptions")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(RedemptionEntity::class.java)
            }
    }

    fun observeContributions(userId: String): Flow<List<EcosystemContributionEntity>> {
        return db.collection("users")
            .document(userId)
            .collection("contributions")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(EcosystemContributionEntity::class.java)
            }
    }


    suspend fun recordContribution(
        userId: String,
        contributionType: String,
        details: String,
        pointsAwarded: Long
    ): Result<String> {
        return try {
            val contributionId = "contrib_" + UUID.randomUUID().toString().replace("-", "").take(12)
            val proofHash = CryptoUtils.calculateProofHash("$userId-$contributionType-${System.currentTimeMillis()}")

            val payload = hashMapOf<String, Any>(
                "userId" to userId,
                "contributionType" to contributionType,
                "details" to details,
                "proofHash" to proofHash,
                "pointsAwarded" to pointsAwarded,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            val summaryDoc = db.collection("users").document(userId).collection("rewards").document("summary")
            val batch = db.batch()

            val contribDoc = db.collection("users").document(userId).collection("contributions").document(contributionId)
            batch.set(contribDoc, payload)

            // Update user's reward summary
            val currentSummary = summaryDoc.get().await().toObject(RewardSummaryEntity::class.java)
            val currentBalance = currentSummary?.pointsBalance ?: 250L
            val currentEarned = currentSummary?.totalEarned ?: 250L
            val currentRedeemed = currentSummary?.totalRedeemed ?: 0L

            val newBalance = currentBalance + pointsAwarded
            val newTotalEarned = currentEarned + pointsAwarded
            val newTier = calculateTier(newTotalEarned)

            val summaryPayload = hashMapOf<String, Any>(
                "userId" to userId,
                "pointsBalance" to newBalance,
                "tier" to newTier,
                "totalEarned" to newTotalEarned,
                "totalRedeemed" to currentRedeemed,
                "createdAt" to (currentSummary?.createdAt ?: FieldValue.serverTimestamp()),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            batch.set(summaryDoc, summaryPayload)

            batch.commit().await()
            Result.success(contributionId)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun redeemSubscription(
        userId: String,
        subscriptionTitle: String,
        serviceName: String,
        pointsCost: Long
    ): Result<String> {
        return try {
            val summaryDoc = db.collection("users").document(userId).collection("rewards").document("summary")
            val currentSummary = summaryDoc.get().await().toObject(RewardSummaryEntity::class.java)
            val currentBalance = currentSummary?.pointsBalance ?: 250L

            if (currentBalance < pointsCost) {
                return Result.failure(IllegalStateException("Insufficient points balance. Needed: $pointsCost, Available: $currentBalance"))
            }

            val redemptionId = "red_" + UUID.randomUUID().toString().replace("-", "").take(12)
            val voucherCode = CryptoUtils.generateVoucherCode(serviceName)

            val redemptionPayload = hashMapOf<String, Any>(
                "userId" to userId,
                "subscriptionTitle" to subscriptionTitle,
                "serviceName" to serviceName,
                "pointsCost" to pointsCost,
                "voucherCode" to voucherCode,
                "status" to "ACTIVE",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            val batch = db.batch()
            val redDoc = db.collection("users").document(userId).collection("redemptions").document(redemptionId)
            batch.set(redDoc, redemptionPayload)

            val newBalance = currentBalance - pointsCost
            val newRedeemed = (currentSummary?.totalRedeemed ?: 0L) + pointsCost
            val currentEarned = currentSummary?.totalEarned ?: 250L
            val tier = currentSummary?.tier ?: "BRONZE"

            val summaryPayload = hashMapOf<String, Any>(
                "userId" to userId,
                "pointsBalance" to newBalance,
                "tier" to tier,
                "totalEarned" to currentEarned,
                "totalRedeemed" to newRedeemed,
                "createdAt" to (currentSummary?.createdAt ?: FieldValue.serverTimestamp()),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            batch.set(summaryDoc, summaryPayload)

            batch.commit().await()
            Result.success(voucherCode)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun calculateTier(totalEarned: Long): String {
        return when {
            totalEarned >= 5000L -> "PLATINUM"
            totalEarned >= 2000L -> "GOLD"
            totalEarned >= 750L -> "SILVER"
            else -> "BRONZE"
        }
    }
}
