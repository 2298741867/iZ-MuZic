package com.izmuzic.app.ai

import android.util.Log
import com.izmuzic.app.data.model.OperatorStateEntity
import com.izmuzic.app.data.model.TunnelTelemetry
import com.izmuzic.app.location.ListeningLocationState
import com.izmuzic.app.music.GroundedMusicSpot
import com.izmuzic.app.music.MusicAccountState
import com.izmuzic.app.ui.ProtocolTab
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.LatLng
import com.google.firebase.ai.type.RequestOptions
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.ToolConfig
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.retrievalConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

private const val TAG = "PolluxAssistant"
private const val OVERALL_TIMEOUT_MS = 60_000L
private const val FIRST_CHUNK_TIMEOUT_MS = 18_000L
private const val CHUNK_STALL_TIMEOUT_MS = 14_000L
private const val SDK_REQUEST_TIMEOUT_MS = 45_000L

enum class PolluxModelTier(
    val modelId: String,
    val displayName: String,
    val shortLabel: String
) {
    FLASH_3_8(
        modelId = "gemini-3.8-flash",
        displayName = "Gemini 3.8 Flash",
        shortLabel = "3.8 Flash"
    ),
    FLASH_LITE_3_5(
        modelId = "gemini-3.5-flash-lite",
        displayName = "Gemini 3.5 Flash-Lite",
        shortLabel = "3.5 Lite (Fast)"
    )
}

data class PolluxChatMessage(
    val id: String,
    val isFromUser: Boolean,
    val text: String,
    val targetTab: ProtocolTab? = null,
    val suggestedActionLabel: String? = null,
    val isError: Boolean = false,
    val modelLabel: String? = null,
    val retryQuery: String? = null,
    val mapSpots: List<GroundedMusicSpot> = emptyList(),
    val suggestedFindSongsQuery: String? = null
)

sealed interface PolluxUiState {
    data object Idle : PolluxUiState
    data class Thinking(
        val modelLabel: String = PolluxModelTier.FLASH_3_8.displayName,
        val isFallback: Boolean = false
    ) : PolluxUiState
    data class Streaming(
        val partialText: String,
        val modelLabel: String = PolluxModelTier.FLASH_3_8.displayName
    ) : PolluxUiState
    data class Error(val message: String) : PolluxUiState
}

sealed interface PolluxStreamEvent {
    data class StageChanged(val modelLabel: String, val isFallback: Boolean) : PolluxStreamEvent
    data class Chunk(val accumulatedText: String, val modelLabel: String) : PolluxStreamEvent
    data class Completed(
        val fullText: String,
        val targetTab: ProtocolTab?,
        val suggestedActionLabel: String?,
        val modelLabel: String,
        val mapSpots: List<GroundedMusicSpot> = emptyList(),
        val suggestedFindSongsQuery: String? = null
    ) : PolluxStreamEvent
}

interface PolluxStreamClient {
    fun askPolluxStream(
        userQuery: String,
        historyMessages: List<PolluxChatMessage>,
        modelTier: PolluxModelTier,
        currentTab: ProtocolTab,
        operator: OperatorStateEntity,
        telemetry: TunnelTelemetry,
        pendingCovenantPts: Int,
        transferCount: Int,
        redemptionCount: Int,
        location: ListeningLocationState,
        musicAccount: MusicAccountState
    ): Flow<PolluxStreamEvent>
}

/**
 * Live AI Navigation, Music & Location Guide ("Pollux") powered by Firebase AI Logic.
 * Uses chunked streaming with a per-token inactivity watchdog, Google Maps Grounding when
 * listening coordinates are active, low-latency ThinkingConfig, and automatic Flash-Lite failover.
 */
class PolluxAssistant : PolluxStreamClient {

    private class PolluxWatchdogTimeoutException(message: String) : Exception(message)

