package com.example.indianscientists.playback

import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.example.indianscientists.domain.model.AppLanguage
import com.example.indianscientists.domain.model.Scientist
import com.example.indianscientists.domain.repository.ScientistRepository
import javax.inject.Inject

/** Identifies one story in one language, and converts to and from what Media3 carries around. */
data class StoryId(val scientistId: String, val language: AppLanguage) {
    val mediaId: String get() = "$scientistId|${language.code}"

    /** Resolved to a real file or URL only when the player opens it. See MediaPlaybackService. */
    val uri: Uri get() = Uri.Builder().scheme(SCHEME).authority(scientistId).appendPath(language.code).build()

    companion object {
        const val SCHEME = "scientist-audio"

        fun fromMediaId(mediaId: String): StoryId? {
            val language = AppLanguage.fromCode(mediaId.substringAfterLast('|', "")) ?: return null
            return StoryId(mediaId.substringBeforeLast('|'), language)
        }

        fun fromUri(uri: Uri): StoryId? {
            if (uri.scheme != SCHEME) return null
            val language = AppLanguage.fromCode(uri.lastPathSegment) ?: return null
            return StoryId(uri.authority ?: return null, language)
        }
    }
}

class PlaybackQueue(val items: List<MediaItem>, val startIndex: Int)

class PlaybackQueueBuilder @Inject constructor(private val scientists: ScientistRepository) {

    /** The whole section [start] belongs to, in order, so Next never jumps from a scientist to a god. Null if [start] is unknown. */
    suspend fun build(start: StoryId): PlaybackQueue? {
        val all = scientists.getAll()
        val section = all.firstOrNull { it.id == start.scientistId }?.section ?: return null
        val queue = all.filter { it.section == section }
        return PlaybackQueue(queue.map { it.toMediaItem(start.language) }, queue.indexOfFirst { it.id == start.scientistId })
    }

    private fun Scientist.toMediaItem(language: AppLanguage): MediaItem {
        val story = StoryId(id, language)
        return MediaItem.Builder()
            .setMediaId(story.mediaId)
            .setUri(story.uri)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(name[language])
                    .setArtist(contribution[language])
                    .setArtworkUri(imageUrl.ifEmpty { null }?.let(Uri::parse))
                    .setIsPlayable(true)
                    .setIsBrowsable(false)
                    .build()
            )
            .build()
    }
}
