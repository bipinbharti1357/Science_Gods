package com.example.indianscientists

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import androidx.work.WorkManager
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import com.example.indianscientists.data.ContentSyncWorker
import com.example.indianscientists.domain.repository.DownloadRepository
import com.example.indianscientists.domain.repository.SettingsRepository
import com.example.indianscientists.reminders.AlarmScheduler
import com.example.indianscientists.reminders.NotificationHelper
import dagger.Lazy
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import javax.inject.Inject

@HiltAndroidApp
class IndianScientistsApp : Application(), Configuration.Provider, SingletonImageLoader.Factory {

    @Inject lateinit var workerFactory: HiltWorkerFactory
    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var downloads: DownloadRepository
    @Inject lateinit var scheduler: AlarmScheduler
    @Inject lateinit var notifications: NotificationHelper
    @Inject lateinit var okHttpClient: Lazy<OkHttpClient>
    @Inject lateinit var workManager: Lazy<WorkManager>

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        super.onCreate()
        scope.launch {
            val initial = settings.current()
            notifications.setLanguage(initial.appLanguage)
            scheduler.apply(initial, onlyIfMissing = true)
            ContentSyncWorker.schedule(workManager.get())
            downloads.cleanUp()
        }
        // From here on, any change to a reminder takes effect at once.
        scope.launch {
            settings.settings
                .distinctUntilChangedBy {
                    listOf(it.language, it.knowledgeEnabled, it.knowledgeTime, it.alarmEnabled, it.alarmTime)
                }
                .drop(1)
                .collect {
                    notifications.setLanguage(it.appLanguage)
                    scheduler.apply(it)
                }
        }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader = ImageLoader.Builder(context)
        .components { add(OkHttpNetworkFetcherFactory(callFactory = { okHttpClient.get() })) }
        .crossfade(true)
        .build()
}
