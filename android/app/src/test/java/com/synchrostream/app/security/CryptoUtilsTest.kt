package com.synchrostream.app.security

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.GeneralSecurityException
import java.util.Base64
import javax.crypto.KeyGenerator

class CryptoUtilsTest {

    private fun ephemeralKeyProvider(): KeyProvider {
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        return KeyProvider { key }
    }

    @Test
    fun encryptAndDecrypt_roundTrip_preservesPlaintext() {
        val provider = ephemeralKeyProvider()
        val samples = listOf(
            "AKIA1234567890ABCDEF",
            "AIzaSy-test-token-with-symbols_!@#\$%^&*()",
            "unicode-secret-鍵-🔐-synchrostream",
            "x".repeat(4096),
            ""
        )

        for (plainText in samples) {
            val encrypted = CryptoUtils.encryptPayload(plainText, provider)
            val decrypted = CryptoUtils.decryptPayload(encrypted, provider)
            assertEquals(plainText, decrypted)
        }
    }

    @Test
    fun encryptPayload_usesUniqueRandomIvForEachCall() {
        val provider = ephemeralKeyProvider()
        val plainText = "AKIA-SAME-SECRET-VALUE"
        val ciphertexts = mutableSetOf<String>()
        val ivs = mutableSetOf<String>()

        repeat(25) {
            val encrypted = CryptoUtils.encryptPayload(plainText, provider)
            assertTrue("Expected distinct ciphertext per encryption", ciphertexts.add(encrypted))
            val decoded = Base64.getDecoder().decode(encrypted)
            assertTrue("Expected IV + tag + ciphertext", decoded.size >= 12 + 16 + plainText.length)
            val ivHex = decoded.copyOfRange(0, 12).joinToString("") { "%02x".format(it) }
            assertTrue("Expected unique random 12-byte IV per encryption", ivs.add(ivHex))
            assertEquals(plainText, CryptoUtils.decryptPayload(encrypted, provider))
        }
    }

    @Test
    fun encryptPayload_doesNotExposePlaintextOrBase64Plaintext() {
        val provider = ephemeralKeyProvider()
        val secret = "sk-live-super-secret-api-key-2026"
        val encrypted = CryptoUtils.encryptPayload(secret, provider)
        val plainBase64 = Base64.getEncoder().encodeToString(secret.toByteArray(Charsets.UTF_8))

        assertFalse(encrypted.contains(secret))
        assertNotEquals(plainBase64, encrypted)
    }

    @Test
    fun decryptPayload_tamperedCiphertext_throwsCryptoException() {
        val provider = ephemeralKeyProvider()
        val encrypted = CryptoUtils.encryptPayload("AKIA9876543210SECRET", provider)
        val raw = Base64.getDecoder().decode(encrypted)

        // Flip a bit in the ciphertext region (after 12-byte IV, before final 16-byte tag)
        raw[14] = (raw[14].toInt() xor 0x01).toByte()
        val tampered = Base64.getEncoder().encodeToString(raw)

        assertThrows(CryptoException::class.java) {
            CryptoUtils.decryptPayload(tampered, provider)
        }
    }

    @Test
    fun decryptPayload_tamperedIv_throwsCryptoException() {
        val provider = ephemeralKeyProvider()
        val encrypted = CryptoUtils.encryptPayload("cf_token_sensitive_value", provider)
        val raw = Base64.getDecoder().decode(encrypted)

        // Flip a bit in the 12-byte IV
        raw[0] = (raw[0].toInt() xor 0x80).toByte()
        val tampered = Base64.getEncoder().encodeToString(raw)

        assertThrows(CryptoException::class.java) {
            CryptoUtils.decryptPayload(tampered, provider)
        }
    }

    @Test
    fun decryptPayload_tamperedAuthTag_throwsCryptoException() {
        val provider = ephemeralKeyProvider()
        val encrypted = CryptoUtils.encryptPayload("az-sec-top-secret-key", provider)
        val raw = Base64.getDecoder().decode(encrypted)

        // Flip a bit in the final GCM authentication tag byte
        raw[raw.lastIndex] = (raw[raw.lastIndex].toInt() xor 0xFF).toByte()
        val tampered = Base64.getEncoder().encodeToString(raw)

        assertThrows(CryptoException::class.java) {
            CryptoUtils.decryptPayload(tampered, provider)
        }
    }

