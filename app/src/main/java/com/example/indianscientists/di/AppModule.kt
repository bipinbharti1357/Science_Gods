package com.example.indianscientists.di

import android.content.Context
import android.os.Build
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import androidx.work.WorkManager
import com.example.indianscientists.BuildConfig
import com.example.indianscientists.data.download.DownloadRepositoryImpl
import com.example.indianscientists.data.local.AppDatabase
import com.example.indianscientists.data.remote.ScientistApi
import com.example.indianscientists.data.repository.DailyRepositoryImpl
import com.example.indianscientists.data.repository.ScientistRepositoryImpl
import com.example.indianscientists.data.settings.SettingsRepositoryImpl
import com.example.indianscientists.data.repository.BabyMantraRepositoryImpl
import com.example.indianscientists.data.repository.MantraRepositoryImpl
import com.example.indianscientists.domain.repository.BabyMantraRepository
import com.example.indianscientists.domain.repository.MantraRepository
import com.example.indianscientists.domain.repository.DailyRepository
import com.example.indianscientists.domain.repository.DownloadRepository
import com.example.indianscientists.domain.repository.ScientistRepository
import com.example.indianscientists.domain.repository.SettingsRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, "indian_scientists.db").build()

    @Provides
    fun scientistDao(db: AppDatabase) = db.scientistDao()

    @Provides
    fun dailyDao(db: AppDatabase) = db.dailyDao()

    @Provides
    fun downloadDao(db: AppDatabase) = db.downloadDao()

    @Provides
    @Singleton
    fun dataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("settings") }

    @Provides
    @Singleton
    fun workManager(@ApplicationContext context: Context): WorkManager = WorkManager.getInstance(context)

    @Provides
    @Singleton
    fun json(): Json = Json { ignoreUnknownKeys = true }

    /** Wikimedia, which hosts the portraits, turns away clients that do not identify themselves. */
    @Provides
    @Singleton
    fun okHttpClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val agent = "IndianScientistsApp/${BuildConfig.VERSION_NAME} (Android ${Build.VERSION.RELEASE})"
            chain.proceed(chain.request().newBuilder().header("User-Agent", agent).build())
        }
        .build()

    @Provides
    @Singleton
    fun scientistApi(client: OkHttpClient, json: Json): ScientistApi = Retrofit.Builder()
        // The placeholder is never contacted: the repository checks CONTENT_BASE_URL first.
        .baseUrl(BuildConfig.CONTENT_BASE_URL.ifBlank { "https://localhost/" })
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(ScientistApi::class.java)
}

@Module
@InstallIn(SingletonComponent::class)
interface RepositoryModule {
    @Binds fun scientists(impl: ScientistRepositoryImpl): ScientistRepository
    @Binds fun daily(impl: DailyRepositoryImpl): DailyRepository
    @Binds fun settings(impl: SettingsRepositoryImpl): SettingsRepository
    @Binds fun babyMantras(impl: BabyMantraRepositoryImpl): BabyMantraRepository
    @Binds fun mantras(impl: MantraRepositoryImpl): MantraRepository
    @Binds fun downloads(impl: DownloadRepositoryImpl): DownloadRepository
}
