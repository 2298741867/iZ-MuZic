package com.izmuzic.app.ui.components

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.izmuzic.app.R
import com.izmuzic.app.ai.PolluxChatMessage
import com.izmuzic.app.ai.PolluxLiveStatus
import com.izmuzic.app.ai.PolluxLiveUiState
import com.izmuzic.app.ai.PolluxModelTier
import com.izmuzic.app.ai.PolluxUiState
import com.izmuzic.app.location.ListeningLocationState
import com.izmuzic.app.music.MusicAccountState
import com.izmuzic.app.music.MusicPlaybackState
import com.izmuzic.app.music.MusicProvider
import com.izmuzic.app.ui.PolluxOverlayState
import com.izmuzic.app.ui.ProtocolTab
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
import java.util.Locale

/**
 * Persistent Live AI Dock rendered across all 5 app screens.
 * Displays Pollux Live voice status, current listening location, active streaming service,
 * mini Now Playing music controls, a one-tap Gemini Live bidirectional voice toggle,
 * and the expandable Pollux sheet button.
 */
@Composable
fun PolluxLiveDock(
    polluxState: PolluxOverlayState,
    polluxLive: PolluxLiveUiState,
    location: ListeningLocationState,
    musicAccount: MusicAccountState,
    playback: MusicPlaybackState = MusicPlaybackState(),
    onOpenSheet: () -> Unit,
    onToggleLiveVoice: () -> Unit,
    onSendLiveText: (String) -> Unit = {},
    onToggleMusicPlayPause: () -> Unit = {},
    onStopMusic: () -> Unit = {},
    onOpenMusicLocation: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var micNotice by remember { mutableStateOf<String?>(null) }
    var livePromptText by remember { mutableStateOf("") }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            micNotice = null
            onToggleLiveVoice()
        } else {
            // Still allow Live speaker mode with text input if user denied mic
            micNotice = context.getString(R.string.pollux_mic_denied)
            onToggleLiveVoice()
        }
    }

    val isLive = polluxLive.status == PolluxLiveStatus.LIVE_ACTIVE
    val isConnecting = polluxLive.status == PolluxLiveStatus.CONNECTING

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 620.dp)
            .testTag("pollux_live_dock"),
        shape = RoundedCornerShape(18.dp),
        color = DeepSlate.copy(alpha = 0.96f),
        border = BorderStroke(
            width = 1.dp,
            color = when {
                isLive -> MatrixEmerald.copy(alpha = 0.75f)
                polluxState.pendingCount > 0 -> ElectricCyan.copy(alpha = 0.7f)
                else -> PulsarViolet.copy(alpha = 0.55f)
            }
        ),
        shadowElevation = 8.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Open Pollux Chat / Queue + Location & Now Playing Strip
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onOpenSheet() }
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        modifier = Modifier.size(36.dp),
                        shape = CircleShape,
                        color = when {
                            isLive -> MatrixEmerald.copy(alpha = 0.2f)
                            polluxState.unreadBackgroundCount > 0 -> ElectricCyan.copy(alpha = 0.2f)
                            else -> PulsarViolet.copy(alpha = 0.22f)
                        },
                        border = BorderStroke(
                            1.dp,
                            when {
                                isLive -> MatrixEmerald
                                polluxState.unreadBackgroundCount > 0 -> ElectricCyan
                                else -> PulsarVioletGlow
                            }
                        )
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (polluxState.pendingCount > 0 || isConnecting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = ElectricCyan
                                )
                            } else {
                                Icon(
                                    imageVector = if (isLive) Icons.Filled.GraphicEq else Icons.Filled.AutoAwesome,
                                    contentDescription = "Pollux Live AI",
                                    tint = if (isLive) MatrixEmerald else PulsarVioletGlow,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        val headline = when {
                            isLive && polluxLive.isModelSpeaking -> "POLLUX LIVE · SPEAKING"
                            isLive && polluxLive.micLevel > 0.08f -> "POLLUX LIVE · HEARING YOU"
                            isLive -> "POLLUX LIVE · VOICE ACTIVE"
                            isConnecting -> "POLLUX LIVE · CONNECTING…"
                            polluxState.pendingCount > 1 -> "POLLUX · QUEUE (${polluxState.pendingCount})"
                            polluxState.pendingCount == 1 -> "POLLUX · STREAMING"
                            polluxState.unreadBackgroundCount > 0 -> "POLLUX · ${polluxState.unreadBackgroundCount} READY"
                            else -> "POLLUX LIVE AI"
                        }
                        Text(
                            text = headline,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isLive) MatrixEmerald else PulsarVioletGlow,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.clickable { onOpenMusicLocation() }
                        ) {
                            Icon(
                                imageVector = Icons.Filled.LocationOn,
                                contentDescription = null,
                                tint = if (location.hasCoordinates) ElectricCyan else TextMuted,
                                modifier = Modifier.size(12.dp)
                            )
                            val subText = buildString {
                                append(location.placeLabel)
                                append(" · ♫ ${musicAccount.activeProvider.shortName}")
                                if (musicAccount.activeConnection.isConnected) {
                                    append(" (Linked)")
                                }
                            }
                            Text(
                                text = subText,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Gemini Live Bidirectional Voice Button (48dp touch target)
                Surface(
                    shape = CircleShape,
                    color = when {
                        isLive -> SignalCrimson.copy(alpha = 0.2f)
                        isConnecting -> ElectricCyan.copy(alpha = 0.16f)
                        else -> CyberSlate
                    },
                    border = BorderStroke(
                        1.dp,
                        when {
                            isLive -> SignalCrimson
                            isConnecting -> ElectricCyan
                            else -> MatrixEmerald.copy(alpha = 0.65f)
                        }
                    )
                ) {
                    IconButton(
                        onClick = {
                            if (isLive || isConnecting) {
                                onToggleLiveVoice()
                            } else {
                                val hasMic = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasMic) {
                                    micNotice = null
                                    onToggleLiveVoice()
                                } else {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("pollux_live_voice_button")
                    ) {
                        Icon(
                            imageVector = if (isLive) Icons.Filled.Stop else Icons.Filled.RecordVoiceOver,
                            contentDescription = if (isLive) "Stop Pollux Live voice" else "Start Pollux Live voice",
                            tint = if (isLive) SignalCrimson else MatrixEmerald
                        )
                    }
                }

                // Expand Pollux Navigator & Queue Sheet
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (polluxState.unreadBackgroundCount > 0) ElectricCyan else PulsarViolet,
                    modifier = Modifier.testTag("pollux_fab")
                ) {
                    IconButton(
                        onClick = onOpenSheet,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = "Open Pollux AI Sheet",
                            tint = if (polluxState.unreadBackgroundCount > 0) AbyssVoid else TextPrimary
                        )
                    }
                }
            }

            // Cross-screen Now Playing Mini Bar when a track preview is loaded
            AnimatedVisibility(visible = playback.hasTrack) {
                playback.song?.let { track ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = CyberSlate,
                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenMusicLocation() }
                            .testTag("pollux_dock_now_playing")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MusicNote,
                                contentDescription = null,
                                tint = MatrixEmerald,
                                modifier = Modifier.size(16.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${track.title} · ${track.artist}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = when {
                                        playback.isResolving -> "Resolving audio stream…"
                                        playback.isBuffering -> "Buffering audio…"
                                        playback.isPlaying -> "Playing on ${playback.provider.shortName}"
                                        playback.errorMessage != null -> "Tap to open in ${playback.provider.shortName}"
                                        else -> "Paused · ${playback.provider.shortName}"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (playback.isPlaying) MatrixEmerald else TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (playback.previewUrl != null) {
                                IconButton(
                                    onClick = onToggleMusicPlayPause,
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = if (playback.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                        contentDescription = if (playback.isPlaying) "Pause music" else "Play music",
                                        tint = ElectricCyan
                                    )
                                }
                            }
                            IconButton(
                                onClick = onStopMusic,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Stop,
                                    contentDescription = "Stop music",
                                    tint = SignalCrimson
                                )
                            }
                        }
                    }
                }
            }

            // Live Gemini Voice Transcript / Error Strip visible across all screens
            val liveBannerText = micNotice
                ?: polluxLive.errorMessage
                ?: if (isLive) {
                    polluxLive.modelTranscript.ifBlank {
                        polluxLive.userTranscript.ifBlank { polluxLive.lastActionNotice }
                    }
                } else {
                    null
                }

            AnimatedVisibility(visible = !liveBannerText.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (polluxLive.errorMessage != null || micNotice != null) {
                        SignalCrimson.copy(alpha = 0.14f)
                    } else {
                        CyberSlate
                    },
                    border = BorderStroke(
                        1.dp,
                        if (polluxLive.errorMessage != null || micNotice != null) {
                            SignalCrimson.copy(alpha = 0.55f)
                        } else {
                            MatrixEmerald.copy(alpha = 0.4f)
                        }
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = liveBannerText.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            // Inline Text-to-Live Prompt Box when Pollux Live is active (great fallback if emulator mic is silent)
            AnimatedVisibility(visible = isLive) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = livePromptText,
                        onValueChange = { livePromptText = it },
                        placeholder = {
                            Text(
                                text = "Speak or type to Pollux Live…",
                                color = TextMuted,
                                style = MaterialTheme.typography.bodySmall
                            )
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                if (livePromptText.isNotBlank()) {
                                    val msg = livePromptText
                                    livePromptText = ""
                                    onSendLiveText(msg)
                                }
                            }
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MatrixEmerald,
                            unfocusedBorderColor = CyberBorder,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pollux_live_inline_input")
                    )
                    IconButton(
                        onClick = {
                            if (livePromptText.isNotBlank()) {
                                val msg = livePromptText
                                livePromptText = ""
                                onSendLiveText(msg)
                            }
                        },
                        enabled = livePromptText.isNotBlank(),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("pollux_live_inline_send")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Send to Pollux Live",
                            tint = if (livePromptText.isNotBlank()) MatrixEmerald else TextMuted
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PolluxNavigatorSheet(
    polluxState: PolluxOverlayState,
    currentTab: ProtocolTab,
    locationLabel: String,
    activeMusicProvider: MusicProvider,
    onSendQuery: (String) -> Unit,
    onRetryQuery: (String) -> Unit,
    onCancelActiveTask: () -> Unit,
    onRemoveQueuedTask: (String) -> Unit,
    onSelectModel: (PolluxModelTier) -> Unit,
    onClearConversation: () -> Unit,
    onNavigateToTab: (ProtocolTab) -> Unit,
    onTriggerFindSongs: (String) -> Unit,
    onDismiss: () -> Unit
) {
    if (!polluxState.isOpen) return

    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val listState = rememberLazyListState()

    var inputText by remember { mutableStateOf("") }
    var isListening by remember { mutableStateOf(false) }
    var voiceRmsLevel by remember { mutableFloatStateOf(0f) }
    var voiceStatusNotice by remember { mutableStateOf<String?>(null) }

    val isBusy = polluxState.isBusy

    // Auto-scroll to latest message or streaming bubble
    LaunchedEffect(polluxState.messages.size, polluxState.uiState) {
        if (polluxState.messages.isNotEmpty()) {
            listState.animateScrollToItem(polluxState.messages.lastIndex)
        }
    }

    // Optional fallback intent launcher if inline SpeechRecognizer service is unavailable
    val recognizerIntentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { activityResult ->
        isListening = false
        if (activityResult.resultCode == Activity.RESULT_OK) {
            val spoken = activityResult.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
            if (!spoken.isNullOrEmpty()) {
                inputText = ""
                voiceStatusNotice = null
                onSendQuery(spoken)
            }
        }
    }

    // Inline SpeechRecognizer managed cleanly across sheet lifecycle
    val speechRecognizer = remember(context) {
        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            SpeechRecognizer.createSpeechRecognizer(context)
        } else {
            null
        }
    }

    DisposableEffect(speechRecognizer) {
        speechRecognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                isListening = true
                voiceStatusNotice = null
            }

            override fun onBeginningOfSpeech() = Unit

            override fun onRmsChanged(rmsdB: Float) {
                voiceRmsLevel = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
            }

            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                voiceRmsLevel = 0f
            }

            override fun onError(error: Int) {
                isListening = false
                voiceRmsLevel = 0f
                voiceStatusNotice = when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH,
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Didn't catch that. Tap the mic to try again."
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                        context.getString(R.string.pollux_mic_denied)
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognizer busy. Try again in a moment."
                    else -> "Voice capture interrupted (code $error). You can also type below."
                }
            }

            override fun onResults(results: Bundle?) {
                isListening = false
                voiceRmsLevel = 0f
                val spokenText = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                if (!spokenText.isNullOrEmpty()) {
                    inputText = ""
                    voiceStatusNotice = null
                    onSendQuery(spokenText)
                } else {
                    voiceStatusNotice = "No speech detected. Tap the mic to try again."
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                if (!partial.isNullOrBlank()) {
                    inputText = partial
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })

        onDispose {
            try {
                speechRecognizer?.cancel()
                speechRecognizer?.destroy()
            } catch (_: Exception) {
            }
        }
    }

    val startVoiceCapture: () -> Unit = {
        voiceStatusNotice = null
        if (speechRecognizer != null) {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
            isListening = true
            speechRecognizer.startListening(intent)
        } else {
            val fallbackIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                putExtra(RecognizerIntent.EXTRA_PROMPT, "Ask Pollux about rewards or network status")
            }
            if (fallbackIntent.resolveActivity(context.packageManager) != null) {
                isListening = true
                recognizerIntentLauncher.launch(fallbackIntent)
            } else {
                voiceStatusNotice = context.getString(R.string.pollux_speech_unavailable)
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startVoiceCapture()
        } else {
            isListening = false
            voiceStatusNotice = context.getString(R.string.pollux_mic_denied)
        }
    }

    ModalBottomSheet(
        onDismissRequest = {
            if (isListening) {
                speechRecognizer?.stopListening()
                isListening = false
            }
            onDismiss()
        },
        sheetState = sheetState,
        containerColor = DeepSlate,
        contentColor = TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Pollux Header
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
                        color = PulsarViolet.copy(alpha = 0.22f),
                        border = BorderStroke(1.dp, PulsarVioletGlow)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = "Pollux AI",
                                tint = PulsarVioletGlow,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "POLLUX · LIVE NAVIGATOR",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${polluxState.selectedModel.displayName} · ${currentTab.name} · $locationLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                val canClear = polluxState.messages.size > 1 || polluxState.pendingCount > 0
                IconButton(
                    onClick = onClearConversation,
                    enabled = canClear,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("pollux_clear_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteSweep,
                        contentDescription = "Clear Pollux conversation",
                        tint = if (canClear) TextSecondary else TextMuted
                    )
                }
            }

            // Model Tier Selector Pills
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PolluxModelTier.entries.forEach { tier ->
                    val isSelected = polluxState.selectedModel == tier
                    FilterChip(
                        selected = isSelected,
                        onClick = { onSelectModel(tier) },
                        label = {
                            Text(
                                text = tier.shortLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = CyberSlate,
                            labelColor = TextSecondary,
                            selectedContainerColor = PulsarViolet.copy(alpha = 0.25f),
                            selectedLabelColor = PulsarVioletGlow
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = isSelected,
                            borderColor = CyberBorder,
                            selectedBorderColor = PulsarVioletGlow
                        ),
                        modifier = Modifier.testTag("pollux_model_${tier.name.lowercase()}")
                    )
                }
            }

            // Quick prompts including network & reward queries (always clickable to enqueue)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val quickPrompts = listOf(
                    "Find upbeat songs for my location",
                    "Nearby music venues",
                    "Switch to Spotify or YouTube Music",
                    "What's my network status?",
                    "How many rewards can I claim?",
                    "Take me to Reward Catalog"
                )
                quickPrompts.forEach { prompt ->
                    AssistChip(
                        onClick = { onSendQuery(prompt) },
                        label = { Text(prompt, style = MaterialTheme.typography.labelSmall) },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = CyberSlate,
                            labelColor = ElectricCyan
                        ),
                        border = BorderStroke(1.dp, CyberBorder)
                    )
                }
            }

            // Chat History + Streaming Bubble
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 170.dp, max = 280.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(polluxState.messages, key = { it.id }) { msg ->
                    PolluxMessageBubble(
                        message = msg,
                        activeMusicProvider = activeMusicProvider,
                        onNavigateToTab = onNavigateToTab,
                        onRetryQuery = onRetryQuery,
                        onTriggerFindSongs = onTriggerFindSongs
                    )
                }

                when (val state = polluxState.uiState) {
                    is PolluxUiState.Thinking -> {
                        item {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                color = CyberSlate,
                                border = BorderStroke(
                                    1.dp,
                                    if (state.isFallback) CyberAmber.copy(alpha = 0.55f)
                                    else PulsarViolet.copy(alpha = 0.45f)
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = if (state.isFallback) CyberAmber else PulsarVioletGlow
                                        )
                                        Text(
                                            text = if (state.isFallback) {
                                                "Auto-switching to ${state.modelLabel}…"
                                            } else {
                                                "Streaming via ${state.modelLabel}…"
                                            },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = TextSecondary
                                        )
                                    }
                                    TextButton(
                                        onClick = onCancelActiveTask,
                                        modifier = Modifier.testTag("pollux_cancel_active_button")
                                    ) {
                                        Text(
                                            text = "Cancel",
                                            color = SignalCrimson,
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    }
                                }
                            }
                        }
                    }

                    is PolluxUiState.Streaming -> {
                        item {
                            PolluxMessageBubble(
                                message = PolluxChatMessage(
                                    id = "streaming_live",
                                    isFromUser = false,
                                    text = state.partialText,
                                    modelLabel = "${state.modelLabel} · Streaming…"
                                ),
                                activeMusicProvider = activeMusicProvider,
                                onNavigateToTab = onNavigateToTab,
                                onRetryQuery = onRetryQuery,
                                onTriggerFindSongs = onTriggerFindSongs,
                                onCancelStream = onCancelActiveTask
                            )
                        }
                    }

                    else -> Unit
                }
            }

            // Background Task Queue Strip
            AnimatedVisibility(visible = polluxState.queuedTasks.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = CyberSlate,
                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pollux_queue_strip")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Schedule,
                                contentDescription = null,
                                tint = ElectricCyan,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "BACKGROUND QUEUE (${polluxState.queuedTasks.size} PENDING)",
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricCyan,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        polluxState.queuedTasks.forEachIndexed { index, task ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${index + 1}. ${task.query}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { onRemoveQueuedTask(task.id) },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("pollux_remove_queued_${task.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Remove queued prompt",
                                        tint = TextMuted,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Live Voice Listening Indicator
            AnimatedVisibility(visible = isListening) {
                val scale by animateFloatAsState(
                    targetValue = 1f + (voiceRmsLevel * 0.25f),
                    label = "mic_rms_scale"
                )
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ElectricCyan.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pollux_listening_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.GraphicEq,
                                contentDescription = null,
                                tint = ElectricCyan,
                                modifier = Modifier
                                    .size(22.dp)
                                    .scale(scale)
                            )
                            Text(
                                text = stringResource(R.string.pollux_listening),
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricCyan
                            )
                        }
                        TextButton(
                            onClick = {
                                speechRecognizer?.stopListening()
                                isListening = false
                            }
                        ) {
                            Text("Stop", color = SignalCrimson, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            // Permission / Speech Service Notice
            if (voiceStatusNotice != null) {
                Text(
                    text = voiceStatusNotice!!,
                    style = MaterialTheme.typography.labelSmall,
                    color = SignalCrimson,
                    modifier = Modifier.testTag("pollux_voice_notice")
                )
            }

            // Input Row with Microphone Voice-to-Text + Text + Send
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (isListening) SignalCrimson.copy(alpha = 0.18f) else CyberSlate,
                    border = BorderStroke(
                        1.dp,
                        if (isListening) SignalCrimson else ElectricCyan.copy(alpha = 0.5f)
                    )
                ) {
                    IconButton(
                        onClick = {
                            if (isListening) {
                                speechRecognizer?.stopListening()
                                isListening = false
                            } else {
                                val hasPerm = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasPerm) {
                                    startVoiceCapture()
                                } else {
                                    permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("pollux_mic_button")
                    ) {
                        Icon(
                            imageVector = if (isListening) Icons.Filled.Stop else Icons.Filled.Mic,
                            contentDescription = if (isListening) {
                                stringResource(R.string.pollux_stop_mic_desc)
                            } else {
                                stringResource(R.string.pollux_mic_desc)
                            },
                            tint = if (isListening) SignalCrimson else ElectricCyan
                        )
                    }
                }

                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = {
                        Text(
                            text = if (isBusy) "Queue another question for Pollux…" else "Ask Pollux by voice or text…",
                            color = TextMuted
                        )
                    },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("pollux_input_field"),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (inputText.isNotBlank()) {
                                val q = inputText
                                inputText = ""
                                onSendQuery(q)
                            }
                        }
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = PulsarVioletGlow,
                        unfocusedBorderColor = CyberBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    )
                )

                IconButton(
                    onClick = {
                        if (inputText.isNotBlank()) {
                            val q = inputText
                            inputText = ""
                            onSendQuery(q)
                        }
                    },
                    enabled = inputText.isNotBlank(),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("pollux_send_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = if (isBusy) "Queue prompt for Pollux" else "Send to Pollux",
                        tint = if (inputText.isNotBlank()) MatrixEmerald else TextMuted
                    )
                }
            }
        }
    }
}

