package com.synchrostream.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stars
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.catch
import java.util.Locale
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.synchrostream.app.data.model.StreamingActivityEntity
import com.synchrostream.app.data.repository.RewardsRepository
import com.synchrostream.app.data.repository.StreamingRepository
import com.synchrostream.app.ui.theme.AmazonMusicTeal
import com.synchrostream.app.ui.theme.CyberCyan
import com.synchrostream.app.ui.theme.DarkBackground
import com.synchrostream.app.ui.theme.DarkSurface
import com.synchrostream.app.ui.theme.DarkSurfaceBorder
import com.synchrostream.app.ui.theme.DarkSurfaceElevated
import com.synchrostream.app.ui.theme.ElectricIndigo
import com.synchrostream.app.ui.theme.NeonEmerald
import com.synchrostream.app.ui.theme.SpotifyGreen
import com.synchrostream.app.ui.theme.YouTubeRed
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class PlaylistPreset(
    val name: String,
    val platform: String,
    val track: String,
    val artist: String,
    val durationSeconds: Long
)

@Composable
fun StreamingAnalyticsScreen(
    userId: String
) {
    val context = LocalContext.current
    val streamingRepo = remember { StreamingRepository(context) }
    val rewardsRepo = remember { RewardsRepository(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    val isGuest = userId == "guest_preview_user"
    val guestDefaultActivities = remember {
        listOf(
            StreamingActivityEntity(id = "demo_1", userId = userId, platform = "SPOTIFY", trackTitle = "Midnight Horizon", artistName = "HyperDrive", playlistName = "Cyber Sonic Waves", durationSeconds = 240, pointsEarned = 15),
            StreamingActivityEntity(id = "demo_2", userId = userId, platform = "YOUTUBE_MUSIC", trackTitle = "Decentralized Groove", artistName = "CloudBeat", playlistName = "Federated Beats", durationSeconds = 180, pointsEarned = 12),
            StreamingActivityEntity(id = "demo_3", userId = userId, platform = "AMAZON_MUSIC", trackTitle = "Atmospheric Echoes", artistName = "SynthWave Labs", playlistName = "Cosmic Synth Lab", durationSeconds = 210, pointsEarned = 14)
        )
    }

    var liveActivities by remember(userId) { mutableStateOf<List<StreamingActivityEntity>>(emptyList()) }
    var isActivitiesLoaded by remember(userId) { mutableStateOf(false) }
    var hasAttemptedSeed by remember(userId) { mutableStateOf(false) }

    LaunchedEffect(userId, isGuest) {
        if (isGuest) return@LaunchedEffect
        streamingRepo.observeActivities(userId)
            .catch { err ->
                snackbarHostState.showSnackbar(
                    "Unable to load streams: ${err.localizedMessage ?: "permission denied"}"
                )
            }
            .collect { list ->
                liveActivities = list
                isActivitiesLoaded = true
            }
    }

    val activities = if (isGuest) guestDefaultActivities else liveActivities

    val playlistPresets = remember {
        listOf(
            PlaylistPreset("Cyber Sonic Waves", "SPOTIFY", "Midnight Grid Resonance", "Neural Pulse", 210),
            PlaylistPreset("Deep Cloud Horizon", "YOUTUBE_MUSIC", "Decentralized Sunset", "Orchestra IX", 185),
            PlaylistPreset("Cosmic Synth Lab", "AMAZON_MUSIC", "Quantum Memory Flow", "Aura Wave", 240),
            PlaylistPreset("Federated Beats", "SPOTIFY", "Proof of Listening Hook", "Cryptic Sound", 195)
        )
    }

    var selectedPreset by remember { mutableStateOf(playlistPresets[0]) }
    var isPlaying by remember { mutableStateOf(false) }
    var playProgress by remember { mutableFloatStateOf(0f) }
    var streamSecondsCounter by remember { mutableIntStateOf(0) }

    // Seed default stream events once after the initial Firestore snapshot reports empty.
    // pointsEarned MUST be 0 under server-only Firestore rules; rewards are awarded server-side.
    LaunchedEffect(isActivitiesLoaded, liveActivities.isEmpty(), isGuest, userId) {
        if (!isGuest && isActivitiesLoaded && !hasAttemptedSeed && liveActivities.isEmpty()) {
            hasAttemptedSeed = true
            val seedResults = listOf(
                streamingRepo.logStreamingSession(
                    userId = userId,
                    platform = "SPOTIFY",
                    trackTitle = "Midnight Horizon",
                    artistName = "HyperDrive",
                    playlistName = "Cyber Sonic Waves",
                    durationSeconds = 240,
                    pointsEarned = 0L
                ),
                streamingRepo.logStreamingSession(
                    userId = userId,
                    platform = "YOUTUBE_MUSIC",
                    trackTitle = "Decentralized Groove",
                    artistName = "CloudBeat",
                    playlistName = "Federated Beats",
                    durationSeconds = 180,
                    pointsEarned = 0L
                ),
                streamingRepo.logStreamingSession(
                    userId = userId,
                    platform = "AMAZON_MUSIC",
                    trackTitle = "Atmospheric Echoes",
                    artistName = "SynthWave Labs",
                    playlistName = "Cosmic Synth Lab",
                    durationSeconds = 210,
                    pointsEarned = 0L
                )
            )
            seedResults.firstOrNull { it.isFailure }?.exceptionOrNull()?.let { err ->
                snackbarHostState.showSnackbar("Unable to seed stream log: ${err.localizedMessage ?: "error"}")
            }
        }
    }

    // Playback simulation ticker
    LaunchedEffect(isPlaying) {
        if (isPlaying) {
            while (isPlaying) {
                delay(1000)
                streamSecondsCounter++
                val safeDuration = selectedPreset.durationSeconds.coerceAtLeast(1L)
                playProgress = (streamSecondsCounter % safeDuration).toFloat() / safeDuration

                // Log append-only telemetry (pointsEarned=0) every 15s; award points only via backend.
                if (!isGuest && streamSecondsCounter > 0 && streamSecondsCounter % 15 == 0) {
                    val logResult = streamingRepo.logStreamingSession(
                        userId = userId,
                        platform = selectedPreset.platform,
                        trackTitle = selectedPreset.track,
                        artistName = selectedPreset.artist,
                        playlistName = selectedPreset.name,
                        durationSeconds = 15,
                        pointsEarned = 0L
                    )
                    logResult.onFailure { err ->
                        snackbarHostState.showSnackbar(
                            "Stream log failed: ${err.localizedMessage ?: "error"}"
                        )
                    }
                    if (rewardsRepo.isBackendConfigured()) {
                        rewardsRepo.logVerifiedStream(
                            platform = selectedPreset.platform,
                            trackTitle = selectedPreset.track,
                            artistName = selectedPreset.artist,
                            playlistName = selectedPreset.name,
                            durationSeconds = 15
                        ).onSuccess { earned ->
                            if (earned > 0L) {
                                snackbarHostState.showSnackbar("Verified stream earned +$earned pts!")
                            }
                        }.onFailure { err ->
                            snackbarHostState.showSnackbar(
                                "Reward sync failed: ${err.localizedMessage ?: "error"}"
                            )
                        }
                    }
                }
            }
        }
    }

    // Metric Calculations
    val totalSeconds = activities.sumOf { it.durationSeconds }
    val totalHours = String.format(Locale.US, "%.1f", totalSeconds / 3600.0)
    val totalPointsEarned = activities.sumOf { it.pointsEarned }

    val spotifyCount = activities.count { it.platform.equals("SPOTIFY", ignoreCase = true) }
    val ytCount = activities.count { it.platform.equals("YOUTUBE_MUSIC", ignoreCase = true) }
    val amznCount = activities.count { it.platform.equals("AMAZON_MUSIC", ignoreCase = true) }
    val totalTracks = (spotifyCount + ytCount + amznCount).coerceAtLeast(1)

    val spotifyPercent = (spotifyCount * 100) / totalTracks
    val ytPercent = (ytCount * 100) / totalTracks
    val amznPercent = (amznCount * 100) / totalTracks

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = DarkBackground
    ) { innerPadding ->
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
            .padding(innerPadding)
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Spacer(modifier = Modifier.height(16.dp))
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Cross-Platform Streaming",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Real-time engagement analytics & listener telemetry",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(CyberCyan.copy(alpha = 0.15f))
                        .padding(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Headphones,
                        contentDescription = null,
                        tint = CyberCyan,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }

        // Metrics Grid Cards
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MetricMiniCard(
                    title = "Hours Streamed",
                    value = "${totalHours}h",
                    subtitle = "${activities.size} sessions",
                    accentColor = CyberCyan,
                    modifier = Modifier.weight(1f)
                )
                MetricMiniCard(
                    title = "Stream Points",
                    value = "+$totalPointsEarned",
                    subtitle = "Federated rewards",
                    accentColor = NeonEmerald,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Live Interactive Player & Telemetry Card
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("interactive_player_card"),
                colors = CardDefaults.cardColors(containerColor = DarkSurface),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(if (isPlaying) NeonEmerald else Color.Gray)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isPlaying) "STREAMING TELEMETRY ACTIVE" else "STREAM STANDBY",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isPlaying) NeonEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        PlatformBadge(platform = selectedPreset.platform)
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = selectedPreset.track,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${selectedPreset.artist} • ${selectedPreset.name}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    // Progress Bar
                    LinearProgressIndicator(
                        progress = { playProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = CyberCyan,
                        trackColor = DarkSurfaceElevated,
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // Playback Controls
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${streamSecondsCounter}s elapsed",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    val nextIdx = (playlistPresets.indexOf(selectedPreset) + 1) % playlistPresets.size
                                    selectedPreset = playlistPresets[nextIdx]
                                    streamSecondsCounter = 0
                                    playProgress = 0f
                                }
                            ) {
                                Icon(Icons.Default.FastForward, contentDescription = "Next Track", tint = CyberCyan)
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            Button(
                                onClick = { isPlaying = !isPlaying },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isPlaying) ElectricIndigo else CyberCyan,
                                    contentColor = if (isPlaying) Color.White else Color.Black
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("play_stream_button")
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause" else "Play"
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isPlaying) "Streaming..." else "Start Stream")
                            }
                        }
                    }
                }
            }
        }

        // Playlist Selector
        item {
            Text(
                text = "Select Curated Ecosystem Playlist",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(playlistPresets) { preset ->
                    val isSel = selectedPreset == preset
                    Card(
                        modifier = Modifier
                            .width(200.dp)
                            .clickable {
                                selectedPreset = preset
                                streamSecondsCounter = 0
                                playProgress = 0f
                            },
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSel) DarkSurfaceElevated else DarkSurface
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            PlatformBadge(preset.platform)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = preset.name,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 14.sp
                            )
                            Text(
                                text = preset.track,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }
        }

        // Platform Distribution Analytics
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = DarkSurface),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Cross-Platform Share Distribution",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(14.dp))

                    PlatformShareBar("Spotify", spotifyPercent, SpotifyGreen)
                    Spacer(modifier = Modifier.height(10.dp))
                    PlatformShareBar("YouTube Music", ytPercent, YouTubeRed)
                    Spacer(modifier = Modifier.height(10.dp))
                    PlatformShareBar("Amazon Music", amznPercent, AmazonMusicTeal)
                }
            }
        }

        // Recent Activity Log
        item {
            Text(
                text = "Recent Streaming Activity & Rewards",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        items(activities.take(8), key = { it.id }) { act ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = DarkSurface),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PlatformBadge(act.platform)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = act.trackTitle,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${act.artistName} • ${act.durationSeconds}s",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Text(
                        text = "+${act.pointsEarned} pts",
                        fontWeight = FontWeight.Bold,
                        color = NeonEmerald,
                        fontSize = 13.sp
                    )
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(80.dp))
        }
    }
    }
}

@Composable
private fun PlatformBadge(platform: String) {
    val (color, label) = when (platform.uppercase()) {
        "SPOTIFY" -> Pair(SpotifyGreen, "Spotify")
        "YOUTUBE_MUSIC" -> Pair(YouTubeRed, "YouTube Music")
        "AMAZON_MUSIC" -> Pair(AmazonMusicTeal, "Amazon Music")
        else -> Pair(CyberCyan, platform)
    }

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.2f))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = label,
            color = color,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp
        )
    }
}

@Composable
private fun MetricMiniCard(
    title: String,
    value: String,
    subtitle: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = DarkSurface),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = accentColor
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PlatformShareBar(
    name: String,
    percentage: Int,
    color: Color
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = name,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "$percentage%",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold,
                color = color
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        LinearProgressIndicator(
            progress = { (percentage / 100f).coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp)),
            color = color,
            trackColor = DarkSurfaceElevated
        )
    }
}
