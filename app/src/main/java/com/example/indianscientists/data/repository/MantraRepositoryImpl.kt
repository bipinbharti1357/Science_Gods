package com.example.indianscientists.data.repository

import android.content.Context
import com.example.indianscientists.domain.model.MantraCollection
import com.example.indianscientists.domain.repository.MantraRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reads the bundled mantras.json, like [BabyMantraRepositoryImpl] without the database or a version number. The file
 * is larger, so it is read once and kept: the list screen and each part's screen share it.
 */
@Singleton
class MantraRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val json: Json,
) : MantraRepository {
    private val lock = Mutex()
    private var cached: MantraCollection? = null

    override suspend fun get(): MantraCollection = lock.withLock {
        cached ?: withContext(Dispatchers.IO) {
            json.decodeFromString<MantraCollection>(context.assets.open("mantras.json").bufferedReader().use { it.readText() })
        }.also { cached = it }
    }
}
