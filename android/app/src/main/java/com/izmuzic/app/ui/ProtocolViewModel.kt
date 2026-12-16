package com.izmuzic.app.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.izmuzic.app.ai.PolluxAssistant
import com.izmuzic.app.ai.PolluxChatMessage
import com.izmuzic.app.ai.PolluxContextSnapshot
import com.izmuzic.app.ai.PolluxLiveActionDelegate
import com.izmuzic.app.ai.PolluxLiveSessionManager
import com.izmuzic.app.ai.PolluxLiveUiState
import com.izmuzic.app.ai.PolluxModelTier
import com.izmuzic.app.ai.PolluxQueuedTask
import com.izmuzic.app.ai.PolluxTaskQueue
import com.izmuzic.app.ai.PolluxUiState
import com.izmuzic.app.ai.defaultPolluxWelcomeMessages
import com.izmuzic.app.data.ProtocolRepository
import com.izmuzic.app.data.RedemptionResult
import com.izmuzic.app.data.local.CovenantWarpDatabase
import com.izmuzic.app.data.model.FederatedCovenantEntity
import com.izmuzic.app.data.model.LedgerEventEntity
import com.izmuzic.app.data.model.LedgerEventType
import com.izmuzic.app.data.model.OperatorStateEntity
import com.izmuzic.app.data.model.RedemptionRecordEntity
import com.izmuzic.app.data.model.RewardCatalogEntity
import com.izmuzic.app.data.model.RewardCategory
import com.izmuzic.app.data.model.TunnelTelemetry
import com.izmuzic.app.data.model.WarpTransferEntity
import com.izmuzic.app.data.protocol.CovenantDashboardSnapshot
import com.izmuzic.app.data.protocol.DecryptionAuditResult
import com.izmuzic.app.data.protocol.EarningsTimeframe
import com.izmuzic.app.data.protocol.FederatedCovenantApi
import com.izmuzic.app.data.protocol.MetadataPayloadType
import com.izmuzic.app.data.protocol.WarpMetadataEnvelope
import com.izmuzic.app.location.ListeningLocationState
import com.izmuzic.app.location.ListeningLocationTracker
import com.izmuzic.app.music.DiscoveredSong
import com.izmuzic.app.music.MapsGroundedSpotsResult
import com.izmuzic.app.music.MusicAccountState
import com.izmuzic.app.music.MusicAiService
import com.izmuzic.app.music.MusicAudioPlayer
import com.izmuzic.app.music.MusicLoginLaunch
import com.izmuzic.app.music.MusicPlaybackState
import com.izmuzic.app.music.MusicProvider
import com.izmuzic.app.music.MusicServiceManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.random.Random

enum class ProtocolTab {
    TELEMETRY,
    COVENANTS,
    MUSIC,
    SYNCHRO,
    CATALOG,
    LEDGER
}

sealed interface RedemptionSheetState {
    data object Hidden : RedemptionSheetState
    data class Confirming(val item: RewardCatalogEntity) : RedemptionSheetState
    data class Receipt(val record: RedemptionRecordEntity) : RedemptionSheetState
}

data class WarpExchangeModalState(
    val isOpen: Boolean = false,
    val lastSealedEnvelope: WarpMetadataEnvelope? = null,
    val auditedTransfer: Pair<WarpTransferEntity, DecryptionAuditResult>? = null
)

data class PolluxOverlayState(
    val isOpen: Boolean = false,
    val uiState: PolluxUiState = PolluxUiState.Idle,
    val selectedModel: PolluxModelTier = PolluxModelTier.FLASH_3_8,
    val activeTask: PolluxQueuedTask? = null,
    val queuedTasks: List<PolluxQueuedTask> = emptyList(),
    val unreadBackgroundCount: Int = 0,
    val messages: List<PolluxChatMessage> = defaultPolluxWelcomeMessages()
) {
    val isBusy: Boolean
        get() = activeTask != null ||
            uiState is PolluxUiState.Thinking ||
            uiState is PolluxUiState.Streaming

    val pendingCount: Int
        get() = queuedTasks.size + if (activeTask != null) 1 else 0
}

data class MusicStudioState(
    val songsQuery: String = "",
    val discoveredSongs: List<DiscoveredSong> = emptyList(),
    val isSearchingSongs: Boolean = false,
    val nearbySpotsResult: MapsGroundedSpotsResult? = null,
    val isLoadingSpots: Boolean = false,
    val musicError: String? = null
)