    @Test
    fun decryptPayload_wrongKey_throwsCryptoException() {
        val providerA = ephemeralKeyProvider()
        val providerB = ephemeralKeyProvider()
        val encrypted = CryptoUtils.encryptPayload("secret-bound-to-device-A", providerA)

        assertThrows(CryptoException::class.java) {
            CryptoUtils.decryptPayload(encrypted, providerB)
        }
    }

    @Test
    fun decryptPayload_plaintextBase64FallbackIsRejected() {
        val provider = ephemeralKeyProvider()
        val plaintextBase64 = Base64.getEncoder().encodeToString(
            "AKIA1234567890ABCD-LONG-PLAINTEXT-VALUE".toByteArray(Charsets.UTF_8)
        )

        val ex = assertThrows(GeneralSecurityException::class.java) {
            CryptoUtils.decryptPayload(plaintextBase64, provider)
        }
        assertTrue(ex is CryptoException)
    }

    @Test
    fun decryptPayload_blankTruncatedOrMalformedInput_throwsCryptoException() {
        val provider = ephemeralKeyProvider()

        assertThrows(CryptoException::class.java) {
            CryptoUtils.decryptPayload("", provider)
        }
        assertThrows(CryptoException::class.java) {
            CryptoUtils.decryptPayload("   ", provider)
        }
        assertThrows(CryptoException::class.java) {
            CryptoUtils.decryptPayload("not-valid-base64!!!", provider)
        }
        // Shorter than 12-byte IV + 16-byte GCM tag (28 bytes)
        val tooShort = Base64.getEncoder().encodeToString(ByteArray(27))
        assertThrows(CryptoException::class.java) {
            CryptoUtils.decryptPayload(tooShort, provider)
        }
    }

    @Test
    fun encryptPayload_failingKeyProvider_failsClosedWithoutPlaintextFallback() {
        val brokenProvider = KeyProvider {
            throw GeneralSecurityException("Simulated Keystore failure")
        }

        val ex = assertThrows(CryptoException::class.java) {
            CryptoUtils.encryptPayload("sensitive-secret", brokenProvider)
        }
        assertTrue(ex is GeneralSecurityException)
    }

    @Test
    fun encryptPayload_defaultAndroidKeyStoreOnJvm_failsClosedWithoutHardcodedKey() {
        // On a host JVM without AndroidKeyStore, defaultKeyProvider must fail closed
        // rather than silently falling back to a hardcoded key or Base64 plaintext.
        assertThrows(CryptoException::class.java) {
            CryptoUtils.encryptPayload("must-never-use-hardcoded-key")
        }
    }

    @Test
    fun strictBase64_matchesStandardJavaBase64() {
        for (len in 0..64) {
            val bytes = ByteArray(len) { (it * 31 + 7).toByte() }
            val encoded = StrictBase64.encode(bytes)
            assertEquals(Base64.getEncoder().encodeToString(bytes), encoded)
            if (len > 0) {
                assertArrayEquals(bytes, StrictBase64.decode(encoded))
            }
        }
    }

    @Test
    fun helpers_maskGenerateAndHash_workAsExpected() {
        assertEquals("••••••••", CryptoUtils.maskKey("short"))
        assertEquals("AKIA••••••••ABCD", CryptoUtils.maskKey("AKIA1234567890ABCD"))

        val awsKey = CryptoUtils.generateRotatedKey("AWS")
        assertTrue(awsKey.startsWith("AKIA"))
        assertEquals(20, awsKey.length)

        val voucher = CryptoUtils.generateVoucherCode("SPOTIFY_PREMIUM")
        assertTrue(voucher.startsWith("SPOT-"))
        assertEquals(13, voucher.length)

        val hash1 = CryptoUtils.calculateProofHash("synchrostream-proof")
        val hash2 = CryptoUtils.calculateProofHash("synchrostream-proof")
        assertEquals(16, hash1.length)
        assertEquals(hash1, hash2)
    }
}
