package com.izmuzic.app.music

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private const val TAG = "MusicAudioPlayer"

data class MusicPlaybackState(
    val song: DiscoveredSong? = null,
    val provider: MusicProvider = MusicProvider.SPOTIFY,
    val previewUrl: String? = null,
    val externalTrackUrl: String? = null,
    val artworkUrl: String? = null,
    val sourceLabel: String? = null,
    val isResolving: Boolean = false,
    val isBuffering: Boolean = false,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val errorMessage: String? = null
) {
    val hasTrack: Boolean
        get() = song != null

    val progressFraction: Float
        get() = if (durationMs > 0L) {
            (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
}

/**
 * In-app streaming audio player backed by Android MediaPlayer (`USAGE_MEDIA`, `CONTENT_TYPE_MUSIC`).
 * Streams official track previews immediately when the user plays a song, while preserving a
 * direct link to open the full track in Spotify, YouTube Music, or Amazon Music.
 */
class MusicAudioPlayer(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private val _state = MutableStateFlow(MusicPlaybackState())
    val state: StateFlow<MusicPlaybackState> = _state.asStateFlow()

    private var mediaPlayer: MediaPlayer? = null
    private var progressJob: Job? = null

    fun setResolving(song: DiscoveredSong, provider: MusicProvider) {
        stopInternal(clearTrack = false)
        _state.value = MusicPlaybackState(
            song = song,
            provider = provider,
            isResolving = true,
            isBuffering = true,
            isPlaying = false,
            errorMessage = null
        )
    }

    fun playResolvedTrack(resolved: ResolvedTrackPlayback) {
        stopInternal(clearTrack = false)

        val streamUrl = resolved.previewUrl
        if (streamUrl.isNullOrBlank()) {
            _state.value = MusicPlaybackState(
                song = resolved.song,
                provider = resolved.provider,
                previewUrl = null,
                externalTrackUrl = resolved.externalTrackUrl,
                artworkUrl = resolved.artworkUrl,
                sourceLabel = resolved.sourceLabel,
                isResolving = false,
                isBuffering = false,
                isPlaying = false,
                errorMessage = "Direct preview audio unavailable for this track. Tap Open in ${resolved.provider.shortName} to play the full track."
            )
            return
        }

        _state.value = MusicPlaybackState(
            song = resolved.song,
            provider = resolved.provider,
            previewUrl = streamUrl,
            externalTrackUrl = resolved.externalTrackUrl,
            artworkUrl = resolved.artworkUrl,
            sourceLabel = resolved.sourceLabel,
            isResolving = false,
            isBuffering = true,
            isPlaying = false,
            errorMessage = null
        )

        val player = MediaPlayer()
        mediaPlayer = player

        try {
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            player.setDataSource(streamUrl)
            player.setOnPreparedListener { mp ->
                val dur = runCatching { mp.duration.toLong() }.getOrDefault(30_000L)
                runCatching { mp.start() }
                _state.update {
                    it.copy(
                        isBuffering = false,
                        isPlaying = true,
                        durationMs = dur.coerceAtLeast(1_000L),
                        positionMs = 0L,
                        errorMessage = null
                    )
                }
                startProgressTicker()
            }
            player.setOnCompletionListener {
                progressJob?.cancel()
                _state.update {
                    it.copy(
                        isPlaying = false,
                        isBuffering = false,
                        positionMs = it.durationMs
                    )
                }
            }
            player.setOnErrorListener { _, what, extra ->
                Log.e(TAG, "MediaPlayer error what=$what extra=$extra for $streamUrl")
                progressJob?.cancel()
                _state.update {
                    it.copy(
                        isPlaying = false,
                        isBuffering = false,
                        errorMessage = "Audio stream error ($what). Tap Open in ${resolved.provider.shortName} to listen."
                    )
                }
                true
            }
            player.prepareAsync()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start MediaPlayer stream", e)
            stopInternal(clearTrack = false)
            _state.update {
                it.copy(
                    isResolving = false,
                    isBuffering = false,
                    isPlaying = false,
                    errorMessage = e.localizedMessage ?: "Unable to stream track preview."
                )
            }
        }
    }

    fun togglePlayPause() {
        val player = mediaPlayer
        val current = _state.value
        if (player == null) {
            val preview = current.previewUrl
            val song = current.song
            if (!preview.isNullOrBlank() && song != null) {
                playResolvedTrack(
                    ResolvedTrackPlayback(
                        song = song,
                        provider = current.provider,
                        previewUrl = preview,
                        externalTrackUrl = current.externalTrackUrl,
                        artworkUrl = current.artworkUrl,
                        sourceLabel = current.sourceLabel ?: "Track Preview"
                    )
                )
            }
            return
        }

        try {
            if (player.isPlaying) {
                player.pause()
                progressJob?.cancel()
                _state.update { it.copy(isPlaying = false) }
            } else {
                player.start()
                _state.update { it.copy(isPlaying = true, errorMessage = null) }
                startProgressTicker()
            }
        } catch (e: Exception) {
            Log.w(TAG, "togglePlayPause failed", e)
        }
    }

    fun seekTo(fraction: Float) {
        val player = mediaPlayer ?: return
        val dur = _state.value.durationMs
        if (dur <= 0L) return
        val targetMs = (dur * fraction.coerceIn(0f, 1f)).toInt()
        runCatching {
            player.seekTo(targetMs)
            _state.update { it.copy(positionMs = targetMs.toLong()) }
        }
    }

    fun stop() {
        stopInternal(clearTrack = true)
    }

    fun release() {
        stopInternal(clearTrack = true)
    }

    private fun startProgressTicker() {
        progressJob?.cancel()
        progressJob = scope.launch(Dispatchers.Main) {
            while (isActive) {
                val player = mediaPlayer ?: break
                val playing = runCatching { player.isPlaying }.getOrDefault(false)
                if (!playing) break
                val pos = runCatching { player.currentPosition.toLong() }.getOrDefault(0L)
                val dur = runCatching { player.duration.toLong() }.getOrDefault(_state.value.durationMs)
                _state.update {
                    it.copy(
                        positionMs = pos.coerceAtLeast(0L),
                        durationMs = dur.coerceAtLeast(1_000L)
                    )
                }
                delay(250L)
            }
        }
    }

    private fun stopInternal(clearTrack: Boolean) {
        progressJob?.cancel()
        progressJob = null
        val old = mediaPlayer
        mediaPlayer = null
        if (old != null) {
            runCatching {
                if (old.isPlaying) old.stop()
            }
            runCatching { old.reset() }
            runCatching { old.release() }
        }
        if (clearTrack) {
            _state.value = MusicPlaybackState()
        }
    }
}
