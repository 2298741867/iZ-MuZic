package com.izmuzic.app.ui.screens

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.MusicVideo
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.izmuzic.app.BuildConfig
import com.izmuzic.app.location.ListeningLocationState
import com.izmuzic.app.music.DiscoveredSong
import com.izmuzic.app.music.MusicAccountState
import com.izmuzic.app.music.MusicAuthMode
import com.izmuzic.app.music.MusicPlaybackState
import com.izmuzic.app.music.MusicProvider
import com.izmuzic.app.music.MusicProviderConnection
import com.izmuzic.app.ui.MusicStudioState
import com.izmuzic.app.ui.theme.AbyssVoid
import com.izmuzic.app.ui.theme.CyberAmber
import com.izmuzic.app.ui.theme.CyberBorder
import com.izmuzic.app.ui.theme.CyberSlate
import com.izmuzic.app.ui.theme.DeepSlate
import com.izmuzic.app.ui.theme.ElectricCyan
import com.izmuzic.app.ui.theme.MatrixEmerald
import com.izmuzic.app.ui.theme.PulsarViolet
import com.izmuzic.app.ui.theme.PulsarVioletGlow
import com.izmuzic.app.ui.theme.SignalCrimson
import com.izmuzic.app.ui.theme.TextMuted
import com.izmuzic.app.ui.theme.TextPrimary
import com.izmuzic.app.ui.theme.TextSecondary
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.rememberCameraPositionState
import java.util.Locale
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun MusicLocationScreen(
    location: ListeningLocationState,
    musicAccount: MusicAccountState,
    music: MusicStudioState,
    playback: MusicPlaybackState,
    onLocationPermissionResult: (Boolean) -> Unit,
    onRefreshLocation: () -> Unit,
    onLoadNearbySpots: () -> Unit,
    onSelectProvider: (MusicProvider) -> Unit,
    onLoginProvider: (MusicProvider) -> Unit,
    onConfirmWebLogin: (MusicProvider) -> Unit,
    onDismissPendingWebLogin: () -> Unit,
    onDisconnectProvider: (MusicProvider) -> Unit,
    onOpenProviderApp: (MusicProvider) -> Unit,
    onSongsQueryChange: (String) -> Unit,
    onFindSongs: (String) -> Unit,
    onPlaySongOnProvider: (DiscoveredSong, MusicProvider) -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekMusic: (Float) -> Unit,
    onStopPlayback: () -> Unit,
    onOpenTrackExternal: (String, MusicProvider, String?) -> Unit,
    onClearError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = (grants[Manifest.permission.ACCESS_FINE_LOCATION] == true) ||
            (grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true)
        onLocationPermissionResult(granted)
    }

    val requestOrRefreshLocation: () -> Unit = {
        if (location.hasPermission) {
            onRefreshLocation()
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Error Banner
        if (!music.musicError.isNullOrBlank()) {
            item {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                        .testTag("music_error_banner"),
                    shape = RoundedCornerShape(14.dp),
                    color = SignalCrimson.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, SignalCrimson.copy(alpha = 0.55f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = music.musicError,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = onClearError,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Dismiss error",
                                tint = SignalCrimson
                            )
                        }
                    }
                }
            }
        }

        // Active In-App Now Playing Card (Audible Track Preview + Open Full Track)
        if (playback.hasTrack) {
            item {
                NowPlayingMusicCard(
                    playback = playback,
                    onTogglePlayPause = onTogglePlayPause,
                    onSeek = onSeekMusic,
                    onStop = onStopPlayback,
                    onOpenExternal = {
                        val song = playback.song ?: return@NowPlayingMusicCard
                        onOpenTrackExternal(
                            song.searchQuery,
                            playback.provider,
                            playback.externalTrackUrl
                        )
                    }
                )
            }
        }

        // Card 1: Streaming Accounts (Spotify / YouTube Music / Amazon Music)
        item {
            MusicAccountsCard(
                musicAccount = musicAccount,
                onSelectProvider = onSelectProvider,
                onLoginProvider = onLoginProvider,
                onConfirmWebLogin = onConfirmWebLogin,
                onDismissPendingWebLogin = onDismissPendingWebLogin,
                onDisconnectProvider = onDisconnectProvider,
                onOpenProviderApp = onOpenProviderApp
            )
        }

        // Card 2: Listening Location & Google Maps / Geospatial Radar
        item {
            ListeningLocationCard(
                location = location,
                music = music,
                onLocateClick = requestOrRefreshLocation,
                onOpenLocationSettings = {
                    runCatching {
                        context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                    }
                },
                onLoadNearbySpots = {
                    if (location.hasPermission) {
                        onLoadNearbySpots()
                    } else {
                        requestOrRefreshLocation()
                    }
                },
                onOpenExternalMaps = {
                    openExternalGoogleMaps(context, location)
                },
                onOpenSpotUri = { uri ->
                    openExternalUrl(context, uri)
                }
            )
        }

        // Card 3: Find Songs ("AI Music Finder")
        item {
            FindSongsCard(
                music = music,
                locationLabel = location.placeLabel,
                activeProvider = musicAccount.activeProvider,
                onQueryChange = onSongsQueryChange,
                onFindSongs = onFindSongs
            )
        }

        // Discovered Song Results (Play audible in-app audio immediately + open in Spotify / YT Music / Amazon Music)
        items(music.discoveredSongs, key = { it.id }) { song ->
            val isCurrentTrack = playback.song?.id == song.id
            DiscoveredSongCard(
                song = song,
                activeProvider = musicAccount.activeProvider,
                isCurrentTrack = isCurrentTrack,
                isPlayingCurrent = isCurrentTrack && playback.isPlaying,
                isBufferingCurrent = isCurrentTrack && (playback.isResolving || playback.isBuffering),
                onPlayOnProvider = { provider ->
                    if (isCurrentTrack && playback.provider == provider && playback.previewUrl != null) {
                        onTogglePlayPause()
                    } else {
                        onPlaySongOnProvider(song, provider)
                    }
                },
                onOpenExternalProvider = { provider ->
                    onOpenTrackExternal(
                        song.searchQuery,
                        provider,
                        if (isCurrentTrack && playback.provider == provider) playback.externalTrackUrl else null
                    )
                }
            )
        }

        item {
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun MusicAccountsCard(
    musicAccount: MusicAccountState,
    onSelectProvider: (MusicProvider) -> Unit,
    onLoginProvider: (MusicProvider) -> Unit,
    onConfirmWebLogin: (MusicProvider) -> Unit,
    onDismissPendingWebLogin: () -> Unit,
    onDisconnectProvider: (MusicProvider) -> Unit,
    onOpenProviderApp: (MusicProvider) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 600.dp)
            .testTag("music_accounts_card"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = DeepSlate),
        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        modifier = Modifier.size(40.dp),
                        shape = CircleShape,
                        color = PulsarViolet.copy(alpha = 0.18f),
                        border = BorderStroke(1.dp, PulsarVioletGlow.copy(alpha = 0.6f))
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.LibraryMusic,
                                contentDescription = "Streaming Services",
                                tint = PulsarVioletGlow,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "MUSIC ACCOUNTS",
                            style = MaterialTheme.typography.labelSmall,
                            color = PulsarVioletGlow,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Spotify · YouTube Music · Amazon Music",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (musicAccount.isExchangingToken) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = ElectricCyan
                    )
                }
            }

            Text(
                text = "Sign in to link your preferred streaming app. Songs discovered with AI open directly in your active music player.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )

            // Pending web/app login confirmation banner
            AnimatedVisibility(visible = musicAccount.pendingWebLoginProvider != null) {
                musicAccount.pendingWebLoginProvider?.let { pending ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ElectricCyan.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("music_pending_login_banner")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Finished signing into ${pending.displayName}?",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Confirm below to mark your ${pending.displayName} session as linked and active.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { onConfirmWebLogin(pending) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MatrixEmerald,
                                        contentColor = AbyssVoid
                                    ),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("music_confirm_web_login")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Link Session", style = MaterialTheme.typography.labelLarge)
                                }
                                OutlinedButton(
                                    onClick = onDismissPendingWebLogin,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, CyberBorder)
                                ) {
                                    Text("Cancel", color = TextSecondary, style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }
            }

            MusicProvider.entries.forEach { provider ->
                val connection = musicAccount.connections[provider]
                    ?: MusicProviderConnection(provider = provider)
                val isActive = musicAccount.activeProvider == provider

                MusicProviderRow(
                    connection = connection,
                    isActive = isActive,
                    onSelect = { onSelectProvider(provider) },
                    onLogin = { onLoginProvider(provider) },
                    onDisconnect = { onDisconnectProvider(provider) },
                    onOpenApp = { onOpenProviderApp(provider) }
                )
            }
        }
    }
}

