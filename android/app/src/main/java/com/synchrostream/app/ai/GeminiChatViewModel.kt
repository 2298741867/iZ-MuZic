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

private const val TAG = "GeminiChatVM"

data class ChatMessage(
    val id: String = java.util.UUID.randomUUID().toString(),
    val sender: String, // "user" or "model"
    val content: String,
    val timestamp: Long = System.currentTimeMillis(),
    val isStreaming: Boolean = false
)

enum class ChatRole(val title: String, val systemPrompt: String) {
    CLOUD_ARCHITECT(
        "Cloud Architect & Security",
        "You are an expert Multi-Cloud Solutions Architect and Security Engineer. You specialize in zero-trust architecture, automated API key rotation, fine-grained IAM policies (AWS, GCP, Azure, Cloudflare), and decentralized infrastructure synchronization."
    ),
    STREAMING_CURATOR(
        "Music & Streaming Curator",
        "You are a music industry analyst and cross-platform streaming expert. You advise users on playlist curation, user engagement algorithms, streaming royalties across Spotify, YouTube Music, and Amazon Music, and optimizing listening analytics."
    ),
    REWARDS_SPECIALIST(
        "Rewards & Subscription Strategist",
        "You are a federated tokenomics and rewards system strategist. You help users maximize their ecosystem contribution rewards, understand subscription redemption value, and balance compute/streaming proofs."
    )
}

enum class ModelChoice(val modelId: String, val label: String, val speed: String) {
    FLASH("gemini-3.8-flash", "Gemini 3.8 Flash (General Tasks)", "Fast & Balanced"),
    ARGON("gemini-4-argon", "Gemini 4 Argon (Complex Reasoning)", "Frontier Deep Reasoning"),
    LITE("gemini-3.5-flash-lite", "Gemini 3.5 Flash-Lite (Fast Queries)", "Ultra Low Latency")
}

sealed interface ChatUiState {
    data object Idle : ChatUiState
    data object Loading : ChatUiState
    data class Streaming(val partial: String) : ChatUiState
    data class Error(val message: String) : ChatUiState
}

class GeminiChatViewModel : ViewModel() {

    private val _messages = MutableStateFlow<List<ChatMessage>>(
        listOf(
            ChatMessage(
                sender = "model",
                content = "Hello! I am your SynchroStream AI Assistant. I can assist with multi-cloud API security, cross-platform streaming analytics, and federated rewards optimization. How can I help you today?"
            )
        )
    )
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _currentRole = MutableStateFlow(ChatRole.CLOUD_ARCHITECT)
    val currentRole: StateFlow<ChatRole> = _currentRole.asStateFlow()

    private val _selectedModel = MutableStateFlow(ModelChoice.FLASH)
    val selectedModel: StateFlow<ModelChoice> = _selectedModel.asStateFlow()

    private val _uiState = MutableStateFlow<ChatUiState>(ChatUiState.Idle)
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    fun setRole(role: ChatRole) {
        _currentRole.value = role
    }

    fun setModel(model: ModelChoice) {
        _selectedModel.value = model
    }

    fun sendMessage(userText: String) {
        if (userText.isBlank()) return

        // Capture prior turns before appending so history never depends on dropLast(1).
        val priorMessages = _messages.value
        val userMsg = ChatMessage(sender = "user", content = userText.trim())
        _messages.value = _messages.value + userMsg
        _uiState.value = ChatUiState.Loading

        viewModelScope.launch {
            val streamingMsgId = java.util.UUID.randomUUID().toString()
            val accumulated = StringBuilder()

            try {
                // Build valid alternating history from prior turns only (current
                // prompt is sent separately, so no turn is silently dropped).
                val historyTurns = validChatHistory(
                    priorMessages,
                    sender = { it.sender },
                    content = { it.content }
                )

                // Temporary placeholder for streaming-compatible UI state
                val tempAssistantMsg = ChatMessage(
                    id = streamingMsgId,
                    sender = "model",
                    content = "",
                    isStreaming = true
                )
                _messages.value = _messages.value + tempAssistantMsg

                val reply = withTimeout(60_000L) {
                    CloudflareAiProxyClient.generateReply(
                        message = userText.trim(),
                        modelId = _selectedModel.value.modelId,
                        systemPrompt = _currentRole.value.systemPrompt,
                        roleId = _currentRole.value.name,
                        history = historyTurns
                    )
                }
                accumulated.append(reply)

                _messages.value = _messages.value.map { msg ->
                    if (msg.id == streamingMsgId) msg.copy(content = accumulated.toString(), isStreaming = false) else msg
                }
                _uiState.value = ChatUiState.Idle

            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Chat response timed out", e)
                val errMsg = "The model response timed out after 60s. Please check network connection."
                _uiState.value = ChatUiState.Error(errMsg)
                _messages.value = _messages.value.map { msg ->
                    if (msg.id == streamingMsgId) msg.copy(content = "[Error: $errMsg]", isStreaming = false) else msg
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Chat request failed", e)
                val errMsg = e.localizedMessage ?: "Failed to generate response."
                _uiState.value = ChatUiState.Error(errMsg)
                _messages.value = _messages.value.map { msg ->
                    if (msg.id == streamingMsgId) msg.copy(content = "[Error: $errMsg]", isStreaming = false) else msg
                }
            }
        }
    }

    fun clearChat() {
        _messages.value = listOf(
            ChatMessage(
                sender = "model",
                content = "Chat history cleared. How can I assist you in ${_currentRole.value.title} mode?"
            )
        )
        _uiState.value = ChatUiState.Idle
    }
}
