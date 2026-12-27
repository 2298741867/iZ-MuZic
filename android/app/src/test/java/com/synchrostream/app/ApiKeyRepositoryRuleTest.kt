package com.synchrostream.app

import com.synchrostream.app.base.FirestoreEmulatorTestBase
import com.synchrostream.app.data.repository.ApiKeyRepository
import com.synchrostream.app.security.KeyProvider
import com.google.firebase.firestore.FirebaseFirestoreException
import javax.crypto.KeyGenerator
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ApiKeyRepositoryRuleTest : FirestoreEmulatorTestBase() {

    private val testKeyProvider: KeyProvider = run {
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        KeyProvider { key }
    }

    @Test
    fun addApiKey_authenticatedUser_createsDocument() = runBlocking {
        val aliceUid = signInTestUser(ALICE_EMAIL)
        val repo = ApiKeyRepository(firestore, testKeyProvider, backendBaseUrl = "")

        val result = withTimeout(DEFAULT_TIMEOUT_MS) {
            repo.addApiKey(
                userId = aliceUid,
                keyName = "Test AWS Key",
                cloudProvider = "AWS",
                rawKey = "AKIA1234567890ABCD"
            )
        }

        assertTrue(result.isSuccess)
        val keyId = result.getOrThrow()
        assertNotNull(keyId)
    }

    @Test
    fun observeApiKeys_authenticatedUser_returnsList() = runBlocking {
        val aliceUid = signInTestUser(ALICE_EMAIL)
        val repo = ApiKeyRepository(firestore, testKeyProvider, backendBaseUrl = "")

        val createResult = withTimeout(DEFAULT_TIMEOUT_MS) {
            repo.addApiKey(
                userId = aliceUid,
                keyName = "GCP Cloud Key",
                cloudProvider = "GCP",
                rawKey = "AIzaSy8901234567"
            )
        }
        val keyId = createResult.getOrThrow()

        val keys = withTimeout(FLOW_TIMEOUT_MS) {
            repo.observeApiKeys(aliceUid).first { list -> list.any { it.id == keyId } }
        }
        assertTrue(keys.any { it.id == keyId })
    }

    @Test
    fun observeApiKeys_unauthenticated_failsWithPermissionDenied() = runBlocking {
        auth.signOut()
        val repo = ApiKeyRepository(firestore, testKeyProvider, backendBaseUrl = "")

        var failedWithPermissionDenied = false
        try {
            withTimeout(FLOW_TIMEOUT_MS) {
                repo.observeApiKeys("some_user_uid").first()
            }
        } catch (e: Exception) {
            val firestoreException = e.unwrapFirestoreException()
            if (firestoreException?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                failedWithPermissionDenied = true
            }
        }
        assertTrue("Expected PERMISSION_DENIED for unauthenticated query", failedWithPermissionDenied)
    }

    private companion object {
        const val ALICE_EMAIL = "alice_tester@synchrostream.com"
        const val BOB_EMAIL = "bob_tester@synchrostream.com"
        const val DEFAULT_TIMEOUT_MS = 15000L
        const val FLOW_TIMEOUT_MS = 15000L
    }
}
