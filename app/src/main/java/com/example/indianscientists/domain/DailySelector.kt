package com.example.indianscientists.domain

import com.example.indianscientists.domain.model.ClockTime
import java.time.ZonedDateTime
import kotlin.random.Random

/** Rules for the Scientist of the Day. Pure, so they can be unit tested. */
object DailySelector {

    /**
     * Picks at random among the scientists featured least often so far. Nobody repeats until everyone
     * has had a turn, and a scientist added later is picked up naturally.
     *
     * @param history ids already featured, oldest first
     */
    fun pickScientist(allIds: List<String>, history: List<String>, random: Random = Random.Default): String {
        require(allIds.isNotEmpty()) { "No scientists to choose from" }
        val timesFeatured = history.groupingBy { it }.eachCount()
        val fewest = allIds.minOf { timesFeatured[it] ?: 0 }
        val candidates = allIds.filter { (timesFeatured[it] ?: 0) == fewest }
        // Only matters when a new round starts: avoid the same person two days running.
        val fresh = candidates.filter { it != history.lastOrNull() }
        return fresh.ifEmpty { candidates }.random(random)
    }

    /** Each time a scientist comes round again, the next quote or fact is used. */
    fun knowledgeIndex(scientistId: String, history: List<String>): Int = history.count { it == scientistId }
}

/** The next moment the wall clock shows [time], strictly after [now]. */
fun nextOccurrence(now: ZonedDateTime, time: ClockTime): ZonedDateTime {
    val today = now.toLocalDate().atTime(time.hour, time.minute).atZone(now.zone)
    return if (today.isAfter(now)) today else now.toLocalDate().plusDays(1).atTime(time.hour, time.minute).atZone(now.zone)
}
