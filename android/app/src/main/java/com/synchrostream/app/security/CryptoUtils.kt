package com.synchrostream.app.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.ByteArrayOutputStream
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Thrown whenever a cryptographic operation (key provisioning, encryption, or decryption) fails.
 * Callers must treat this as a hard failure (fail closed) and never fall back to plaintext storage.
 */
class CryptoException(
    message: String,
    cause: Throwable? = null
) : GeneralSecurityException(message, cause)

/**
 * Provides the AES-256-GCM [SecretKey] used by [CryptoUtils].
 *
 * Production code uses [AndroidKeyStoreKeyProvider] (hardware-backed per-device key).
 * Unit tests may inject an ephemeral in-memory [KeyProvider] without using any hardcoded key.
 */
fun interface KeyProvider {
    @Throws(GeneralSecurityException::class)
    fun getOrCreateSecretKey(): SecretKey
}

/**
 * Hardware-backed Android Keystore [KeyProvider] storing an AES-256-GCM key per device.
 */
class AndroidKeyStoreKeyProvider(
    private val keyAlias: String = DEFAULT_KEY_ALIAS
) : KeyProvider {

    @Throws(CryptoException::class)
    override fun getOrCreateSecretKey(): SecretKey {
        synchronized(keyLock) {
            try {
                val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
                val existingKey = keyStore.getKey(keyAlias, null) as? SecretKey
                if (existingKey != null) {
                    return existingKey
                }

                val keyGenerator = KeyGenerator.getInstance(
                    KeyProperties.KEY_ALGORITHM_AES,
                    ANDROID_KEYSTORE
                )
                val spec = KeyGenParameterSpec.Builder(
                    keyAlias,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(AES_KEY_SIZE_BITS)
                    .setRandomizedEncryptionRequired(true)
                    .build()

                keyGenerator.init(spec)
                return keyGenerator.generateKey()
            } catch (e: CryptoException) {
                throw e
            } catch (e: GeneralSecurityException) {
                throw CryptoException(
                    "Failed to retrieve or provision Android Keystore key '$keyAlias'",
                    e
                )
            } catch (e: Exception) {
                throw CryptoException(
                    "Android Keystore unavailable while accessing key '$keyAlias'",
                    e
                )
            }
        }
    }

    companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val DEFAULT_KEY_ALIAS = "synchrostream_vault_aes256_gcm_key"
        private const val AES_KEY_SIZE_BITS = 256
        private val keyLock = Any()
    }
}

object CryptoUtils {
    private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_IV_LENGTH = 12
    private const val GCM_TAG_LENGTH_BITS = 128
    private const val GCM_TAG_LENGTH_BYTES = GCM_TAG_LENGTH_BITS / 8

    private val secureRandom = SecureRandom()

    val defaultKeyProvider: KeyProvider = AndroidKeyStoreKeyProvider()

    fun maskKey(rawKey: String): String {
        if (rawKey.length <= 8) return "••••••••"
        val prefix = rawKey.take(4)
        val suffix = rawKey.takeLast(4)
        return "$prefix••••••••$suffix"
    }

    /**
     * Encrypts [plainText] using AES-256-GCM with a freshly generated 12-byte IV.
     *
     * Fails closed by throwing [CryptoException] on any error; never stores plaintext Base64.
     */
    @Throws(CryptoException::class)
    fun encryptPayload(
        plainText: String,
        keyProvider: KeyProvider = defaultKeyProvider
    ): String {
        try {
            val secretKey = keyProvider.getOrCreateSecretKey()
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            // Let the JCA/AndroidKeyStore provider generate a cryptographically random 12-byte IV
            // (required when KeyGenParameterSpec.setRandomizedEncryptionRequired(true) is active).
            cipher.init(Cipher.ENCRYPT_MODE, secretKey)
            val iv = cipher.iv
            if (iv == null || iv.size != GCM_IV_LENGTH) {
                throw CryptoException(
                    "Cipher produced an invalid GCM IV length: ${iv?.size ?: 0} (expected $GCM_IV_LENGTH)"
                )
            }
            val cipherText = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(iv.size + cipherText.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(cipherText, 0, combined, iv.size, cipherText.size)
            return StrictBase64.encode(combined)
        } catch (e: CryptoException) {
            throw e
        } catch (e: GeneralSecurityException) {
            throw CryptoException("Failed to encrypt payload with AES-256-GCM", e)
        } catch (e: Exception) {
            throw CryptoException("Unexpected error during payload encryption", e)
        }
    }

    /**
     * Decrypts a Base64-encoded `[12-byte IV || ciphertext || 16-byte GCM tag]` payload.
     *
     * Fails closed by throwing [CryptoException] if the payload is malformed, tampered with,
     * or encrypted under a different key; never falls back to raw Base64 decoding.
     */
    @Throws(CryptoException::class)
    fun decryptPayload(
        encryptedBase64: String,
        keyProvider: KeyProvider = defaultKeyProvider
    ): String {
        if (encryptedBase64.isBlank()) {
            throw CryptoException("Encrypted payload must not be blank")
        }
        try {
            val combined = StrictBase64.decode(encryptedBase64)
            if (combined.size < GCM_IV_LENGTH + GCM_TAG_LENGTH_BYTES) {
                throw CryptoException(
                    "Encrypted payload is truncated (${combined.size} bytes; minimum ${GCM_IV_LENGTH + GCM_TAG_LENGTH_BYTES})"
                )
            }
            val iv = combined.copyOfRange(0, GCM_IV_LENGTH)
            val cipherText = combined.copyOfRange(GCM_IV_LENGTH, combined.size)
            val secretKey = keyProvider.getOrCreateSecretKey()
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            val spec = GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, spec)
            val plainBytes = cipher.doFinal(cipherText)
            return String(plainBytes, Charsets.UTF_8)
        } catch (e: CryptoException) {
            throw e
        } catch (e: AEADBadTagException) {
            throw CryptoException(
                "Decryption failed: authentication tag verification failed (tampered payload or wrong key)",
                e
            )
        } catch (e: GeneralSecurityException) {
            throw CryptoException("Failed to decrypt payload with AES-256-GCM", e)
        } catch (e: IllegalArgumentException) {
            throw CryptoException("Encrypted payload is not valid Base64", e)
        } catch (e: Exception) {
            throw CryptoException("Unexpected error during payload decryption", e)
        }
    }

