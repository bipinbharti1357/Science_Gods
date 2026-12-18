package com.example.indianscientists.domain.repository

import com.example.indianscientists.domain.model.AppLanguage
import com.example.indianscientists.domain.model.AudioDownload
import com.example.indianscientists.domain.model.BabyMantras
import com.example.indianscientists.domain.model.MantraCollection
import com.example.indianscientists.domain.model.Scientist
import com.example.indianscientists.domain.model.ScientistOfTheDay
import com.example.indianscientists.domain.model.UserSettings
import kotlinx.coroutines.flow.Flow
import java.io.File
import java.time.LocalDate

interface ScientistRepository {
    fun observeAll(): Flow<List<Scientist>>
    fun observe(id: String): Flow<Scientist?>
    suspend fun getAll(): List<Scientist>
    suspend fun get(id: String): Scientist?
    fun observeFavoriteIds(): Flow<Set<String>>
    suspend fun setFavorite(id: String, favorite: Boolean)

    /** Fetches newer content if a server is configured. Returns true if anything changed. */
    suspend fun refreshFromServer(): Boolean
}

interface DailyRepository {
    /** The selection is stored on first request, so it stays the same for the whole day. */
    suspend fun scientistOfTheDay(date: LocalDate = LocalDate.now()): ScientistOfTheDay
    fun observePrevious(before: LocalDate = LocalDate.now()): Flow<List<ScientistOfTheDay>>
}

interface SettingsRepository {
    val settings: Flow<UserSettings>
    suspend fun current(): UserSettings
    suspend fun update(transform: (UserSettings) -> UserSettings)
}

interface DownloadRepository {
    fun observeAll(): Flow<List<AudioDownload>>
    suspend fun download(scientistId: String, languages: Collection<AppLanguage>)
    suspend fun pause(scientistId: String, language: AppLanguage)
    suspend fun resume(scientistId: String, language: AppLanguage)
    suspend fun delete(scientistId: String, language: AppLanguage)
    suspend fun deleteAll()

    /** The finished download, if there is one and its file still exists. */
    suspend fun localFile(scientistId: String, language: AppLanguage): File?

    /** Applies a changed Wi-Fi preference to downloads that are still waiting. */
    suspend fun reapplyNetworkPreference()

    /** Repairs records and removes stray files left by an interrupted run. */
    suspend fun cleanUp()
    fun availableBytes(): Long
}

interface BabyMantraRepository {
    suspend fun get(): BabyMantras
}

interface MantraRepository {
    suspend fun get(): MantraCollection
}
