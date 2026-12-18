package com.example.indianscientists

import com.example.indianscientists.data.remote.ContentDto
import com.example.indianscientists.data.remote.GodsDto
import com.example.indianscientists.domain.NarrationScript
import com.example.indianscientists.domain.model.AppLanguage
import com.example.indianscientists.domain.model.BabyMantras
import com.example.indianscientists.domain.model.LocalizedText
import com.example.indianscientists.domain.model.Mantra
import com.example.indianscientists.domain.model.MantraCollection
import com.example.indianscientists.domain.model.Category
import com.example.indianscientists.domain.model.Scientist
import com.example.indianscientists.domain.model.Section
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate

/** Guards scientists.json and gods.json, which are edited by hand. */
class BundledContentTest {
    private val content = Json.decodeFromString<ContentDto>(File("src/main/assets/scientists.json").readText())
    private val gods = Json.decodeFromString<GodsDto>(File("src/main/assets/gods.json").readText())
    private val scientists = (content.scientists + gods.gods).mapIndexed { i, dto -> dto.toEntity(i).toDomain() }

    private val baby = Json.decodeFromString<BabyMantras>(File("src/main/assets/baby_mantras.json").readText())

    private val collection = Json.decodeFromString<MantraCollection>(File("src/main/assets/mantras.json").readText())

    private fun Mantra.allTexts() = listOfNotNull(title, text, meaning)

    private fun Scientist.allTexts(): List<LocalizedText> =
        listOf(name, birthplace, contribution, summary, biography) + achievements + awards + facts +
            quotes.flatMap { listOf(it.text, it.attribution) } + mantras.flatMap { it.allTexts() } +
            listOfNotNull(aarti).flatMap { listOf(it.title, it.lyrics) }

    @Test
    fun `totals are right`() {
        assertEquals(content.scientists.size, content.total)
        assertEquals(gods.gods.size, gods.total)
    }

    @Test
    fun `each file holds only its own section`() {
        content.scientists.forEach { assertEquals(it.id, Section.SCIENTISTS, it.category.section) }
        gods.gods.forEach { assertEquals(it.id, Section.GODS, it.category.section) }
    }

    @Test
    fun `ids are unique`() = assertEquals(scientists.size, scientists.distinctBy { it.id }.size)

    @Test
    fun `every text is filled in and uses the right script`() {
        scientists.forEach { scientist -> scientist.allTexts().forEach { checkScripts(scientist.id, it) } }
        baby.groups.forEach { group ->
            checkScripts("baby", group.title)
            group.mantras.flatMap { it.allTexts() }.forEach { checkScripts("baby", it) }
        }
        baby.tips.forEach { checkScripts("baby", it) }
        collection.parts.forEach { part ->
            (listOfNotNull(part.title, part.intro) + part.groups.flatMap { group ->
                listOfNotNull(group.title, group.intro, group.note, group.numberLabel, group.detailLabel) +
                    group.entries.flatMap { listOfNotNull(it.name, it.detail, it.text, it.meaning) }
            }).forEach { checkScripts(part.id, it) }
        }
    }

    private fun checkScripts(id: String, text: LocalizedText) {
        val gujarati = Regex("[\\u0A80-\\u0AFF]")
        val devanagariLetter = Regex("[\\u0904-\\u0963\\u0966-\\u097F]")
        // A text may be nothing but the Om sign.
        val hindi = Regex("[\\u0904-\\u097F]")
        assertTrue("$id: ${text.en}", text.en.isNotBlank())
        assertFalse("$id: Indic script in English: ${text.en}", gujarati.containsMatchIn(text.en) || devanagariLetter.containsMatchIn(text.en))
        assertTrue("$id: not Gujarati: ${text.gu}", gujarati.containsMatchIn(text.gu) && !devanagariLetter.containsMatchIn(text.gu))
        assertTrue("$id: not Hindi: ${text.hi}", hindi.containsMatchIn(text.hi) && !gujarati.containsMatchIn(text.hi))
    }

    @Test
    fun `a page titles all of its mantras or none, each differently`() = scientists.forEach { scientist ->
        val titles = scientist.mantras.mapNotNull { it.title?.en }
        assertTrue(scientist.id, titles.isEmpty() || titles.size == scientist.mantras.size)
        assertEquals(scientist.id, titles.size, titles.distinct().size)
    }

    @Test
    fun `mantras for children have as many lines in each script, and the longer ones a title`() {
        assertTrue(baby.groups.isNotEmpty() && baby.groups.all { it.mantras.isNotEmpty() })
        baby.groups.flatMap { it.mantras }.forEach {
            assertTrue(it.text.en, it.title != null || it.text.hi.lines().size == 1)
            assertEquals(it.text.en, it.text.hi.lines().size, it.text.gu.lines().size)
            assertEquals(it.text.en, it.text.hi.lines().size, it.text.en.lines().size)
        }
    }

    @Test
    fun `the mantra collection is complete and its mantras have as many lines in each script`() {
        assertEquals(8, collection.parts.size)
        assertEquals(collection.parts.size, collection.parts.distinctBy { it.id }.size)
        collection.parts.forEach { part ->
            assertTrue(part.id, part.groups.isNotEmpty() && part.groups.all { it.entries.isNotEmpty() })
            part.groups.flatMap { it.entries }.forEach { entry ->
                assertTrue(part.id, entry.name != null || entry.text != null)
                entry.text?.let {
                    assertEquals(it.en, it.hi.lines().size, it.gu.lines().size)
                    assertEquals(it.en, it.hi.lines().size, it.en.lines().size)
                }
            }
        }
    }