    private val systemPrompt = content {
        text(
            """
            You are Pollux, the live AI voice, music & navigation assistant inside Covenant WARP, an Android node operator & location-aware music app.
            Help users inspect rewards, check network/relay status, explore their live listening location, find songs to play on Spotify, YouTube Music, or Amazon Music, and navigate across all 5 app screens:
            1. Telemetry: WARP+ decentralized relay toggle, real-time dual-line bandwidth visualizer, WARP+ data quota GB, latency/peers, and the Warp.plus Secure Metadata Exchange module.
            2. Covenants: Federated AI Rewards Covenant API dashboard showing real-time balances, 24H/7D/30D historical earnings chart, active AI model covenants, gradient verification, and epoch claims.
            3. Music: Listening Location & Radar/Map view, Spotify / YouTube Music / Amazon Music account login & launcher, nearby Google Maps music spots, and AI Song Finder.
            4. Catalog: Reward Catalog displaying perks with point costs and cryptographic voucher redemption.
            5. Ledger: Decentralized exchange & redemption ledger showing vouchers, SHA-256 proof hashes, and Warp.plus encrypted envelopes.

            Keep answers sharp, helpful, and concise (2-3 sentences max) using the live telemetry, listening location, and connected music service state provided.
            If another page is most relevant to the user's request, mention that page by name (Telemetry, Covenants, Music, Catalog, or Ledger).
            """.trimIndent()
        )
    }

