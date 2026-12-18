package com.example.indianscientists.data

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.indianscientists.domain.repository.DailyRepository
import com.example.indianscientists.domain.repository.DownloadRepository
import com.example.indianscientists.domain.repository.ScientistRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

/** Deferrable daily upkeep: pick today's scientist, tidy the audio files and fetch newer content. */
@HiltWorker
class ContentSyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val scientists: ScientistRepository,
    private val daily: DailyRepository,
    private val downloads: DownloadRepository,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        daily.scientistOfTheDay()
        downloads.cleanUp()
        return try {
            scientists.refreshFromServer()
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Offline, or the server sent something unusable. The stored content still works.
            if (runAttemptCount < 3) Result.retry() else Result.success()
        }
    }

    companion object {
        fun schedule(workManager: WorkManager) {
            workManager.enqueueUniquePeriodicWork(
                "content-sync",
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<ContentSyncWorker>(1, TimeUnit.DAYS).build(),
            )
        }
    }
}
