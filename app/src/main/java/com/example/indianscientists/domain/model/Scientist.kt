package com.example.indianscientists.domain.model

import androidx.annotation.Keep
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.Period
import java.util.Locale

enum class AppLanguage(val code: String, val nativeName: String) {
    ENGLISH("en", "English"),
    GUJARATI("gu", "ગુજરાતી"),
    HINDI("hi", "हिन्दी");

    val locale: Locale get() = Locale.Builder().setLanguage(code).setRegion("IN").build()

    companion object {
        fun fromCode(code: String?): AppLanguage? = entries.firstOrNull { it.code == code }
    }
}

/** Text that exists in all three app languages. */
@Serializable
data class LocalizedText(val en: String, val gu: String, val hi: String) {
    operator fun get(language: AppLanguage): String = when (language) {
        AppLanguage.ENGLISH -> en
        AppLanguage.GUJARATI -> gu
        AppLanguage.HINDI -> hi
    }
}

/** Recorded audio per language. Null means no recording exists and the story is narrated on the device. */
@Serializable
data class AudioUrls(val en: String? = null, val gu: String? = null, val hi: String? = null) {
    operator fun get(language: AppLanguage): String? = when (language) {
        AppLanguage.ENGLISH -> en
        AppLanguage.GUJARATI -> gu
        AppLanguage.HINDI -> hi
    }?.takeIf { it.isNotBlank() }
}

/** A quotation whose wording was checked against [sourceUrl]. Unsourced quotes do not belong here. */
@Serializable
data class VerifiedQuote(
    val text: LocalizedText,
    val attribution: LocalizedText,
    val sourceUrl: String,
)

/**
 * The words of [text] are the same in every language, written in that language's script; [title] and [meaning] are
 * translated. [title] is null where it would only repeat [text]. [recording], if any, is one recording for all
 * languages: an https URL or asset:///… for a file in assets/. Without one, the phone reads [text] aloud.
 */
@Serializable
data class Mantra(
    val text: LocalizedText,
    val meaning: LocalizedText,
    val title: LocalizedText? = null,
    val recording: String? = null,
)

/** Short mantras for small children, and the format of baby_mantras.json. */
@Serializable
data class BabyMantras(val groups: List<Group>, val tips: List<LocalizedText>) {
    @Serializable
    data class Group(val title: LocalizedText, val mantras: List<Mantra>)
}

/**
 * The mantra collection, and the format of mantras.json: parts, each with groups of entries. An entry is a table row
 * (number, name, short [Entry.detail], short mantra) or a longer mantra (title in [Entry.name], [Entry.text],
 * [Entry.meaning]); every field is optional. As with [Mantra], [Entry.text] is the same words in three scripts, and
 * [Entry.recording] an optional recording of it.
 */
@Serializable
data class MantraCollection(val parts: List<Part>) {
    @Serializable
    data class Part(val id: String, val title: LocalizedText, val intro: LocalizedText? = null, val groups: List<Group>) {
        val mantraCount: Int get() = groups.sumOf { group -> group.entries.count { it.text != null } }
    }

    /** [numberLabel] is shown before each entry's number, e.g. "Day"; [detailLabel] before each entry's detail. */
    @Serializable
    data class Group(
        val title: LocalizedText? = null,
        val intro: LocalizedText? = null,
        val note: LocalizedText? = null,
        val numberLabel: LocalizedText? = null,
        val detailLabel: LocalizedText? = null,
        val entries: List<Entry>,
    )

    @Serializable
    data class Entry(
        val number: Int? = null,
        val name: LocalizedText? = null,
        val detail: LocalizedText? = null,
        val text: LocalizedText? = null,
        val meaning: LocalizedText? = null,
        /** As in [Mantra.recording]. Only for an entry with [text]. */
        val recording: String? = null,
    )
}

/** As with [Mantra], [lyrics] are the same words in three scripts. They were checked against [sourceUrl]. */
@Serializable
data class Aarti(val title: LocalizedText, val lyrics: LocalizedText, val sourceUrl: String)

/** The two parts of the app. They are listed, counted and played separately. */
@Keep // Navigation looks this class up by name.
@Serializable
enum class Section {
    SCIENTISTS, GODS;

