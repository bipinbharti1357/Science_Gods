package com.example.indianscientists.data.remote

import com.example.indianscientists.data.local.ScientistEntity
import com.example.indianscientists.domain.model.Aarti
import com.example.indianscientists.domain.model.AudioUrls
import com.example.indianscientists.domain.model.LocalizedText
import com.example.indianscientists.domain.model.Mantra
import com.example.indianscientists.domain.model.Category
import com.example.indianscientists.domain.model.VerifiedQuote
import kotlinx.serialization.Serializable
import retrofit2.http.GET

interface ScientistApi {
    @GET("scientists.json")
    suspend fun getScientists(): ContentDto

    @GET("gods.json")
    suspend fun getGods(): GodsDto
}

/**
 * The format of scientists.json, shared by the bundled asset and the server. Raise [version] whenever the content changes.
 * [total] is for people reading the file; the app counts [scientists] itself.
 */
@Serializable
data class ContentDto(val version: Int, val total: Int? = null, val scientists: List<ScientistDto>)

/** The format of gods.json. It has its own [version], so either file can change without the other. */
@Serializable
data class GodsDto(val version: Int, val total: Int? = null, val gods: List<ScientistDto>)

@Serializable
data class ScientistDto(
    val id: String,
    val category: Category,
    val alsoIn: List<Category> = emptyList(),
    val popular: Boolean = false,
    val birthDate: String,
    val deathDate: String? = null,
    val name: LocalizedText,
    val birthplace: LocalizedText,
    val contribution: LocalizedText,
    val summary: LocalizedText,
    val biography: LocalizedText,
    val achievements: List<LocalizedText> = emptyList(),
    val awards: List<LocalizedText> = emptyList(),
    val facts: List<LocalizedText>,
    val quotes: List<VerifiedQuote> = emptyList(),
    val imageUrl: String,
    val imageCredit: String,
    val imageSourceUrl: String,
    val audio: AudioUrls = AudioUrls(),
    val mantras: List<Mantra> = emptyList(),
    val aarti: Aarti? = null,
) {
    fun toEntity(sortOrder: Int) = ScientistEntity(
        id = id, sortOrder = sortOrder, name = name, birthplace = birthplace, birthDate = birthDate, deathDate = deathDate,
        contribution = contribution, summary = summary, biography = biography, category = category,
        achievements = achievements, awards = awards, facts = facts, quotes = quotes, imageUrl = imageUrl,
        imageCredit = imageCredit, imageSourceUrl = imageSourceUrl, audioUrls = audio, isPopular = popular,
        mantras = mantras, aarti = aarti, alsoIn = alsoIn,
    )
}
