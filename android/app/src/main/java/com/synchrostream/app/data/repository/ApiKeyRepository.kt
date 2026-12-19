package com.synchrostream.app.data.repository

import android.content.Context
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import com.izmuzic.app.BuildConfig
import com.izmuzic.app.R
import com.synchrostream.app.data.model.ApiKeyEntity
import com.synchrostream.app.security.CryptoException
import com.synchrostream.app.security.CryptoUtils
import com.synchrostream.app.security.KeyProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONObject
import java.security.GeneralSecurityException
import java.util.UUID

/**
 * Multi-cloud API key vault repository.
 *
 * Raw API keys are always encrypted on-device with AES-256-GCM before upload.
 * When `REWARDS_BACKEND_URL` is configured, Cloudflare Workers + D1 acts as the primary
 * encrypted key store and Firestore is updated as a best-effort backup mirror.
 * When `REWARDS_BACKEND_URL` is unset, Firestore remains the primary store.
 */
class ApiKeyRepository(
    private val db: FirebaseFirestore,
    private val keyProvider: KeyProvider = CryptoUtils.defaultKeyProvider,
    private val backendBaseUrl: String = BuildConfig.REWARDS_BACKEND_URL,
    private val httpClient: OkHttpClient = CloudflareBackendClient.defaultHttpClient,
    private val idTokenProvider: suspend () -> String? = { CloudflareBackendClient.fetchCurrentIdToken() }
) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))
    )

    fun isBackendConfigured(): Boolean = CloudflareBackendClient.normalizeBackendUrl(backendBaseUrl) != null

    fun observeApiKeys(userId: String): Flow<List<ApiKeyEntity>> {
        return db.collection("users")
            .document(userId)
            .collection("api_keys")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(ApiKeyEntity::class.java)
            }
    }

    suspend fun fetchApiKeysFromBackend(userId: String): Result<List<ApiKeyEntity>> {
        return try {
            val body = CloudflareBackendClient.executeJsonRequest(
                backendBaseUrl = backendBaseUrl,
                httpClient = httpClient,
                idTokenProvider = idTokenProvider,
                method = "GET",
                path = "/api/vault/keys",
                payload = null
            )
            Result.success(parseApiKeys(body.optJSONArray("keys"), userId))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Clones encrypted API key records (never raw keys) from a backup list such as Firestore
     * into Cloudflare Workers + D1 using idempotent PUT upserts.
     */
    suspend fun cloneKeysToBackend(keys: List<ApiKeyEntity>): Result<Int> {
        if (!isBackendConfigured()) {
            return Result.failure(IllegalStateException("Cloudflare backend URL is not configured."))
        }
        return try {
            var synced = 0
            for (key in keys) {
                if (!CloudflareBackendClient.SAFE_ID_REGEX.matches(key.id)) continue
                if (key.encryptedKeyPayload.isBlank()) continue
                val payload = JSONObject()
                    .put("keyName", key.keyName.trim().take(100))
                    .put("cloudProvider", key.cloudProvider)
                    .put("maskedKey", key.maskedKey)
                    .put("encryptedKeyPayload", key.encryptedKeyPayload)
                    .put("accessPolicy", key.accessPolicy.ifBlank { "READ_WRITE" })
                    .put("status", key.status.ifBlank { "ACTIVE" })
                    .put("rotationDays", key.rotationDays.coerceIn(1L, 3650L))
                    .put("lastRotatedAtMs", key.lastRotatedAt?.toDate()?.time ?: 0L)
                CloudflareBackendClient.executeJsonRequest(
                    backendBaseUrl = backendBaseUrl,
                    httpClient = httpClient,
                    idTokenProvider = idTokenProvider,
                    method = "PUT",
                    path = "/api/vault/keys/${key.id}",
                    payload = payload
                )
                synced++
            }
            Result.success(synced)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun addApiKey(
        userId: String,
        keyName: String,
        cloudProvider: String,
        rawKey: String,
        accessPolicy: String = "READ_WRITE",
        rotationDays: Long = 30L
    ): Result<String> {
        return try {
            val keyId = "key_" + UUID.randomUUID().toString().replace("-", "").take(12)
            val masked = CryptoUtils.maskKey(rawKey)
            val encrypted = try {
                CryptoUtils.encryptPayload(rawKey, keyProvider)
            } catch (e: GeneralSecurityException) {
                return Result.failure(
                    CryptoException("Refusing to store API key: encryption failed", e)
                )
            }

            val firestorePayload = hashMapOf<String, Any>(
                "userId" to userId,
                "keyName" to keyName,
                "cloudProvider" to cloudProvider,
                "maskedKey" to masked,
                "encryptedKeyPayload" to encrypted,
                "accessPolicy" to accessPolicy,
                "status" to "ACTIVE",
                "rotationDays" to rotationDays,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            if (isBackendConfigured()) {
                val workerPayload = JSONObject()
                    .put("keyName", keyName)
                    .put("cloudProvider", cloudProvider)
                    .put("maskedKey", masked)
                    .put("encryptedKeyPayload", encrypted)
                    .put("accessPolicy", accessPolicy)
                    .put("status", "ACTIVE")
                    .put("rotationDays", rotationDays)
                CloudflareBackendClient.executeJsonRequest(
                    backendBaseUrl = backendBaseUrl,
                    httpClient = httpClient,
                    idTokenProvider = idTokenProvider,
                    method = "PUT",
                    path = "/api/vault/keys/$keyId",
                    payload = workerPayload
                )
                // Best-effort Firestore backup mirror (never blocks on billing/permission errors)
                runCatching {
                    db.collection("users")
                        .document(userId)
                        .collection("api_keys")
                        .document(keyId)
                        .set(firestorePayload)
                        .await()
                }
            } else {
                db.collection("users")
                    .document(userId)
                    .collection("api_keys")
                    .document(keyId)
                    .set(firestorePayload)
                    .await()
            }

            Result.success(keyId)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun rotateApiKey(userId: String, key: ApiKeyEntity): Result<String> {
        return try {
            if (!CloudflareBackendClient.SAFE_ID_REGEX.matches(key.id)) {
                return Result.failure(IllegalArgumentException("Invalid API key ID"))
            }
            val newRawKey = CryptoUtils.generateRotatedKey(key.cloudProvider)
            val newMasked = CryptoUtils.maskKey(newRawKey)
            val newEncrypted = try {
                CryptoUtils.encryptPayload(newRawKey, keyProvider)
            } catch (e: GeneralSecurityException) {
                return Result.failure(
                    CryptoException("Refusing to rotate API key: encryption failed", e)
                )
            }

            val updates = hashMapOf<String, Any>(
                "maskedKey" to newMasked,
                "encryptedKeyPayload" to newEncrypted,
                "status" to "ACTIVE",
                "lastRotatedAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            if (isBackendConfigured()) {
                val workerPayload = JSONObject()
                    .put("maskedKey", newMasked)
                    .put("encryptedKeyPayload", newEncrypted)
                    .put("status", "ACTIVE")
                CloudflareBackendClient.executeJsonRequest(
                    backendBaseUrl = backendBaseUrl,
                    httpClient = httpClient,
                    idTokenProvider = idTokenProvider,
                    method = "PATCH",
                    path = "/api/vault/keys/${key.id}",
                    payload = workerPayload
                )
                runCatching {
                    db.collection("users")
                        .document(userId)
                        .collection("api_keys")
                        .document(key.id)
                        .update(updates)
                        .await()
                }
            } else {
                db.collection("users")
                    .document(userId)
                    .collection("api_keys")
                    .document(key.id)
                    .update(updates)
                    .await()
            }
            Result.success(newMasked)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun revokeApiKey(userId: String, keyId: String): Result<Unit> {
        return try {
            if (!CloudflareBackendClient.SAFE_ID_REGEX.matches(keyId)) {
                return Result.failure(IllegalArgumentException("Invalid API key ID"))
            }
            val updates = hashMapOf<String, Any>(
                "status" to "REVOKED",
                "updatedAt" to FieldValue.serverTimestamp()
            )

            if (isBackendConfigured()) {
                CloudflareBackendClient.executeJsonRequest(
                    backendBaseUrl = backendBaseUrl,
                    httpClient = httpClient,
                    idTokenProvider = idTokenProvider,
                    method = "PATCH",
                    path = "/api/vault/keys/$keyId",
                    payload = JSONObject().put("status", "REVOKED")
                )
                runCatching {
                    db.collection("users")
                        .document(userId)
                        .collection("api_keys")
                        .document(keyId)
                        .update(updates)
                        .await()
                }
            } else {
                db.collection("users")
                    .document(userId)
                    .collection("api_keys")
                    .document(keyId)
                    .update(updates)
                    .await()
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun decryptApiKey(encryptedPayload: String): Result<String> {
        return try {
            Result.success(CryptoUtils.decryptPayload(encryptedPayload, keyProvider))
        } catch (e: GeneralSecurityException) {
            Result.failure(e)
        }
    }

    suspend fun deleteApiKey(userId: String, keyId: String): Result<Unit> {
        return try {
            if (!CloudflareBackendClient.SAFE_ID_REGEX.matches(keyId)) {
                return Result.failure(IllegalArgumentException("Invalid API key ID"))
            }
            if (isBackendConfigured()) {
                CloudflareBackendClient.executeJsonRequest(
                    backendBaseUrl = backendBaseUrl,
                    httpClient = httpClient,
                    idTokenProvider = idTokenProvider,
                    method = "DELETE",
                    path = "/api/vault/keys/$keyId",
                    payload = null
                )
                runCatching {
                    db.collection("users")
                        .document(userId)
                        .collection("api_keys")
                        .document(keyId)
                        .delete()
                        .await()
                }
            } else {
                db.collection("users")
                    .document(userId)
                    .collection("api_keys")
                    .document(keyId)
                    .delete()
                    .await()
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun parseApiKeys(arr: JSONArray?, fallbackUserId: String): List<ApiKeyEntity> {
        if (arr == null) return emptyList()
        return buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                add(
                    ApiKeyEntity(
                        id = obj.optString("id", ""),
                        userId = obj.optString("userId", fallbackUserId),
                        keyName = obj.optString("keyName", ""),
                        cloudProvider = obj.optString("cloudProvider", "AWS"),
                        maskedKey = obj.optString("maskedKey", ""),
                        encryptedKeyPayload = obj.optString("encryptedKeyPayload", ""),
                        accessPolicy = obj.optString("accessPolicy", "READ_ONLY"),
                        status = obj.optString("status", "ACTIVE"),
                        rotationDays = obj.optLong("rotationDays", 30L),
                        lastRotatedAt = CloudflareBackendClient.timestampFromMillis(obj.optLong("lastRotatedAtMs", 0L)),
                        createdAt = CloudflareBackendClient.timestampFromMillis(obj.optLong("createdAtMs", 0L)),
                        updatedAt = CloudflareBackendClient.timestampFromMillis(obj.optLong("updatedAtMs", 0L))
                    )
                )
            }
        }
    }
}
