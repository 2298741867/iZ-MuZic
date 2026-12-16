package com.synchrostream.app.data.repository

import android.content.Context
import com.izmuzic.app.R
import com.synchrostream.app.data.model.ApiKeyEntity
import com.synchrostream.app.security.CryptoException
import com.synchrostream.app.security.CryptoUtils
import com.synchrostream.app.security.KeyProvider
import java.security.GeneralSecurityException
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class ApiKeyRepository(
    private val db: FirebaseFirestore,
    private val keyProvider: KeyProvider = CryptoUtils.defaultKeyProvider
) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))
    )

    fun observeApiKeys(userId: String): Flow<List<ApiKeyEntity>> {
        return db.collection("users")
            .document(userId)
            .collection("api_keys")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(ApiKeyEntity::class.java)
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

            val payload = hashMapOf<String, Any>(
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

            db.collection("users")
                .document(userId)
                .collection("api_keys")
                .document(keyId)
                .set(payload)
                .await()

            Result.success(keyId)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun rotateApiKey(userId: String, key: ApiKeyEntity): Result<String> {
        return try {
            val newRawKey = CryptoUtils.generateRotatedKey(key.cloudProvider)
            val newMasked = CryptoUtils.maskKey(newRawKey)
            val newEncrypted = try {
                CryptoUtils.encryptPayload(newRawKey, keyProvider)
            } catch (e: GeneralSecurityException) {
                return Result.failure(
                    CryptoException("Refusing to rotate API key: encryption failed", e)
                )
            }

            val docRef = db.collection("users")
                .document(userId)
                .collection("api_keys")
                .document(key.id)

            val updates = hashMapOf<String, Any>(
                "maskedKey" to newMasked,
                "encryptedKeyPayload" to newEncrypted,
                "status" to "ACTIVE",
                "lastRotatedAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            docRef.update(updates).await()
            Result.success(newMasked)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun revokeApiKey(userId: String, keyId: String): Result<Unit> {
        return try {
            val docRef = db.collection("users")
                .document(userId)
                .collection("api_keys")
                .document(keyId)

            val updates = hashMapOf<String, Any>(
                "status" to "REVOKED",
                "updatedAt" to FieldValue.serverTimestamp()
            )

            docRef.update(updates).await()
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
            db.collection("users")
                .document(userId)
                .collection("api_keys")
                .document(keyId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
