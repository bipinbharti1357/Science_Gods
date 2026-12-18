package com.example.indianscientists.data.repository

import android.content.Context
import com.example.indianscientists.domain.model.BabyMantras
import com.example.indianscientists.domain.repository.BabyMantraRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import javax.inject.Inject

/** Reads the small bundled file each time, so it needs neither the database nor a version number. */
class BabyMantraRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val json: Json,
) : BabyMantraRepository {
    override suspend fun get(): BabyMantras = withContext(Dispatchers.IO) {
        json.decodeFromString(context.assets.open("baby_mantras.json").bufferedReader().use { it.readText() })
    }
}
