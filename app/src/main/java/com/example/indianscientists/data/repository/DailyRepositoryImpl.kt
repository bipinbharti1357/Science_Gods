package com.example.indianscientists.data.repository

import com.example.indianscientists.data.local.DailyDao
import com.example.indianscientists.data.local.DailySelectionEntity
import com.example.indianscientists.domain.DailySelector
import com.example.indianscientists.domain.model.Scientist
import com.example.indianscientists.domain.model.ScientistOfTheDay
import com.example.indianscientists.domain.model.Section
import com.example.indianscientists.domain.repository.DailyRepository
import com.example.indianscientists.domain.repository.ScientistRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DailyRepositoryImpl @Inject constructor(
    private val dao: DailyDao,
    private val scientists: ScientistRepository,
) : DailyRepository {

    // The home screen, the alarm and the background worker can all ask at the same moment.
    private val mutex = Mutex()

    override suspend fun scientistOfTheDay(date: LocalDate): ScientistOfTheDay = mutex.withLock {
        val key = date.toString()
        dao.get(key)?.let { saved ->
            scientists.get(saved.scientistId)?.let { return@withLock saved.toDomain(it) }
        }
        val history = dao.featuredBefore(key)
        val candidates = scientists.getAll().filter { it.section == Section.SCIENTISTS }
        val id = DailySelector.pickScientist(candidates.map { it.id }, history)
        val selection = DailySelectionEntity(key, id, DailySelector.knowledgeIndex(id, history))
        dao.save(selection)
        selection.toDomain(checkNotNull(scientists.get(id)))
    }

    override fun observePrevious(before: LocalDate): Flow<List<ScientistOfTheDay>> =
        combine(dao.observeBefore(before.toString()), scientists.observeAll()) { days, all ->
            val byId = all.associateBy { it.id }
            days.mapNotNull { day -> byId[day.scientistId]?.let { day.toDomain(it) } }
        }

    private fun DailySelectionEntity.toDomain(scientist: Scientist): ScientistOfTheDay {
        val items = scientist.knowledgeItems
        return ScientistOfTheDay(LocalDate.parse(date), scientist, items[knowledgeIndex % items.size])
    }
}
