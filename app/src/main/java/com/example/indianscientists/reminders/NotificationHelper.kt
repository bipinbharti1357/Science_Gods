package com.example.indianscientists.reminders

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.Build
import androidx.annotation.StringRes
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.example.indianscientists.MainActivity
import com.example.indianscientists.R
import com.example.indianscientists.domain.model.AppLanguage
import com.example.indianscientists.domain.model.KnowledgeItem
import com.example.indianscientists.domain.model.Scientist
import com.example.indianscientists.domain.model.ScientistOfTheDay
import com.example.indianscientists.domain.model.UserSettings
import com.example.indianscientists.playback.MediaPlaybackService
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NotificationHelper @Inject constructor(@ApplicationContext private val context: Context) {
    private val manager = NotificationManagerCompat.from(context)

    /** The app language. Notifications are built outside any activity, so it is tracked here. */
    @Volatile
    var language: AppLanguage = AppLanguage.ENGLISH
        private set

    fun setLanguage(value: AppLanguage) {
        language = value
        createChannels()
    }

    /** Safe to call repeatedly. Doing so also updates the channel names after a language change. */
    fun createChannels() {
        fun channel(id: String, @StringRes name: Int, importance: Int) =
            NotificationChannel(id, localizedString(name), importance)
        context.getSystemService(NotificationManager::class.java).createNotificationChannels(
            listOf(
                channel(CHANNEL_KNOWLEDGE, R.string.channel_knowledge, NotificationManager.IMPORTANCE_DEFAULT),
                channel(CHANNEL_ALARM, R.string.channel_alarm, NotificationManager.IMPORTANCE_HIGH),
                channel(CHANNEL_PLAYBACK, R.string.channel_playback, NotificationManager.IMPORTANCE_LOW),
            )
        )
    }

    fun localizedString(@StringRes id: Int, vararg args: Any): String {
        val configuration = Configuration(context.resources.configuration).apply { setLocale(language.locale) }
        return context.createConfigurationContext(configuration).getString(id, *args)
    }

    suspend fun showKnowledge(today: ScientistOfTheDay, settings: UserSettings) {
        setLanguage(settings.appLanguage)
        val scientist = today.scientist
        val knowledge = when (val item = today.knowledge) {
            is KnowledgeItem.Fact -> item.text[language]
            is KnowledgeItem.Quote -> "“${item.quote.text[language]}”\n— ${item.quote.attribution[language]}"
        }
        show(
            id = ID_KNOWLEDGE,
            channel = CHANNEL_KNOWLEDGE,
            title = localizedString(R.string.notification_today_title, scientist.name[language]),
            summary = scientist.contribution[language],
            details = "$knowledge\n\n${scientist.contribution[language]}",
            scientist = scientist,
            settings = settings,
        )
    }

    suspend fun showAudioReminder(scientist: Scientist, settings: UserSettings) {
        setLanguage(settings.appLanguage)
        show(
            id = ID_ALARM,
            channel = CHANNEL_ALARM,
            title = localizedString(R.string.notification_alarm_title, scientist.name[language]),
            summary = scientist.summary[language],
            details = scientist.summary[language],
            scientist = scientist,
            settings = settings,
        )
    }

    fun cancel(id: Int) = manager.cancel(id)

    private suspend fun show(
        id: Int,
        channel: String,
        title: String,
        summary: String,
        details: String,
        scientist: Scientist,
        settings: UserSettings,
    ) {
        val openProfile = PendingIntent.getActivity(
            context, id, MainActivity.openScientistIntent(context, scientist.id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val play = PendingIntent.getForegroundService(
            context, id, MediaPlaybackService.playIntent(context, scientist.id, settings.audioLanguage, id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_atom)
            .setColor(ContextCompat.getColor(context, R.color.brand))
            .setContentTitle(title)
            .setContentText(summary)
            .setStyle(NotificationCompat.BigTextStyle().bigText(details))
            .setLargeIcon(scientist.imageUrl.ifEmpty { null }?.let { portrait(it) })
            .setContentIntent(openProfile)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .addAction(R.drawable.ic_stat_play, localizedString(R.string.play_audio), play)
            .build()
        val allowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (allowed) manager.notify(id, notification)
    }

    /** A broadcast has only seconds to finish, so a slow network means no picture. */
    private suspend fun portrait(url: String): Bitmap? = withTimeoutOrNull(4_000) {
        val request = ImageRequest.Builder(context).data(url).size(256).allowHardware(false).build()
        (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image?.toBitmap()
    }

    companion object {
        const val CHANNEL_KNOWLEDGE = "daily_knowledge"
        const val CHANNEL_ALARM = "daily_audio"
        const val CHANNEL_PLAYBACK = "playback"
        private const val ID_KNOWLEDGE = 1
        private const val ID_ALARM = 2
    }
}
