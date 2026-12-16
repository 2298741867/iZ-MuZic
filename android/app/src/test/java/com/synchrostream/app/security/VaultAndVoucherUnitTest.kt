package com.synchrostream.app.security

import com.synchrostream.app.data.model.ApiKeyEntity
import com.synchrostream.app.data.model.EcosystemContributionEntity
import com.synchrostream.app.data.model.RedemptionEntity
import com.synchrostream.app.data.model.RewardSummaryEntity
import com.synchrostream.app.data.model.StreamingActivityEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VaultAndVoucherUnitTest {

    @Test
    fun maskKey_shortAndLongKeys_masksSensitiveMiddle() {
        assertEquals("••••••••", CryptoUtils.maskKey(""))
        assertEquals("••••••••", CryptoUtils.maskKey("12345678"))
        assertEquals("AKIA••••••••ABCD", CryptoUtils.maskKey("AKIA1234567890ABCD"))
    }

    @Test
    fun generateRotatedKey_usesExpectedProviderPrefixes() {
        val aws = CryptoUtils.generateRotatedKey("aws")
        val gcp = CryptoUtils.generateRotatedKey("GCP")
        val azure = CryptoUtils.generateRotatedKey("AZURE")
        val cf = CryptoUtils.generateRotatedKey("CLOUDFLARE")
        val custom = CryptoUtils.generateRotatedKey("CUSTOM")

        assertTrue(aws.startsWith("AKIA") && aws.length == 20)
        assertTrue(gcp.startsWith("AIzaSy") && gcp.length == 22)
        assertTrue(azure.startsWith("az-sec-") && azure.length == 23)
        assertTrue(cf.startsWith("cf-token-") && cf.length == 25)
        assertTrue(custom.startsWith("key-") && custom.length == 20)
        assertNotEquals(aws, CryptoUtils.generateRotatedKey("AWS"))
    }

    @Test
    fun calculateProofHash_isDeterministic16HexChars() {
        val h1 = CryptoUtils.calculateProofHash("synchrostream-proof-input")
        val h2 = CryptoUtils.calculateProofHash("synchrostream-proof-input")
        val h3 = CryptoUtils.calculateProofHash("different-input")

        assertEquals(16, h1.length)
        assertTrue(h1.all { it in '0'..'9' || it in 'a'..'f' })
        assertEquals(h1, h2)
        assertNotEquals(h1, h3)
    }

    @Test
    fun generateVoucherCode_usesExpectedServicePrefixes() {
        assertTrue(CryptoUtils.generateVoucherCode("SPOTIFY_PREMIUM").startsWith("SPOT-"))
        assertTrue(CryptoUtils.generateVoucherCode("YOUTUBE_PREMIUM").startsWith("YTP-"))
        assertTrue(CryptoUtils.generateVoucherCode("AMAZON_MUSIC_UNLIMITED").startsWith("AMZN-"))
        assertTrue(CryptoUtils.generateVoucherCode("CLOUD_CREDITS").startsWith("CLD-"))
        assertTrue(CryptoUtils.generateVoucherCode("NETFLIX").startsWith("NFLX-"))
        assertTrue(CryptoUtils.generateVoucherCode("OTHER").startsWith("PASS-"))
    }

    @Test
    fun dataModelDefaults_areConsistent() {
        val apiKey = ApiKeyEntity(id = "k1", userId = "u1", keyName = "Prod")
        assertEquals("AWS", apiKey.cloudProvider)
        assertEquals("READ_ONLY", apiKey.accessPolicy)
        assertEquals("ACTIVE", apiKey.status)
        assertEquals(30L, apiKey.rotationDays)

        val reward = RewardSummaryEntity(userId = "u1", pointsBalance = 250L)
        assertEquals("BRONZE", reward.tier)
        assertEquals(250L, reward.pointsBalance)

        val redemption = RedemptionEntity(userId = "u1", pointsCost = 100L)
        assertEquals("SPOTIFY_PREMIUM", redemption.serviceName)
        assertEquals("ACTIVE", redemption.status)

        val stream = StreamingActivityEntity(userId = "u1", durationSeconds = 180L, pointsEarned = 15L)
        assertEquals("SPOTIFY", stream.platform)
        assertEquals(15L, stream.pointsEarned)

        val contrib = EcosystemContributionEntity(userId = "u1", pointsAwarded = 50L)
        assertEquals("KEY_ROTATION_AUDIT", contrib.contributionType)
        assertEquals(50L, contrib.pointsAwarded)
    }
}
