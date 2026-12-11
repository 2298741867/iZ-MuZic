package com.izmuzic.app.ai

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.util.Log
import androidx.core.content.ContextCompat
import com.izmuzic.app.music.MusicProvider
import com.izmuzic.app.ui.ProtocolTab
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AudioTranscriptionConfig
import com.google.firebase.ai.type.FunctionCallPart
import com.google.firebase.ai.type.FunctionDeclaration
import com.google.firebase.ai.type.FunctionResponsePart
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.InlineData
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.LiveServerContent
import com.google.firebase.ai.type.LiveServerGoAway
import com.google.firebase.ai.type.LiveServerToolCall
import com.google.firebase.ai.type.LiveSession
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.liveGenerationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.sqrt

private const val TAG = "PolluxLiveSession"
private const val LIVE_MODEL_ID = "gemini-3.1-flash-live-preview"
private const val LIVE_CONNECT_TIMEOUT_MS = 20_000L
private const val INPUT_SAMPLE_RATE = 16_000
private const val OUTPUT_SAMPLE_RATE = 24_000

enum class PolluxLiveStatus {
    IDLE,
    CONNECTING,
    LIVE_ACTIVE,
    ERROR
}

data class PolluxLiveUiState(
    val status: PolluxLiveStatus = PolluxLiveStatus.IDLE,
    val userTranscript: String = "",
    val modelTranscript: String = "",
    val micLevel: Float = 0f,
    val isModelSpeaking: Boolean = false,
    val hasMicHardware: Boolean = true,
    val activeModelLabel: String = LIVE_MODEL_ID,
    val lastActionNotice: String? = null,
    val errorMessage: String? = null
) {
    val isLiveOrConnecting: Boolean
        get() = status == PolluxLiveStatus.LIVE_ACTIVE || status == PolluxLiveStatus.CONNECTING
}

interface PolluxLiveActionDelegate {
    fun getStatusSummary(): String
    fun navigateTo(tab: ProtocolTab)
    fun triggerFindSongs(query: String)
    fun switchMusicProvider(provider: MusicProvider)
}

/**
 * Real-time bidirectional voice conversation manager powered by Firebase AI Logic Live API
 * (`gemini-3.1-flash-live-preview`). Uses explicit `AudioRecord` (16kHz PCM) and `AudioTrack`
 * (`USAGE_MEDIA` at 24kHz PCM) so Pollux is clearly audible over device speakers and emulators
 * and resiliently supports live text injection if hardware mic capture is unavailable.
 */
