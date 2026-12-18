package com.example.indianscientists.data.local

import androidx.room.AutoMigration
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.Upsert
import com.example.indianscientists.domain.model.Aarti
import com.example.indianscientists.domain.model.AppLanguage
import com.example.indianscientists.domain.model.DownloadStatus
import com.example.indianscientists.domain.model.LocalizedText
import com.example.indianscientists.domain.model.Category
import com.example.indianscientists.domain.model.Mantra
import com.example.indianscientists.domain.model.VerifiedQuote
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.Json

@Dao
interface ScientistDao {
    @Query("SELECT * FROM scientists ORDER BY sortOrder")
    fun observeAll(): Flow<List<ScientistEntity>>

    @Query("SELECT * FROM scientists WHERE id = :id")
    fun observe(id: String): Flow<ScientistEntity?>

    @Query("SELECT * FROM scientists ORDER BY sortOrder")
    suspend fun getAll(): List<ScientistEntity>

    @Query("SELECT * FROM scientists WHERE id = :id")
    suspend fun get(id: String): ScientistEntity?

    @Query("SELECT COUNT(*) FROM scientists WHERE category IN (:categories)")
    suspend fun count(categories: List<Category>): Int

    @Query("DELETE FROM scientists WHERE category IN (:categories)")
    suspend fun clear(categories: List<Category>)

    @Insert
    suspend fun insertAll(scientists: List<ScientistEntity>)

    @Transaction
    suspend fun replace(categories: List<Category>, scientists: List<ScientistEntity>) {
        clear(categories)
        insertAll(scientists)
    }

    @Query("SELECT scientistId FROM favorites ORDER BY addedAt DESC")
    fun observeFavoriteIds(): Flow<List<String>>

    @Upsert
    suspend fun addFavorite(favorite: FavoriteEntity)

    @Query("DELETE FROM favorites WHERE scientistId = :id")
    suspend fun removeFavorite(id: String)
}

@Dao
interface DailyDao {
    @Query("SELECT * FROM daily_selections WHERE date = :date")
    suspend fun get(date: String): DailySelectionEntity?

    @Query("SELECT scientistId FROM daily_selections WHERE date < :date ORDER BY date")
    suspend fun featuredBefore(date: String): List<String>

    @Query("SELECT * FROM daily_selections WHERE date < :date ORDER BY date DESC")
    fun observeBefore(date: String): Flow<List<DailySelectionEntity>>

    @Upsert
    suspend fun save(selection: DailySelectionEntity)
}

@Dao
interface DownloadDao {
    @Query("SELECT * FROM audio_downloads ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<AudioDownloadEntity>>

    @Query("SELECT * FROM audio_downloads")
    suspend fun getAll(): List<AudioDownloadEntity>

    @Query("SELECT * FROM audio_downloads WHERE scientistId = :id AND language = :language")
    suspend fun get(id: String, language: AppLanguage): AudioDownloadEntity?

    @Upsert
    suspend fun save(download: AudioDownloadEntity)

    @Query("UPDATE audio_downloads SET status = :status WHERE scientistId = :id AND language = :language")
    suspend fun setStatus(id: String, language: AppLanguage, status: DownloadStatus)

    // The worker's updates only apply while the row is RUNNING. If the user paused or deleted the
    // download in the meantime they change nothing and return 0.
    @Query(
        "UPDATE audio_downloads SET status = 'RUNNING' WHERE scientistId = :id AND language = :language " +
            "AND status IN ('QUEUED', 'RUNNING')"
    )
    suspend fun markRunning(id: String, language: AppLanguage): Int

    @Query(
        "UPDATE audio_downloads SET downloadedBytes = :downloaded, totalBytes = :total, etag = :etag " +
            "WHERE scientistId = :id AND language = :language AND status = 'RUNNING'"
    )
    suspend fun setProgress(id: String, language: AppLanguage, downloaded: Long, total: Long, etag: String?): Int

    @Query(
        "UPDATE audio_downloads SET status = 'COMPLETED', localPath = :path, downloadedBytes = :size, totalBytes = :size " +
            "WHERE scientistId = :id AND language = :language AND status = 'RUNNING'"
    )
    suspend fun markCompleted(id: String, language: AppLanguage, path: String, size: Long): Int

    @Query(
        "UPDATE audio_downloads SET status = 'FAILED' WHERE scientistId = :id AND language = :language AND status = 'RUNNING'"
    )
    suspend fun markFailed(id: String, language: AppLanguage): Int

    @Query("DELETE FROM audio_downloads WHERE scientistId = :id AND language = :language")
    suspend fun delete(id: String, language: AppLanguage)

    @Query("DELETE FROM audio_downloads")
    suspend fun deleteAll()
}

class Converters {
    @TypeConverter
    fun textsToJson(value: List<LocalizedText>): String = Json.encodeToString(value)

    @TypeConverter
    fun jsonToTexts(value: String): List<LocalizedText> = Json.decodeFromString(value)

    @TypeConverter
    fun quotesToJson(value: List<VerifiedQuote>): String = Json.encodeToString(value)

    @TypeConverter
    fun jsonToQuotes(value: String): List<VerifiedQuote> = Json.decodeFromString(value)

    @TypeConverter
    fun mantrasToJson(value: List<Mantra>): String = Json.encodeToString(value)

    @TypeConverter
    fun jsonToMantras(value: String): List<Mantra> = Json.decodeFromString(value)

    @TypeConverter
    fun categoriesToJson(value: List<Category>): String = Json.encodeToString(value)

    @TypeConverter
    fun jsonToCategories(value: String): List<Category> = Json.decodeFromString(value)

    @TypeConverter
    fun aartiToJson(value: Aarti?): String? = value?.let { Json.encodeToString(it) }

    @TypeConverter
    fun jsonToAarti(value: String?): Aarti? = value?.let { Json.decodeFromString(it) }
}

@Database(
    entities = [ScientistEntity::class, FavoriteEntity::class, DailySelectionEntity::class, AudioDownloadEntity::class],
    version = 3,
    autoMigrations = [
        AutoMigration(from = 1, to = 2), // Adds mantras and aarti.
        AutoMigration(from = 2, to = 3), // Adds alsoIn.
    ],
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun scientistDao(): ScientistDao
    abstract fun dailyDao(): DailyDao
    abstract fun downloadDao(): DownloadDao
}
