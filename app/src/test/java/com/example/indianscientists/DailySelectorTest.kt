package com.example.indianscientists

import com.example.indianscientists.domain.DailySelector
import com.example.indianscientists.domain.model.ClockTime
import com.example.indianscientists.domain.nextOccurrence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.random.Random

class DailySelectorTest {
    private val ids = List(20) { "s$it" }

    private fun simulate(days: Int, seed: Int): List<String> {
        val random = Random(seed)
        return (1..days).fold(emptyList()) { history, _ -> history + DailySelector.pickScientist(ids, history, random) }
    }

    @Test
    fun `nobody repeats until everyone has been featured`() {
        repeat(50) { seed ->
            simulate(60, seed).chunked(20).forEach { round -> assertEquals(ids.toSet(), round.toSet()) }
        }
    }

    @Test
    fun `never the same scientist two days running`() {
        repeat(50) { seed -> simulate(60, seed).zipWithNext { a, b -> assertNotEquals(a, b) } }
    }

    @Test
    fun `a scientist added later is featured before anyone repeats`() {
        assertEquals("new", DailySelector.pickScientist(ids + "new", simulate(20, 1)))
    }

    @Test
    fun `history of removed scientists is ignored and a single scientist still works`() {
        assertEquals("only", DailySelector.pickScientist(listOf("only"), listOf("gone", "only", "only")))
    }

    @Test
    fun `knowledge moves on each time a scientist returns`() {
        assertEquals(0, DailySelector.knowledgeIndex("a", listOf("b")))
        assertEquals(2, DailySelector.knowledgeIndex("a", listOf("a", "b", "a")))
    }

    @Test
    fun `alarm is later today, or tomorrow once the time has passed`() {
        val now = ZonedDateTime.of(2026, 12, 31, 9, 0, 0, 0, ZoneId.of("Asia/Kolkata"))
        assertEquals(now.plusMinutes(1), nextOccurrence(now, ClockTime(9, 1)))
        assertEquals(now.plusDays(1), nextOccurrence(now, ClockTime(9, 0)))
        assertEquals(2027, nextOccurrence(now, ClockTime(8, 59)).year)
    }

    @Test
    fun `alarm in a skipped daylight saving hour still lies in the future`() {
        val now = ZonedDateTime.of(2026, 3, 8, 1, 30, 0, 0, ZoneId.of("America/New_York"))
        assertTrue(nextOccurrence(now, ClockTime(2, 30)).isAfter(now))
    }
}