    private val flash38Model: GenerativeModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = PolluxModelTier.FLASH_3_8.modelId,
            generationConfig = generationConfig {
                temperature = 0.4f
                maxOutputTokens = 1024
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.LOW
                }
            },
            systemInstruction = systemPrompt,
            requestOptions = RequestOptions(timeoutInMillis = SDK_REQUEST_TIMEOUT_MS)
        )
    }

    private val flashLite35Model: GenerativeModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = PolluxModelTier.FLASH_LITE_3_5.modelId,
            generationConfig = generationConfig {
                temperature = 0.4f
                maxOutputTokens = 1024
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            },
            systemInstruction = systemPrompt,
            requestOptions = RequestOptions(timeoutInMillis = SDK_REQUEST_TIMEOUT_MS)
        )
    }

    override fun askPolluxStream(
        userQuery: String,
        historyMessages: List<PolluxChatMessage>,
        modelTier: PolluxModelTier,
        currentTab: ProtocolTab,
        operator: OperatorStateEntity,
        telemetry: TunnelTelemetry,
        pendingCovenantPts: Int,
        transferCount: Int,
        redemptionCount: Int,
        location: ListeningLocationState,
        musicAccount: MusicAccountState
    ): Flow<PolluxStreamEvent> = channelFlow {
        val remainingGb = (operator.allocatedDataGb - operator.dataUsedGb).coerceAtLeast(0.0)
        val locationLine = if (location.hasCoordinates) {
            "${location.placeLabel} (${String.format(Locale.US, "%.4f, %.4f", location.latitude, location.longitude)})"
        } else {
            location.placeLabel
        }
        val activeConn = musicAccount.activeConnection
        val musicLine = "${activeConn.provider.displayName} (${if (activeConn.isConnected) "Linked" else "Not signed in"})"

        val contextualPrompt = """
            Live Node, Location & Music State:
            - Current Page: ${currentTab.name}
            - Listening Location: $locationLine
            - Active Music Service: $musicLine
            - Relay Status: ${if (telemetry.isConnected) "ENCRYPTED & LIVE" else "STANDBY / OFFLINE"}
            - Downlink / Uplink: ${String.format(Locale.US, "%.1f", telemetry.downloadSpeedMbps)} Mbps DL / ${String.format(Locale.US, "%.1f", telemetry.uploadSpeedMbps)} Mbps UL
            - Latency & Peers: ${telemetry.pingMs} ms · ${telemetry.activePeers} peers
            - WARP+ Remaining Data Quota: ${String.format(Locale.US, "%.2f", remainingGb)} / ${String.format(Locale.US, "%.2f", operator.allocatedDataGb)} GB
            - Available Points Balance: ${operator.pointsBalance} PTS (Claimable Covenant Pool: $pendingCovenantPts PTS)
            - Warp.plus Transfers: $transferCount · Redeemed Vouchers: $redemptionCount

            User Question: $userQuery
        """.trimIndent()

        val chatHistory = buildChatHistory(historyMessages)
        val useMapsGrounding = location.hasCoordinates && shouldUseMapsGrounding(userQuery)

        try {
            withTimeout(OVERALL_TIMEOUT_MS) {
                val primaryTier = modelTier
                var usedTier = primaryTier
                send(PolluxStreamEvent.StageChanged(primaryTier.displayName, isFallback = false))

                var groundedSpots: List<GroundedMusicSpot> = emptyList()
                val finalText = try {
                    if (useMapsGrounding) {
                        val lat = location.latitude!!
                        val lng = location.longitude!!
                        val groundedModel = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
                            modelName = primaryTier.modelId,
                            generationConfig = generationConfig {
                                temperature = 0.35f
                                maxOutputTokens = 1024
                                thinkingConfig = thinkingConfig {
                                    thinkingLevel = if (primaryTier == PolluxModelTier.FLASH_3_8) ThinkingLevel.LOW else ThinkingLevel.MINIMAL
                                }
                            },
                            tools = listOf(Tool.googleMaps()),
                            toolConfig = ToolConfig(
                                retrievalConfig = retrievalConfig {
                                    latLng = LatLng(latitude = lat, longitude = lng)
                                    languageCode = "en-US"
                                }
                            ),
                            systemInstruction = systemPrompt,
                            requestOptions = RequestOptions(timeoutInMillis = SDK_REQUEST_TIMEOUT_MS)
                        )
                        val (text, spots) = streamWithInactivityWatchdog(
                            model = groundedModel,
                            tier = primaryTier,
                            history = chatHistory,
                            prompt = contextualPrompt,
                            onChunk = { accumulated ->
                                send(PolluxStreamEvent.Chunk(accumulated, primaryTier.displayName))
                            }
                        )
                        groundedSpots = spots
                        text
                    } else {
                        val (text, _) = streamWithInactivityWatchdog(
                            model = if (primaryTier == PolluxModelTier.FLASH_3_8) flash38Model else flashLite35Model,
                            tier = primaryTier,
                            history = chatHistory,
                            prompt = contextualPrompt,
                            onChunk = { accumulated ->
                                send(PolluxStreamEvent.Chunk(accumulated, primaryTier.displayName))
                            }
                        )
                        text
                    }
                } catch (e: Exception) {
                    currentCoroutineContext().ensureActive()
                    val shouldFallback = primaryTier != PolluxModelTier.FLASH_LITE_3_5 &&
                        (e is PolluxWatchdogTimeoutException ||
                            e is TimeoutCancellationException ||
                            e is RequestTimeoutException)
                    if (!shouldFallback) {
                        throw e
                    }
                    Log.w(
                        TAG,
                        "${primaryTier.modelId} stalled before completing; failing over to ${PolluxModelTier.FLASH_LITE_3_5.modelId}",
                        e
                    )
                    usedTier = PolluxModelTier.FLASH_LITE_3_5
                    send(PolluxStreamEvent.StageChanged(usedTier.displayName, isFallback = true))
                    val (text, _) = streamWithInactivityWatchdog(
                        model = flashLite35Model,
                        tier = usedTier,
                        history = chatHistory,
                        prompt = contextualPrompt,
                        onChunk = { accumulated ->
                            send(PolluxStreamEvent.Chunk(accumulated, usedTier.displayName))
                        }
                    )
                    text
                }

                if (finalText.isBlank()) {
                    throw IllegalStateException("Pollux received an empty response from Gemini.")
                }

                val (targetTab, actionLabel) = inferNavigationTarget(
                    query = userQuery,
                    reply = finalText,
                    currentTab = currentTab
                )
                val findSongsQuery = inferMusicQuickAction(userQuery)

                send(
                    PolluxStreamEvent.Completed(
                        fullText = finalText,
                        targetTab = targetTab,
                        suggestedActionLabel = actionLabel,
                        modelLabel = usedTier.displayName,
                        mapSpots = groundedSpots,
                        suggestedFindSongsQuery = findSongsQuery
                    )
                )
            }
        } catch (e: PolluxWatchdogTimeoutException) {
            Log.e(TAG, "Pollux stream watchdog triggered", e)
            throw IllegalStateException(
                "${e.message}. Tap Retry to re-queue on Gemini 3.5 Flash-Lite.",
                e
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Pollux streaming exceeded overall 60s budget", e)
            throw IllegalStateException(
                "Pollux timed out reaching Gemini AI. Check connectivity and tap Retry.",
                e
            )
        } catch (e: RequestTimeoutException) {
            Log.e(TAG, "Firebase AI RequestOptions timed out", e)
            throw IllegalStateException(
                "Gemini request timed out. Tap Retry or switch to 3.5 Lite.",
                e
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Pollux streaming failed", e)
            throw e
        }
    }.flowOn(Dispatchers.IO)

    private suspend fun streamWithInactivityWatchdog(
        model: GenerativeModel,
        tier: PolluxModelTier,
        history: List<Content>,
        prompt: String,
        onChunk: suspend (String) -> Unit
    ): Pair<String, List<GroundedMusicSpot>> = coroutineScope {
        val chat = model.startChat(history = history)
        val accumulated = StringBuilder()
        val collectedSpots = mutableListOf<GroundedMusicSpot>()
        val receivedFirstChunk = AtomicBoolean(false)
        val lastActivityMs = AtomicLong(System.currentTimeMillis())
        val stallReason = AtomicReference<String?>(null)

        val streamJob = async {
            chat.sendMessageStream(prompt).collect { chunk ->
                lastActivityMs.set(System.currentTimeMillis())
                receivedFirstChunk.set(true)
                val chunkText = chunk.text.orEmpty()
                if (chunkText.isNotEmpty()) {
                    accumulated.append(chunkText)
                    onChunk(accumulated.toString())
                }
                chunk.candidates.firstOrNull()?.groundingMetadata?.groundingChunks?.forEach { gc ->
                    val maps = gc.maps ?: return@forEach
                    val title = maps.title?.takeIf { it.isNotBlank() } ?: return@forEach
                    val uri = maps.uri?.takeIf { it.isNotBlank() } ?: return@forEach
                    if (collectedSpots.none { it.uri == uri }) {
                        collectedSpots.add(GroundedMusicSpot(title = title, uri = uri, placeId = maps.placeId))
                    }
                }
            }
            accumulated.toString().trim() to collectedSpots.toList()
        }

        val watchdogJob = launch {
            while (streamJob.isActive) {
                delay(400L)
                val elapsed = System.currentTimeMillis() - lastActivityMs.get()
                val limit = if (receivedFirstChunk.get()) CHUNK_STALL_TIMEOUT_MS else FIRST_CHUNK_TIMEOUT_MS
                if (elapsed >= limit) {
                    val reason = if (receivedFirstChunk.get()) {
                        "Stream stalled after ${elapsed / 1000}s on ${tier.displayName}"
                    } else {
                        "No first token from ${tier.displayName} after ${elapsed / 1000}s"
                    }
                    stallReason.set(reason)
                    streamJob.cancel(CancellationException(reason))
                    break
                }
            }
        }

        try {
            streamJob.await()
        } catch (e: CancellationException) {
            currentCoroutineContext().ensureActive()
            val reason = stallReason.get()
            if (reason != null) {
                throw PolluxWatchdogTimeoutException(reason)
            }
            throw e
        } finally {
            watchdogJob.cancel()
        }
    }

    internal fun buildChatHistory(
        messages: List<PolluxChatMessage>,
        maxEntries: Int = 10
    ): List<Content> {
        val validMessages = messages.filter {
            !it.isError && it.id != "pollux_welcome" && it.text.isNotBlank()
        }

        val pairedTurns = mutableListOf<PolluxChatMessage>()
        var pendingUser: PolluxChatMessage? = null
        for (msg in validMessages) {
            if (msg.isFromUser) {
                pendingUser = msg
            } else if (pendingUser != null) {
                pairedTurns.add(pendingUser)
                pairedTurns.add(msg)
                pendingUser = null
            }
        }

        val cappedLimit = (maxEntries / 2) * 2
        val bounded = if (cappedLimit > 0) pairedTurns.takeLast(cappedLimit) else emptyList()
        return bounded.map { msg ->
            content(role = if (msg.isFromUser) "user" else "model") {
                text(msg.text)
            }
        }
    }

    private fun shouldUseMapsGrounding(query: String): Boolean {
        val lower = query.lowercase(Locale.US)
        return lower.contains("near") ||
            lower.contains("around") ||
            lower.contains("where am i") ||
            lower.contains("location") ||
            lower.contains("venue") ||
            lower.contains("cafe") ||
            lower.contains("club") ||
            lower.contains("record store") ||
            lower.contains("spot") ||
            lower.contains("map")
    }

    private fun inferMusicQuickAction(query: String): String? {
        val lower = query.lowercase(Locale.US)
        return if (
            lower.contains("find song") ||
            lower.contains("find music") ||
            lower.contains("recommend song") ||
            lower.contains("songs for") ||
            lower.contains("playlist") ||
            lower.contains("listen to")
        ) {
            query
        } else {
            null
        }
    }

    private fun inferNavigationTarget(
        query: String,
        reply: String,
        currentTab: ProtocolTab
    ): Pair<ProtocolTab?, String?> {
        val combined = "$query $reply".lowercase(Locale.US)
        val candidate = when {
            combined.contains("music") || combined.contains("song") || combined.contains("spotify") ||
                combined.contains("youtube music") || combined.contains("amazon music") ||
                combined.contains("location") || combined.contains("venue") ->
                ProtocolTab.MUSIC to "Open Music & Location"
            combined.contains("vault") || combined.contains("api key") || combined.contains("synchro") ||
                combined.contains("lyria") || combined.contains("analytics") || combined.contains("aes-256") ->
                ProtocolTab.SYNCHRO to "Open SynchroStream Vault & Studio"
            combined.contains("catalog") || combined.contains("redeem") || combined.contains("voucher") || combined.contains("perk") ->
                ProtocolTab.CATALOG to "Open Reward Catalog"
            combined.contains("covenant") || combined.contains("gradient") || combined.contains("epoch") || combined.contains("earnings") || combined.contains("claim") ->
                ProtocolTab.COVENANTS to "Open Covenants Dashboard"
            combined.contains("ledger") || combined.contains("audit") || combined.contains("receipt") || combined.contains("proof hash") ->
                ProtocolTab.LEDGER to "Open Exchange Ledger"
            combined.contains("telemetry") || combined.contains("bandwidth") || combined.contains("warp.plus") || combined.contains("relay") || combined.contains("network") || combined.contains("ping") ->
                ProtocolTab.TELEMETRY to "Open Telemetry & Relay"
            else -> null
        }

        return if (candidate != null && candidate.first != currentTab) {
            candidate
        } else if (candidate != null && query.lowercase(Locale.US).let {
                it.contains("go to") || it.contains("take me") || it.contains("open") || it.contains("show")
            }
        ) {
            candidate
        } else {
            null to null
        }
    }
}
