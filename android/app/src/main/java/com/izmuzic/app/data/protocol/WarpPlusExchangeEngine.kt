package com.izmuzic.app.data.protocol

import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

enum class MetadataPayloadType(val label: String, val summary: String) {
    COVENANT_ATTESTATION("Covenant Attestation", "Signed epoch points & federated node score"),
    GRADIENT_PROOF("Gradient Proof Batch", "Differential-privacy model delta verification"),
    VOUCHER_PROOF("Voucher Ownership Proof", "Zero-knowledge proof of redeemed WARP+ perk"),
    QUORUM_TELEMETRY("Quorum Telemetry", "Anonymized relay bandwidth & latency metrics")
}

data class WarpMetadataEnvelope(
    val envelopeId: String,
    val warpRelayUri: String,
    val payloadType: MetadataPayloadType,
    val privacyMasked: Boolean,
    val senderCommitment: String,
    val cipherSuite: String,
    val ivBase64: String,
    val encryptedPayloadBase64: String,
    val sessionKeyFingerprint: String,
    val merkleProofHash: String,
    val timestamp: Long,
    val plainPreviewForLocalAudit: String
)

data class DecryptionAuditResult(
    val isIntegrityValid: Boolean,
    val decryptedMetadata: String,
    val verifiedMerkleHash: String
)

/**
 * Cryptographic Warp.plus protocol module for sealing, transferring, and verifying
 * reward-related metadata with AES-256-GCM encryption and privacy-preserving node commitments.
 */
object WarpPlusExchangeEngine {

    private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_LENGTH_BITS = 128
    private const val GCM_IV_LENGTH_BYTES = 12

    private val secureRandom = SecureRandom()

    // Ephemeral session keyring held in memory for local verification audit
    private val sessionKeyStore = mutableMapOf<String, ByteArray>()

    fun sealMetadataEnvelope(
        nodeId: String,
        pointsBalance: Int,
        payloadType: MetadataPayloadType,
        metadataNote: String,
        targetRelayUri: String,
        privacyMasked: Boolean
    ): WarpMetadataEnvelope {
        val now = System.currentTimeMillis()
        val nonceBytes = ByteArray(8).also { secureRandom.nextBytes(it) }
        val nonceHex = nonceBytes.joinToString("") { "%02x".format(it) }

        val senderCommitment = if (privacyMasked) {
            "zk-commit:" + sha256Hex("$nodeId|$nonceHex|BLINDED").take(18)
        } else {
            nodeId
        }

        val canonicalPayload = buildString {
            append("{")
            append("\"protocol\":\"warp.plus/nQB8n\",")
            append("\"type\":\"${payloadType.name}\",")
            append("\"sender\":\"$senderCommitment\",")
            append("\"pointsSnapshot\":$pointsBalance,")
            append("\"privacyMasked\":$privacyMasked,")
            append("\"note\":\"${metadataNote.replace("\"", "'")}\",")
            append("\"nonce\":\"$nonceHex\",")
            append("\"ts\":$now")
            append("}")
        }

        val keyGen = KeyGenerator.getInstance("AES").apply { init(256, secureRandom) }
        val secretKey: SecretKey = keyGen.generateKey()
        val iv = ByteArray(GCM_IV_LENGTH_BYTES).also { secureRandom.nextBytes(it) }

        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
        val ciphertext = cipher.doFinal(canonicalPayload.toByteArray(StandardCharsets.UTF_8))

        val envelopeId = "WARP-ENV-${nonceHex.uppercase()}"
        val keyBytes = secretKey.encoded
        sessionKeyStore[envelopeId] = keyBytes

        val relayUri = targetRelayUri.ifBlank { "warp.plus/nQB8n" }
        val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        val cipherB64 = Base64.encodeToString(ciphertext, Base64.NO_WRAP)
        val keyFingerprint = "key:" + sha256Bytes(keyBytes).take(12)
        val merkleProofHash = computeMerkleProofHash(envelopeId, relayUri, cipherB64, now)

        return WarpMetadataEnvelope(
            envelopeId = envelopeId,
            warpRelayUri = relayUri,
            payloadType = payloadType,
            privacyMasked = privacyMasked,
            senderCommitment = senderCommitment,
            cipherSuite = "AES-256-GCM · Ephemeral",
            ivBase64 = ivB64,
            encryptedPayloadBase64 = cipherB64,
            sessionKeyFingerprint = keyFingerprint,
            merkleProofHash = merkleProofHash,
            timestamp = now,
            plainPreviewForLocalAudit = canonicalPayload
        )
    }

    fun computeMerkleProofHash(
        envelopeId: String,
        warpRelayUri: String,
        encryptedPayloadBase64: String,
        timestamp: Long
    ): String = "0x" + sha256Hex("$envelopeId|$warpRelayUri|$encryptedPayloadBase64|$timestamp").take(32)

    fun verifyAndDecryptEnvelope(
        envelopeId: String,
        ivBase64: String,
        encryptedPayloadBase64: String,
        expectedMerkleHash: String,
        warpRelayUri: String,
        timestamp: Long
    ): DecryptionAuditResult {
        val recomputedMerkle = computeMerkleProofHash(
            envelopeId = envelopeId,
            warpRelayUri = warpRelayUri,
            encryptedPayloadBase64 = encryptedPayloadBase64,
            timestamp = timestamp
        )
        if (recomputedMerkle != expectedMerkleHash) {
            return DecryptionAuditResult(
                isIntegrityValid = false,
                decryptedMetadata = "Merkle proof mismatch: envelope contents were altered after sealing.",
                verifiedMerkleHash = recomputedMerkle
            )
        }

        val keyBytes = sessionKeyStore[envelopeId]
            ?: return DecryptionAuditResult(
                isIntegrityValid = false,
                decryptedMetadata = "Session key unavailable; AES-256-GCM authentication tag cannot be verified.",
                verifiedMerkleHash = recomputedMerkle
            )

        return try {
            val iv = Base64.decode(ivBase64, Base64.NO_WRAP)
            val ciphertext = Base64.decode(encryptedPayloadBase64, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                SecretKeySpec(keyBytes, "AES"),
                GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv)
            )
            val plainBytes = cipher.doFinal(ciphertext)
            DecryptionAuditResult(
                isIntegrityValid = true,
                decryptedMetadata = String(plainBytes, StandardCharsets.UTF_8),
                verifiedMerkleHash = recomputedMerkle
            )
        } catch (e: Exception) {
            DecryptionAuditResult(
                isIntegrityValid = false,
                decryptedMetadata = "GCM tag verification failed: ${e.localizedMessage}",
                verifiedMerkleHash = recomputedMerkle
            )
        }
    }

    internal fun clearSessionKey(envelopeId: String) {
        sessionKeyStore.remove(envelopeId)
    }

    private fun sha256Hex(input: String): String =
        sha256Bytes(input.toByteArray(StandardCharsets.UTF_8))

    private fun sha256Bytes(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