@Composable
private fun MusicProviderRow(
    connection: MusicProviderConnection,
    isActive: Boolean,
    onSelect: () -> Unit,
    onLogin: () -> Unit,
    onDisconnect: () -> Unit,
    onOpenApp: () -> Unit
) {
    val provider = connection.provider
    val accent = providerAccentColor(provider)
    val icon = providerIcon(provider)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onSelect() }
            .testTag("music_provider_${provider.name.lowercase()}"),
        shape = RoundedCornerShape(14.dp),
        color = CyberSlate,
        border = BorderStroke(
            width = if (isActive) 1.5.dp else 1.dp,
            color = if (isActive) accent.copy(alpha = 0.85f) else CyberBorder
        )
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        modifier = Modifier.size(40.dp),
                        shape = RoundedCornerShape(10.dp),
                        color = accent.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.5f))
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = icon,
                                contentDescription = provider.displayName,
                                tint = accent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = provider.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            if (connection.isConnected) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = accent.copy(alpha = 0.18f),
                                    border = BorderStroke(1.dp, accent.copy(alpha = 0.5f))
                                ) {
                                    Text(
                                        text = if (connection.authMode == MusicAuthMode.OAUTH) "OAUTH" else "LINKED",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = accent,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }

                        val statusSubtitle = when {
                            connection.isConnected && !connection.accountLabel.isNullOrBlank() ->
                                connection.accountLabel
                            connection.isAppInstalled ->
                                "${provider.displayName} app installed · Tap Log in"
                            connection.hasOAuthConfigured ->
                                "OAuth 2.0 PKCE ready · Tap Log in"
                            else ->
                                "Official web sign-in · Tap Log in"
                        }
                        Text(
                            text = statusSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (connection.isConnected) TextPrimary else TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Active player selection pill
                Surface(
                    onClick = onSelect,
                    shape = RoundedCornerShape(8.dp),
                    color = if (isActive) accent.copy(alpha = 0.2f) else DeepSlate,
                    border = BorderStroke(1.dp, if (isActive) accent else CyberBorder),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("music_select_${provider.name.lowercase()}")
                ) {
                    Text(
                        text = if (isActive) "Active" else "Set Active",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isActive) accent else TextSecondary,
                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (connection.isConnected) {
                    Button(
                        onClick = onOpenApp,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accent,
                            contentColor = AbyssVoid
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("music_open_${provider.name.lowercase()}")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Open ${provider.shortName}", style = MaterialTheme.typography.labelLarge)
                    }

                    OutlinedButton(
                        onClick = onDisconnect,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, SignalCrimson.copy(alpha = 0.55f)),
                        modifier = Modifier.testTag("music_disconnect_${provider.name.lowercase()}")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Logout,
                            contentDescription = "Sign out of ${provider.displayName}",
                            tint = SignalCrimson,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Sign out", color = SignalCrimson, style = MaterialTheme.typography.labelMedium)
                    }
                } else {
                    Button(
                        onClick = onLogin,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accent,
                            contentColor = AbyssVoid
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("music_login_${provider.name.lowercase()}")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Login,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (connection.hasOAuthConfigured) {
                                "Sign in with ${provider.displayName} (OAuth)"
                            } else {
                                "Log in to ${provider.displayName}"
                            },
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    }
}

private fun providerAccentColor(provider: MusicProvider): Color = when (provider) {
    MusicProvider.SPOTIFY -> MatrixEmerald
    MusicProvider.YOUTUBE_MUSIC -> SignalCrimson
    MusicProvider.AMAZON_MUSIC -> ElectricCyan
}

private fun providerIcon(provider: MusicProvider): ImageVector = when (provider) {
    MusicProvider.SPOTIFY -> Icons.Filled.Headphones
    MusicProvider.YOUTUBE_MUSIC -> Icons.Filled.MusicVideo
    MusicProvider.AMAZON_MUSIC -> Icons.Filled.LibraryMusic
}

@Composable
private fun ListeningLocationCard(
    location: ListeningLocationState,
    music: MusicStudioState,
    onLocateClick: () -> Unit,
    onOpenLocationSettings: () -> Unit,
    onLoadNearbySpots: () -> Unit,
    onOpenExternalMaps: () -> Unit,
    onOpenSpotUri: (String) -> Unit
) {
    val hasMapsApiKey = remember {
        BuildConfig.MAPS_API_KEY.isNotBlank() && BuildConfig.MAPS_API_KEY != "MY_MAPS_API_KEY"
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 600.dp),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = DeepSlate),
        border = BorderStroke(
            1.dp,
            if (location.hasCoordinates) ElectricCyan.copy(alpha = 0.5f) else CyberBorder
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        modifier = Modifier.size(40.dp),
                        shape = CircleShape,
                        color = ElectricCyan.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.55f))
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.LocationOn,
                                contentDescription = "Listening location",
                                tint = ElectricCyan,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "LISTENING LOCATION",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = location.placeLabel,
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (location.hasCoordinates) MatrixEmerald.copy(alpha = 0.16f) else CyberSlate,
                    border = BorderStroke(
                        1.dp,
                        if (location.hasCoordinates) MatrixEmerald.copy(alpha = 0.5f) else CyberBorder
                    )
                ) {
                    Text(
                        text = if (location.isFetching) "FIXING…"
                        else if (location.hasCoordinates) "GPS LIVE"
                        else "STANDBY",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (location.hasCoordinates) MatrixEmerald else TextSecondary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            if (location.hasCoordinates) {
                val accuracyText = location.accuracyMeters?.let { " · ±${it.roundToInt()}m" }.orEmpty()
                val providerTag = location.providerName?.uppercase()?.let { " · $it" }.orEmpty()
                Text(
                    text = String.format(
                        Locale.US,
                        "Coordinates: %.4f, %.4f%s%s",
                        location.latitude,
                        location.longitude,
                        accuracyText,
                        providerTag
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }

            if (!location.errorMessage.isNullOrBlank()) {
                Text(
                    text = location.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = CyberAmber
                )
            }

            if (!location.isLocationEnabled) {
                OutlinedButton(
                    onClick = onOpenLocationSettings,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, CyberAmber.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("music_location_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Settings,
                        contentDescription = null,
                        tint = CyberAmber,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Open Device Location Settings",
                        style = MaterialTheme.typography.labelLarge,
                        color = CyberAmber
                    )
                }
            }

            // Interactive Google Map (when MAPS_API_KEY is configured) or Geospatial Radar Canvas
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(AbyssVoid)
            ) {
                if (hasMapsApiKey && location.hasCoordinates) {
                    val latLng = LatLng(location.latitude!!, location.longitude!!)
                    val cameraState = rememberCameraPositionState {
                        position = CameraPosition.fromLatLngZoom(latLng, 14f)
                    }
                    LaunchedEffect(latLng) {
                        cameraState.animate(CameraUpdateFactory.newLatLngZoom(latLng, 14f))
                    }
                    val markerState = remember(latLng) { MarkerState(position = latLng) }
                    GoogleMap(
                        modifier = Modifier.fillMaxSize(),
                        cameraPositionState = cameraState,
                        uiSettings = MapUiSettings(
                            zoomControlsEnabled = false,
                            compassEnabled = true,
                            myLocationButtonEnabled = false
                        )
                    ) {
                        Marker(
                            state = markerState,
                            title = "Listening Here",
                            snippet = location.placeLabel
                        )
                    }
                } else {
                    GeospatialListeningRadar(
                        hasCoordinates = location.hasCoordinates,
                        spotCount = music.nearbySpotsResult?.spots?.size ?: 0,
                        modifier = Modifier.fillMaxSize()
                    )
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(10.dp),
                        shape = RoundedCornerShape(8.dp),
                        color = DeepSlate.copy(alpha = 0.88f),
                        border = BorderStroke(1.dp, CyberBorder)
                    ) {
                        Text(
                            text = if (location.hasCoordinates) {
                                "Geospatial Radar · ${location.placeLabel}"
                            } else {
                                "Tap Locate Me to pin where you are listening"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            // Location & Maps Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onLocateClick,
                    enabled = !location.isFetching,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricCyan,
                        contentColor = AbyssVoid
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("music_locate_button")
                ) {
                    if (location.isFetching) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = AbyssVoid
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.MyLocation,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (location.hasPermission) "Locate Me" else "Enable GPS",
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                OutlinedButton(
                    onClick = onOpenExternalMaps,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, CyberBorder),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("music_open_maps_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Map,
                        contentDescription = null,
                        tint = ElectricCyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Open Maps",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextPrimary
                    )
                }
            }

            OutlinedButton(
                onClick = onLoadNearbySpots,
                enabled = !music.isLoadingSpots,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, PulsarViolet.copy(alpha = 0.6f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("music_nearby_spots_button")
            ) {
                if (music.isLoadingSpots) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = PulsarVioletGlow
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.Place,
                        contentDescription = null,
                        tint = PulsarVioletGlow,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (music.isLoadingSpots) "Scanning nearby venues via Google Maps…"
                    else "Discover Nearby Listening Spots",
                    style = MaterialTheme.typography.labelLarge,
                    color = PulsarVioletGlow
                )
            }

            // Grounded Google Maps Spots (with required exact "Google Maps" attribution)
            AnimatedVisibility(visible = music.nearbySpotsResult != null) {
                music.nearbySpotsResult?.let { spotsResult ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = CyberSlate,
                        border = BorderStroke(1.dp, CyberBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("music_nearby_spots_panel")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "NEARBY MUSIC SPOTS",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ElectricCyan,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Google Maps",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            Text(
                                text = spotsResult.summaryText,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )

                            spotsResult.spots.forEach { spot ->
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onOpenSpotUri(spot.uri) },
                                    shape = RoundedCornerShape(10.dp),
                                    color = DeepSlate,
                                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.3f))
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            modifier = Modifier.weight(1f),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Place,
                                                contentDescription = null,
                                                tint = CyberAmber,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Column {
                                                Text(
                                                    text = spot.title,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = TextPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "Google Maps",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = TextSecondary
                                                )
                                            }
                                        }
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                            contentDescription = "Open ${spot.title} in Google Maps",
                                            tint = ElectricCyan,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GeospatialListeningRadar(
    hasCoordinates: Boolean,
    spotCount: Int,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "radar_sweep")
    val sweepAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "radar_angle"
    )

    Canvas(modifier = modifier) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val maxRadius = (minOf(size.width, size.height) * 0.44f).coerceAtLeast(32f)

        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    ElectricCyan.copy(alpha = if (hasCoordinates) 0.14f else 0.06f),
                    AbyssVoid
                ),
                center = center,
                radius = maxRadius * 1.6f
            )
        )

        listOf(0.34f, 0.67f, 1.0f).forEach { factor ->
            drawCircle(
                color = CyberBorder.copy(alpha = 0.7f),
                radius = maxRadius * factor,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )
        }

        drawLine(
            color = CyberBorder.copy(alpha = 0.45f),
            start = Offset(0f, center.y),
            end = Offset(size.width, center.y),
            strokeWidth = 1.dp.toPx()
        )
        drawLine(
            color = CyberBorder.copy(alpha = 0.45f),
            start = Offset(center.x, 0f),
            end = Offset(center.x, size.height),
            strokeWidth = 1.dp.toPx()
        )

        if (hasCoordinates) {
            rotate(degrees = sweepAngle, pivot = center) {
                drawArc(
                    brush = Brush.sweepGradient(
                        0.0f to ElectricCyan.copy(alpha = 0f),
                        0.2f to ElectricCyan.copy(alpha = 0.34f),
                        0.25f to ElectricCyan.copy(alpha = 0f),
                        center = center
                    ),
                    startAngle = 0f,
                    sweepAngle = 72f,
                    useCenter = true,
                    topLeft = Offset(center.x - maxRadius, center.y - maxRadius),
                    size = Size(maxRadius * 2f, maxRadius * 2f)
                )
            }
        }

        drawCircle(
            color = if (hasCoordinates) ElectricCyan.copy(alpha = 0.28f) else PulsarViolet.copy(alpha = 0.22f),
            radius = 16.dp.toPx(),
            center = center
        )
        drawCircle(
            color = if (hasCoordinates) ElectricCyan else TextMuted,
            radius = 6.dp.toPx(),
            center = center
        )

        val blipCount = spotCount.coerceIn(0, 5)
        for (i in 0 until blipCount) {
            val angleRad = (i * 1.35 + 0.5)
            val dist = maxRadius * (0.45f + (i % 3) * 0.18f)
            val bx = center.x + (cos(angleRad) * dist).toFloat()
            val by = center.y + (sin(angleRad) * dist).toFloat()
            drawCircle(
                color = CyberAmber,
                radius = 4.dp.toPx(),
                center = Offset(bx, by)
            )
        }
    }
}

