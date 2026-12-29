// SPDX-License-Identifier: Apache-2.0
// Copyright 2026 iZzuddin Slaton with Gemini, Muse, Cloudflare, Firebase, and AI Studio
package com.synchrostream.app.ai

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import java.util.UUID

private const val TAG = "PolluxChatVM"

data class PolluxMessage(
    val id: String = UUID.randomUUID().toString(),
    val sender: String, // "user" or "model"
    val content: String,
    val timestamp: Long = System.currentTimeMillis(),
    val isStreaming: Boolean = false,
    val modelTag: String? = null
)

enum class PolluxRole(
    val shortName: String,
    val title: String,
    val description: String,
    val systemPrompt: String
) {
    GENERAL(
        shortName = "General",
        title = "Pollux Core",
        description = "Multi-cloud architecture, streaming telemetry & federated rewards",
        systemPrompt = """
            You are Pollux, an expert multi-cloud systems architect and audio-intelligence AI assistant for the SynchroStream ecosystem.
            Your core capabilities include:
            1. Multi-cloud ecosystem synchronization, secure zero-trust API key management, and cross-cloud policies across AWS, GCP, Azure, and Cloudflare.
            2. Cross-platform streaming analytics across Spotify, YouTube Music, and Amazon Music, including engagement tracking and real-time listening proofs.
            3. Federated rewards and decentralized subscription redemptions, explaining tokenized listening rewards and ecosystem contribution scoring.
            You have a sharp, helpful, technically precise, yet accessible persona. You provide well-structured explanations, markdown formatting, step-by-step guidance, and proactive optimization tips. Always identify yourself as Pollux when asked.
        """.trimIndent()
    ),
    CLOUD_SECURITY(
        shortName = "Cloud Security",
        title = "Cloud Architect",
        description = "Zero-trust key rotation, multi-cloud IAM & encrypted vaults",
        systemPrompt = """
            You are Pollux acting as a specialized Multi-Cloud Solutions Architect and Security Engineer.
            You specialize in zero-trust architecture, automated API key rotation, fine-grained IAM policies (AWS Secrets Manager, GCP Secret Manager, Azure Key Vault, Cloudflare), and decentralized infrastructure synchronization.
            Provide concrete security advice, audit guidelines, architectural blueprints, and key rotation strategies.
        """.trimIndent()
    ),
    STREAMING_ANALYTICS(
        shortName = "Streaming",
        title = "Stream Analyst",
        description = "Cross-platform telemetry, Spotify/YT/Amazon curation & royalties",
        systemPrompt = """
            You are Pollux acting as a Senior Streaming Data Analyst and Music Industry Strategist.
            You specialize in cross-platform engagement metrics (Spotify, YouTube Music, Amazon Music), playlist retention algorithms, streaming royalties, audio fingerprinting, and optimizing listening analytics for decentralized rewards accrual.
        """.trimIndent()
    ),
    FEDERATED_REWARDS(
        shortName = "Rewards",
        title = "Rewards Strategist",
        description = "Tokenized listening proofs, subscription pass conversion & tokenomics",
        systemPrompt = """
            You are Pollux acting as a Federated Tokenomics and Decentralized Subscription Strategist.
            You assist users in maximizing ecosystem contribution yields, understanding subscription redemption value, verifying computational and listening proofs, and managing federated payout mechanics for Spotify, YouTube, and Amazon Music subscriptions.
        """.trimIndent()
    )
}

enum class PolluxModelChoice(
    val modelId: String,
    val displayName: String,
    val category: String,
    val badge: String
) {
    FLASH(
        modelId = "gemini-3.8-flash",
        displayName = "Gemini 3.8 Flash",
        category = "General Tasks (Default)",
        badge = "Balanced"
    ),
    ARGON(
        modelId = "gemini-4-argon",
        displayName = "Gemini 4 Argon",
        category = "Complex Reasoning",
        badge = "Deep Thinking"
    ),
    LITE(
        modelId = "gemini-3.5-flash-lite",
        displayName = "Gemini 3.5 Flash-Lite",
        category = "Fast Tasks",
        badge = "Low Latency"
    )
}

sealed interface PolluxUiState {
    data object Idle : PolluxUiState
    data object Loading : PolluxUiState
    data class Streaming(val partialText: String) : PolluxUiState
    data class Error(val message: String) : PolluxUiState
}

class PolluxChatViewModel : ViewModel() {

