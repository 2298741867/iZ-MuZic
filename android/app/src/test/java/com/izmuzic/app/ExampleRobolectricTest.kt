package com.izmuzic.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.izmuzic.app.ai.PolluxAssistant
import com.izmuzic.app.ai.PolluxChatMessage
import com.izmuzic.app.ai.PolluxContextSnapshot
import com.izmuzic.app.ai.PolluxModelTier
import com.izmuzic.app.ai.PolluxStreamClient
import com.izmuzic.app.ai.PolluxStreamEvent
import com.izmuzic.app.ai.PolluxTaskQueue
import com.izmuzic.app.ai.PolluxUiState
import com.izmuzic.app.data.ProtocolRepository
import com.izmuzic.app.data.RedemptionResult
import com.izmuzic.app.data.local.CovenantWarpDatabase
import com.izmuzic.app.data.model.OperatorStateEntity
import com.izmuzic.app.data.model.TunnelTelemetry
import com.izmuzic.app.data.protocol.EarningsTimeframe
import com.izmuzic.app.data.protocol.FederatedCovenantApi
import com.izmuzic.app.data.protocol.MetadataPayloadType
import com.izmuzic.app.data.protocol.WarpPlusExchangeEngine
import com.izmuzic.app.location.ListeningLocationState
import com.izmuzic.app.music.MusicAccountState
import com.izmuzic.app.music.MusicAiService
import com.izmuzic.app.music.MusicAuthMode
import com.izmuzic.app.music.MusicProvider
import com.izmuzic.app.music.MusicServiceManager
import com.izmuzic.app.ui.ProtocolTab
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ExampleRobolectricTest {

    private lateinit var database: CovenantWarpDatabase
    private lateinit var repository: ProtocolRepository

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(
            context,
            CovenantWarpDatabase::class.java
        ).allowMainThreadQueries().build()
        repository = ProtocolRepository(database.protocolDao())
        runBlocking {
            repository.initializeSeedData()
        }
    }

    @After
    fun teardown() {
        database.close()
    }

    @Test
    fun `read app name from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Covenant WARP", appName)
    }

    @Test
    fun `redeem bandwidth pack updates balance quota and ledger`() = runBlocking {
        val initial = repository.operatorState.first()!!
        assertEquals(3250, initial.pointsBalance)

        val result = repository.redeemReward("rew_warp_5gb")
        assertTrue(result is RedemptionResult.Success)
        val success = result as RedemptionResult.Success
        assertTrue(success.record.redemptionCode.startsWith("WARP-"))

        val updated = repository.operatorState.first()!!
        assertEquals(3250 - 1600, updated.pointsBalance)
        assertEquals(19.80, updated.allocatedDataGb, 0.01)

        val redemptions = repository.redemptions.first()
        assertEquals(1, redemptions.size)
        val ledger = repository.ledgerEvents.first()
        assertTrue(ledger.any { it.redemptionCode == success.record.redemptionCode })
    }

    @Test
    fun `redeem fails gracefully when points are insufficient`() = runBlocking {
        val result = repository.redeemReward("rew_warp_25gb")
        assertTrue(result is RedemptionResult.InsufficientPoints)
        val insufficient = result as RedemptionResult.InsufficientPoints
        assertEquals(6200 - 3250, insufficient.missingPoints)

        val unchanged = repository.operatorState.first()!!
        assertEquals(3250, unchanged.pointsBalance)
    }

    @Test
    fun `claiming covenant rewards increases points for catalog redemptions`() = runBlocking {
        val settled = repository.claimAllCovenantRewards()
        assertEquals(480 + 620 + 290 + 350, settled)

        val afterClaim = repository.operatorState.first()!!
        assertEquals(3250 + settled, afterClaim.pointsBalance)

        val boostResult = repository.redeemReward("rew_boost_15")
        assertTrue(boostResult is RedemptionResult.Success)
        val afterBoost = repository.operatorState.first()!!
        assertEquals(1.15, afterBoost.activeYieldMultiplier, 0.01)
    }

    @Test
    fun `warp plus exchange encrypts masks and verifies metadata envelope`() = runBlocking {
        val envelope = repository.sendSecureWarpMetadata(
            payloadType = MetadataPayloadType.COVENANT_ATTESTATION,
            metadataNote = "Epoch 14 settlement proof",
            targetRelayUri = "warp.plus/nQB8n",
            privacyMasked = true
        )
        assertNotNull(envelope)
        assertTrue(envelope!!.senderCommitment.startsWith("zk-commit:"))
        assertFalse(envelope.encryptedPayloadBase64.contains("NODE #8821-COV"))

        val transfers = repository.warpTransfers.first()
        assertEquals(1, transfers.size)

        val audit = WarpPlusExchangeEngine.verifyAndDecryptEnvelope(
            envelopeId = transfers.first().envelopeId,
            ivBase64 = transfers.first().ivBase64,
            encryptedPayloadBase64 = transfers.first().encryptedPayloadBase64,
            expectedMerkleHash = transfers.first().merkleProofHash,
            warpRelayUri = transfers.first().warpRelayUri,
            timestamp = transfers.first().timestamp
        )
        assertTrue(audit.isIntegrityValid)
        assertTrue(audit.decryptedMetadata.contains("COVENANT_ATTESTATION"))
    }

    @Test
    fun `federated covenant dashboard builds real time balance and historical earnings`() = runBlocking {
        val operator = repository.operatorState.first()!!
        val ledger = repository.ledgerEvents.first()
        val snapshot7d = FederatedCovenantApi.buildDashboardSnapshot(
            operator = operator,
            pendingPoolPts = 1740,
            ledgerEvents = ledger,
            timeframe = EarningsTimeframe.D7,
            lastSyncedAtMs = System.currentTimeMillis(),
            isSyncing = false
        )
        assertEquals(3250, snapshot7d.realTimeBalancePts)
        assertEquals(1740, snapshot7d.pendingPoolPts)
        assertEquals(7, snapshot7d.historySeries.size)
        assertTrue(snapshot7d.periodGainPts > 0)
    }

    @Test
    fun `pollux buildChatHistory filters welcome errors blanks pairs turns and caps entries`() {
        val assistant = PolluxAssistant()
        val messages = listOf(
            PolluxChatMessage(id = "pollux_welcome", isFromUser = false, text = "Pollux online."),
            PolluxChatMessage(id = "u1", isFromUser = true, text = "   "),
            PolluxChatMessage(id = "u2", isFromUser = true, text = "hello twin"),
            PolluxChatMessage(id = "e1", isFromUser = false, text = "Timed out", isError = true),
            PolluxChatMessage(id = "u3", isFromUser = true, text = "what is my network status?"),
            PolluxChatMessage(id = "p3", isFromUser = false, text = "Relay is live at 496 Mbps."),
            PolluxChatMessage(id = "u4", isFromUser = true, text = "how many points?"),
            PolluxChatMessage(id = "p4", isFromUser = false, text = "You have 3250 PTS."),
            PolluxChatMessage(id = "u5", isFromUser = true, text = "orphan failed turn"),
            PolluxChatMessage(id = "e2", isFromUser = false, text = "Another error", isError = true)
        )

        val history = assistant.buildChatHistory(messages, maxEntries = 4)
        assertEquals(4, history.size)
        assertEquals("user", history[0].role)
        assertEquals("model", history[1].role)
        assertEquals("user", history[2].role)
        assertEquals("model", history[3].role)

        val cappedHistory = assistant.buildChatHistory(messages, maxEntries = 2)
        assertEquals(2, cappedHistory.size)
        assertEquals("user", cappedHistory[0].role)
        assertEquals("model", cappedHistory[1].role)
    }

    @Test
    fun `pollux task queue streams sequentially in FIFO order and supports cancelling active or queued tasks`() = runBlocking {
        val queueScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val firstGate = CompletableDeferred<Unit>()
            val startedQueries = mutableListOf<String>()
            val fakeClient = object : PolluxStreamClient {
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
                ): Flow<PolluxStreamEvent> = flow {
                    startedQueries.add(userQuery)
                    emit(PolluxStreamEvent.StageChanged(modelTier.displayName, isFallback = false))
                    emit(PolluxStreamEvent.Chunk("Partial ", modelTier.displayName))
                    if (userQuery == "first prompt") {
                        firstGate.await()
                    } else {
                        delay(20L)
                    }
                    emit(
                        PolluxStreamEvent.Completed(
                            fullText = "Reply to $userQuery",
                            targetTab = null,
                            suggestedActionLabel = null,
                            modelLabel = modelTier.displayName
                        )
                    )
                }
            }

            val queue = PolluxTaskQueue(
                scope = queueScope,
                streamClient = fakeClient,
                contextProvider = {
                    PolluxContextSnapshot(
                        currentTab = ProtocolTab.TELEMETRY,
                        operator = OperatorStateEntity(),
                        telemetry = TunnelTelemetry(),
                        pendingCovenantPts = 0,
                        transferCount = 0,
                        redemptionCount = 0
                    )
                }
            )

            queue.enqueue("first prompt", PolluxModelTier.FLASH_3_8)
            val secondId = queue.enqueue("drop me", PolluxModelTier.FLASH_3_8)!!
            queue.enqueue("third prompt", PolluxModelTier.FLASH_LITE_3_5)

            // Wait until first prompt reaches Streaming state
            withTimeout(2_000L) {
                queue.snapshot.first { it.uiState is PolluxUiState.Streaming }
            }
            assertEquals(2, queue.snapshot.value.queuedTasks.size)

            // Remove the 2nd queued prompt before it runs, then cancel active 1st prompt
            queue.removeQueuedTask(secondId)
            assertEquals(1, queue.snapshot.value.queuedTasks.size)

            queue.cancelActiveTask()

            // Verify 3rd prompt automatically executes after 1st is cancelled
            val settled = withTimeout(2_000L) {
                queue.snapshot.first { snap ->
                    !snap.isBusy && snap.messages.any { it.text == "Reply to third prompt" }
                }
            }

            assertEquals(listOf("first prompt", "third prompt"), startedQueries)
            assertTrue(settled.messages.any { it.isError && it.text.contains("cancelled") && it.retryQuery == "first prompt" })
            assertTrue(settled.messages.any { !it.isFromUser && it.text == "Reply to third prompt" })
        } finally {
            queueScope.cancel()
        }
    }

    @Test
    fun `music ai service parses discovered songs json cleanly`() {
        val service = MusicAiService()
        val songsJson = """
            {
              "songs": [
                {
                  "title": "Midnight City",
                  "artist": "M83",
                  "genre": "Synthpop",
                  "bpm": 105,
                  "vibeMatch": "Fits late-night skyline cruising.",
                  "searchQuery": "Midnight City M83"
                }
              ]
            }
        """.trimIndent()
        val songs = service.parseDiscoveredSongsJson(songsJson)
        assertEquals(1, songs.size)
        assertEquals("Midnight City", songs.first().title)
        assertEquals(105, songs.first().bpm)
        assertEquals("Midnight City M83", songs.first().searchQuery)
    }

    @Test
    fun `music service manager switches providers, links accounts, and resolves play intents`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = MusicServiceManager(context)

        assertEquals(MusicProvider.SPOTIFY, manager.state.value.activeProvider)

        manager.selectActiveProvider(MusicProvider.YOUTUBE_MUSIC)
        assertEquals(MusicProvider.YOUTUBE_MUSIC, manager.state.value.activeProvider)

        val launch = manager.prepareLogin(MusicProvider.AMAZON_MUSIC)
        assertFalse(launch.isOAuthPkce)
        assertEquals(MusicProvider.AMAZON_MUSIC, manager.state.value.pendingWebLoginProvider)
        assertTrue(launch.intent.dataString.orEmpty().contains("amazon.com"))

        manager.confirmWebSessionConnected(MusicProvider.AMAZON_MUSIC)
        val amazonConn = manager.state.value.connections[MusicProvider.AMAZON_MUSIC]!!
        assertTrue(amazonConn.isConnected)
        assertEquals(MusicAuthMode.APP_WEB, amazonConn.authMode)
        assertEquals(MusicProvider.AMAZON_MUSIC, manager.state.value.activeProvider)

        val ytPlayIntent = manager.resolvePlaySongIntent("Midnight City M83", MusicProvider.YOUTUBE_MUSIC)
        assertEquals(
            "https://music.youtube.com/search?q=Midnight%20City%20M83",
            ytPlayIntent.dataString
        )

        val amazonPlayIntent = manager.resolvePlaySongIntent("Midnight City M83", MusicProvider.AMAZON_MUSIC)
        assertEquals(
            "https://music.amazon.com/search/Midnight%20City%20M83",
            amazonPlayIntent.dataString
        )

        val spotifyPlayIntent = manager.resolvePlaySongIntent("Midnight City M83", MusicProvider.SPOTIFY)
        assertTrue(spotifyPlayIntent.dataString.orEmpty().contains("open.spotify.com/search/"))

        manager.disconnectProvider(MusicProvider.AMAZON_MUSIC)
        assertFalse(manager.state.value.connections[MusicProvider.AMAZON_MUSIC]!!.isConnected)
    }

    @Test
    fun `music service manager parses itunes deezer and spotify audio preview json`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = MusicServiceManager(context)

        val itunesJson = """
            {
              "resultCount": 1,
              "results": [
                {
                  "previewUrl": "https://audio-ssl.itunes.apple.com/preview/midnight.m4a",
                  "trackViewUrl": "https://music.apple.com/us/album/midnight-city/123",
                  "artworkUrl100": "https://is1-ssl.mzstatic.com/art100.jpg"
                }
              ]
            }
        """.trimIndent()
        val itunesMeta = manager.parseItunesPreviewJson(itunesJson)
        assertNotNull(itunesMeta)
        assertEquals("https://audio-ssl.itunes.apple.com/preview/midnight.m4a", itunesMeta!!.previewUrl)
        assertEquals("https://music.apple.com/us/album/midnight-city/123", itunesMeta.externalTrackUrl)

        val deezerJson = """
            {
              "data": [
                {
                  "preview": "https://cdns-preview.dzcdn.net/stream.mp3",
                  "link": "https://www.deezer.com/track/456",
                  "album": { "cover_medium": "https://e-cdns-images.dzcdn.net/cover.jpg" }
                }
              ]
            }
        """.trimIndent()
        val deezerMeta = manager.parseDeezerPreviewJson(deezerJson)
        assertNotNull(deezerMeta)
        assertEquals("https://cdns-preview.dzcdn.net/stream.mp3", deezerMeta!!.previewUrl)

        val spotifyJson = """
            {
              "tracks": {
                "items": [
                  {
                    "uri": "spotify:track:123abc",
                    "preview_url": "https://p.scdn.co/mp3-preview/xyz",
                    "external_urls": { "spotify": "https://open.spotify.com/track/123abc" },
                    "album": { "images": [ { "url": "https://i.scdn.co/image/art" } ] }
                  }
                ]
              }
            }
        """.trimIndent()
        val spotifyMeta = manager.parseSpotifyTrackJson(spotifyJson, spotifyInstalled = false)
        assertNotNull(spotifyMeta)
        assertEquals("https://p.scdn.co/mp3-preview/xyz", spotifyMeta!!.previewUrl)
        assertEquals("https://open.spotify.com/track/123abc", spotifyMeta.externalTrackUrl)
    }

    @Test
    fun `listening location tracker never stays stuck fetching without permission`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tracker = com.izmuzic.app.location.ListeningLocationTracker(context)
        tracker.refreshLocation()
        val state = tracker.state.value
        assertFalse(state.isFetching)
        assertFalse(state.hasPermission)
        assertEquals("Location permission needed", state.placeLabel)
    }

    @Test
    fun `music playback state calculates progress fraction safely`() {
        val song = com.izmuzic.app.music.DiscoveredSong(
            id = "s1",
            title = "Test",
            artist = "Artist",
            genre = "Synth",
            bpm = 120,
            vibeMatch = "Chill",
            searchQuery = "Test Artist"
        )
        val state = com.izmuzic.app.music.MusicPlaybackState(
            song = song,
            provider = MusicProvider.SPOTIFY,
            previewUrl = "https://example.com/preview.m4a",
            isPlaying = true,
            positionMs = 15_000L,
            durationMs = 30_000L
        )
        assertTrue(state.hasTrack)
        assertEquals(0.5f, state.progressFraction, 0.001f)
    }

    @Test
    fun `tunnel telemetry evaluates optimal, degraded, and standby health accurately`() {
        val optimal = TunnelTelemetry(
            isConnected = true,
            pingMs = 18,
            jitterMs = 2,
            packetLossPct = 0.01,
            hasValidatedNetwork = true
        )
        assertEquals(com.izmuzic.app.data.model.TunnelHealthStatus.OPTIMAL, optimal.healthStatus)

        val degradedHighPing = optimal.copy(pingMs = 95)
        assertEquals(com.izmuzic.app.data.model.TunnelHealthStatus.DEGRADED, degradedHighPing.healthStatus)

        val degradedPacketLoss = optimal.copy(packetLossPct = 1.5)
        assertEquals(com.izmuzic.app.data.model.TunnelHealthStatus.DEGRADED, degradedPacketLoss.healthStatus)

        val degradedNoNetwork = optimal.copy(hasValidatedNetwork = false)
        assertEquals(com.izmuzic.app.data.model.TunnelHealthStatus.DEGRADED, degradedNoNetwork.healthStatus)

        val standby = optimal.copy(isConnected = false, hasValidatedNetwork = false)
        assertEquals(com.izmuzic.app.data.model.TunnelHealthStatus.STANDBY, standby.healthStatus)
    }
}
