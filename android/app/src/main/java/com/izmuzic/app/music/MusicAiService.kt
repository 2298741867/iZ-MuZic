package com.izmuzic.app.music

import android.util.Log
import com.izmuzic.app.ai.PolluxModelTier
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.LatLng
import com.google.firebase.ai.type.RequestOptions
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.ToolConfig
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.retrievalConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.UUID

private const val TAG = "MusicAiService"
private const val MUSIC_TIMEOUT_MS = 45_000L

data class DiscoveredSong(
    val id: String,
    val title: String,
    val artist: String,
    val genre: String,
    val bpm: Int,
    val vibeMatch: String,
    val searchQuery: String
)

data class GroundedMusicSpot(
    val title: String,
    val uri: String,
    val placeId: String?
)

data class MapsGroundedSpotsResult(
    val summaryText: String,
    val spots: List<GroundedMusicSpot>
)

/**
 * Powers AI Song Discovery ("Find Songs") and Google Maps Grounded Listening Spots
 * via Firebase AI Logic.
 */
class MusicAiService {

    private val songDiscoverySchema = Schema.obj(
        properties = mapOf(
            "songs" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string("Track title"),
                        "artist" to Schema.string("Artist name"),
                        "genre" to Schema.string("Music genre"),
                        "bpm" to Schema.integer("Approximate tempo BPM"),
                        "vibeMatch" to Schema.string("Short 1-sentence reason this matches the user's mood and listening location"),
                        "searchQuery" to Schema.string("Exact song title and artist search query for Spotify, YouTube Music, or Amazon Music")
                    )
                ),
                description = "4 to 5 real songs matching the prompt and location vibe"
            )
        )
    )

    private val songDiscoveryFlash38 by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = PolluxModelTier.FLASH_3_8.modelId,
            generationConfig = generationConfig {
                temperature = 0.5f
                maxOutputTokens = 1024
                responseMimeType = "application/json"
                responseSchema = songDiscoverySchema
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
            },
            requestOptions = RequestOptions(timeoutInMillis = 25_000L)
        )
    }

    private val songDiscoveryLite by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = PolluxModelTier.FLASH_LITE_3_5.modelId,
            generationConfig = generationConfig {
                temperature = 0.5f
                maxOutputTokens = 1024
                responseMimeType = "application/json"
                responseSchema = songDiscoverySchema
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
            },
            requestOptions = RequestOptions(timeoutInMillis = 25_000L)
        )
    }

    suspend fun findSongsWithAi(
        query: String,
        locationLabel: String,
        latitude: Double?,
        longitude: Double?
    ): List<DiscoveredSong> = withContext(Dispatchers.IO) {
        val locationContext = if (latitude != null && longitude != null) {
            "$locationLabel (${String.format(java.util.Locale.US, "%.3f, %.3f", latitude, longitude)})"
        } else {
            locationLabel
        }
        val prompt = """
            Find 4 to 5 real, well-known songs matching this listener request.
            Listener Request: $query
            Listener Current Location: $locationContext
            Return accurate real tracks with realistic BPM and a concise reason why each song fits the vibe and location.
        """.trimIndent()

        try {
            val rawJson = withTimeout(MUSIC_TIMEOUT_MS) {
                try {
                    songDiscoveryFlash38.generateContent(prompt).text
                } catch (e: Exception) {
                    if (e is TimeoutCancellationException || e is RequestTimeoutException) {
                        Log.w(TAG, "Song discovery falling back to 3.5 Flash-Lite", e)
                        songDiscoveryLite.generateContent(prompt).text
                    } else {
                        throw e
                    }
                }
            } ?: throw IllegalStateException("Gemini returned an empty song list.")

            parseDiscoveredSongsJson(rawJson)
        } catch (e: CancellationException) {
            throw e
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Song discovery timed out", e)
            throw IllegalStateException("Song search timed out. Please try again.", e)
        } catch (e: Exception) {
            Log.e(TAG, "Song discovery failed", e)
            throw e
        }
    }

    /**
     * Queries Gemini 3.8 Flash grounded with Google Maps (`Tool.googleMaps()`) using the
     * listener's live coordinates to discover real nearby music venues, cafes, or record shops.
     */
    suspend fun findNearbyMusicSpots(
        latitude: Double,
        longitude: Double,
        locationLabel: String
    ): MapsGroundedSpotsResult = withContext(Dispatchers.IO) {
        val retrievalConfig = retrievalConfig {
            latLng = LatLng(latitude = latitude, longitude = longitude)
            languageCode = "en-US"
        }
        val groundedModel = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = PolluxModelTier.FLASH_3_8.modelId,
            generationConfig = generationConfig {
                temperature = 0.3f
                maxOutputTokens = 512
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
            },
            tools = listOf(Tool.googleMaps()),
            toolConfig = ToolConfig(retrievalConfig = retrievalConfig),
            requestOptions = RequestOptions(timeoutInMillis = 28_000L)
        )

        val prompt = "Recommend 3 real nearby live music venues, listening lounges, vinyl record stores, or cozy coffee spots near $locationLabel for listening to music right now. Keep the summary concise (2 sentences)."

        try {
            val response = withTimeout(MUSIC_TIMEOUT_MS) {
                groundedModel.generateContent(prompt)
            }
            val text = response.text?.trim().orEmpty()
                .ifBlank { "Nearby listening spots grounded via Google Maps." }
            val chunks = response.candidates.firstOrNull()
                ?.groundingMetadata
                ?.groundingChunks
                .orEmpty()

            val spots = chunks.mapNotNull { chunk ->
                val maps = chunk.maps ?: return@mapNotNull null
                val title = maps.title?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val uri = maps.uri?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                GroundedMusicSpot(
                    title = title,
                    uri = uri,
                    placeId = maps.placeId
                )
            }.distinctBy { it.uri }

            MapsGroundedSpotsResult(summaryText = text, spots = spots)
        } catch (e: CancellationException) {
            throw e
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Google Maps grounding timed out", e)
            throw IllegalStateException("Nearby Google Maps lookup timed out. Please try again.", e)
        } catch (e: Exception) {
            Log.e(TAG, "Google Maps grounding failed", e)
            throw e
        }
    }

    internal fun parseDiscoveredSongsJson(rawJson: String): List<DiscoveredSong> {
        val root = JSONObject(rawJson)
        val arr = root.optJSONArray("songs")
            ?: throw IllegalStateException("Invalid song response structure.")
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val title = obj.optString("title").trim()
                val artist = obj.optString("artist").trim()
                if (title.isNotBlank() && artist.isNotBlank()) {
                    add(
                        DiscoveredSong(
                            id = "song_${UUID.randomUUID().toString().take(8)}",
                            title = title,
                            artist = artist,
                            genre = obj.optString("genre", "Electronic").ifBlank { "Electronic" },
                            bpm = obj.optInt("bpm", 110).coerceIn(60, 180),
                            vibeMatch = obj.optString("vibeMatch", "Matches your current listening vibe."),
                            searchQuery = obj.optString("searchQuery", "$title $artist").ifBlank { "$title $artist" }
                        )
                    )
                }
            }
        }
    }
}