    @Test
    fun `mantra recordings are https links or files that exist in assets`() {
        val entries = collection.parts.flatMap { part -> part.groups.flatMap { it.entries } }
        entries.forEach { assertTrue("A recording needs a mantra", it.recording == null || it.text != null) }
        val recordings = entries.mapNotNull { it.recording } +
            (scientists.flatMap { it.mantras } + baby.groups.flatMap { it.mantras }).mapNotNull { it.recording }
        recordings.forEach { uri ->
            when {
                uri.startsWith("https://") -> Unit
                uri.startsWith(ASSET) -> assertTrue("Missing file for $uri", File("src/main/assets", uri.removePrefix(ASSET)).isFile)
                else -> throw AssertionError("A recording must start with https:// or $ASSET: $uri")
            }
        }
    }

    private companion object {
        const val ASSET = "asset:///"
    }

    @Test
    fun `every quote names its source`() = scientists.flatMap { it.quotes }.forEach {
        assertTrue(it.sourceUrl.startsWith("https://"))
        assertTrue(it.attribution.en.isNotBlank())
    }

    @Test
    fun `everyone has something for the daily card`() = scientists.forEach { assertTrue(it.id, it.knowledgeItems.isNotEmpty()) }

    @Test
    fun `life dates are sensible`() = scientists.forEach { scientist ->
        val age = scientist.age(LocalDate.of(2026, 1, 1))
        val datesAreComplete = scientist.birthDate.length == 10 && scientist.deathDate?.length != 4
        assertEquals(scientist.id, datesAreComplete, age != null)
        if (age != null) assertTrue(scientist.id, age in 30..105)
    }

    @Test
    fun `portraits are credited`() = scientists.forEach {
        assertEquals(it.id, it.imageUrl.isEmpty(), it.imageCredit.isEmpty())
        assertEquals(it.id, it.imageUrl.isEmpty(), it.imageSourceUrl.isEmpty())
    }

    @Test
    fun `every category has someone in it`() = Category.entries.forEach { category ->
        assertTrue(category.name, scientists.any { it.category == category })
    }

    @Test
    fun `extra categories are new ones from the same section`() = scientists.forEach {
        assertEquals(it.id, it.categories.size, it.categories.distinct().size)
        assertTrue(it.id, it.alsoIn.all { extra -> extra.section == it.section })
    }

    @Test
    fun `Hanuman is listed among the avatars of Shiva`() =
        assertTrue(scientists.single { it.id == "hanuman" }.categories.contains(Category.SHIVA_AVATAR))

    @Test
    fun `ordered groups are complete and in order`() {
        fun ids(category: Category) = scientists.filter { category in it.categories }.map { it.id }
        assertEquals(10, ids(Category.AVATAR).size)
        assertEquals(9, ids(Category.DURGA_FORM).size)
        assertEquals(
            listOf("kali", "tara", "tripurasundari", "bhuvaneshwari", "bhairavi", "chhinnamasta", "dhumavati", "bagalamukhi", "matangi", "kamala"),
            ids(Category.MAHAVIDYA),
        )
        assertEquals("durga", ids(Category.DEVI_AVATAR).first())
    }

    @Test
    fun `gods have no life dates`() = scientists.filter { it.section == Section.GODS }.forEach {
        assertEquals(it.id, "", it.birthDate)
        assertEquals(it.id, null, it.deathDate)
    }

    @Test
    fun `only gods have mantras and aartis, with as many lines in each script`() = scientists.forEach { scientist ->
        val isGod = scientist.section == Section.GODS
        assertEquals(scientist.id, isGod, scientist.mantras.isNotEmpty())
        val aartiIsOptional = scientist.category in setOf(Category.SHIVA_AVATAR, Category.DEVI_AVATAR, Category.DURGA_FORM, Category.MAHAVIDYA)
        if (!aartiIsOptional) assertEquals(scientist.id, isGod, scientist.aarti != null)
        (scientist.mantras.map { it.text } + listOfNotNull(scientist.aarti?.lyrics)).forEach { text ->
            assertEquals(scientist.id, text.hi.lines().size, text.gu.lines().size)
            assertEquals(scientist.id, text.hi.lines().size, text.en.lines().size)
        }
        scientist.aarti?.let { assertTrue(scientist.id, it.sourceUrl.startsWith("https://")) }
    }

    @Test
    fun `ages and years`() {
        val byId = scientists.associateBy { it.id }
        assertEquals(32, byId.getValue("ramanujan").age(LocalDate.now()))
        assertEquals("1887–1920", byId.getValue("ramanujan").lifeYears)
        assertEquals(null, byId.getValue("aryabhata").age(LocalDate.now()))
        assertEquals("476–550", byId.getValue("aryabhata").lifeYears)
        assertEquals("", byId.getValue("charaka").lifeYears)
    }

    @Test
    fun `whole story fits in one narration`() = scientists.forEach { scientist ->
        AppLanguage.entries.forEach { language ->
            val script = NarrationScript.build(scientist, language)
            assertTrue(script.length <= NarrationScript.MAX_LENGTH)
            assertTrue("${scientist.id} $language was shortened", script.contains(scientist.facts.last()[language]))
        }
    }
}
