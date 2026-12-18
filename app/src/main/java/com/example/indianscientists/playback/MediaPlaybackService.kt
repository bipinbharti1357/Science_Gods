package com.example.indianscientists.playback

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.example.indianscientists.MainActivity
import com.example.indianscientists.R
import com.example.indianscientists.data.audio.AudioResolver
import com.example.indianscientists.domain.model.AppLanguage
import com.example.indianscientists.domain.repository.SettingsRepository
import com.example.indianscientists.reminders.NotificationHelper
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import java.io.IOException
import java.io.InterruptedIOException
import javax.inject.Inject

/**
 * Plays stories in the background. Media3 supplies the media notification, the lock-screen controls
 * and headset buttons from the [MediaSession].
 */
@OptIn(UnstableApi::class)
@AndroidEntryPoint
class MediaPlaybackService : MediaSessionService() {

    @Inject lateinit var resolver: AudioResolver
    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var queueBuilder: PlaybackQueueBuilder
    @Inject lateinit var notifications: NotificationHelper
    @Inject lateinit var okHttpClient: OkHttpClient

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        notifications.createChannels()
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this)
                .setChannelId(NotificationHelper.CHANNEL_PLAYBACK)
                .setChannelName(R.string.channel_playback)
                .build()
                .apply { setSmallIcon(R.drawable.ic_stat_atom) }
        )

        val upstream = DefaultDataSource.Factory(this, OkHttpDataSource.Factory(okHttpClient))
        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(resolving(upstream)))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

        val openApp = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        session = MediaSession.Builder(this, player)
            .setSessionActivity(openApp)
            .setCallback(SessionCallback())
            .build()
            // Normally this happens when a controller connects. An alarm or notification starts the service
            // without one, and Media3 would then never show the media notification.
            .also(::addSession)

        scope.launch { player.setPlaybackSpeed(settings.current().playbackSpeed) }
    }

    /**
     * Swaps our own story URIs for something playable. This runs on the player's loading thread, where
     * blocking is expected, so narration can be made on demand while the player shows as buffering.
     */
    private fun resolving(upstream: DataSource.Factory) = ResolvingDataSource.Factory(
        upstream,
        object : ResolvingDataSource.Resolver {
            override fun resolveDataSpec(dataSpec: DataSpec): DataSpec {
                val story = StoryId.fromUri(dataSpec.uri) ?: return dataSpec
                return try {
                    dataSpec.withUri(runBlocking { resolver.resolve(story.scientistId, story.language) })
                } catch (e: InterruptedException) {
                    Thread.currentThread().interrupt()
                    throw InterruptedIOException().initCause(e) as IOException
                }
            }
        },
    )

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val result = super.onStartCommand(intent, flags, startId)
        if (intent?.action == ACTION_PLAY_STORY) {
            // A foreground start must be confirmed at once. Media3 then replaces this with the media
            // notification, which uses the same ID.
            ServiceCompat.startForeground(
                this,
                DefaultMediaNotificationProvider.DEFAULT_NOTIFICATION_ID,
                preparingNotification(),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
            )
            val story = intent.getStringExtra(EXTRA_STORY)?.let(StoryId::fromMediaId)
            intent.getIntExtra(EXTRA_DISMISS_NOTIFICATION, 0).takeIf { it != 0 }?.let(notifications::cancel)
            scope.launch { play(story) }
        }
        return result
    }

    private suspend fun play(story: StoryId?) {
        val player = session?.player ?: return
        val queue = story?.let { queueBuilder.build(it) }
        if (queue == null) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }
        player.setMediaItems(queue.items, queue.startIndex, C.TIME_UNSET)
        player.prepare()
        player.play()
    }

    private fun preparingNotification() =
        NotificationCompat.Builder(this, NotificationHelper.CHANNEL_PLAYBACK)
            .setSmallIcon(R.drawable.ic_stat_atom)
            .setContentTitle(notifications.localizedString(R.string.preparing_audio))
            .setSilent(true)
            .build()

    override fun onDestroy() {
        scope.cancel()
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }

    private class SessionCallback : MediaSession.Callback {
        // URIs do not survive the trip from a controller, so they are rebuilt from the media ID.
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: List<MediaItem>,
        ): ListenableFuture<List<MediaItem>> = Futures.immediateFuture(
            mediaItems.mapNotNull { item ->
                StoryId.fromMediaId(item.mediaId)?.let { item.buildUpon().setUri(it.uri).build() }
            }
        )
    }

    companion object {
        private const val ACTION_PLAY_STORY = "com.example.indianscientists.PLAY_STORY"
        private const val EXTRA_STORY = "story"
        private const val EXTRA_DISMISS_NOTIFICATION = "dismissNotification"

        /** Start with startForegroundService, or through a foreground-service PendingIntent. */
        fun playIntent(context: Context, scientistId: String, language: AppLanguage, dismissNotification: Int = 0) =
            Intent(context, MediaPlaybackService::class.java)
                .setAction(ACTION_PLAY_STORY)
                .putExtra(EXTRA_STORY, StoryId(scientistId, language).mediaId)
                .putExtra(EXTRA_DISMISS_NOTIFICATION, dismissNotification)
    }
}
