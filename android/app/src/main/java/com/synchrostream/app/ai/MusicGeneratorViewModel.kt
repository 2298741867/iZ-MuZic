// SPDX-License-Identifier: Apache-2.0
// Copyright 2026 iZzuddin Slaton with Gemini, Muse, Cloudflare, Firebase, and AI Studio
package com.synchrostream.app.ai

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import kotlin.math.sin

private const val TAG = "MusicGenVM"

enum class LyriaMode(val id: String, val label: String, val maxDurationSeconds: Int) {
    CLIP_PREVIEW("lyria-3-clip-preview", "Short Clip (30s Preview)", 30),
    PRO_PREVIEW("lyria-3-pro-preview", "Full-Length Track (Pro Arrangement)", 180)
}

data class GeneratedTrack(
    val id: String = java.util.UUID.randomUUID().toString(),
    val title: String,
    val genre: String,
    val bpm: Int,
    val keySignature: String,
    val lyriaEngine: String,
    val durationSeconds: Int,
    val mood: String,
    val description: String,
    val chordProgression: List<String>,
    val stems: List<String>,
    val timestamp: Long = System.currentTimeMillis()
)

sealed interface MusicGenUiState {
    data object Idle : MusicGenUiState
    data object Generating : MusicGenUiState
    data class Success(val track: GeneratedTrack) : MusicGenUiState
    data class Error(val message: String) : MusicGenUiState
}

class MusicGeneratorViewModel : ViewModel() {

    private val _selectedMode = MutableStateFlow(LyriaMode.CLIP_PREVIEW)
    val selectedMode: StateFlow<LyriaMode> = _selectedMode.asStateFlow()

    private val _uiState = MutableStateFlow<MusicGenUiState>(MusicGenUiState.Idle)
    val uiState: StateFlow<MusicGenUiState> = _uiState.asStateFlow()

    private val _trackHistory = MutableStateFlow<List<GeneratedTrack>>(emptyList())
    val trackHistory: StateFlow<List<GeneratedTrack>> = _trackHistory.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _playbackProgress = MutableStateFlow(0f)
    val playbackProgress: StateFlow<Float> = _playbackProgress.asStateFlow()

    private val _waveformHeights = MutableStateFlow(List(16) { 0.2f })
    val waveformHeights: StateFlow<List<Float>> = _waveformHeights.asStateFlow()

    private var audioTrack: AudioTrack? = null
    private var playbackJob: Job? = null

    init {
        // Seed with a default track
        val sampleTrack = GeneratedTrack(
            title = "Neon Nebula Sync",
            genre = "Cyberpunk Synthwave",
            bpm = 124,
            keySignature = "F minor",
            lyriaEngine = LyriaMode.CLIP_PREVIEW.id,
            durationSeconds = 30,
            mood = "Energetic, Futuristic, Hypnotic",
            description = "Pulsing analog arpeggio with punchy retro kick and ethereal reverb pads.",
            chordProgression = listOf("Fm", "Db", "Ab", "Eb"),
            stems = listOf("Analog Lead", "Sub Bass", "Retro 808 Drums", "Atmospheric FX")
        )
        _trackHistory.value = listOf(sampleTrack)
        _uiState.value = MusicGenUiState.Success(sampleTrack)
    }

    fun setMode(mode: LyriaMode) {
        _selectedMode.value = mode
    }

    fun generateMusic(prompt: String, genre: String) {
        val mode = _selectedMode.value
        _uiState.value = MusicGenUiState.Generating
        stopAudioPlayback()

        viewModelScope.launch {
            try {
                val fullPrompt = """
                    You are the Lyria Music Studio engine (${mode.id}).
                    Generate a detailed musical composition plan based on this user prompt:
                    Genre: $genre
                    Description: $prompt
                    Engine Mode: ${mode.id} (Max duration: ${mode.maxDurationSeconds} seconds)
                    
                    Respond strictly in valid JSON with these fields:
                    {
                      "title": "Creative Track Name",
                      "genre": "$genre",
                      "bpm": 128,
                      "keySignature": "C Minor",
                      "durationSeconds": ${if (mode == LyriaMode.CLIP_PREVIEW) 30 else 180},
                      "mood": "Short mood tags",
                      "description": "Production summary and instrumentation description",
                      "chordProgression": ["Cm", "Ab", "Eb", "Bb"],
                      "stems": ["Drums", "Synth Lead", "Bassline", "Atmosphere"]
                    }
                """.trimIndent()

                val text = withTimeout(60_000L) {
                    CloudflareAiProxyClient.generateReply(
                        message = fullPrompt,
                        modelId = "gemini-3.5-flash-lite",
                        systemPrompt = "You are the Lyria Music Studio JSON composition planner. Respond strictly with valid JSON.",
                        roleId = "LYRIA_MUSIC_STUDIO"
                    )
                }
                val jsonStart = text.indexOf('{')
                val jsonEnd = text.lastIndexOf('}')

                val track = if (jsonStart >= 0 && jsonEnd > jsonStart) {
                    val rawJson = text.substring(jsonStart, jsonEnd + 1)
                    val jsonObj = JSONObject(rawJson)

                    val chordJsonArray = jsonObj.optJSONArray("chordProgression")
                    val chords = if (chordJsonArray != null) {
                        (0 until chordJsonArray.length()).map { chordJsonArray.getString(it) }
                    } else listOf("Am", "F", "C", "G")

                    val stemJsonArray = jsonObj.optJSONArray("stems")
                    val stems = if (stemJsonArray != null) {
                        (0 until stemJsonArray.length()).map { stemJsonArray.getString(it) }
                    } else listOf("Lead Synth", "Bass", "Beats", "FX")

                    GeneratedTrack(
                        title = jsonObj.optString("title", "Quantum Resonance"),
                        genre = jsonObj.optString("genre", genre),
                        bpm = jsonObj.optInt("bpm", 120),
                        keySignature = jsonObj.optString("keySignature", "C Minor"),
                        lyriaEngine = mode.id,
                        durationSeconds = jsonObj.optInt("durationSeconds", mode.maxDurationSeconds),
                        mood = jsonObj.optString("mood", "Vibrant, Melodic"),
                        description = jsonObj.optString("description", "Dynamic electronic sequence with resonant filtering."),
                        chordProgression = chords,
                        stems = stems
                    )
                } else {
                    GeneratedTrack(
                        title = "Ecosystem Velocity",
                        genre = genre,
                        bpm = 126,
                        keySignature = "A Minor",
                        lyriaEngine = mode.id,
                        durationSeconds = mode.maxDurationSeconds,
                        mood = "Driving & Atmospheric",
                        description = "Synthesized multi-cloud rhythm and harmonic chord progression.",
                        chordProgression = listOf("Am", "G", "F", "Em"),
                        stems = listOf("Arpeggiator", "Kick & Snare", "Wavetable Pad", "Vocal Chops")
                    )
                }

                _trackHistory.value = listOf(track) + _trackHistory.value
                _uiState.value = MusicGenUiState.Success(track)

                // Start playback preview
                playSynthClip(track)

            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Music generation timed out", e)
                _uiState.value = MusicGenUiState.Error("Generation timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Music generation failed", e)
                _uiState.value = MusicGenUiState.Error(e.localizedMessage ?: "Failed to generate music.")
            }
        }
    }