    val categories: List<Category> get() = Category.entries.filter { it.section == this }
}

/** Saved by name in scientists.json, gods.json and the database, so do not rename the entries. */
@Keep // Navigation looks this class up by name.
@Serializable
enum class Category(val section: Section) {
    PHYSICS(Section.SCIENTISTS),
    SPACE(Section.SCIENTISTS),
    MATHEMATICS(Section.SCIENTISTS),
    CHEMISTRY(Section.SCIENTISTS),
    BIOLOGY(Section.SCIENTISTS),
    AGRICULTURE(Section.SCIENTISTS),
    ASTRONOMY(Section.SCIENTISTS),
    MEDICINE(Section.SCIENTISTS),
    ENGINEERING(Section.SCIENTISTS),
    DEVA(Section.GODS),
    DEVI(Section.GODS),
    AVATAR(Section.GODS),
    SHIVA_AVATAR(Section.GODS),
    DEVI_AVATAR(Section.GODS),
    DURGA_FORM(Section.GODS),
    MAHAVIDYA(Section.GODS);

    /** True if tradition puts the members in an order, which gods.json follows, so lists can number them. */
    val isOrdered: Boolean get() = this == AVATAR || this == DEVI_AVATAR || this == DURGA_FORM || this == MAHAVIDYA
}

/**
 * One profile: a scientist or, when [section] is [Section.GODS], a deity. For a deity [birthplace] is a sacred place,
 * [achievements] are symbols, [awards] are festivals, and there are no dates. The profile screen labels them so.
 */
data class Scientist(
    val id: String,
    val name: LocalizedText,
    val birthplace: LocalizedText,
    /** ISO date, only a year when the exact day is not known, or empty when not even the century is certain. */
    val birthDate: String,
    /** Same format as [birthDate]; null for a living scientist, or when [birthDate] is empty. */
    val deathDate: String?,
    val contribution: LocalizedText,
    val summary: LocalizedText,
    val biography: LocalizedText,
    val category: Category,
    val achievements: List<LocalizedText>,
    val awards: List<LocalizedText>,
    val facts: List<LocalizedText>,
    val quotes: List<VerifiedQuote>,
    /** Empty, like the credit and source, when no free portrait exists. */
    val imageUrl: String,
    val imageCredit: String,
    val imageSourceUrl: String,
    val audioUrls: AudioUrls,
    val isPopular: Boolean,
    /** Only deities have these. [aarti] may be null for avatars of Shiva and forms of the goddess, which often have none of their own. */
    val mantras: List<Mantra> = emptyList(),
    val aarti: Aarti? = null,
    /** Other categories of the same section that list this profile too, e.g. Hanuman among the avatars of Shiva. */
    val alsoIn: List<Category> = emptyList(),
) {
    val section: Section get() = category.section

    /** Every category that lists this profile, the main one first. */
    val categories: List<Category> get() = listOf(category) + alsoIn

    /** Age at death, or current age if living. Null when the dates are only known to the year. */
    fun age(today: LocalDate): Int? {
        val born = parseFullDate(birthDate) ?: return null
        val end = if (deathDate == null) today else parseFullDate(deathDate) ?: return null
        return Period.between(born, end).years
    }

    val lifeYears: String
        get() = if (birthDate.isEmpty()) "" else listOf(birthDate, deathDate.orEmpty()).joinToString("–") { it.substringBefore('-').trimStart('0') }

    val knowledgeItems: List<KnowledgeItem>
        get() = quotes.map(KnowledgeItem::Quote) + facts.map(KnowledgeItem::Fact)

    companion object {
        fun parseFullDate(value: String): LocalDate? = runCatching { LocalDate.parse(value) }.getOrNull()
    }
}

sealed interface KnowledgeItem {
    data class Quote(val quote: VerifiedQuote) : KnowledgeItem
    data class Fact(val text: LocalizedText) : KnowledgeItem
}

data class ScientistOfTheDay(
    val date: LocalDate,
    val scientist: Scientist,
    val knowledge: KnowledgeItem,
)