@Composable
private fun PolluxMessageBubble(
    message: PolluxChatMessage,
    activeMusicProvider: MusicProvider,
    onNavigateToTab: (ProtocolTab) -> Unit,
    onRetryQuery: (String) -> Unit,
    onTriggerFindSongs: (String) -> Unit,
    onCancelStream: (() -> Unit)? = null
) {
    val context = LocalContext.current

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (message.isFromUser) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.88f),
            shape = RoundedCornerShape(14.dp),
            color = when {
                message.isError -> SignalCrimson.copy(alpha = 0.14f)
                message.isFromUser -> ElectricCyan.copy(alpha = 0.14f)
                else -> CyberSlate
            },
            border = BorderStroke(
                width = 1.dp,
                color = when {
                    message.isError -> SignalCrimson.copy(alpha = 0.55f)
                    message.isFromUser -> ElectricCyan.copy(alpha = 0.45f)
                    else -> PulsarViolet.copy(alpha = 0.4f)
                }
            )
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (message.isError) {
                            Icon(
                                imageVector = Icons.Filled.ErrorOutline,
                                contentDescription = "Error",
                                tint = SignalCrimson,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = if (message.isFromUser) "YOU" else if (message.isError) "POLLUX ERROR" else "POLLUX",
                            style = MaterialTheme.typography.labelSmall,
                            color = when {
                                message.isError -> SignalCrimson
                                message.isFromUser -> ElectricCyan
                                else -> PulsarVioletGlow
                            },
                            fontWeight = FontWeight.Bold
                        )
                        if (!message.isFromUser && !message.isError && !message.modelLabel.isNullOrBlank()) {
                            Text(
                                text = "· ${message.modelLabel}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        }
                    }

                    if (onCancelStream != null) {
                        TextButton(
                            onClick = onCancelStream,
                            modifier = Modifier.testTag("pollux_cancel_stream_button")
                        ) {
                            Text(
                                text = "Stop",
                                color = SignalCrimson,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary
                )

                // Grounded Google Maps Places (with exact "Google Maps" attribution)
                if (message.mapSpots.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Google Maps",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                        message.mapSpots.take(4).forEach { spot ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = DeepSlate,
                                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        try {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(spot.uri)))
                                        } catch (_: ActivityNotFoundException) {
                                        }
                                    }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Place,
                                            contentDescription = null,
                                            tint = CyberAmber,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = spot.title,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                        contentDescription = "Open ${spot.title} on Google Maps",
                                        tint = ElectricCyan,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Direct AI Song Finder Quick-Action Button
                val findQuery = message.suggestedFindSongsQuery
                if (!findQuery.isNullOrBlank()) {
                    OutlinedButton(
                        onClick = { onTriggerFindSongs(findQuery) },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.6f))
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MusicNote,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Find Songs & Play on ${activeMusicProvider.shortName}",
                            color = ElectricCyan,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }

                val retryText = message.retryQuery
                if (message.isError && !retryText.isNullOrBlank()) {
                    OutlinedButton(
                        onClick = { onRetryQuery(retryText) },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.6f)),
                        modifier = Modifier.testTag("pollux_retry_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Retry with 3.5 Lite (Fast)",
                            style = MaterialTheme.typography.labelLarge,
                            color = ElectricCyan
                        )
                    }
                }

                val target = message.targetTab
                if (target != null) {
                    Button(
                        onClick = { onNavigateToTab(target) },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricCyan,
                            contentColor = AbyssVoid
                        ),
                        modifier = Modifier.testTag("pollux_nav_${target.name.lowercase()}")
                    ) {
                        Text(
                            text = message.suggestedActionLabel ?: "Go to ${target.name}",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}
