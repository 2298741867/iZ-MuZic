package com.izmuzic.app.ai

import android.util.Log
import com.izmuzic.app.data.model.OperatorStateEntity
import com.izmuzic.app.data.model.TunnelTelemetry
import com.izmuzic.app.location.ListeningLocationState
import com.izmuzic.app.music.MusicAccountState
import com.izmuzic.app.ui.ProtocolTab
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

private const val TAG = "PolluxTaskQueue"

enum class PolluxTaskStatus {
    QUEUED,
    STREAMING,
    FALLBACK_RETRY
}

data class PolluxQueuedTask(
    val id: String,
    val query: String,
    val requestedTier: PolluxModelTier,
    val activeModelLabel: String = requestedTier.displayName,
    val status: PolluxTaskStatus = PolluxTaskStatus.QUEUED,
    val enqueuedAtMs: Long = System.currentTimeMillis()
)

data class PolluxContextSnapshot(
    val currentTab: ProtocolTab,
    val operator: OperatorStateEntity,
    val telemetry: TunnelTelemetry,
    val pendingCovenantPts: Int,
    val transferCount: Int,
    val redemptionCount: Int,
    val location: ListeningLocationState = ListeningLocationState(),
    val musicAccount: MusicAccountState = MusicAccountState()
)

data class PolluxQueueSnapshot(
    val uiState: PolluxUiState = PolluxUiState.Idle,
    val activeTask: PolluxQueuedTask? = null,
    val queuedTasks: List<PolluxQueuedTask> = emptyList(),
    val messages: List<PolluxChatMessage> = defaultPolluxWelcomeMessages()
) {
    val isBusy: Boolean
        get() = activeTask != null ||
            uiState is PolluxUiState.Thinking ||
            uiState is PolluxUiState.Streaming

    val pendingCount: Int
        get() = queuedTasks.size + if (activeTask != null) 1 else 0
}

fun defaultPolluxWelcomeMessages(): List<PolluxChatMessage> = listOf(
    PolluxChatMessage(
        id = "pollux_welcome",
        isFromUser = false,
        text = "Pollux live across all screens. Ask me to find songs for your listening spot, open Spotify, YouTube Music, or Amazon Music, or jump to Telemetry, Covenants, Music, Catalog, or Ledger."
    )
)

/**
 * Sequential background task queue for Pollux AI requests.
 * Runs independently of the modal bottom sheet lifecycle so users can queue multiple prompts,
 * cancel stalled tasks, or switch tabs while Pollux streams replies in the background.
 */
