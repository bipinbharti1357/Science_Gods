package com.example.indianscientists.playback

import android.content.ComponentName
import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.indianscientists.data.audio.AudioResolver
import com.example.indianscientists.domain.model.AppLanguage
import com.example.indianscientists.domain.repository.SettingsRepository
import com.google.common.util.concurrent.ListenableFuture
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

sealed interface PlayerError {
    data class VoiceMissing(val language: AppLanguage) : PlayerError
    data object Unavailable : PlayerError
}

data class PlayerState(
    /** Null when nothing is loaded. */
    val story: StoryId? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val speed: Float = 1f,
    val hasNext: Boolean = false,
    val hasPrevious: Boolean = false,
    val error: PlayerError? = null,
)

/** The UI's remote control for [MediaPlaybackService]. Connected only while the app is on screen. */
@Singleton
class PlayerController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val queueBuilder: PlaybackQueueBuilder,
    private val settings: SettingsRepository,
    private val resolver: AudioResolver,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = _state.asStateFlow()

    private var connection: ListenableFuture<MediaController>? = null
    private var connected: MediaController? = null
    private var ticker: Job? = null

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = publish()
    }

    fun connect() {
        if (connection != null) return
        val token = SessionToken(context, ComponentName(context, MediaPlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        connection = future
        scope.launch {
            val controller = runCatching { future.await() }.getOrNull() ?: return@launch
            if (connection !== future) return@launch // Released while still connecting.
            connected = controller
            controller.addListener(listener)
            publish()
            while (isActive && connected === controller) {
                if (controller.isPlaying) publish()
                delay(POSITION_UPDATE_MS)
            }
        }.also { ticker = it }
    }

    /** Lets the service stop by itself once playback ends. Playback in progress continues. */
    fun release() {
        ticker?.cancel()
        connected?.removeListener(listener)
        connected = null
        connection?.let(MediaController::releaseFuture)
        connection = null
    }

    fun play(scientistId: String, language: AppLanguage) = withController { controller ->
        val story = StoryId(scientistId, language)
        if (controller.currentMediaItem?.mediaId == story.mediaId && controller.playerError == null) {
            if (controller.playbackState == Player.STATE_ENDED) controller.seekToDefaultPosition()
            controller.play()
            return@withController
        }
        val queue = queueBuilder.build(story) ?: return@withController
        controller.setMediaItems(queue.items, queue.startIndex, C.TIME_UNSET)
        controller.prepare()
        controller.play()
    }

    fun togglePlayPause() = withController { controller ->
        when {
            controller.isPlaying || (controller.playWhenReady && controller.playbackState == Player.STATE_BUFFERING) ->
                controller.pause()
            else -> {
                if (controller.playbackState == Player.STATE_IDLE) controller.prepare()
                if (controller.playbackState == Player.STATE_ENDED) controller.seekToDefaultPosition()
                controller.play()
            }
        }
    }

    /** Pauses a story, if one is connected and playing. Does not start the service. */
    fun pause() {
        connected?.takeIf { it.isPlaying }?.pause()
    }

    fun seekTo(positionMs: Long) = withController { it.seekTo(positionMs) }
    fun skipBy(deltaMs: Long) = withController {
        val end = if (it.duration == C.TIME_UNSET) Long.MAX_VALUE else it.duration
        it.seekTo((it.currentPosition + deltaMs).coerceIn(0, end))
    }

    fun next() = withController { recover(it); it.seekToNextMediaItem() }
    fun previous() = withController { recover(it); it.seekToPreviousMediaItem() }

    fun setSpeed(speed: Float) = withController { controller ->
        controller.setPlaybackSpeed(speed)
        settings.update { it.copy(playbackSpeed = speed) }
    }

    fun stop() = withController {
        it.stop()
        it.clearMediaItems()
    }

    /** After an error the player is idle and has to be prepared before it can move on. */
    private fun recover(controller: MediaController) {
        if (controller.playbackState == Player.STATE_IDLE) controller.prepare()
    }

    private fun withController(block: suspend (MediaController) -> Unit) {
        scope.launch {
            connect()
            val controller = connection?.let { future -> runCatching { future.await() }.getOrNull() } ?: return@launch
            block(controller)
        }
    }

    private fun publish() {
        val player = connected ?: return
        _state.value = PlayerState(
            story = player.currentMediaItem?.mediaId?.let(StoryId::fromMediaId),
            isPlaying = player.isPlaying,
            isBuffering = player.playbackState == Player.STATE_BUFFERING && player.playWhenReady,
            positionMs = player.currentPosition.coerceAtLeast(0),
            durationMs = player.duration.takeIf { it != C.TIME_UNSET } ?: 0,
            speed = player.playbackParameters.speed,
            hasNext = player.hasNextMediaItem(),
            hasPrevious = player.hasPreviousMediaItem(),
            error = player.playerError?.let(::describe),
        )
    }

    private fun describe(@Suppress("UNUSED_PARAMETER") error: PlaybackException): PlayerError =
        resolver.missingVoice.value?.let(PlayerError::VoiceMissing) ?: PlayerError.Unavailable

    private companion object {
        const val POSITION_UPDATE_MS = 500L
    }
}
