package com.example.indianscientists.data.download

import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.indianscientists.data.audio.AudioFiles
import com.example.indianscientists.data.local.AudioDownloadEntity
import com.example.indianscientists.data.local.DownloadDao
import com.example.indianscientists.domain.model.AppLanguage
import com.example.indianscientists.domain.model.AudioDownload
import com.example.indianscientists.domain.model.DownloadStatus
import com.example.indianscientists.domain.repository.DownloadRepository
import com.example.indianscientists.domain.repository.ScientistRepository
import com.example.indianscientists.domain.repository.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DownloadRepositoryImpl @Inject constructor(
    private val dao: DownloadDao,
    private val workManager: WorkManager,
    private val scientists: ScientistRepository,
    private val settings: SettingsRepository,
    private val files: AudioFiles,
) : DownloadRepository {

    override fun observeAll(): Flow<List<AudioDownload>> = dao.observeAll().map { list -> list.map { it.toDomain() } }

    override suspend fun download(scientistId: String, languages: Collection<AppLanguage>) {
        val scientist = scientists.get(scientistId) ?: return
        for (language in languages) {
            val existing = dao.get(scientistId, language)
            val alreadyHandled = when (existing?.status) {
                DownloadStatus.COMPLETED -> existing.localPath?.let { File(it).exists() } == true
                DownloadStatus.QUEUED, DownloadStatus.RUNNING -> true
                else -> false
            }
            if (alreadyHandled) continue
            val url = scientist.audioUrls[language]
            dao.save(
                // Keep the progress of a paused or failed download, unless the recording has moved.
                if (existing != null && existing.url == url && existing.status != DownloadStatus.COMPLETED) {
                    existing.copy(status = DownloadStatus.QUEUED)
                } else {
                    AudioDownloadEntity(
                        scientistId, language, DownloadStatus.QUEUED, url = url, createdAt = System.currentTimeMillis(),
                    )
                }
            )
            enqueue(scientistId, language, isRemote = url != null)
        }
    }

    override suspend fun pause(scientistId: String, language: AppLanguage) {
        dao.setStatus(scientistId, language, DownloadStatus.PAUSED)
        workManager.cancelUniqueWork(workName(scientistId, language))
    }

    override suspend fun resume(scientistId: String, language: AppLanguage) = download(scientistId, listOf(language))

    override suspend fun delete(scientistId: String, language: AppLanguage) {
        val record = dao.get(scientistId, language)
        dao.delete(scientistId, language)
        workManager.cancelUniqueWork(workName(scientistId, language))
        if (record != null) withContext(Dispatchers.IO) {
            val target = files.downloadTarget(scientistId, language, record.url)
            target.delete()
            files.partial(target).delete()
        }
    }

    override suspend fun deleteAll() {
        dao.getAll().forEach { delete(it.scientistId, it.language) }
        cleanUp()
    }

    override suspend fun localFile(scientistId: String, language: AppLanguage): File? =
        dao.get(scientistId, language)
            ?.takeIf { it.status == DownloadStatus.COMPLETED }
            ?.localPath?.let(::File)?.takeIf { it.exists() }

    override suspend fun reapplyNetworkPreference() {
        dao.getAll().filter { it.status == DownloadStatus.QUEUED && it.url != null }
            .forEach { enqueue(it.scientistId, it.language, isRemote = true) }
    }

    override suspend fun cleanUp() = withContext(Dispatchers.IO) {
        val records = dao.getAll()
        // A restored backup lists downloads whose files were not backed up.
        records.filter { it.status == DownloadStatus.COMPLETED && it.localPath?.let { path -> File(path).exists() } != true }
            .forEach { dao.delete(it.scientistId, it.language) }
        // WorkManager restarts interrupted work by itself; this covers work it no longer knows about.
        records.filter { it.status == DownloadStatus.QUEUED || it.status == DownloadStatus.RUNNING }
            .forEach { enqueue(it.scientistId, it.language, it.url != null, ExistingWorkPolicy.KEEP) }

        val expected = records.flatMap {
            val target = files.downloadTarget(it.scientistId, it.language, it.url)
            listOf(target, files.partial(target))
        }.toSet()
        files.downloadsDir.listFiles().orEmpty().filter { it !in expected }.forEach { it.delete() }
        files.trimNarrationCache()
    }

    override fun availableBytes(): Long = files.downloadsDir.usableSpace

    private suspend fun enqueue(
        scientistId: String,
        language: AppLanguage,
        isRemote: Boolean,
        policy: ExistingWorkPolicy = ExistingWorkPolicy.REPLACE,
    ) {
        val network = when {
            !isRemote -> NetworkType.NOT_REQUIRED
            settings.current().downloadOnWifiOnly -> NetworkType.UNMETERED
            else -> NetworkType.CONNECTED
        }
        val request = OneTimeWorkRequestBuilder<DownloadWorker>()
            .setInputData(DownloadWorker.input(scientistId, language))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(network).setRequiresStorageNotLow(true).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS)
            .build()
        workManager.enqueueUniqueWork(workName(scientistId, language), policy, request)
    }

    private fun workName(scientistId: String, language: AppLanguage) = "audio-$scientistId-${language.code}"
}
