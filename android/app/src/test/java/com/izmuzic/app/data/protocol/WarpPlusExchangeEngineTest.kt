package com.izmuzic.app.data.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WarpPlusExchangeEngineTest {

    private fun sealSample(): WarpMetadataEnvelope {
        return WarpPlusExchangeEngine.sealMetadataEnvelope(
            nodeId = "NODE #8821-COV",
            pointsBalance = 3250,
            payloadType = MetadataPayloadType.COVENANT_ATTESTATION,
            metadataNote = "Epoch 14 settlement proof",
            targetRelayUri = "warp.plus/nQB8n",
            privacyMasked = true
        )
    }

    @Test
    fun verifyAndDecryptEnvelope_acceptsUntamperedEnvelope() {
        val envelope = sealSample()
        val audit = WarpPlusExchangeEngine.verifyAndDecryptEnvelope(
            envelopeId = envelope.envelopeId,
            ivBase64 = envelope.ivBase64,
            encryptedPayloadBase64 = envelope.encryptedPayloadBase64,
            expectedMerkleHash = envelope.merkleProofHash,
            warpRelayUri = envelope.warpRelayUri,
            timestamp = envelope.timestamp
        )
        assertTrue(audit.isIntegrityValid)
        assertTrue(audit.decryptedMetadata.contains("COVENANT_ATTESTATION"))
        assertTrue(envelope.envelopeId.startsWith("WARP-ENV-"))
        assertTrue(envelope.envelopeId.length > "WARP-ENV-".length + 6)
    }

    @Test
    fun verifyAndDecryptEnvelope_rejectsTamperedCiphertextAndMerkleMismatch() {
        val envelope = sealSample()
        val tamperedCipher = envelope.encryptedPayloadBase64.dropLast(2) + "AA"
        val tampered = WarpPlusExchangeEngine.verifyAndDecryptEnvelope(
            envelopeId = envelope.envelopeId,
            ivBase64 = envelope.ivBase64,
            encryptedPayloadBase64 = tamperedCipher,
            expectedMerkleHash = envelope.merkleProofHash,
            warpRelayUri = envelope.warpRelayUri,
            timestamp = envelope.timestamp
        )
        assertFalse(tampered.isIntegrityValid)

        val wrongMerkle = WarpPlusExchangeEngine.verifyAndDecryptEnvelope(
            envelopeId = envelope.envelopeId,
            ivBase64 = envelope.ivBase64,
            encryptedPayloadBase64 = envelope.encryptedPayloadBase64,
            expectedMerkleHash = "0xdeadbeef",
            warpRelayUri = envelope.warpRelayUri,
            timestamp = envelope.timestamp
        )
        assertFalse(wrongMerkle.isIntegrityValid)
        assertEquals(envelope.merkleProofHash, wrongMerkle.verifiedMerkleHash)
    }

    @Test
    fun verifyAndDecryptEnvelope_failsClosedWhenSessionKeyIsMissing() {
        val envelope = sealSample()
        WarpPlusExchangeEngine.clearSessionKey(envelope.envelopeId)
        val audit = WarpPlusExchangeEngine.verifyAndDecryptEnvelope(
            envelopeId = envelope.envelopeId,
            ivBase64 = envelope.ivBase64,
            encryptedPayloadBase64 = envelope.encryptedPayloadBase64,
            expectedMerkleHash = envelope.merkleProofHash,
            warpRelayUri = envelope.warpRelayUri,
            timestamp = envelope.timestamp
        )
        assertFalse(audit.isIntegrityValid)
        assertTrue(audit.decryptedMetadata.contains("Session key unavailable"))
    }
}
