package com.example.indianscientists

import com.example.indianscientists.data.local.DailyDao
import com.example.indianscientists.data.local.DailySelectionEntity
import com.example.indianscientists.data.remote.ContentDto
import com.example.indianscientists.data.remote.GodsDto
import com.example.indianscientists.data.repository.DailyRepositoryImpl
import com.example.indianscientists.domain.model.Scientist
import com.example.indianscientists.domain.model.Section
import com.example.indianscientists.domain.repository.ScientistRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.time.LocalDate

class DailyRepositoryTest {
    private val everyone = (
        Json.decodeFromString<ContentDto>(File("src/main/assets/scientists.json").readText()).scientists +
            Json.decodeFromString<GodsDto>(File("src/main/assets/gods.json").readText()).gods
        ).mapIndexed { i, dto -> dto.toEntity(i).toDomain() }

    private val repository = object : ScientistRepository {
        override fun observeAll(): Flow<List<Scientist>> = flowOf(everyone)
        override fun observe(id: String): Flow<Scientist?> = flowOf(everyone.find { it.id == id })
        override suspend fun getAll() = everyone
        override suspend fun get(id: String) = everyone.find { it.id == id }
        override fun observeFavoriteIds(): Flow<Set<String>> = flowOf(emptySet())
        override suspend fun setFavorite(id: String, favorite: Boolean) = Unit
        override suspend fun refreshFromServer() = false
    }

    private val dao = object : DailyDao {
        val saved = sortedMapOf<String, DailySelectionEntity>()
        override suspend fun get(date: String) = saved[date]
        override suspend fun featuredBefore(date: String) = saved.headMap(date).values.map { it.scientistId }
        override fun observeBefore(date: String): Flow<List<DailySelectionEntity>> = flowOf(saved.headMap(date).values.reversed())
        override suspend fun save(selection: DailySelectionEntity) { saved[selection.date] = selection }
    }

    @Test
    fun `gods are never the scientist of the day`() = runTest {
        val daily = DailyRepositoryImpl(dao, repository)
        val scientists = everyone.filter { it.section == Section.SCIENTISTS }
        val start = LocalDate.of(2026, 1, 1)
        val picked = scientists.indices.map { daily.scientistOfTheDay(start.plusDays(it.toLong())).scientist.id }
        assertEquals(scientists.map { it.id }.toSet(), picked.toSet())
    }
}
