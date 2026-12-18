package com.example.indianscientists.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import com.example.indianscientists.BuildConfig
import com.example.indianscientists.data.local.FavoriteEntity
import com.example.indianscientists.data.local.ScientistDao
import com.example.indianscientists.data.remote.ContentDto
import com.example.indianscientists.data.remote.GodsDto
import com.example.indianscientists.data.remote.ScientistApi
import com.example.indianscientists.data.remote.ScientistDto
import com.example.indianscientists.domain.model.Scientist
import com.example.indianscientists.domain.model.Section
import com.example.indianscientists.domain.repository.ScientistRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ScientistRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: ScientistDao,
    private val api: ScientistApi,
    private val dataStore: DataStore<Preferences>,
    private val json: Json,
) : ScientistRepository {

    // "content_version" dates from when one file held both sections.
    private val versionKeys = mapOf(
        Section.SCIENTISTS to intPreferencesKey("content_version"),
        Section.GODS to intPreferencesKey("gods_version"),
    )
    private val mutex = Mutex()

    @Volatile
    private var bundledContentLoaded = false

    override fun observeAll(): Flow<List<Scientist>> = flow {
        ensureBundledContent()
        emitAll(dao.observeAll().map { list -> list.map { it.toDomain() } })
    }

    override fun observe(id: String): Flow<Scientist?> = flow {
        ensureBundledContent()
        emitAll(dao.observe(id).map { it?.toDomain() })
    }

    override suspend fun getAll(): List<Scientist> {
        ensureBundledContent()
        return dao.getAll().map { it.toDomain() }
    }

    override suspend fun get(id: String): Scientist? {
        ensureBundledContent()
        return dao.get(id)?.toDomain()
    }

    override fun observeFavoriteIds(): Flow<Set<String>> = dao.observeFavoriteIds().map { it.toSet() }

    override suspend fun setFavorite(id: String, favorite: Boolean) {
        if (favorite) dao.addFavorite(FavoriteEntity(id, System.currentTimeMillis())) else dao.removeFavorite(id)
    }

    override suspend fun refreshFromServer(): Boolean {
        if (BuildConfig.CONTENT_BASE_URL.isBlank()) return false
        ensureBundledContent()
        val scientists = api.getScientists()
        val scientistsChanged = mutex.withLock { storeIfNewer(Section.SCIENTISTS, scientists.version, scientists.scientists) }
        val gods = api.getGods()
        val godsChanged = mutex.withLock { storeIfNewer(Section.GODS, gods.version, gods.gods) }
        return scientistsChanged || godsChanged
    }

    /** Loads the JSON files shipped in the APK on first launch, and again when an app update ships newer content. */
    private suspend fun ensureBundledContent() {
        if (bundledContentLoaded) return
        mutex.withLock {
            if (bundledContentLoaded) return
            val (scientists, gods) = withContext(Dispatchers.IO) {
                json.decodeFromString<ContentDto>(readAsset("scientists.json")) to json.decodeFromString<GodsDto>(readAsset("gods.json"))
            }
            storeIfNewer(Section.SCIENTISTS, scientists.version, scientists.scientists)
            storeIfNewer(Section.GODS, gods.version, gods.gods)
            bundledContentLoaded = true
        }
    }

    private fun readAsset(name: String): String = context.assets.open(name).bufferedReader().use { it.readText() }

    /** Replaces only the entries of [section]. */
    private suspend fun storeIfNewer(section: Section, version: Int, entries: List<ScientistDto>): Boolean {
        // Each file holds one section, and everyone needs a fact or quote.
        if (entries.isEmpty() || entries.any { it.category.section != section || (it.facts.isEmpty() && it.quotes.isEmpty()) }) return false
        val versionKey = versionKeys.getValue(section)
        val stored = dataStore.data.first()[versionKey] ?: 0
        if (version <= stored && dao.count(section.categories) > 0) return false
        // Scientists come before gods wherever both are listed.
        val firstPosition = section.ordinal * 10_000
        dao.replace(section.categories, entries.mapIndexed { index, dto -> dto.toEntity(firstPosition + index) })
        dataStore.edit { it[versionKey] = version }
        return true
    }
}