@OptIn(PublicPreviewAPI::class)
class PolluxLiveSessionManager(
    private val context: Context,
    private val scope: CoroutineScope,
    private val actionDelegate: PolluxLiveActionDelegate
) {
    private val _state = MutableStateFlow(PolluxLiveUiState())
    val state: StateFlow<PolluxLiveUiState> = _state.asStateFlow()

    private var activeSession: LiveSession? = null
    private var sessionJob: Job? = null
    private var audioTrack: AudioTrack? = null
    private var audioRecord: AudioRecord? = null
    private var echoCanceler: AcousticEchoCanceler? = null
    private var noiseSuppressor: NoiseSuppressor? = null

    private val liveTools = listOf(
        Tool.functionDeclarations(
            listOf(
                FunctionDeclaration(
                    name = "navigate_to_screen",
                    description = "Navigate the Covenant WARP app to a specific screen tab.",
                    parameters = mapOf(
                        "screen" to Schema.enumeration(
                            values = listOf("TELEMETRY", "COVENANTS", "MUSIC", "CATALOG", "LEDGER"),
                            description = "Target screen name"
                        )
                    )
                ),
                FunctionDeclaration(
                    name = "find_songs",
                    description = "Search and discover real songs matching a mood, genre, or current listening location.",
                    parameters = mapOf(
                        "query" to Schema.string("Mood, genre, or song style to search for")
                    )
                ),
                FunctionDeclaration(
                    name = "switch_music_provider",
                    description = "Select the user's preferred streaming app: Spotify, YouTube Music, or Amazon Music.",
                    parameters = mapOf(
                        "provider" to Schema.enumeration(
                            values = listOf("SPOTIFY", "YOUTUBE_MUSIC", "AMAZON_MUSIC"),
                            description = "Target music streaming provider"
                        )
                    )
                ),
                FunctionDeclaration(
                    name = "get_node_and_location_status",
                    description = "Get current node relay status, points balance, active music provider, and GPS listening location.",
                    parameters = emptyMap()
                )
            )
        )
    )

    private fun buildLiveModel(includeTools: Boolean) =
        Firebase.ai(backend = GenerativeBackend.googleAI()).liveModel(
            modelName = LIVE_MODEL_ID,
            generationConfig = liveGenerationConfig {
                responseModality = ResponseModality.AUDIO
                speechConfig = SpeechConfig(voice = Voice("Puck"))
                inputAudioTranscription = AudioTranscriptionConfig()
                outputAudioTranscription = AudioTranscriptionConfig()
            },
            tools = if (includeTools) liveTools else emptyList(),
            systemInstruction = content {
                text(
                    """
                    You are Pollux Live, a real-time conversational AI voice co-pilot inside Covenant WARP.
                    You operate across all 5 app screens: Telemetry (WARP+ relay), Covenants (Federated AI earnings), Music (listening location map, Spotify/YouTube Music/Amazon Music login, and AI song finder), Catalog (reward perks), and Ledger (proofs).
                    Keep spoken answers natural, warm, and concise (1-2 sentences). Use your tools whenever the user asks to open a screen, check their location/status, switch between Spotify/YouTube Music/Amazon Music, or find songs.
                    """.trimIndent()
                )
            }
        )

    fun toggleLiveVoice() {
        if (_state.value.isLiveOrConnecting) {
            stopLiveVoice()
        } else {
            startLiveVoice()
        }
    }

    fun startLiveVoice() {
        if (_state.value.isLiveOrConnecting) return

        _state.value = PolluxLiveUiState(
            status = PolluxLiveStatus.CONNECTING,
            lastActionNotice = "Connecting to Pollux Live ($LIVE_MODEL_ID)…"
        )

        sessionJob = scope.launch(Dispatchers.IO) {
            try {
                val session = connectWithToolFallback()
                activeSession = session

                val hasMic = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED

                val playerTrack = createMediaAudioTrack()
                audioTrack = playerTrack
                playerTrack?.play()

                val recorder = if (hasMic) createMicAudioRecord() else null
                audioRecord = recorder
                val micReady = recorder != null

                _state.update {
                    it.copy(
                        status = PolluxLiveStatus.LIVE_ACTIVE,
                        hasMicHardware = micReady,
                        activeModelLabel = LIVE_MODEL_ID,
                        lastActionNotice = if (micReady) {
                            "Pollux Live active · Speak anytime"
                        } else {
                            "Pollux Live active (Speaker on · Type below if mic is muted)"
                        },
                        errorMessage = null
                    )
                }

                // Trigger an immediate spoken greeting so the user hears Pollux right away
                runCatching {
                    session.send(
                        content { text("Say a quick 1-sentence hello confirming Pollux Live voice is ready.") },
                        turnComplete = true
                    )
                }

                coroutineScope {
                    val receiveJob = launch {
                        collectServerResponses(session, playerTrack)
                    }
                    val micJob = if (recorder != null) {
                        launch {
                            streamMicAudio(session, recorder)
                        }
                    } else {
                        null
                    }

                    receiveJob.join()
                    micJob?.cancel()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini Live API voice session failed", e)
                val msg = e.localizedMessage ?: "Unable to start Pollux Live voice session."
                releaseAudioHardware()
                _state.update {
                    it.copy(
                        status = PolluxLiveStatus.ERROR,
                        micLevel = 0f,
                        isModelSpeaking = false,
                        errorMessage = msg,
                        lastActionNotice = null
                    )
                }
            }
        }
    }

    fun sendTextToLive(text: String) {
        val clean = text.trim()
        val session = activeSession ?: return
        if (clean.isEmpty()) return

        _state.update {
            it.copy(
                userTranscript = clean,
                lastActionNotice = "Sent to Pollux Live…"
            )
        }
        scope.launch(Dispatchers.IO) {
            try {
                session.send(content { text(clean) }, turnComplete = true)
            } catch (e: Exception) {
                Log.e(TAG, "Failed sending text to LiveSession", e)
                _state.update {
                    it.copy(errorMessage = e.localizedMessage ?: "Failed to send prompt to Pollux Live")
                }
            }
        }
    }

    fun stopLiveVoice() {
        val currentSession = activeSession
        activeSession = null
        sessionJob?.cancel()
        sessionJob = null
        releaseAudioHardware()
        scope.launch(Dispatchers.IO) {
            try {
                currentSession?.close()
            } catch (e: Exception) {
                Log.w(TAG, "Error closing LiveSession", e)
            }
        }
        _state.update {
            it.copy(
                status = PolluxLiveStatus.IDLE,
                micLevel = 0f,
                isModelSpeaking = false,
                lastActionNotice = "Live voice standby"
            )
        }
    }

    private suspend fun connectWithToolFallback(): LiveSession {
        return try {
            withTimeout(LIVE_CONNECT_TIMEOUT_MS) {
                buildLiveModel(includeTools = true).connect()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Live connect with tools failed, retrying voice-only Live session", e)
            withTimeout(LIVE_CONNECT_TIMEOUT_MS) {
                buildLiveModel(includeTools = false).connect()
            }
        }
    }

    private suspend fun collectServerResponses(session: LiveSession, track: AudioTrack?) {
        var resetModelTranscriptNext = true
        var resetUserTranscriptNext = true

        try {
            session.receive().collect { message ->
                when (message) {
                    is LiveServerContent -> {
                        if (message.interrupted) {
                            runCatching {
                                track?.pause()
                                track?.flush()
                                track?.play()
                            }
                            resetModelTranscriptNext = true
                            _state.update { it.copy(isModelSpeaking = false) }
                        }

                        val parts = message.content?.parts.orEmpty()
                        var wroteAudio = false

                        for (part in parts) {
                            if (part is InlineDataPart &&
                                part.mimeType.startsWith("audio/", ignoreCase = true) &&
                                part.inlineData.isNotEmpty()
                            ) {
                                wroteAudio = true
                                writePcmToTrack(track, part.inlineData)
                            }
                        }

                        val inTx = message.inputTranscription?.text
                        val outTx = message.outputTranscription?.text

                        _state.update { current ->
                            val nextUser = if (!inTx.isNullOrEmpty()) {
                                if (resetUserTranscriptNext) {
                                    resetUserTranscriptNext = false
                                    inTx.trimStart()
                                } else if (inTx.startsWith(current.userTranscript)) {
                                    inTx
                                } else {
                                    current.userTranscript + inTx
                                }
                            } else {
                                current.userTranscript
                            }

                            val nextModel = if (!outTx.isNullOrEmpty()) {
                                resetUserTranscriptNext = true
                                if (resetModelTranscriptNext) {
                                    resetModelTranscriptNext = false
                                    outTx.trimStart()
                                } else if (outTx.startsWith(current.modelTranscript)) {
                                    outTx
                                } else {
                                    current.modelTranscript + outTx
                                }
                            } else {
                                current.modelTranscript
                            }

                            if (message.turnComplete) {
                                resetModelTranscriptNext = true
                            }

                            current.copy(
                                userTranscript = nextUser,
                                modelTranscript = nextModel,
                                isModelSpeaking = when {
                                    message.turnComplete -> false
                                    wroteAudio -> true
                                    else -> current.isModelSpeaking
                                }
                            )
                        }
                    }

                    is LiveServerToolCall -> {
                        val responses = message.functionCalls.map { call ->
                            handleFunctionCall(call)
                        }
                        if (responses.isNotEmpty()) {
                            runCatching {
                                session.sendFunctionResponse(responses)
                            }.onFailure { err ->
                                Log.w(TAG, "Failed to send function response", err)
                            }
                        }
                    }

                    is LiveServerGoAway -> {
                        _state.update {
                            it.copy(
                                status = PolluxLiveStatus.IDLE,
                                isModelSpeaking = false,
                                micLevel = 0f,
                                lastActionNotice = "Live session closed cleanly."
                            )
                        }
                    }

                    else -> Unit
                }
            }
        } finally {
            if (activeSession === session) {
                activeSession = null
                releaseAudioHardware()
                _state.update { current ->
                    if (current.status == PolluxLiveStatus.LIVE_ACTIVE) {
                        current.copy(
                            status = PolluxLiveStatus.IDLE,
                            isModelSpeaking = false,
                            micLevel = 0f,
                            lastActionNotice = current.lastActionNotice ?: "Live session ended"
                        )
                    } else {
                        current
                    }
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun streamMicAudio(session: LiveSession, recorder: AudioRecord) {
        val chunkBytes = 1280 // ~40ms at 16kHz 16-bit mono
        val buffer = ByteArray(chunkBytes)
        try {
            recorder.startRecording()
            while (scope.isActive && activeSession === session) {
                val read = recorder.read(buffer, 0, buffer.size)
                if (read > 0) {
                    val chunk = if (read == buffer.size) buffer.copyOf() else buffer.copyOf(read)
                    val rms = computePcm16Rms(chunk, read)
                    _state.update { it.copy(micLevel = rms) }
                    session.sendAudioRealtime(
                        InlineData(data = chunk, mimeType = "audio/pcm;rate=$INPUT_SAMPLE_RATE")
                    )
                } else if (read < 0) {
                    Log.w(TAG, "AudioRecord.read returned error $read")
                    break
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Mic streaming stopped", e)
            _state.update {
                it.copy(
                    hasMicHardware = false,
                    micLevel = 0f,
                    lastActionNotice = "Mic capture paused · Type below to talk to Pollux Live"
                )
            }
        } finally {
            runCatching { recorder.stop() }
        }
    }

    private fun writePcmToTrack(track: AudioTrack?, pcm: ByteArray) {
        if (track == null || pcm.isEmpty()) return
        try {
            if (track.playState != AudioTrack.PLAYSTATE_PLAYING) {
                track.play()
            }
            var offset = 0
            while (offset < pcm.size) {
                val written = track.write(pcm, offset, pcm.size - offset, AudioTrack.WRITE_BLOCKING)
                if (written <= 0) break
                offset += written
            }
        } catch (e: Exception) {
            Log.w(TAG, "AudioTrack write failed", e)
        }
    }

    private fun createMediaAudioTrack(): AudioTrack? {
        return try {
            val minBuf = AudioTrack.getMinBufferSize(
                OUTPUT_SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(4096)

            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(OUTPUT_SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minBuf * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        } catch (e: Exception) {
            Log.e(TAG, "Failed creating AudioTrack", e)
            null
        }
    }

    @SuppressLint("MissingPermission")
    private fun createMicAudioRecord(): AudioRecord? {
        val minBuf = AudioRecord.getMinBufferSize(
            INPUT_SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuf <= 0) return null
        val bufferSize = (minBuf * 2).coerceAtLeast(4096)

        val sources = listOf(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            MediaRecorder.AudioSource.MIC,
            MediaRecorder.AudioSource.DEFAULT
        )
        for (source in sources) {
            try {
                val rec = AudioRecord(
                    source,
                    INPUT_SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferSize
                )
                if (rec.state == AudioRecord.STATE_INITIALIZED) {
                    attachAudioEffects(rec.audioSessionId)
                    return rec
                } else {
                    rec.release()
                }
            } catch (e: Exception) {
                Log.w(TAG, "AudioRecord init failed for source=$source", e)
            }
        }
        return null
    }

    private fun attachAudioEffects(sessionId: Int) {
        if (AcousticEchoCanceler.isAvailable()) {
            echoCanceler = runCatching {
                AcousticEchoCanceler.create(sessionId)?.apply { enabled = true }
            }.getOrNull()
        }
        if (NoiseSuppressor.isAvailable()) {
            noiseSuppressor = runCatching {
                NoiseSuppressor.create(sessionId)?.apply { enabled = true }
            }.getOrNull()
        }
    }

    private fun releaseAudioHardware() {
        runCatching { echoCanceler?.release() }
        echoCanceler = null
        runCatching { noiseSuppressor?.release() }
        noiseSuppressor = null

        val rec = audioRecord
        audioRecord = null
        if (rec != null) {
            runCatching { rec.stop() }
            runCatching { rec.release() }
        }

        val track = audioTrack
        audioTrack = null
        if (track != null) {
            runCatching { track.pause() }
            runCatching { track.flush() }
            runCatching { track.release() }
        }
    }

    private fun computePcm16Rms(bytes: ByteArray, length: Int): Float {
        if (length < 2) return 0f
        var sumSq = 0.0
        var samples = 0
        var i = 0
        while (i + 1 < length) {
            val lo = bytes[i].toInt() and 0xFF
            val hi = bytes[i + 1].toInt()
            val sample = ((hi shl 8) or lo).toShort().toDouble()
            sumSq += sample * sample
            samples++
            i += 2
        }
        if (samples == 0) return 0f
        val rms = sqrt(sumSq / samples) / 32768.0
        return (rms * 5.0).toFloat().coerceIn(0f, 1f)
    }

    private fun handleFunctionCall(call: FunctionCallPart): FunctionResponsePart {
        return when (call.name) {
            "navigate_to_screen" -> {
                val raw = call.args["screen"]?.jsonPrimitive?.contentOrNull?.uppercase()
                val tab = runCatching { ProtocolTab.valueOf(raw ?: "MUSIC") }.getOrDefault(ProtocolTab.MUSIC)
                actionDelegate.navigateTo(tab)
                _state.update { it.copy(lastActionNotice = "Live opened ${tab.name}") }
                FunctionResponsePart(
                    name = call.name,
                    response = JsonObject(mapOf("navigatedTo" to JsonPrimitive(tab.name))),
                    id = call.id
                )
            }

            "find_songs" -> {
                val query = call.args["query"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank {
                    "energetic electronic"
                }
                actionDelegate.navigateTo(ProtocolTab.MUSIC)
                actionDelegate.triggerFindSongs(query)
                _state.update { it.copy(lastActionNotice = "Finding songs: $query") }
                FunctionResponsePart(
                    name = call.name,
                    response = JsonObject(mapOf("searchingSongsFor" to JsonPrimitive(query))),
                    id = call.id
                )
            }

            "switch_music_provider" -> {
                val raw = call.args["provider"]?.jsonPrimitive?.contentOrNull?.uppercase()
                val provider = runCatching { MusicProvider.valueOf(raw ?: "SPOTIFY") }
                    .getOrDefault(MusicProvider.SPOTIFY)
                actionDelegate.switchMusicProvider(provider)
                actionDelegate.navigateTo(ProtocolTab.MUSIC)
                _state.update { it.copy(lastActionNotice = "Switched music app to ${provider.displayName}") }
                FunctionResponsePart(
                    name = call.name,
                    response = JsonObject(mapOf("activeProvider" to JsonPrimitive(provider.displayName))),
                    id = call.id
                )
            }

            "get_node_and_location_status" -> {
                val summary = actionDelegate.getStatusSummary()
                FunctionResponsePart(
                    name = call.name,
                    response = JsonObject(mapOf("status" to JsonPrimitive(summary))),
                    id = call.id
                )
            }

            else -> FunctionResponsePart(
                name = call.name,
                response = JsonObject(mapOf("error" to JsonPrimitive("Unsupported function: ${call.name}"))),
                id = call.id
            )
        }
    }
}
