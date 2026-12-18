package com.example.indianscientists.playback

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.OkHttpClient
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Plays recorded mantras for [MantraVoice]: an https URL, or asset:///… for a file bundled in the app. Streamed
 * recordings are cached as they play, so a mantra heard once also plays offline. Call only from the main thread.
 */
@OptIn(UnstableApi::class)
@Singleton
class MantraRecordings @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient,
) {
    private val cache by lazy {
        SimpleCache(
            File(context.cacheDir, "mantra_recordings"),
            LeastRecentlyUsedCacheEvictor(MAX_CACHE_BYTES),
            StandaloneDatabaseProvider(context),
        )
    }

    private var exoPlayer: ExoPlayer? = null

    private fun player(): ExoPlayer = exoPlayer ?: ExoPlayer.Builder(context)
        .setMediaSourceFactory(
            DefaultMediaSourceFactory(
                CacheDataSource.Factory()
                    .setCache(cache)
                    .setUpstreamDataSourceFactory(DefaultDataSource.Factory(context, OkHttpDataSource.Factory(okHttpClient)))
                    .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
            )
        )
        // Like the spoken mantras, and unlike stories, this does not take audio focus: MantraVoice pauses stories itself.
        .setAudioAttributes(
            AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
            /* handleAudioFocus = */ false,
        )
        .build()
        .also { exoPlayer = it }

    /** Plays [uri] to the end. Throws if it cannot be played, e.g. offline and not cached. Cancelling stops it. */
    suspend fun play(uri: String) {
        val player = player()
        var listener: Player.Listener? = null
        try {
            suspendCancellableCoroutine { continuation ->
                listener = object : Player.Listener {
                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playbackState == Player.STATE_ENDED && continuation.isActive) continuation.resume(Unit)
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        if (continuation.isActive) continuation.resumeWithException(error)
                    }
                }.also(player::addListener)
                player.setMediaItem(MediaItem.fromUri(uri))
                player.prepare()
                player.play()
            }
        } finally {
            // Runs on the main thread, where the player lives, also when cancelled.
            listener?.let(player::removeListener)
            player.stop()
        }
    }

    private companion object {
        const val MAX_CACHE_BYTES = 100L * 1024 * 1024
    }
}
