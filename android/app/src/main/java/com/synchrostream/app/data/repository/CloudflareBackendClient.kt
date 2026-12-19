package com.synchrostream.app.data.repository

import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URI
import java.util.Date
import java.util.concurrent.TimeUnit

/**
 * Shared HTTPS-only OkHttp client for the $0 Cloudflare Workers + D1 backend (`workers/rewards`).
 * Authenticates every call with the signed-in user's Firebase Auth ID token.
 */
internal object CloudflareBackendClient {
    const val PLACEHOLDER_BACKEND_URL = "MY_REWARDS_BACKEND_URL"
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    val SAFE_ID_REGEX = Regex("^[a-zA-Z0-9_-]{1,128}$")

    val defaultHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    fun normalizeBackendUrl(raw: String?): String? {
        val trimmed = raw?.trim()?.trimEnd('/').orEmpty()
        if (trimmed.isEmpty() || trimmed == PLACEHOLDER_BACKEND_URL) {
            return null
        }
        if (!trimmed.startsWith("https://", ignoreCase = true)) {
            return null
        }
        return try {
            val uri = URI(trimmed)
            if (uri.host.isNullOrBlank()) null else trimmed
        } catch (_: Exception) {
            null
        }
    }

    fun timestampFromMillis(ms: Long): Timestamp? {
        return if (ms > 0L) Timestamp(Date(ms)) else null
    }

    suspend fun fetchCurrentIdToken(): String? {
        val user = Firebase.auth.currentUser ?: return null
        return user.getIdToken(false).await().token
    }

    suspend fun executeJsonRequest(
        backendBaseUrl: String,
        httpClient: OkHttpClient,
        idTokenProvider: suspend () -> String?,
        method: String,
        path: String,
        payload: JSONObject?
    ): JSONObject = withContext(Dispatchers.IO) {
        val baseUrl = normalizeBackendUrl(backendBaseUrl)
            ?: throw IllegalStateException(
                "Cloudflare backend is not configured. Deploy workers/rewards (free tier) and set REWARDS_BACKEND_URL in android/.env."
            )
        val idToken = idTokenProvider()?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Sign in with Google to authenticate with the Cloudflare backend.")

        val requestBuilder = Request.Builder()
            .url(baseUrl + path)
            .header("Authorization", "Bearer $idToken")
            .header("Accept", "application/json")

        val body = (payload ?: JSONObject()).toString().toRequestBody(JSON_MEDIA_TYPE)
        when (method.uppercase()) {
            "GET" -> requestBuilder.get()
            "POST" -> requestBuilder.post(body)
            "PUT" -> requestBuilder.put(body)
            "PATCH" -> requestBuilder.patch(body)
            "DELETE" -> requestBuilder.delete()
            else -> throw IllegalArgumentException("Unsupported HTTP method: $method")
        }

        httpClient.newCall(requestBuilder.build()).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            val parsed = if (rawBody.isNotBlank()) {
                try {
                    JSONObject(rawBody)
                } catch (_: Exception) {
                    null
                }
            } else {
                null
            }
            if (!response.isSuccessful) {
                val message = parsed?.optString("error")?.takeIf { it.isNotBlank() }
                    ?: "Cloudflare backend error (HTTP ${response.code})"
                throw IllegalStateException(message)
            }
            parsed ?: throw IllegalStateException("Cloudflare backend returned an invalid JSON response.")
        }
    }
}