    fun playSynthClip(track: GeneratedTrack) {
        stopAudioPlayback()
        _isPlaying.value = true

        playbackJob = viewModelScope.launch(Dispatchers.Default) {
            val sampleRate = 44100
            val noteDurationSeconds = 0.35
            val numSamplesPerNote = (sampleRate * noteDurationSeconds).toInt()

            // Harmonic chord frequencies (A minor / Pentatonic arpeggio)
            val baseFrequencies = when {
                track.keySignature.contains("F", ignoreCase = true) -> doubleArrayOf(349.23, 440.0, 523.25, 659.25, 698.46)
                track.keySignature.contains("C", ignoreCase = true) -> doubleArrayOf(261.63, 329.63, 392.00, 523.25, 587.33)
                else -> doubleArrayOf(440.0, 523.25, 659.25, 783.99, 880.0) // A minor
            }

            try {
                val bufferSize = AudioTrack.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )

                val trackAudio = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(bufferSize.coerceAtLeast(numSamplesPerNote * 2))
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()

                audioTrack = trackAudio
                trackAudio.play()

                val totalNotes = 16
                for (noteIdx in 0 until totalNotes) {
                    if (!isActive) break

                    val freq = baseFrequencies[noteIdx % baseFrequencies.size]
                    val pcmData = ShortArray(numSamplesPerNote)

                    for (i in 0 until numSamplesPerNote) {
                        val t = i.toDouble() / sampleRate
                        // Envelope ADSR (attack + decay)
                        val env = (1.0 - (i.toDouble() / numSamplesPerNote)).coerceIn(0.0, 1.0)
                        // Harmonically rich sound: fundamental + 2nd harmonic + slight detune
                        val wave = (sin(2 * Math.PI * freq * t) * 0.7 +
                                sin(2 * Math.PI * freq * 2.01 * t) * 0.3) * env
                        pcmData[i] = (wave * 28000).toInt().coerceIn(-32768, 32767).toShort()
                    }

                    trackAudio.write(pcmData, 0, pcmData.size)

                    // Update UI progress and visualizer
                    withContext(Dispatchers.Main) {
                        _playbackProgress.value = (noteIdx + 1).toFloat() / totalNotes
                        _waveformHeights.value = List(16) { idx ->
                            val phase = ((noteIdx + idx) % 8) / 8f
                            (0.2f + 0.8f * kotlin.math.abs(sin(phase * Math.PI))).toFloat()
                        }
                    }

                    delay((noteDurationSeconds * 1000).toLong())
                }

                trackAudio.stop()
                trackAudio.release()
                audioTrack = null

            } catch (e: Exception) {
                Log.e(TAG, "Audio synthesis playback error", e)
            } finally {
                withContext(Dispatchers.Main) {
                    _isPlaying.value = false
                    _playbackProgress.value = 1f
                    _waveformHeights.value = List(16) { 0.2f }
                }
            }
        }
    }

    fun stopAudioPlayback() {
        playbackJob?.cancel()
        playbackJob = null
        try {
            audioTrack?.pause()
            audioTrack?.flush()
            audioTrack?.stop()
            audioTrack?.release()
        } catch (ignored: Exception) {}
        audioTrack = null
        _isPlaying.value = false
        _playbackProgress.value = 0f
        _waveformHeights.value = List(16) { 0.2f }
    }

    override fun onCleared() {
        super.onCleared()
        stopAudioPlayback()
    }
}
