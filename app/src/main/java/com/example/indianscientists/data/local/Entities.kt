package com.example.indianscientists.data.local

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.indianscientists.domain.model.Aarti
import com.example.indianscientists.domain.model.AppLanguage
import com.example.indianscientists.domain.model.AudioDownload
import com.example.indianscientists.domain.model.AudioUrls
import com.example.indianscientists.domain.model.DownloadStatus
import com.example.indianscientists.domain.model.LocalizedText
import com.example.indianscientists.domain.model.Mantra
import com.example.indianscientists.domain.model.Category
import com.example.indianscientists.domain.model.Scientist
import com.example.indianscientists.domain.model.VerifiedQuote

@Entity(tableName = "scientists")
data class ScientistEntity(
    @PrimaryKey val id: String,
    val sortOrder: Int,
    @Embedded(prefix = "name_") val name: LocalizedText,
    @Embedded(prefix = "birthplace_") val birthplace: LocalizedText,
    val birthDate: String,
    val deathDate: String?,
    @Embedded(prefix = "contribution_") val contribution: LocalizedText,
    @Embedded(prefix = "summary_") val summary: LocalizedText,
    @Embedded(prefix = "biography_") val biography: LocalizedText,
    val category: Category,
    val achievements: List<LocalizedText>,
    val awards: List<LocalizedText>,
    val facts: List<LocalizedText>,
    val quotes: List<VerifiedQuote>,
    val imageUrl: String,
    val imageCredit: String,
    val imageSourceUrl: String,
    @Embedded(prefix = "audioUrl_") val audioUrls: AudioUrls,
    val isPopular: Boolean,
    @ColumnInfo(defaultValue = "[]") val mantras: List<Mantra>,
    val aarti: Aarti?,
    @ColumnInfo(defaultValue = "[]") val alsoIn: List<Category>,
) {
    fun toDomain() = Scientist(
        id, name, birthplace, birthDate, deathDate, contribution, summary, biography, category, achievements,
        awards, facts, quotes, imageUrl, imageCredit, imageSourceUrl, audioUrls, isPopular,
        mantras, aarti, alsoIn,
    )
}

@Entity(tableName = "favorites")
data class FavoriteEntity(@PrimaryKey val scientistId: String, val addedAt: Long)

/** One row per day. [date] is ISO formatted, so text order is date order. */
@Entity(tableName = "daily_selections")
data class DailySelectionEntity(
    @PrimaryKey val date: String,
    val scientistId: String,
    val knowledgeIndex: Int,
)

/** Local path and state of one scientist's audio in one language. */
@Entity(tableName = "audio_downloads", primaryKeys = ["scientistId", "language"])
data class AudioDownloadEntity(
    val scientistId: String,
    val language: AppLanguage,
    val status: DownloadStatus,
    val downloadedBytes: Long = 0,
    val totalBytes: Long = 0,
    /** Null when the story is narrated on the device. */
    val url: String?,
    /** Lets an interrupted download check that the file on the server has not changed. */
    val etag: String? = null,
    val localPath: String? = null,
    val createdAt: Long,
) {
    fun toDomain() = AudioDownload(
        scientistId, language, status, downloadedBytes, totalBytes, isNarrated = url == null, localPath = localPath,
    )
}
