package com.example.indianscientists.data.audio

import android.content.Context
import com.example.indianscientists.domain.model.AppLanguage
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** Decides where audio lives. Everything is in app-specific storage, so no permission is needed. */
@Singleton
class AudioFiles @Inject constructor(@ApplicationContext private val context: Context) {

    val downloadsDir: File get() = File(context.filesDir, "audio").apply { mkdirs() }

    /** Narration made for streaming-style playback. The system may clear it at any time. */
    private val narrationCache: File get() = File(context.cacheDir, "narration").apply { mkdirs() }

    fun downloadTarget(scientistId: String, language: AppLanguage, url: String?): File {
        val extension = url?.substringBefore('?')?.substringAfterLast('/')?.substringAfterLast('.', "")
            ?.takeIf { it.length in 2..4 } ?: if (url == null) "wav" else "audio"
        return File(downloadsDir, "${scientistId}_${language.code}.$extension")
    }

    fun partial(target: File) = File(target.path + ".part")

    /**
     * The script's hash is in the name, so edited content is narrated afresh. "v2" leaves behind files made when
     * narration still followed the phone's speech rate.
     */
    fun narration(scientistId: String, language: AppLanguage, script: String) =
        File(narrationCache, "${scientistId}_${language.code}_${Integer.toHexString(script.hashCode())}_v2.wav")

    fun trimNarrationCache(maxBytes: Long = 150L * 1024 * 1024) {
        var total = 0L
        narrationCache.listFiles().orEmpty().sortedByDescending { it.lastModified() }.forEach { file ->
            total += file.length()
            if (total > maxBytes) file.delete()
        }
    }
}