class PolluxTaskQueue(
    private val scope: CoroutineScope,
    private val streamClient: PolluxStreamClient,
    private val contextProvider: () -> PolluxContextSnapshot,
    private val onTaskCompleted: (PolluxChatMessage) -> Unit = {}
) {
    private val _snapshot = MutableStateFlow(PolluxQueueSnapshot())
    val snapshot: StateFlow<PolluxQueueSnapshot> = _snapshot.asStateFlow()

    private val queueChannel = Channel<PolluxQueuedTask>(Channel.UNLIMITED)
    private val lock = Any()
    private val cancelledTaskIds = mutableSetOf<String>()
    private var activeTaskJob: Job? = null

    init {
        scope.launch {
            for (task in queueChannel) {
                val isCancelledBeforeStart = synchronized(lock) {
                    cancelledTaskIds.remove(task.id)
                }
                if (isCancelledBeforeStart) continue
                executeTask(task)
            }
        }
    }

    fun enqueue(query: String, modelTier: PolluxModelTier): String? {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return null

        val task = PolluxQueuedTask(
            id = "task_${UUID.randomUUID().toString().take(8)}",
            query = trimmed,
            requestedTier = modelTier
        )

        _snapshot.update { current ->
            current.copy(queuedTasks = current.queuedTasks + task)
        }
        queueChannel.trySend(task)
        return task.id
    }

    fun cancelActiveTask() {
        val currentActive = _snapshot.value.activeTask ?: return
        synchronized(lock) {
            cancelledTaskIds.add(currentActive.id)
        }
        activeTaskJob?.cancel(CancellationException("Cancelled by operator"))
    }

    fun removeQueuedTask(taskId: String) {
        synchronized(lock) {
            cancelledTaskIds.add(taskId)
        }
        _snapshot.update { current ->
            current.copy(
                queuedTasks = current.queuedTasks.filterNot { it.id == taskId }
            )
        }
    }

    fun clearAll() {
        val current = _snapshot.value
        synchronized(lock) {
            current.activeTask?.let { cancelledTaskIds.add(it.id) }
            current.queuedTasks.forEach { cancelledTaskIds.add(it.id) }
        }
        activeTaskJob?.cancel(CancellationException("Conversation cleared"))
        _snapshot.value = PolluxQueueSnapshot()
    }

    private suspend fun executeTask(task: PolluxQueuedTask) {
        val priorHistory = _snapshot.value.messages
        val userMsg = PolluxChatMessage(
            id = "u_${UUID.randomUUID().toString().take(8)}",
            isFromUser = true,
            text = task.query
        )

        val runningTask = task.copy(status = PolluxTaskStatus.STREAMING)
        _snapshot.update { current ->
            current.copy(
                uiState = PolluxUiState.Thinking(
                    modelLabel = task.requestedTier.displayName,
                    isFallback = false
                ),
                activeTask = runningTask,
                queuedTasks = current.queuedTasks.filterNot { it.id == task.id },
                messages = current.messages + userMsg
            )
        }

        val liveContext = contextProvider()

        val job = scope.launch(start = kotlinx.coroutines.CoroutineStart.LAZY) {
            try {
                streamClient.askPolluxStream(
                    userQuery = task.query,
                    historyMessages = priorHistory,
                    modelTier = task.requestedTier,
                    currentTab = liveContext.currentTab,
                    operator = liveContext.operator,
                    telemetry = liveContext.telemetry,
                    pendingCovenantPts = liveContext.pendingCovenantPts,
                    transferCount = liveContext.transferCount,
                    redemptionCount = liveContext.redemptionCount,
                    location = liveContext.location,
                    musicAccount = liveContext.musicAccount
                ).collect { event ->
                    when (event) {
                        is PolluxStreamEvent.StageChanged -> {
                            _snapshot.update { current ->
                                val active = current.activeTask
                                current.copy(
                                    activeTask = active?.copy(
                                        activeModelLabel = event.modelLabel,
                                        status = if (event.isFallback) {
                                            PolluxTaskStatus.FALLBACK_RETRY
                                        } else {
                                            PolluxTaskStatus.STREAMING
                                        }
                                    ),
                                    uiState = PolluxUiState.Thinking(
                                        modelLabel = event.modelLabel,
                                        isFallback = event.isFallback
                                    )
                                )
                            }
                        }

                        is PolluxStreamEvent.Chunk -> {
                            _snapshot.update { current ->
                                current.copy(
                                    uiState = PolluxUiState.Streaming(
                                        partialText = event.accumulatedText,
                                        modelLabel = event.modelLabel
                                    )
                                )
                            }
                        }

                        is PolluxStreamEvent.Completed -> {
                            val botMsg = PolluxChatMessage(
                                id = "p_${UUID.randomUUID().toString().take(8)}",
                                isFromUser = false,
                                text = event.fullText,
                                targetTab = event.targetTab,
                                suggestedActionLabel = event.suggestedActionLabel,
                                modelLabel = event.modelLabel,
                                mapSpots = event.mapSpots,
                                suggestedFindSongsQuery = event.suggestedFindSongsQuery
                            )
                            _snapshot.update { current ->
                                current.copy(
                                    uiState = PolluxUiState.Idle,
                                    activeTask = null,
                                    messages = current.messages + botMsg
                                )
                            }
                            onTaskCompleted(botMsg)
                        }
                    }
                }
            } catch (e: CancellationException) {
                val clearedOrCancelled = synchronized(lock) {
                    cancelledTaskIds.remove(task.id)
                }
                if (clearedOrCancelled) {
                    // Only append notice if the conversation wasn't wiped by clearAll()
                    _snapshot.update { current ->
                        if (current.messages.any { it.id == userMsg.id }) {
                            val cancelNotice = PolluxChatMessage(
                                id = "c_${UUID.randomUUID().toString().take(8)}",
                                isFromUser = false,
                                text = "Request cancelled by operator.",
                                isError = true,
                                retryQuery = task.query
                            )
                            current.copy(
                                uiState = PolluxUiState.Idle,
                                activeTask = null,
                                messages = current.messages + cancelNotice
                            )
                        } else {
                            current.copy(uiState = PolluxUiState.Idle, activeTask = null)
                        }
                    }
                } else {
                    throw e
                }
            } catch (e: Exception) {
                Log.e(TAG, "Pollux background task failed", e)
                val errorText = e.localizedMessage ?: "Pollux could not reach Gemini AI."
                val errorMsg = PolluxChatMessage(
                    id = "e_${UUID.randomUUID().toString().take(8)}",
                    isFromUser = false,
                    text = errorText,
                    isError = true,
                    retryQuery = task.query
                )
                _snapshot.update { current ->
                    current.copy(
                        uiState = PolluxUiState.Error(errorText),
                        activeTask = null,
                        messages = current.messages + errorMsg
                    )
                }
            }
        }

        activeTaskJob = job
        val cancelledBeforeLaunch = synchronized(lock) {
            cancelledTaskIds.contains(task.id)
        }
        if (cancelledBeforeLaunch) {
            job.cancel(CancellationException("Cancelled before launch"))
        } else {
            job.start()
        }
        job.join()
        if (activeTaskJob === job) {
            activeTaskJob = null
        }
    }
}
