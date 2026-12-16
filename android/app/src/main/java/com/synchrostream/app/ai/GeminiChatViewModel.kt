package com.synchrostream.app.ai

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.content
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

        val userMsg = ChatMessage(sender = "user", content = userText.trim())
        _messages.value = _messages.value + userMsg
        _uiState.value = ChatUiState.Loading

        viewModelScope.launch {
            val streamingMsgId = java.util.UUID.randomUUID().toString()
            val accumulated = StringBuilder()

            try {
                val generativeModel = Firebase.ai.generativeModel(
                    modelName = _selectedModel.value.modelId,
                    systemInstruction = content { text(_currentRole.value.systemPrompt) }
                )

                // Build conversation history
                val historyContents = _messages.value.dropLast(1).takeLast(10).map { msg ->
                    content(role = if (msg.sender == "user") "user" else "model") {
                        text(msg.content)
                    }
                }

                val chatSession = generativeModel.startChat(history = historyContents)

                // Temporary placeholder for streaming message
                val tempAssistantMsg = ChatMessage(
                    id = streamingMsgId,
                    sender = "model",
                    content = "",
                    isStreaming = true
                )
                _messages.value = _messages.value + tempAssistantMsg

                withTimeout(60_000L) {
                    chatSession.sendMessageStream(userText).collect { chunk ->
                        val text = chunk.text.orEmpty()
                        accumulated.append(text)
                        val currentText = accumulated.toString()

                        _messages.value = _messages.value.map { msg ->
                            if (msg.id == streamingMsgId) msg.copy(content = currentText) else msg
                        }
                        _uiState.value = ChatUiState.Streaming(currentText)
                    }
                }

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