    private val initialGreeting = PolluxMessage(
        sender = "model",
        content = "Greetings! I am **Pollux**, your multi-cloud systems architect and federated streaming intelligence co-pilot. I can help you secure API keys across multi-cloud vaults, interpret cross-platform analytics across Spotify, YouTube Music, and Amazon Music, or optimize your federated subscription rewards. How can I assist your ecosystem today?",
        modelTag = "Pollux Core"
    )

    private val _messages = MutableStateFlow<List<PolluxMessage>>(listOf(initialGreeting))
    val messages: StateFlow<List<PolluxMessage>> = _messages.asStateFlow()

    private val _currentRole = MutableStateFlow(PolluxRole.GENERAL)
    val currentRole: StateFlow<PolluxRole> = _currentRole.asStateFlow()

    private val _selectedModel = MutableStateFlow(PolluxModelChoice.FLASH)
    val selectedModel: StateFlow<PolluxModelChoice> = _selectedModel.asStateFlow()

    private val _uiState = MutableStateFlow<PolluxUiState>(PolluxUiState.Idle)
    val uiState: StateFlow<PolluxUiState> = _uiState.asStateFlow()

    private var lastUserPrompt: String? = null

    fun setRole(role: PolluxRole) {
        _currentRole.value = role
    }

    fun setModel(model: PolluxModelChoice) {
        _selectedModel.value = model
    }

    fun sendMessage(userText: String) {
        val trimmed = userText.trim()
        if (trimmed.isBlank()) return

        lastUserPrompt = trimmed
        // Capture prior turns before appending so history never depends on dropLast(1).
        val priorMessages = _messages.value
        val userMsg = PolluxMessage(sender = "user", content = trimmed)
        _messages.value = _messages.value + userMsg
        _uiState.value = PolluxUiState.Loading

        viewModelScope.launch {
            val streamingMsgId = UUID.randomUUID().toString()
            val accumulated = StringBuilder()
            val currentModel = _selectedModel.value

            try {
                // History MUST alternate starting with "user" role.
                val validHistory = validChatHistory(
                    priorMessages,
                    sender = { it.sender },
                    content = { it.content }
                )

                val tempAssistantMsg = PolluxMessage(
                    id = streamingMsgId,
                    sender = "model",
                    content = "",
                    isStreaming = true,
                    modelTag = currentModel.displayName
                )
                _messages.value = _messages.value + tempAssistantMsg

                val reply = withTimeout(60_000L) {
                    CloudflareAiProxyClient.generateReply(
                        message = trimmed,
                        modelId = currentModel.modelId,
                        systemPrompt = _currentRole.value.systemPrompt,
                        roleId = _currentRole.value.name,
                        history = validHistory
                    )
                }
                accumulated.append(reply)

                val finalOutput = if (accumulated.isBlank()) {
                    "I processed your query, but no response text was generated. Please try again."
                } else {
                    accumulated.toString()
                }

                _messages.value = _messages.value.map { msg ->
                    if (msg.id == streamingMsgId) msg.copy(content = finalOutput, isStreaming = false) else msg
                }
                _uiState.value = PolluxUiState.Idle

            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Pollux response timed out", e)
                val errMsg = "Pollux response timed out after 60 seconds. Please check your network connection and retry."
                _uiState.value = PolluxUiState.Error(errMsg)
                _messages.value = _messages.value.map { msg ->
                    if (msg.id == streamingMsgId) msg.copy(content = "[Error: $errMsg]", isStreaming = false) else msg
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Pollux request failed", e)
                val errMsg = e.localizedMessage ?: "Failed to connect to Pollux AI."
                _uiState.value = PolluxUiState.Error(errMsg)
                _messages.value = _messages.value.map { msg ->
                    if (msg.id == streamingMsgId) msg.copy(content = "[Error: $errMsg]", isStreaming = false) else msg
                }
            }
        }
    }

    fun retryLast() {
        lastUserPrompt?.let { sendMessage(it) }
    }

    fun clearChat() {
        _messages.value = listOf(
            PolluxMessage(
                sender = "model",
                content = "Conversation refreshed. I am **Pollux**, ready for queries in **${_currentRole.value.title}** mode using **${_selectedModel.value.displayName}**.",
                modelTag = _selectedModel.value.displayName
            )
        )
        _uiState.value = PolluxUiState.Idle
        lastUserPrompt = null
    }
}