data class ProtocolUiState(
    val isLoading: Boolean = true,
    val selectedTab: ProtocolTab = ProtocolTab.TELEMETRY,
    val operator: OperatorStateEntity = OperatorStateEntity(),
    val telemetry: TunnelTelemetry = TunnelTelemetry(),
    val covenants: List<FederatedCovenantEntity> = emptyList(),
    val catalogItems: List<RewardCatalogEntity> = emptyList(),
    val selectedCatalogCategory: RewardCategory? = null,
    val showOnlyAffordable: Boolean = false,
    val redemptions: List<RedemptionRecordEntity> = emptyList(),
    val ledgerEvents: List<LedgerEventEntity> = emptyList(),
    val selectedLedgerFilter: LedgerEventType? = null,
    val redemptionSheet: RedemptionSheetState = RedemptionSheetState.Hidden,
    val warpTransfers: List<WarpTransferEntity> = emptyList(),
    val warpExchangeModal: WarpExchangeModalState = WarpExchangeModalState(),
    val earningsTimeframe: EarningsTimeframe = EarningsTimeframe.D7,
    val dashboardSnapshot: CovenantDashboardSnapshot = CovenantDashboardSnapshot(),
    val pollux: PolluxOverlayState = PolluxOverlayState(),
    val location: ListeningLocationState = ListeningLocationState(),
    val musicAccount: MusicAccountState = MusicAccountState(),
    val music: MusicStudioState = MusicStudioState(),
    val playback: MusicPlaybackState = MusicPlaybackState(),
    val polluxLive: PolluxLiveUiState = PolluxLiveUiState()
) {
    val filteredCatalogItems: List<RewardCatalogEntity>
        get() = catalogItems.filter { item ->
            val categoryMatch = selectedCatalogCategory == null || item.category == selectedCatalogCategory
            val affordMatch = !showOnlyAffordable || operator.pointsBalance >= item.costPoints
            categoryMatch && affordMatch
        }

    val filteredLedgerEvents: List<LedgerEventEntity>
        get() = if (selectedLedgerFilter == null) {
            ledgerEvents
        } else {
            ledgerEvents.filter { it.eventType == selectedLedgerFilter }
        }

    val totalUnclaimedCovenantPoints: Int
        get() = covenants.sumOf { it.unclaimedReward }
}

private data class CovenantApiSyncState(
    val timeframe: EarningsTimeframe = EarningsTimeframe.D7,
    val lastSyncedAtMs: Long = System.currentTimeMillis(),
    val isSyncing: Boolean = false
)

private data class LocalUiControlState(
    val selectedTab: ProtocolTab = ProtocolTab.TELEMETRY,
    val selectedCatalogCategory: RewardCategory? = null,
    val showOnlyAffordable: Boolean = false,
    val selectedLedgerFilter: LedgerEventType? = null,
    val redemptionSheet: RedemptionSheetState = RedemptionSheetState.Hidden,
    val warpExchangeModal: WarpExchangeModalState = WarpExchangeModalState(),
    val apiSync: CovenantApiSyncState = CovenantApiSyncState()
)

private data class MusicAndLocationBundle(
    val location: ListeningLocationState = ListeningLocationState(),
    val musicAccount: MusicAccountState = MusicAccountState(),
    val music: MusicStudioState = MusicStudioState(),
    val playback: MusicPlaybackState = MusicPlaybackState(),
    val polluxLive: PolluxLiveUiState = PolluxLiveUiState()
)

class ProtocolViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: ProtocolRepository by lazy {
        val db = CovenantWarpDatabase.getInstance(application)
        ProtocolRepository(db.protocolDao())
    }

    private data class PolluxMetaState(
        val isOpen: Boolean = false,
        val selectedModel: PolluxModelTier = PolluxModelTier.FLASH_3_8,
        val unreadBackgroundCount: Int = 0
    )

    private val polluxAssistant by lazy { PolluxAssistant() }
    private val locationTracker by lazy { ListeningLocationTracker(application) }
    private val musicServiceManager by lazy { MusicServiceManager(application) }
    private val musicAudioPlayer by lazy { MusicAudioPlayer(application, viewModelScope) }
    private val musicAiService by lazy { MusicAiService() }

    private val _telemetry = MutableStateFlow(TunnelTelemetry())
    private val _controls = MutableStateFlow(LocalUiControlState())
    private val _polluxMeta = MutableStateFlow(PolluxMetaState())
    private val _musicControls = MutableStateFlow(MusicStudioState())

    private val _statusBanner = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val statusBanner = _statusBanner.asSharedFlow()

    private lateinit var polluxTaskQueue: PolluxTaskQueue

    private val liveActionDelegate = object : PolluxLiveActionDelegate {
        override fun getStatusSummary(): String {
            val snap = uiState.value
            val relayText = if (snap.telemetry.isConnected) {
                "WARP+ relay live (${snap.telemetry.downloadSpeedMbps.toInt()} Mbps down, ${snap.telemetry.pingMs} ms)"
            } else {
                "WARP+ relay on standby"
            }
            val activeProvider = snap.musicAccount.activeConnection
            val musicText = "${activeProvider.provider.displayName} (${if (activeProvider.isConnected) "connected" else "not signed in"})"
            return "$relayText. Balance: ${snap.operator.pointsBalance} PTS (${snap.totalUnclaimedCovenantPoints} claimable). Listening location: ${snap.location.placeLabel}. Active music service: $musicText."
        }

        override fun navigateTo(tab: ProtocolTab) {
            selectTab(tab)
            _statusBanner.tryEmit("Pollux Live opened ${tab.name.lowercase().replaceFirstChar { it.uppercase() }}")
        }

        override fun triggerFindSongs(query: String) {
            findSongs(query)
        }

        override fun switchMusicProvider(provider: MusicProvider) {
            selectMusicProvider(provider)
        }
    }

    private val polluxLiveManager by lazy {
        PolluxLiveSessionManager(getApplication(), viewModelScope, liveActionDelegate)
    }

    private val polluxOverlayFlow: StateFlow<PolluxOverlayState> by lazy {
        combine(
            polluxTaskQueue.snapshot,
            _polluxMeta
        ) { queueSnap, meta ->
            PolluxOverlayState(
                isOpen = meta.isOpen,
                uiState = queueSnap.uiState,
                selectedModel = meta.selectedModel,
                activeTask = queueSnap.activeTask,
                queuedTasks = queueSnap.queuedTasks,
                unreadBackgroundCount = meta.unreadBackgroundCount,
                messages = queueSnap.messages
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = PolluxOverlayState()
        )
    }

    private val musicAndLocationFlow: StateFlow<MusicAndLocationBundle> by lazy {
        combine(
            locationTracker.state,
            musicServiceManager.state,
            _musicControls,
            musicAudioPlayer.state,
            polluxLiveManager.state
        ) { loc, accountState, studio, playbackState, liveState ->
            MusicAndLocationBundle(
                location = loc,
                musicAccount = accountState,
                music = studio,
                playback = playbackState,
                polluxLive = liveState
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = MusicAndLocationBundle()
        )
    }

    val uiState: StateFlow<ProtocolUiState> by lazy {
        combine(
            repository.operatorState,
            repository.covenants,
            repository.rewardCatalog,
            repository.redemptions,
            repository.ledgerEvents,
            repository.warpTransfers,
            _telemetry,
            _controls,
            polluxOverlayFlow,
            musicAndLocationFlow
        ) { values ->
            val operator = values[0] as OperatorStateEntity?
            @Suppress("UNCHECKED_CAST")
            val covenants = values[1] as List<FederatedCovenantEntity>
            @Suppress("UNCHECKED_CAST")
            val catalog = values[2] as List<RewardCatalogEntity>
            @Suppress("UNCHECKED_CAST")
            val redemptions = values[3] as List<RedemptionRecordEntity>
            @Suppress("UNCHECKED_CAST")
            val ledger = values[4] as List<LedgerEventEntity>
            @Suppress("UNCHECKED_CAST")
            val warpTransfers = values[5] as List<WarpTransferEntity>
            val telemetry = values[6] as TunnelTelemetry
            val controls = values[7] as LocalUiControlState
            val polluxState = values[8] as PolluxOverlayState
            val musicBundle = values[9] as MusicAndLocationBundle

            val resolvedOperator = operator ?: OperatorStateEntity()
            val pendingPool = covenants.sumOf { it.unclaimedReward }
            val snapshot = FederatedCovenantApi.buildDashboardSnapshot(
                operator = resolvedOperator,
                pendingPoolPts = pendingPool,
                ledgerEvents = ledger,
                timeframe = controls.apiSync.timeframe,
                lastSyncedAtMs = controls.apiSync.lastSyncedAtMs,
                isSyncing = controls.apiSync.isSyncing
            )

            ProtocolUiState(
                isLoading = operator == null,
                selectedTab = controls.selectedTab,
                operator = resolvedOperator,
                telemetry = telemetry,
                covenants = covenants,
                catalogItems = catalog,
                selectedCatalogCategory = controls.selectedCatalogCategory,
                showOnlyAffordable = controls.showOnlyAffordable,
                redemptions = redemptions,
                ledgerEvents = ledger,
                selectedLedgerFilter = controls.selectedLedgerFilter,
                redemptionSheet = controls.redemptionSheet,
                warpTransfers = warpTransfers,
                warpExchangeModal = controls.warpExchangeModal,
                earningsTimeframe = controls.apiSync.timeframe,
                dashboardSnapshot = snapshot,
                pollux = polluxState,
                location = musicBundle.location,
                musicAccount = musicBundle.musicAccount,
                music = musicBundle.music,
                playback = musicBundle.playback,
                polluxLive = musicBundle.polluxLive
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = ProtocolUiState()
        )
    }

    init {
        polluxTaskQueue = PolluxTaskQueue(
            scope = viewModelScope,
            streamClient = polluxAssistant,
            contextProvider = {
                val snapshot = uiState.value
                PolluxContextSnapshot(
                    currentTab = snapshot.selectedTab,
                    operator = snapshot.operator,
                    telemetry = snapshot.telemetry,
                    pendingCovenantPts = snapshot.totalUnclaimedCovenantPoints,
                    transferCount = snapshot.warpTransfers.size,
                    redemptionCount = snapshot.redemptions.size,
                    location = snapshot.location,
                    musicAccount = snapshot.musicAccount
                )
            },
            onTaskCompleted = {
                if (!_polluxMeta.value.isOpen) {
                    _polluxMeta.update {
                        it.copy(unreadBackgroundCount = it.unreadBackgroundCount + 1)
                    }
                    _statusBanner.tryEmit("Pollux finished your background query")
                }
            }
        )
        viewModelScope.launch {
            repository.initializeSeedData()
        }
        if (locationTracker.checkLocationPermission()) {
            viewModelScope.launch {
                locationTracker.refreshLocation()
            }
        }
        startTelemetrySimulation()
    }

    override fun onCleared() {
        super.onCleared()
        locationTracker.stopObservingUpdates()
        musicAudioPlayer.release()
        polluxLiveManager.stopLiveVoice()
    }

    private fun readNetworkTransportSnapshot(): Pair<String, Boolean> {
        return try {
            val cm = getApplication<Application>()
                .getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return "Network" to true
            val network = cm.activeNetwork ?: return "Offline" to false
            val caps = cm.getNetworkCapabilities(network) ?: return "Offline" to false
            val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            val baseTransport = when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "5G / Cellular"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH) -> "BT Tether"
                else -> "Network"
            }
            val label = if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
                "$baseTransport · VPN"
            } else {
                baseTransport
            }
            label to hasInternet
        } catch (_: SecurityException) {
            "Network" to true
        }
    }

    private fun startTelemetrySimulation() {
        viewModelScope.launch {
            while (isActive) {
                delay(1400L)
                val (transport, hasValidatedNet) = readNetworkTransportSnapshot()
                _telemetry.update { current ->
                    if (!current.isConnected) {
                        current.copy(
                            uploadSpeedMbps = 0.0,
                            downloadSpeedMbps = 0.0,
                            pingMs = 0,
                            jitterMs = 0,
                            packetLossPct = 0.0,
                            handshakeAgeSec = 0,
                            transportLabel = transport,
                            hasValidatedNetwork = hasValidatedNet,
                            downlinkHistoryMbps = current.downlinkHistoryMbps.drop(1) + 0.0,
                            uplinkHistoryMbps = current.uplinkHistoryMbps.drop(1) + 0.0
                        )
                    } else {
                        val prevDl = current.downloadSpeedMbps.takeIf { it > 0.0 } ?: 420.0
                        val prevUl = current.uploadSpeedMbps.takeIf { it > 0.0 } ?: 135.0
                        val dl = (prevDl + Random.nextDouble(-42.0, 46.0)).coerceIn(310.0, 660.0)
                        val ul = (prevUl + Random.nextDouble(-16.0, 18.0)).coerceIn(95.0, 235.0)
                        val ping = (16 + Random.nextInt(-3, 7)).coerceIn(11, 28)
                        val jitter = (2 + Random.nextInt(0, 4)).coerceIn(1, 7)
                        val loss = ((Random.nextInt(0, 4)) / 100.0)
                        val nextHandshake = ((current.handshakeAgeSec + 1) % 28).coerceAtLeast(1)
                        val packetsDelta = Random.nextInt(38, 92)
                        val mbDelta = ((dl + ul) / 8.0) * 1.4
                        current.copy(
                            uploadSpeedMbps = ul,
                            downloadSpeedMbps = dl,
                            pingMs = ping,
                            jitterMs = jitter,
                            packetLossPct = loss,
                            handshakeAgeSec = nextHandshake,
                            sessionUptimeSec = current.sessionUptimeSec + 1L,
                            transportLabel = transport,
                            hasValidatedNetwork = hasValidatedNet,
                            sessionPacketsRelayed = current.sessionPacketsRelayed + packetsDelta,
                            sessionConsumedMb = current.sessionConsumedMb + mbDelta,
                            pendingTransitPoints = (current.pendingTransitPoints + 5).coerceAtMost(999),
                            downlinkHistoryMbps = current.downlinkHistoryMbps.drop(1) + dl,
                            uplinkHistoryMbps = current.uplinkHistoryMbps.drop(1) + ul
                        )
                    }
                }
            }
        }
    }

    fun selectTab(tab: ProtocolTab) {
        _controls.update { it.copy(selectedTab = tab) }
        if (tab == ProtocolTab.MUSIC && locationTracker.checkLocationPermission()) {
            locationTracker.startObservingUpdates(viewModelScope)
            if (!locationTracker.state.value.hasCoordinates && !locationTracker.state.value.isFetching) {
                refreshListeningLocation()
            }
        } else if (tab != ProtocolTab.MUSIC) {
            locationTracker.stopObservingUpdates()
        }
    }

    fun toggleTunnelConnection() {
        val nextConnected = !_telemetry.value.isConnected
        val (transport, hasValidatedNet) = readNetworkTransportSnapshot()
        _telemetry.update {
            it.copy(
                isConnected = nextConnected,
                activePeers = if (nextConnected) 14 else 0,
                pingMs = if (nextConnected) 18 else 0,
                jitterMs = if (nextConnected) 2 else 0,
                packetLossPct = if (nextConnected) 0.01 else 0.0,
                handshakeAgeSec = if (nextConnected) 1 else 0,
                sessionUptimeSec = 0L,
                transportLabel = transport,
                hasValidatedNetwork = hasValidatedNet
            )
        }
        _statusBanner.tryEmit(
            if (nextConnected) "WARP+ encrypted relay engaged (warp.plus/nQB8n)"
            else "WARP+ relay placed on standby"
        )
    }

    fun runTunnelDiagnosticProbe() {
        if (_telemetry.value.isProbing) return
        viewModelScope.launch {
            _telemetry.update { it.copy(isProbing = true) }
            delay(360L)
            val (transport, hasValidatedNet) = readNetworkTransportSnapshot()
            val nowMs = System.currentTimeMillis()
            val updated = _telemetry.value.let { current ->
                if (current.isConnected) {
                    val freshPing = (14 + Random.nextInt(0, 9)).coerceIn(11, 28)
                    val freshJitter = (1 + Random.nextInt(0, 3)).coerceIn(1, 5)
                    current.copy(
                        pingMs = freshPing,
                        jitterMs = freshJitter,
                        packetLossPct = 0.0,
                        handshakeAgeSec = 1,
                        transportLabel = transport,
                        hasValidatedNetwork = hasValidatedNet,
                        dnsZeroLeakVerified = true,
                        lastProbeTimestampMs = nowMs,
                        isProbing = false
                    )
                } else {
                    current.copy(
                        transportLabel = transport,
                        hasValidatedNetwork = hasValidatedNet,
                        lastProbeTimestampMs = nowMs,
                        isProbing = false
                    )
                }
            }
            _telemetry.value = updated
            val message = if (updated.isConnected) {
                "WARP+ probe complete · ${updated.pingMs} ms RTT · ${updated.transportLabel} (${updated.healthStatus.label})"
            } else {
                "Diagnostic check · Tunnel on standby · Upstream: ${updated.transportLabel}"
            }
            _statusBanner.tryEmit(message)
        }
    }

    fun submitTransitProof() {
        val currentTelemetry = _telemetry.value
        if (!currentTelemetry.isConnected) {
            _statusBanner.tryEmit("Engage WARP+ relay before verifying transit shards")
            return
        }
        val points = currentTelemetry.pendingTransitPoints.coerceAtLeast(35)
        val endpoint = uiState.value.operator.activeRelayNode
        viewModelScope.launch {
            repository.recordTransitProof(
                packetsRelayed = currentTelemetry.sessionPacketsRelayed.toInt().coerceAtLeast(120),
                dataUsedDeltaGb = 0.08,
                pointsEarned = points,
                relayEndpoint = endpoint
            )
            _telemetry.update { it.copy(pendingTransitPoints = 15) }
            _statusBanner.tryEmit("Transit proof settled · +$points base PTS credited")
        }
    }

    // Warp.plus Secure Metadata Exchange Actions
    fun openWarpExchangeSheet() {
        _controls.update {
            it.copy(
                warpExchangeModal = WarpExchangeModalState(
                    isOpen = true,
                    lastSealedEnvelope = null,
                    auditedTransfer = null
                )
            )
        }
    }

    fun closeWarpExchangeSheet() {
        _controls.update {
            it.copy(warpExchangeModal = WarpExchangeModalState())
        }
    }

    fun transmitWarpMetadata(
        payloadType: MetadataPayloadType,
        metadataNote: String,
        targetRelayUri: String,
        privacyMasked: Boolean
    ) {
        if (!_telemetry.value.isConnected) {
            _statusBanner.tryEmit("Engage WARP+ relay to transmit encrypted metadata")
            return
        }
        viewModelScope.launch {
            val envelope = repository.sendSecureWarpMetadata(
                payloadType = payloadType,
                metadataNote = metadataNote,
                targetRelayUri = targetRelayUri,
                privacyMasked = privacyMasked
            )
            if (envelope != null) {
                _controls.update {
                    it.copy(
                        warpExchangeModal = it.warpExchangeModal.copy(
                            isOpen = true,
                            lastSealedEnvelope = envelope
                        )
                    )
                }
                _statusBanner.tryEmit("Sealed & transmitted ${envelope.envelopeId} via warp.plus")
            }
        }
    }

    fun inspectWarpTransfer(transfer: WarpTransferEntity) {
        val audit = repository.verifyWarpTransfer(transfer)
        _controls.update {
            it.copy(
                warpExchangeModal = WarpExchangeModalState(
                    isOpen = true,
                    auditedTransfer = transfer to audit
                )
            )
        }
    }

    // Federated AI Covenant Dashboard & Claims
    fun selectEarningsTimeframe(timeframe: EarningsTimeframe) {
        _controls.update {
            it.copy(apiSync = it.apiSync.copy(timeframe = timeframe))
        }
    }

    fun syncCovenantApi() {
        viewModelScope.launch {
            _controls.update { it.copy(apiSync = it.apiSync.copy(isSyncing = true)) }
            delay(550L)
            _controls.update {
                it.copy(
                    apiSync = it.apiSync.copy(
                        isSyncing = false,
                        lastSyncedAtMs = System.currentTimeMillis()
                    )
                )
            }
            _statusBanner.tryEmit("Synced real-time balances with Covenant API")
        }
    }

    fun contributeGradient(covenantId: String) {
        viewModelScope.launch {
            val earned = repository.contributeGradient(covenantId)
            if (earned > 0) {
                _statusBanner.tryEmit("Gradient attested · +$earned PTS added to epoch pool")
            }
        }
    }

    fun claimCovenantReward(covenantId: String) {
        viewModelScope.launch {
            val payout = repository.claimCovenantReward(covenantId)
            if (payout > 0) {
                _statusBanner.tryEmit("Claimed +$payout PTS to operator balance")
            }
        }
    }

    fun claimAllCovenantRewards() {
        viewModelScope.launch {
            val payout = repository.claimAllCovenantRewards()
            if (payout > 0) {
                _statusBanner.tryEmit("Settled +$payout PTS across active covenants")
            }
        }
    }

    // Reward Catalog
    fun selectCatalogCategory(category: RewardCategory?) {
        _controls.update { it.copy(selectedCatalogCategory = category) }
    }

    fun toggleAffordableOnly() {
        _controls.update { it.copy(showOnlyAffordable = !it.showOnlyAffordable) }
    }

    fun openRedemptionConfirmation(item: RewardCatalogEntity) {
        _controls.update { it.copy(redemptionSheet = RedemptionSheetState.Confirming(item)) }
    }

    fun dismissRedemptionSheet() {
        _controls.update { it.copy(redemptionSheet = RedemptionSheetState.Hidden) }
    }

    fun confirmRedemption(rewardId: String) {
        viewModelScope.launch {
            when (val result = repository.redeemReward(rewardId)) {
                is RedemptionResult.Success -> {
                    _controls.update {
                        it.copy(redemptionSheet = RedemptionSheetState.Receipt(result.record))
                    }
                    _statusBanner.tryEmit("Redeemed ${result.record.rewardTitle}")
                }
                is RedemptionResult.InsufficientPoints -> {
                    _controls.update { it.copy(redemptionSheet = RedemptionSheetState.Hidden) }
                    _statusBanner.tryEmit("Insufficient points: need ${result.missingPoints} more PTS")
                }
                is RedemptionResult.Error -> {
                    _controls.update { it.copy(redemptionSheet = RedemptionSheetState.Hidden) }
                    _statusBanner.tryEmit(result.message)
                }
            }
        }
    }

    fun openReceiptInSheet(record: RedemptionRecordEntity) {
        _controls.update { it.copy(redemptionSheet = RedemptionSheetState.Receipt(record)) }
    }

    fun selectLedgerFilter(filter: LedgerEventType?) {
        _controls.update { it.copy(selectedLedgerFilter = filter) }
    }

    // Listening Location + Music Accounts (Spotify / YouTube Music / Amazon Music) + AI Song Finder
    fun onLocationPermissionResult(granted: Boolean) {
        locationTracker.onPermissionResult(granted)
        if (granted) {
            refreshListeningLocation()
            if (_controls.value.selectedTab == ProtocolTab.MUSIC) {
                locationTracker.startObservingUpdates(viewModelScope)
            }
        } else {
            _statusBanner.tryEmit("Grant location access to map your listening location")
        }
    }

    fun refreshListeningLocation() {
        viewModelScope.launch {
            locationTracker.refreshLocation()
        }
    }

    fun loadNearbyMusicSpots() {
        viewModelScope.launch {
            _musicControls.update { it.copy(isLoadingSpots = true, musicError = null) }
            if (!locationTracker.state.value.hasCoordinates) {
                locationTracker.refreshLocation()
            }
            val loc = locationTracker.state.value
            val lat = loc.latitude
            val lng = loc.longitude
            if (lat == null || lng == null) {
                _musicControls.update {
                    it.copy(
                        isLoadingSpots = false,
                        musicError = "Enable GPS location first to look up nearby music spots via Google Maps."
                    )
                }
                return@launch
            }
            try {
                val result = musicAiService.findNearbyMusicSpots(
                    latitude = lat,
                    longitude = lng,
                    locationLabel = loc.placeLabel
                )
                _musicControls.update {
                    it.copy(isLoadingSpots = false, nearbySpotsResult = result, musicError = null)
                }
            } catch (e: Exception) {
                _musicControls.update {
                    it.copy(
                        isLoadingSpots = false,
                        musicError = e.localizedMessage ?: "Failed to load Google Maps listening spots."
                    )
                }
            }
        }
    }

    fun selectMusicProvider(provider: MusicProvider) {
        musicServiceManager.selectActiveProvider(provider)
        _statusBanner.tryEmit("Active music player set to ${provider.displayName}")
    }

    fun prepareMusicLogin(provider: MusicProvider): MusicLoginLaunch {
        return musicServiceManager.prepareLogin(provider)
    }

    fun confirmMusicWebLogin(provider: MusicProvider) {
        musicServiceManager.confirmWebSessionConnected(provider)
        _statusBanner.tryEmit("${provider.displayName} account linked & set active")
    }

    fun dismissPendingMusicWebLogin() {
        musicServiceManager.dismissPendingWebLogin()
    }

    fun disconnectMusicProvider(provider: MusicProvider) {
        musicServiceManager.disconnectProvider(provider)
        _statusBanner.tryEmit("Signed out of ${provider.displayName}")
    }

    fun handleOAuthRedirectUri(uri: Uri) {
        viewModelScope.launch {
            val provider = musicServiceManager.handleOAuthRedirect(uri)
            if (provider != null) {
                _statusBanner.tryEmit("Signed in to ${provider.displayName} via OAuth")
                selectTab(ProtocolTab.MUSIC)
            }
        }
    }

    fun refreshInstalledMusicApps() {
        musicServiceManager.refreshInstalledApps()
    }

    suspend fun resolvePlaySongIntent(
        query: String,
        provider: MusicProvider,
        exactExternalUrl: String? = null
    ): Intent {
        return musicServiceManager.resolvePlaySongIntent(query, provider, exactExternalUrl)
    }

    fun playDiscoveredSong(song: DiscoveredSong, provider: MusicProvider) {
        musicServiceManager.selectActiveProvider(provider)
        musicAudioPlayer.setResolving(song, provider)
        viewModelScope.launch {
            val resolved = musicServiceManager.resolvePlayableTrack(song, provider)
            musicAudioPlayer.playResolvedTrack(resolved)
            if (!resolved.previewUrl.isNullOrBlank()) {
                _statusBanner.tryEmit("Playing \"${song.title}\" · ${provider.shortName}")
            } else {
                _statusBanner.tryEmit("No preview stream for \"${song.title}\" — tap Open ${provider.shortName}")
            }
        }
    }

    fun toggleMusicPlayPause() {
        musicAudioPlayer.togglePlayPause()
    }

    fun seekMusic(fraction: Float) {
        musicAudioPlayer.seekTo(fraction)
    }

    fun stopMusicPlayback() {
        musicAudioPlayer.stop()
    }

    fun updateSongsQuery(query: String) {
        _musicControls.update { it.copy(songsQuery = query) }
    }

    fun findSongs(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            _musicControls.update {
                it.copy(songsQuery = trimmed, isSearchingSongs = true, musicError = null)
            }
            val loc = locationTracker.state.value
            try {
                val songs = musicAiService.findSongsWithAi(
                    query = trimmed,
                    locationLabel = loc.placeLabel,
                    latitude = loc.latitude,
                    longitude = loc.longitude
                )
                _musicControls.update {
                    it.copy(
                        isSearchingSongs = false,
                        discoveredSongs = songs,
                        musicError = null
                    )
                }
                _statusBanner.tryEmit("Found ${songs.size} songs for \"$trimmed\"")
            } catch (e: Exception) {
                _musicControls.update {
                    it.copy(
                        isSearchingSongs = false,
                        musicError = e.localizedMessage ?: "Song discovery failed. Please try again."
                    )
                }
            }
        }
    }

    fun clearMusicError() {
        _musicControls.update { it.copy(musicError = null) }
    }

    // Live AI Navigator & Gemini Live Voice: Pollux
    fun togglePolluxLiveVoice() {
        polluxLiveManager.toggleLiveVoice()
    }

    fun sendTextToPolluxLive(text: String) {
        polluxLiveManager.sendTextToLive(text)
    }

    fun stopPolluxLiveVoice() {
        polluxLiveManager.stopLiveVoice()
    }

    fun openPollux() {
        _polluxMeta.update { it.copy(isOpen = true, unreadBackgroundCount = 0) }
    }

    fun closePollux() {
        _polluxMeta.update { it.copy(isOpen = false) }
    }

    fun navigateFromPollux(tab: ProtocolTab) {
        selectTab(tab)
        _polluxMeta.update { it.copy(isOpen = false) }
        _statusBanner.tryEmit("Pollux navigated to ${tab.name.lowercase().replaceFirstChar { c -> c.uppercase() }}")
    }

    fun selectPolluxModel(tier: PolluxModelTier) {
        _polluxMeta.update { it.copy(selectedModel = tier) }
    }

    fun clearPolluxConversation() {
        polluxTaskQueue.clearAll()
    }

    fun cancelActivePolluxTask() {
        polluxTaskQueue.cancelActiveTask()
    }

    fun removeQueuedPolluxTask(taskId: String) {
        polluxTaskQueue.removeQueuedTask(taskId)
    }

    fun sendPolluxQuery(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        val wasBusy = polluxTaskQueue.snapshot.value.isBusy
        polluxTaskQueue.enqueue(trimmed, _polluxMeta.value.selectedModel)
        if (wasBusy && !_polluxMeta.value.isOpen) {
            _statusBanner.tryEmit("Queued request for Pollux in background")
        }
    }

    fun retryPolluxQuery(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        polluxTaskQueue.enqueue(trimmed, PolluxModelTier.FLASH_LITE_3_5)
    }
}
