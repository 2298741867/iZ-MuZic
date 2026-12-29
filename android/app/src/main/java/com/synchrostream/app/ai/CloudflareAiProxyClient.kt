// SPDX-License-Identifier: Apache-2.0
// Copyright 2026 iZzuddin Slaton with Gemini, Muse, Cloudflare, Firebase, and AI Studio
package com.synchrostream.app.ai

import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.izmuzic.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.util.concurrent.TimeUnit

data class AiHistoryTurn(
    val role: String,
    val text: String
)

/**
 * HTTPS-only client for routing SynchroStream hub AI chat and Lyria blueprint generation
 * through the authenticated Cloudflare Worker endpoint (`POST /api/ai/chat`) at $0.
 */
internal object CloudflareAiProxyClient {
    const val PLACEHOLDER_AI_PROXY_URL = "MY_AI_PROXY_URL"
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    fun normalizeProxyUrl(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty() || trimmed == PLACEHOLDER_AI_PROXY_URL) return null
        if (!trimmed.startsWith("https://", ignoreCase = true)) return null
        return try {
            val uri = URI(trimmed)
            if (uri.host.isNullOrBlank()) null else trimmed
        } catch (_: Exception) {
            null
        }
    }

    fun isConfigured(): Boolean = normalizeProxyUrl(BuildConfig.AI_PROXY_URL) != null

    suspend fun generateReply(
        message: String,
        modelId: String,
        systemPrompt: String,
        roleId: String,
        history: List<AiHistoryTurn> = emptyList(),
        proxyUrlOverride: String? = null
    ): String = withContext(Dispatchers.IO) {
        val targetUrl = normalizeProxyUrl(proxyUrlOverride ?: BuildConfig.AI_PROXY_URL)
            ?: throw IllegalStateException(
                "AI proxy is not configured. Set AI_PROXY_URL in android/.env to your deployed /api/ai/chat Worker endpoint."
            )

        val historyArray = JSONArray().apply {
            for (turn in history) {
                if (turn.text.isBlank()) continue
                put(
                    JSONObject()
                        .put("role", turn.role)
                        .put("text", turn.text)
                )
            }
        }

        val payload = JSONObject()
            .put("message", message)
            .put("model", modelId)
            .put("role", roleId)
            .put("systemPrompt", systemPrompt)
            .put("history", historyArray)
            .put("stream", false)

        val requestBuilder = Request.Builder()
            .url(targetUrl)
            .header("Accept", "application/json")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))

        val idToken = runCatching { Firebase.auth.currentUser?.getIdToken(false)?.await()?.token }.getOrNull()
        if (!idToken.isNullOrBlank()) {
            requestBuilder.header("Authorization", "Bearer $idToken")
        }

        httpClient.newCall(requestBuilder.build()).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            val parsed = if (rawBody.isNotBlank()) {
                runCatching { JSONObject(rawBody) }.getOrNull()
            } else {
                null
            }
            if (!response.isSuccessful) {
                val err = parsed?.optString("error")?.takeIf { it.isNotBlank() }
                    ?: "Cloudflare AI proxy error (HTTP ${response.code})"
                throw IllegalStateException(err)
            }
            val reply = parsed?.optString("reply")?.takeIf { it.isNotBlank() }
                ?: parsed?.optString("text")?.takeIf { it.isNotBlank() }
            reply ?: throw IllegalStateException("Cloudflare AI proxy returned an empty response.")
        }
    }
}