@Composable
private fun FindSongsCard(
    music: MusicStudioState,
    locationLabel: String,
    activeProvider: MusicProvider,
    onQueryChange: (String) -> Unit,
    onFindSongs: (String) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 600.dp),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = DeepSlate),
        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = null,
                    tint = ElectricCyan,
                    modifier = Modifier.size(20.dp)
                )
                Column {
                    Text(
                        text = "FIND SONGS · AI DISCOVERY",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "Matches your location ($locationLabel) · Plays on ${activeProvider.displayName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val quickMoods = listOf(
                    "Night Drive Synth",
                    "Rainy Lo-Fi Focus",
                    "Rooftop Deep House",
                    "Ambient Late Night"
                )
                quickMoods.forEach { mood ->
                    AssistChip(
                        onClick = { onFindSongs(mood) },
                        label = { Text(mood, style = MaterialTheme.typography.labelSmall) },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = CyberSlate,
                            labelColor = ElectricCyan
                        ),
                        border = BorderStroke(1.dp, CyberBorder)
                    )
                }
            }

            OutlinedTextField(
                value = music.songsQuery,
                onValueChange = onQueryChange,
                placeholder = {
                    Text(
                        text = "Describe a song, artist vibe, or mood…",
                        color = TextMuted
                    )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        if (music.songsQuery.isNotBlank()) onFindSongs(music.songsQuery)
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("music_find_songs_input"),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ElectricCyan,
                    unfocusedBorderColor = CyberBorder,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                )
            )

            Button(
                onClick = {
                    onFindSongs(music.songsQuery.ifBlank { "Atmospheric electronic for my current location" })
                },
                enabled = !music.isSearchingSongs,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ElectricCyan,
                    contentColor = AbyssVoid
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("music_find_songs_button")
            ) {
                if (music.isSearchingSongs) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = AbyssVoid
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Finding Matching Songs…")
                } else {
                    Icon(
                        imageVector = Icons.Filled.MusicNote,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Find Songs with AI")
                }
            }
        }
    }
}

