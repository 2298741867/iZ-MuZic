package com.synchrostream.app.data.repository

import android.content.Context
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import com.izmuzic.app.BuildConfig
import com.izmuzic.app.R
import com.synchrostream.app.data.model.EcosystemContributionEntity
import com.synchrostream.app.data.model.RedemptionEntity
import com.synchrostream.app.data.model.RewardSummaryEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONObject

data class RewardsState(
    val summary: RewardSummaryEntity,
    val redemptions: List<RedemptionEntity>,
    val contributions: List<EcosystemContributionEntity>
)

/**
 * Read-only Firestore observer for server-authored reward documents plus HTTPS client
 * for the $0 Cloudflare Workers + D1 server-authoritative rewards backend (`workers/rewards`).
 *
 * Client code never writes directly to `rewards`, `redemptions`, or `contributions` in Firestore.
 */
class RewardsRepository(
    private val db: FirebaseFirestore,
    private val backendBaseUrl: String = BuildConfig.REWARDS_BACKEND_URL,
    private val httpClient: OkHttpClient = CloudflareBackendClient.defaultHttpClient,
    private val idTokenProvider: suspend () -> String? = { CloudflareBackendClient.fetchCurrentIdToken() }
) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))
    )

    fun isBackendConfigured(): Boolean = CloudflareBackendClient.normalizeBackendUrl(backendBaseUrl) != null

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
                        pointsBalance = 0L,
                        tier = "BRONZE",
                        totalEarned = 0L,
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

    suspend fun fetchRewardsState(userId: String): Result<RewardsState> {
        return try {
            val body = CloudflareBackendClient.executeJsonRequest(
                backendBaseUrl = backendBaseUrl,
                httpClient = httpClient,
                idTokenProvider = idTokenProvider,
                method = "GET",
                path = "/api/rewards/state",
                payload = null
            )
            val summary = parseSummary(body.optJSONObject("summary"), userId)
            val redemptions = parseRedemptions(body.optJSONArray("redemptions"), userId)
            val contributions = parseContributions(body.optJSONArray("contributions"), userId)
            Result.success(RewardsState(summary, redemptions, contributions))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Submits a contribution proof to the server-authoritative rewards backend.
     * [pointsAwarded] is kept for source compatibility and ignored by the server.
     */
    suspend fun recordContribution(
        @Suppress("UNUSED_PARAMETER") userId: String,
        contributionType: String,
        details: String,
        @Suppress("UNUSED_PARAMETER") pointsAwarded: Long
    ): Result<String> {
        return try {
            val payload = JSONObject()
                .put("contributionType", contributionType)
                .put("details", details)
            val body = CloudflareBackendClient.executeJsonRequest(
                backendBaseUrl = backendBaseUrl,
                httpClient = httpClient,
                idTokenProvider = idTokenProvider,
                method = "POST",
                path = "/api/rewards/contributions",
                payload = payload
            )
            val id = body.optString("id", "")
            if (id.isBlank()) {
                return Result.failure(IllegalStateException("Rewards backend returned an empty contribution ID."))
            }
            Result.success(id)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Submits a verified streaming session to the rewards backend.
     * Returns the server-computed points awarded (0 when under threshold or in cooldown).
     */
    suspend fun logVerifiedStream(
        platform: String,
        trackTitle: String,
        artistName: String,
        playlistName: String,
        durationSeconds: Long
    ): Result<Long> {
        return try {
            val payload = JSONObject()
                .put("platform", platform)
                .put("trackTitle", trackTitle)
                .put("artistName", artistName)
                .put("playlistName", playlistName)
                .put("durationSeconds", durationSeconds)
            val body = CloudflareBackendClient.executeJsonRequest(
                backendBaseUrl = backendBaseUrl,
                httpClient = httpClient,
                idTokenProvider = idTokenProvider,
                method = "POST",
                path = "/api/rewards/streams",
                payload = payload
            )
            Result.success(body.optLong("pointsEarned", 0L))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Requests a subscription redemption from the server-authoritative rewards backend.
     * [subscriptionTitle] and [pointsCost] are kept for source compatibility and ignored by the server.
     */
    suspend fun redeemSubscription(
        @Suppress("UNUSED_PARAMETER") userId: String,
        @Suppress("UNUSED_PARAMETER") subscriptionTitle: String,
        serviceName: String,
        @Suppress("UNUSED_PARAMETER") pointsCost: Long
    ): Result<String> {
        return try {
            val payload = JSONObject()
                .put("serviceName", serviceName)
            val body = CloudflareBackendClient.executeJsonRequest(
                backendBaseUrl = backendBaseUrl,
                httpClient = httpClient,
                idTokenProvider = idTokenProvider,
                method = "POST",
                path = "/api/rewards/redemptions",
                payload = payload
            )
            val voucherCode = body.optString("voucherCode", "")
            if (voucherCode.isBlank()) {
                return Result.failure(IllegalStateException("Rewards backend returned an empty voucher code."))
            }
            Result.success(voucherCode)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun parseSummary(obj: JSONObject?, fallbackUserId: String): RewardSummaryEntity {
        if (obj == null) {
            return RewardSummaryEntity(id = "summary", userId = fallbackUserId, tier = "BRONZE")
        }
        return RewardSummaryEntity(
            id = obj.optString("id", "summary"),
            userId = obj.optString("userId", fallbackUserId),
            pointsBalance = obj.optLong("pointsBalance", 0L),
            tier = obj.optString("tier", "BRONZE"),
            totalEarned = obj.optLong("totalEarned", 0L),
            totalRedeemed = obj.optLong("totalRedeemed", 0L),
            createdAt = CloudflareBackendClient.timestampFromMillis(obj.optLong("createdAtMs", 0L)),
            updatedAt = CloudflareBackendClient.timestampFromMillis(obj.optLong("updatedAtMs", 0L))
        )
    }

    private fun parseRedemptions(arr: JSONArray?, fallbackUserId: String): List<RedemptionEntity> {
        if (arr == null) return emptyList()
        return buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                add(
                    RedemptionEntity(
                        id = obj.optString("id", ""),
                        userId = obj.optString("userId", fallbackUserId),
                        subscriptionTitle = obj.optString("subscriptionTitle", ""),
                        serviceName = obj.optString("serviceName", "SPOTIFY_PREMIUM"),
                        pointsCost = obj.optLong("pointsCost", 0L),
                        voucherCode = obj.optString("voucherCode", ""),
                        status = obj.optString("status", "ACTIVE"),
                        createdAt = CloudflareBackendClient.timestampFromMillis(obj.optLong("createdAtMs", 0L)),
                        updatedAt = CloudflareBackendClient.timestampFromMillis(obj.optLong("updatedAtMs", 0L))
                    )
                )
            }
        }
    }

    private fun parseContributions(arr: JSONArray?, fallbackUserId: String): List<EcosystemContributionEntity> {
        if (arr == null) return emptyList()
        return buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                add(
                    EcosystemContributionEntity(
                        id = obj.optString("id", ""),
                        userId = obj.optString("userId", fallbackUserId),
                        contributionType = obj.optString("contributionType", "KEY_ROTATION_AUDIT"),
                        details = obj.optString("details", ""),
                        proofHash = obj.optString("proofHash", ""),
                        pointsAwarded = obj.optLong("pointsAwarded", 0L),
                        createdAt = CloudflareBackendClient.timestampFromMillis(obj.optLong("createdAtMs", 0L)),
                        updatedAt = CloudflareBackendClient.timestampFromMillis(obj.optLong("updatedAtMs", 0L))
                    )
                )
            }
        }
    }

    companion object {
        fun normalizeBackendUrl(raw: String?): String? = CloudflareBackendClient.normalizeBackendUrl(raw)
    }
}
