package com.example.indianscientists.data.download

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.indianscientists.data.audio.AudioFiles
import com.example.indianscientists.data.audio.NarrationSynthesizer
import com.example.indianscientists.data.audio.VoiceMissingException
import com.example.indianscientists.data.local.DownloadDao
import com.example.indianscientists.domain.NarrationScript
import com.example.indianscientists.domain.model.AppLanguage
import com.example.indianscientists.domain.repository.ScientistRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** Saves one scientist's audio in one language, either from the server or by narrating it on the device. */
@HiltWorker
class DownloadWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val dao: DownloadDao,
    private val scientists: ScientistRepository,
    private val synthesizer: NarrationSynthesizer,
    private val downloader: HttpFileDownloader,
    private val files: AudioFiles,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val id = inputData.getString(KEY_ID) ?: return Result.failure()
        val language = AppLanguage.fromCode(inputData.getString(KEY_LANGUAGE)) ?: return Result.failure()
        if (dao.markRunning(id, language) == 0) return Result.success() // Paused or deleted before it started.
        val record = dao.get(id, language) ?: return Result.success()
        val target = files.downloadTarget(id, language, record.url)

        return try {
            if (record.url != null) {
                val partial = files.partial(target)
                downloader.download(record.url, partial, record.etag) { downloaded, total, etag ->
                    dao.setProgress(id, language, downloaded, total, etag)
                }
                if (!partial.renameTo(target)) throw IOException("Could not save ${target.name}")
            } else {
                narrate(id, language, target)
            }
            // Deleted or paused at the last moment: leave nothing behind.
            if (dao.markCompleted(id, language, target.path, target.length()) == 0) target.delete()
            Result.success()
        } catch (e: IOException) {
            val permanent = e is VoiceMissingException || e is DownloadRejectedException
            if (!permanent && runAttemptCount < MAX_RETRIES) {
                Result.retry()
            } else {
                dao.markFailed(id, language)
                Result.failure()
            }
        }
    }

    private suspend fun narrate(id: String, language: AppLanguage, target: File) {
        val scientist = scientists.get(id) ?: throw IOException("Unknown scientist $id")
        val script = NarrationScript.build(scientist, language)
        // Playback may already have narrated this story.
        val cached = files.narration(id, language, script)
        synthesizer.synthesize(script, language, cached)
        withContext(Dispatchers.IO) { cached.copyTo(target, overwrite = true) }
    }

    companion object {
        private const val KEY_ID = "scientistId"
        private const val KEY_LANGUAGE = "language"
        private const val MAX_RETRIES = 4

        fun input(scientistId: String, language: AppLanguage) =
            workDataOf(KEY_ID to scientistId, KEY_LANGUAGE to language.code)
    }
}