    fun generateRotatedKey(provider: String): String {
        val hexChars = "0123456789ABCDEF"
        val randomHex = buildString(16) {
            repeat(16) { append(hexChars[secureRandom.nextInt(hexChars.length)]) }
        }
        return when (provider.uppercase()) {
            "AWS" -> "AKIA$randomHex"
            "GCP" -> "AIzaSy$randomHex"
            "AZURE" -> "az-sec-$randomHex"
            "CLOUDFLARE" -> "cf-token-$randomHex"
            else -> "key-$randomHex"
        }
    }

    fun calculateProofHash(data: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val hashBytes = digest.digest(data.toByteArray(Charsets.UTF_8))
        return hashBytes.joinToString("") { "%02x".format(it) }.take(16)
    }

    fun generateVoucherCode(serviceName: String): String {
        val prefix = when (serviceName.uppercase()) {
            "SPOTIFY_PREMIUM" -> "SPOT"
            "YOUTUBE_PREMIUM" -> "YTP"
            "AMAZON_MUSIC_UNLIMITED" -> "AMZN"
            "CLOUD_CREDITS" -> "CLD"
            "NETFLIX" -> "NFLX"
            else -> "PASS"
        }
        val chars = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"
        val randomChars = buildString(8) {
            repeat(8) { append(chars[secureRandom.nextInt(chars.length)]) }
        }
        return "$prefix-$randomChars"
    }
}

/**
 * Strict RFC 4648 Base64 codec (no line wraps) compatible with Android API 24+ and standard JVM tests.
 */
internal object StrictBase64 {
    private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
    private val DECODE_TABLE = IntArray(128) { -1 }.apply {
        for (i in ALPHABET.indices) {
            this[ALPHABET[i].code] = i
        }
    }

    fun encode(input: ByteArray): String {
        if (input.isEmpty()) return ""
        val out = StringBuilder(((input.size + 2) / 3) * 4)
        var i = 0
        while (i < input.size) {
            val b0 = input[i].toInt() and 0xFF
            val hasB1 = i + 1 < input.size
            val hasB2 = i + 2 < input.size
            val b1 = if (hasB1) input[i + 1].toInt() and 0xFF else 0
            val b2 = if (hasB2) input[i + 2].toInt() and 0xFF else 0

            out.append(ALPHABET[b0 ushr 2])
            out.append(ALPHABET[((b0 and 0x03) shl 4) or (b1 ushr 4)])
            out.append(if (hasB1) ALPHABET[((b1 and 0x0F) shl 2) or (b2 ushr 6)] else '=')
            out.append(if (hasB2) ALPHABET[b2 and 0x3F] else '=')
            i += 3
        }
        return out.toString()
    }

    fun decode(encoded: String): ByteArray {
        require(encoded.isNotEmpty() && encoded.length % 4 == 0) {
            "Base64 input must be non-empty and a multiple of 4 characters"
        }
        val out = ByteArrayOutputStream((encoded.length / 4) * 3)
        var i = 0
        while (i < encoded.length) {
            val c0 = encoded[i]
            val c1 = encoded[i + 1]
            val c2 = encoded[i + 2]
            val c3 = encoded[i + 3]

            val v0 = decodeChar(c0)
            val v1 = decodeChar(c1)
            val isLastBlock = (i + 4 == encoded.length)
            val pad2 = c2 == '='
            val pad3 = c3 == '='

            if ((pad2 || pad3) && !isLastBlock) {
                throw IllegalArgumentException("Unexpected Base64 padding before end of input")
            }
            if (pad2 && !pad3) {
                throw IllegalArgumentException("Malformed Base64 padding")
            }

            out.write((v0 shl 2) or (v1 ushr 4))
            if (!pad2) {
                val v2 = decodeChar(c2)
                out.write(((v1 and 0x0F) shl 4) or (v2 ushr 2))
                if (!pad3) {
                    val v3 = decodeChar(c3)
                    out.write(((v2 and 0x03) shl 6) or v3)
                } else if ((v2 and 0x03) != 0) {
                    throw IllegalArgumentException("Non-canonical trailing bits in Base64 input")
                }
            } else if ((v1 and 0x0F) != 0) {
                throw IllegalArgumentException("Non-canonical trailing bits in Base64 input")
            }
            i += 4
        }
        return out.toByteArray()
    }

    private fun decodeChar(c: Char): Int {
        val code = c.code
        if (code >= DECODE_TABLE.size) {
            throw IllegalArgumentException("Invalid Base64 character: '$c'")
        }
        val value = DECODE_TABLE[code]
        if (value < 0) {
            throw IllegalArgumentException("Invalid Base64 character: '$c'")
        }
        return value
    }
}
