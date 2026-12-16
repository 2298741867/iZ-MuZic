package com.izmuzic.app

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Redeem
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Redeem
import androidx.compose.material.icons.outlined.Sensors
import androidx.compose.material.icons.outlined.VpnKey
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.izmuzic.app.music.MusicProvider
import com.izmuzic.app.telemetry.TelemetryManager
import com.izmuzic.app.ui.ProtocolTab
import com.izmuzic.app.ui.ProtocolViewModel
import com.izmuzic.app.ui.components.PolluxLiveDock
import com.izmuzic.app.ui.components.PolluxNavigatorSheet
import com.izmuzic.app.ui.components.ProtocolTopHud
import com.izmuzic.app.ui.components.WarpExchangeBottomSheet
import com.izmuzic.app.ui.screens.CatalogScreen
import com.izmuzic.app.ui.screens.CovenantsScreen
import com.izmuzic.app.ui.screens.LedgerScreen
import com.izmuzic.app.ui.screens.MusicLocationScreen
import com.izmuzic.app.ui.screens.RedemptionBottomSheetHost
import com.izmuzic.app.ui.screens.TelemetryScreen
import com.izmuzic.app.ui.theme.AbyssVoid
import com.izmuzic.app.ui.theme.CovenantWarpTheme
import com.izmuzic.app.ui.theme.CyberAmber
import com.izmuzic.app.ui.theme.CyberSlate
import com.izmuzic.app.ui.theme.DeepSlate
import com.izmuzic.app.ui.theme.ElectricCyan
import com.izmuzic.app.ui.theme.TextPrimary
import com.izmuzic.app.ui.theme.TextSecondary
import com.izmuzic.app.util.configureAppCheck
import com.synchrostream.app.ui.screens.SynchroStreamEmbeddedHub
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val pendingOAuthRedirect = mutableStateOf<Uri?>(null)
    private val pendingShortcutTarget = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before UI or ViewModels
        configureAppCheck(this, intent)
        TelemetryManager.recordAppStart("MainActivity")
        captureLaunchIntent(intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        setContent {
            CovenantWarpTheme {
                CovenantWarpApp(
                    oauthRedirectUri = pendingOAuthRedirect.value,
                    onOAuthRedirectHandled = { pendingOAuthRedirect.value = null },
                    shortcutTarget = pendingShortcutTarget.value,
                    onShortcutHandled = { pendingShortcutTarget.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        configureAppCheck(this, intent)
        captureLaunchIntent(intent)
    }

    private fun captureLaunchIntent(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme != "covenantwarp") return
        when (data.host) {
            "oauth" -> pendingOAuthRedirect.value = data
            "shortcut" -> pendingShortcutTarget.value = data.lastPathSegment
        }
    }
}

private data class NavDestination(
    val tab: ProtocolTab,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val Destinations = listOf(
    NavDestination(
        tab = ProtocolTab.TELEMETRY,
        labelRes = R.string.nav_telemetry,
        selectedIcon = Icons.Filled.Sensors,
        unselectedIcon = Icons.Outlined.Sensors
    ),
    NavDestination(
        tab = ProtocolTab.COVENANTS,
        labelRes = R.string.nav_covenants,
        selectedIcon = Icons.Filled.Hub,
        unselectedIcon = Icons.Outlined.Hub
    ),
    NavDestination(
        tab = ProtocolTab.MUSIC,
        labelRes = R.string.nav_music,
        selectedIcon = Icons.Filled.LibraryMusic,
        unselectedIcon = Icons.Outlined.LibraryMusic
    ),
    NavDestination(
        tab = ProtocolTab.SYNCHRO,
        labelRes = R.string.nav_synchro,
        selectedIcon = Icons.Filled.VpnKey,
        unselectedIcon = Icons.Outlined.VpnKey
    ),
    NavDestination(
        tab = ProtocolTab.CATALOG,
        labelRes = R.string.nav_catalog,
        selectedIcon = Icons.Filled.Redeem,
        unselectedIcon = Icons.Outlined.Redeem
    ),
    NavDestination(
        tab = ProtocolTab.LEDGER,
        labelRes = R.string.nav_ledger,
        selectedIcon = Icons.AutoMirrored.Filled.ReceiptLong,
        unselectedIcon = Icons.AutoMirrored.Outlined.ReceiptLong
    )
)

@Composable
fun CovenantWarpApp(
    oauthRedirectUri: Uri? = null,
    onOAuthRedirectHandled: () -> Unit = {},
    shortcutTarget: String? = null,
    onShortcutHandled: () -> Unit = {},
    viewModel: ProtocolViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(oauthRedirectUri) {
        if (oauthRedirectUri != null) {
            viewModel.handleOAuthRedirectUri(oauthRedirectUri)
            onOAuthRedirectHandled()
        }
    }

    LaunchedEffect(shortcutTarget) {
        when (shortcutTarget) {
            "pollux" -> viewModel.openPollux()
            "music" -> viewModel.selectTab(ProtocolTab.MUSIC)
            "synchro" -> viewModel.selectTab(ProtocolTab.SYNCHRO)
            "covenants" -> viewModel.selectTab(ProtocolTab.COVENANTS)
            "telemetry" -> viewModel.selectTab(ProtocolTab.TELEMETRY)
        }
        if (shortcutTarget != null) {
            onShortcutHandled()
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshInstalledMusicApps()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        viewModel.statusBanner.collect { message ->
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }

    BackHandler(enabled = uiState.selectedTab != ProtocolTab.TELEMETRY) {
        viewModel.selectTab(ProtocolTab.TELEMETRY)
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(AbyssVoid)
    ) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = AbyssVoid,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                ProtocolTopHud(
                    operator = uiState.operator,
                    isTunnelConnected = uiState.telemetry.isConnected
                )
            },
            snackbarHost = {
                SnackbarHost(hostState = snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = CyberSlate,
                        contentColor = TextPrimary,
                        actionColor = ElectricCyan
                    )
                }
            },
            bottomBar = {
                if (!useRail) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(AbyssVoid)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            PolluxLiveDock(
                                polluxState = uiState.pollux,
                                polluxLive = uiState.polluxLive,
                                location = uiState.location,
                                musicAccount = uiState.musicAccount,
                                playback = uiState.playback,
                                onOpenSheet = viewModel::openPollux,
                                onToggleLiveVoice = viewModel::togglePolluxLiveVoice,
                                onSendLiveText = viewModel::sendTextToPolluxLive,
                                onToggleMusicPlayPause = viewModel::toggleMusicPlayPause,
                                onStopMusic = viewModel::stopMusicPlayback,
                                onOpenMusicLocation = { viewModel.selectTab(ProtocolTab.MUSIC) }
                            )
                        }

                        NavigationBar(
                            containerColor = DeepSlate,
                            contentColor = TextPrimary,
                            windowInsets = WindowInsets.navigationBars
                        ) {
                            Destinations.forEach { dest ->
                                val selected = uiState.selectedTab == dest.tab
                                val hasBadge = dest.tab == ProtocolTab.COVENANTS &&
                                    uiState.totalUnclaimedCovenantPoints > 0

                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { viewModel.selectTab(dest.tab) },
                                    icon = {
                                        BadgedBox(
                                            badge = {
                                                if (hasBadge) {
                                                    Badge(containerColor = CyberAmber)
                                                }
                                            }
                                        ) {
                                            Icon(
                                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = stringResource(dest.labelRes)
                                            )
                                        }
                                    },
                                    label = {
                                        Text(
                                            text = stringResource(dest.labelRes),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = ElectricCyan,
                                        selectedTextColor = ElectricCyan,
                                        indicatorColor = ElectricCyan.copy(alpha = 0.14f),
                                        unselectedIconColor = TextSecondary,
                                        unselectedTextColor = TextSecondary
                                    ),
                                    modifier = Modifier.testTag("nav_${dest.tab.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        modifier = Modifier.fillMaxHeight(),
                        containerColor = DeepSlate,
                        contentColor = TextPrimary
                    ) {
                        Destinations.forEach { dest ->
                            val selected = uiState.selectedTab == dest.tab
                            val hasBadge = dest.tab == ProtocolTab.COVENANTS &&
                                uiState.totalUnclaimedCovenantPoints > 0

                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(dest.tab) },
                                icon = {
                                    BadgedBox(
                                        badge = {
                                            if (hasBadge) {
                                                Badge(containerColor = CyberAmber)
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = stringResource(dest.labelRes)
                                        )
                                    }
                                },
                                label = {
                                    Text(
                                        text = stringResource(dest.labelRes),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = ElectricCyan,
                                    selectedTextColor = ElectricCyan,
                                    indicatorColor = ElectricCyan.copy(alpha = 0.14f),
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                ),
                                modifier = Modifier.testTag("rail_${dest.tab.name.lowercase()}")
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        Crossfade(
                            targetState = uiState.selectedTab,
                            animationSpec = tween(220),
                            label = "tab_crossfade"
                        ) { tab ->
                            when (tab) {
                                ProtocolTab.TELEMETRY -> TelemetryScreen(
                                    operator = uiState.operator,
                                    telemetry = uiState.telemetry,
                                    warpTransfers = uiState.warpTransfers,
                                    onToggleTunnel = viewModel::toggleTunnelConnection,
                                    onRunTunnelDiagnostic = viewModel::runTunnelDiagnosticProbe,
                                    onSubmitTransitProof = viewModel::submitTransitProof,
                                    onOpenWarpExchange = viewModel::openWarpExchangeSheet,
                                    onInspectWarpTransfer = viewModel::inspectWarpTransfer,
                                    onNavigateToCatalog = { viewModel.selectTab(ProtocolTab.CATALOG) }
                                )

                                ProtocolTab.COVENANTS -> CovenantsScreen(
                                    operator = uiState.operator,
                                    covenants = uiState.covenants,
                                    dashboardSnapshot = uiState.dashboardSnapshot,
                                    selectedTimeframe = uiState.earningsTimeframe,
                                    onSelectTimeframe = viewModel::selectEarningsTimeframe,
                                    onSyncApi = viewModel::syncCovenantApi,
                                    onContributeGradient = viewModel::contributeGradient,
                                    onClaimCovenant = viewModel::claimCovenantReward,
                                    onClaimAll = viewModel::claimAllCovenantRewards
                                )

                                ProtocolTab.MUSIC -> MusicLocationScreen(
                                    location = uiState.location,
                                    musicAccount = uiState.musicAccount,
                                    music = uiState.music,
                                    playback = uiState.playback,
                                    onLocationPermissionResult = viewModel::onLocationPermissionResult,
                                    onRefreshLocation = viewModel::refreshListeningLocation,
                                    onLoadNearbySpots = viewModel::loadNearbyMusicSpots,
                                    onSelectProvider = viewModel::selectMusicProvider,
                                    onLoginProvider = { provider ->
                                        val launch = viewModel.prepareMusicLogin(provider)
                                        try {
                                            context.startActivity(launch.intent)
                                        } catch (_: ActivityNotFoundException) {
                                            try {
                                                context.startActivity(
                                                    Intent(Intent.ACTION_VIEW, Uri.parse(provider.loginWebUrl))
                                                )
                                            } catch (_: ActivityNotFoundException) {
                                                coroutineScope.launch {
                                                    snackbarHostState.showSnackbar(
                                                        "No browser or ${provider.displayName} app available"
                                                    )
                                                }
                                            }
                                        }
                                    },
                                    onConfirmWebLogin = viewModel::confirmMusicWebLogin,
                                    onDismissPendingWebLogin = viewModel::dismissPendingMusicWebLogin,
                                    onDisconnectProvider = viewModel::disconnectMusicProvider,
                                    onOpenProviderApp = { provider ->
                                        val appIntent = context.packageManager
                                            .getLaunchIntentForPackage(provider.packageName)
                                            ?: Intent(Intent.ACTION_VIEW, Uri.parse(provider.homeWebUrl))
                                        try {
                                            context.startActivity(appIntent)
                                        } catch (_: ActivityNotFoundException) {
                                            coroutineScope.launch {
                                                snackbarHostState.showSnackbar(
                                                    "Could not open ${provider.displayName}"
                                                )
                                            }
                                        }
                                    },
                                    onSongsQueryChange = viewModel::updateSongsQuery,
                                    onFindSongs = viewModel::findSongs,
                                    onPlaySongOnProvider = { song, provider ->
                                        viewModel.playDiscoveredSong(song, provider)
                                    },
                                    onTogglePlayPause = viewModel::toggleMusicPlayPause,
                                    onSeekMusic = viewModel::seekMusic,
                                    onStopPlayback = viewModel::stopMusicPlayback,
                                    onOpenTrackExternal = { query, provider, exactUrl ->
                                        coroutineScope.launch {
                                            val playIntent = viewModel.resolvePlaySongIntent(
                                                query = query,
                                                provider = provider,
                                                exactExternalUrl = exactUrl
                                            )
                                            try {
                                                context.startActivity(playIntent)
                                            } catch (_: ActivityNotFoundException) {
                                                val fallbackUrl = provider.searchWebPrefix +
                                                    Uri.encode(query)
                                                try {
                                                    context.startActivity(
                                                        Intent(Intent.ACTION_VIEW, Uri.parse(fallbackUrl))
                                                    )
                                                } catch (_: ActivityNotFoundException) {
                                                    snackbarHostState.showSnackbar(
                                                        "Could not open ${provider.displayName}"
                                                    )
                                                }
                                            }
                                        }
                                    },
                                    onClearError = viewModel::clearMusicError
                                )

                                ProtocolTab.SYNCHRO -> SynchroStreamEmbeddedHub()

                                ProtocolTab.CATALOG -> CatalogScreen(
                                    operator = uiState.operator,
                                    catalogItems = uiState.filteredCatalogItems,
                                    selectedCategory = uiState.selectedCatalogCategory,
                                    showOnlyAffordable = uiState.showOnlyAffordable,
                                    redemptionCount = uiState.redemptions.size,
                                    onSelectCategory = viewModel::selectCatalogCategory,
                                    onToggleAffordable = viewModel::toggleAffordableOnly,
                                    onRedeemClick = viewModel::openRedemptionConfirmation
                                )

                                ProtocolTab.LEDGER -> LedgerScreen(
                                    events = uiState.filteredLedgerEvents,
                                    redemptions = uiState.redemptions,
                                    warpTransfers = uiState.warpTransfers,
                                    selectedFilter = uiState.selectedLedgerFilter,
                                    onSelectFilter = viewModel::selectLedgerFilter,
                                    onInspectRedemption = viewModel::openReceiptInSheet,
                                    onInspectWarpTransfer = viewModel::inspectWarpTransfer
                                )
                            }
                        }
                    }

                    if (useRail) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            PolluxLiveDock(
                                polluxState = uiState.pollux,
                                polluxLive = uiState.polluxLive,
                                location = uiState.location,
                                musicAccount = uiState.musicAccount,
                                playback = uiState.playback,
                                onOpenSheet = viewModel::openPollux,
                                onToggleLiveVoice = viewModel::togglePolluxLiveVoice,
                                onSendLiveText = viewModel::sendTextToPolluxLive,
                                onToggleMusicPlayPause = viewModel::toggleMusicPlayPause,
                                onStopMusic = viewModel::stopMusicPlayback,
                                onOpenMusicLocation = { viewModel.selectTab(ProtocolTab.MUSIC) }
                            )
                        }
                    }
                }
            }
        }

        RedemptionBottomSheetHost(
            sheetState = uiState.redemptionSheet,
            operatorBalance = uiState.operator.pointsBalance,
            onConfirmRedeem = viewModel::confirmRedemption,
            onDismiss = viewModel::dismissRedemptionSheet,
            onViewInLedger = {
                viewModel.dismissRedemptionSheet()
                viewModel.selectTab(ProtocolTab.LEDGER)
            }
        )

        WarpExchangeBottomSheet(
            modalState = uiState.warpExchangeModal,
            onTransmit = viewModel::transmitWarpMetadata,
            onDismiss = viewModel::closeWarpExchangeSheet
        )

        PolluxNavigatorSheet(
            polluxState = uiState.pollux,
            currentTab = uiState.selectedTab,
            locationLabel = uiState.location.placeLabel,
            activeMusicProvider = uiState.musicAccount.activeProvider,
            onSendQuery = viewModel::sendPolluxQuery,
            onRetryQuery = viewModel::retryPolluxQuery,
            onCancelActiveTask = viewModel::cancelActivePolluxTask,
            onRemoveQueuedTask = viewModel::removeQueuedPolluxTask,
            onSelectModel = viewModel::selectPolluxModel,
            onClearConversation = viewModel::clearPolluxConversation,
            onNavigateToTab = viewModel::navigateFromPollux,
            onTriggerFindSongs = { query ->
                viewModel.navigateFromPollux(ProtocolTab.MUSIC)
                viewModel.findSongs(query)
            },
            onDismiss = viewModel::closePollux
        )
    }
}
