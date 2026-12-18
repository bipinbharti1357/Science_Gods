package com.example.indianscientists.playback

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.example.indianscientists.MainActivity
import com.example.indianscientists.R
import com.example.indianscientists.reminders.NotificationHelper
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import javax.inject.Inject

/**
 * Shows [MantraVoice] to the system as a media player, so mantras get a media notification, lock-screen controls and
 * headset buttons. The sound itself comes from [MantraVoice]; this only reports its state and passes on commands.
 *
 * Text-to-speech cannot pause mid-word, so pausing stops the current mantra and resuming starts it again.
 */
@OptIn(UnstableApi::class)
class MantraSessionPlayer(private val voice: MantraVoice) : SimpleBasePlayer(Looper.getMainLooper()) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    init {
        voice.state.onEach { invalidateState() }.launchIn(scope)
    }

    override fun getState(): State {
        val current = voice.state.value
        val playlist = current.queue.mapIndexed { i, mantra ->
            MediaItemData.Builder("$i:${mantra.key}")
                .setMediaItem(
                    MediaItem.Builder()
                        .setMediaId(mantra.key)
                        .setMediaMetadata(
                            MediaMetadata.Builder()
                                .setTitle(mantra.title)
                                .setArtist(mantra.subtitle)
                                .setArtworkUri(mantra.artworkUri?.let(Uri::parse))
                                .setIsPlayable(true)
                                .setIsBrowsable(false)
                                .build()
                        )
                        .build()
                )
                .build()
        }
        return State.Builder()
            .setAvailableCommands(COMMANDS)
            .setPlaylist(playlist)
            .setCurrentMediaItemIndex(if (playlist.isEmpty()) C.INDEX_UNSET else current.index.coerceIn(playlist.indices))
            .setContentPositionMs(0)
            .setPlayWhenReady(current.isPlaying, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
            .setPlaybackState(
                when {
                    playlist.isEmpty() -> Player.STATE_IDLE
                    current.ended -> Player.STATE_ENDED
                    else -> Player.STATE_READY
                }
            )
            .build()
    }

    override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> {
        if (playWhenReady) voice.resume() else voice.pause()
        return Futures.immediateVoidFuture()
    }

    override fun handlePrepare(): ListenableFuture<*> = Futures.immediateVoidFuture()

    override fun handleStop(): ListenableFuture<*> {
        voice.stop()
        return Futures.immediateVoidFuture()
    }

    override fun handleSeek(mediaItemIndex: Int, positionMs: Long, seekCommand: Int): ListenableFuture<*> {
        when {
            // Play after the end seeks to the default position first: start the queue again from the beginning.
            voice.state.value.ended && seekCommand == Player.COMMAND_SEEK_TO_DEFAULT_POSITION -> voice.skipTo(0)
            mediaItemIndex != C.INDEX_UNSET -> voice.skipTo(mediaItemIndex)
        }
        return Futures.immediateVoidFuture()
    }

    override fun handleRelease(): ListenableFuture<*> {
        scope.cancel()
        return Futures.immediateVoidFuture()
    }

    private companion object {
        val COMMANDS: Player.Commands = Player.Commands.Builder().addAll(
            Player.COMMAND_PLAY_PAUSE,
            Player.COMMAND_PREPARE,
            Player.COMMAND_STOP,
            Player.COMMAND_SEEK_TO_DEFAULT_POSITION,
            Player.COMMAND_SEEK_TO_MEDIA_ITEM,
            Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
            Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
            Player.COMMAND_SEEK_TO_NEXT,
            Player.COMMAND_SEEK_TO_PREVIOUS,
            Player.COMMAND_GET_CURRENT_MEDIA_ITEM,
            Player.COMMAND_GET_TIMELINE,
            Player.COMMAND_GET_METADATA,
            Player.COMMAND_RELEASE,
        ).build()
    }
}

/**
 * Holds the media session for mantras. [MantraVoice] starts it; Media3 makes it a foreground service while a mantra
 * plays. It stops itself when the queue is cleared. Separate from [MediaPlaybackService], which plays stories.
 */
@OptIn(UnstableApi::class)
@AndroidEntryPoint
class MantraPlaybackService : MediaSessionService() {

    @Inject lateinit var voice: MantraVoice
    @Inject lateinit var notifications: NotificationHelper

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        notifications.createChannels()
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this)
                .setChannelId(NotificationHelper.CHANNEL_PLAYBACK)
                .setChannelName(R.string.channel_playback)
                // Its own ID, so a story's notification and a mantra's never replace each other.
                .setNotificationId(NOTIFICATION_ID)
                .build()
                .apply { setSmallIcon(R.drawable.ic_stat_play) }
        )
        val openApp = PendingIntent.getActivity(
            this, REQUEST_OPEN_APP,
            Intent(this, MainActivity::class.java).setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        session = MediaSession.Builder(this, MantraSessionPlayer(voice))
            .setId(SESSION_ID)
            .setSessionActivity(openApp)
            .build()
            // No controller ever connects to this service, so the session has to be added by hand.
            .also(::addSession)

        voice.state.onEach { if (it.queue.isEmpty()) stopSelf() }.launchIn(scope)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    /** Swiping the app away stops the mantras unless they are playing. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!voice.state.value.isPlaying) {
            voice.stop()
            stopSelf()
        }
    }

    override fun onDestroy() {
        scope.cancel()
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }

    private companion object {
        const val SESSION_ID = "mantras"
        const val NOTIFICATION_ID = 1_002
        const val REQUEST_OPEN_APP = 2
    }
}