@Composable
private fun NowPlayingMusicCard(
    playback: MusicPlaybackState,
    onTogglePlayPause: () -> Unit,
    onSeek: (Float) -> Unit,
    onStop: () -> Unit,
    onOpenExternal: () -> Unit
) {
    val song = playback.song ?: return
    val accent = providerAccentColor(playback.provider)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 600.dp)
            .testTag("music_now_playing_card"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = DeepSlate),
        border = BorderStroke(1.5.dp, accent.copy(alpha = 0.8f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        modifier = Modifier.size(42.dp),
                        shape = CircleShape,
                        color = accent.copy(alpha = 0.2f),
                        border = BorderStroke(1.dp, accent)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (playback.isResolving || playback.isBuffering) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = accent
                                )
                            } else {
                                Icon(
                                    imageVector = if (playback.isPlaying) Icons.Filled.GraphicEq else Icons.Filled.MusicNote,
                                    contentDescription = "Now Playing",
                                    tint = accent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when {
                                playback.isResolving -> "RESOLVING STREAM…"
                                playback.isBuffering -> "BUFFERING AUDIO…"
                                playback.isPlaying -> "NOW PLAYING · ${playback.provider.shortName.uppercase()}"
                                else -> "PAUSED · ${playback.provider.shortName.uppercase()}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = song.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${song.artist} · ${playback.sourceLabel ?: song.genre}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                IconButton(
                    onClick = onStop,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("music_now_playing_stop")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Stop,
                        contentDescription = "Stop playback",
                        tint = SignalCrimson
                    )
                }
            }

            if (playback.previewUrl != null) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Slider(
                        value = playback.progressFraction,
                        onValueChange = onSeek,
                        colors = SliderDefaults.colors(
                            thumbColor = accent,
                            activeTrackColor = accent,
                            inactiveTrackColor = CyberSlate
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = formatDurationMs(playback.positionMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                        Text(
                            text = formatDurationMs(playback.durationMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    }
                }
            }

            if (!playback.errorMessage.isNullOrBlank()) {
                Text(
                    text = playback.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = CyberAmber
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (playback.previewUrl != null) {
                    Button(
                        onClick = onTogglePlayPause,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accent,
                            contentColor = AbyssVoid
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("music_now_playing_toggle")
                    ) {
                        Icon(
                            imageVector = if (playback.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (playback.isPlaying) "Pause" else "Play",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }

                OutlinedButton(
                    onClick = onOpenExternal,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("music_now_playing_open_external")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Open in ${playback.provider.shortName}",
                        color = accent,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private fun formatDurationMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return String.format(Locale.US, "%d:%02d", min, sec)
}

@Composable
private fun DiscoveredSongCard(
    song: DiscoveredSong,
    activeProvider: MusicProvider,
    isCurrentTrack: Boolean,
    isPlayingCurrent: Boolean,
    isBufferingCurrent: Boolean,
    onPlayOnProvider: (MusicProvider) -> Unit,
    onOpenExternalProvider: (MusicProvider) -> Unit
) {
    val activeAccent = providerAccentColor(activeProvider)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 600.dp)
            .testTag("music_discovered_${song.id}"),
        shape = RoundedCornerShape(14.dp),
        color = CyberSlate,
        border = BorderStroke(
            width = if (isCurrentTrack) 1.5.dp else 1.dp,
            color = if (isCurrentTrack) activeAccent else CyberBorder
        )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = song.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${song.artist} · ${song.genre}",
                        style = MaterialTheme.typography.bodySmall,
                        color = ElectricCyan
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = DeepSlate,
                    border = BorderStroke(1.dp, CyberBorder)
                ) {
                    Text(
                        text = "${song.bpm} BPM",
                        style = MaterialTheme.typography.labelSmall,
                        color = CyberAmber,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = song.vibeMatch,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { onPlayOnProvider(activeProvider) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = activeAccent,
                        contentColor = AbyssVoid
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("music_play_primary_${song.id}")
                ) {
                    if (isBufferingCurrent) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = AbyssVoid
                        )
                    } else {
                        Icon(
                            imageVector = if (isPlayingCurrent) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = when {
                            isBufferingCurrent -> "Loading Audio…"
                            isPlayingCurrent -> "Pause Audio"
                            isCurrentTrack -> "Resume Audio"
                            else -> "Play Now (${activeProvider.shortName})"
                        },
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                OutlinedButton(
                    onClick = { onOpenExternalProvider(activeProvider) },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, activeAccent.copy(alpha = 0.6f)),
                    modifier = Modifier.testTag("music_external_primary_${song.id}")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = "Open in ${activeProvider.displayName}",
                        tint = activeAccent,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MusicProvider.entries.forEach { provider ->
                    val accent = providerAccentColor(provider)
                    OutlinedButton(
                        onClick = { onPlayOnProvider(provider) },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("music_play_${provider.name.lowercase()}_${song.id}")
                    ) {
                        Text(
                            text = "▶ ${provider.shortName}",
                            color = accent,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

private fun openExternalGoogleMaps(context: Context, location: ListeningLocationState) {
    val uri = if (location.hasCoordinates) {
        val label = Uri.encode(location.placeLabel)
        Uri.parse("geo:${location.latitude},${location.longitude}?q=${location.latitude},${location.longitude}($label)")
    } else {
        Uri.parse("geo:0,0?q=live+music+near+me")
    }
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
    } catch (_: ActivityNotFoundException) {
        val webFallback = if (location.hasCoordinates) {
            "https://maps.google.com/?q=${location.latitude},${location.longitude}"
        } else {
            "https://maps.google.com/?q=live+music+near+me"
        }
        openExternalUrl(context, webFallback)
    }
}

private fun openExternalUrl(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (_: ActivityNotFoundException) {
    }
}
