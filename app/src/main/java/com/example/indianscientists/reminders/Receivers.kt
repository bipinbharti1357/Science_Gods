package com.example.indianscientists.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.indianscientists.domain.model.AlarmSource
import com.example.indianscientists.domain.model.Scientist
import com.example.indianscientists.domain.model.UserSettings
import com.example.indianscientists.domain.repository.DailyRepository
import com.example.indianscientists.domain.repository.ScientistRepository
import com.example.indianscientists.domain.repository.SettingsRepository
import com.example.indianscientists.playback.MediaPlaybackService
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Runs when a daily alarm goes off. */
@AndroidEntryPoint
class DailyAlarmReceiver : BroadcastReceiver() {
    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var daily: DailyRepository
    @Inject lateinit var scientists: ScientistRepository
    @Inject lateinit var scheduler: AlarmScheduler
    @Inject lateinit var notifications: NotificationHelper

    override fun onReceive(context: Context, intent: Intent) {
        val reminder = Reminder.entries.firstOrNull { it.name == intent.action } ?: return
        runAsync {
            val current = settings.current()
            scheduler.apply(reminder, current) // Tomorrow's alarm first, in case anything below fails.
            when (reminder) {
                Reminder.KNOWLEDGE -> if (current.knowledgeEnabled) {
                    notifications.showKnowledge(daily.scientistOfTheDay(), current)
                }
                Reminder.AUDIO -> if (current.alarmEnabled) playOrRemind(context, current)
            }
        }
    }

    private suspend fun playOrRemind(context: Context, current: UserSettings) {
        val scientist = chooseScientist(current)
        // Android lets an app start playback from the background only when an exact alarm went off.
        // In every other case the notification offers a Play button instead.
        val started = current.autoPlay && scheduler.canBeExact() && try {
            ContextCompat.startForegroundService(
                context, MediaPlaybackService.playIntent(context, scientist.id, current.audioLanguage),
            )
            true
        } catch (e: IllegalStateException) {
            Log.w("DailyAlarm", "Background playback not allowed, showing a notification", e)
            false
        }
        if (!started) notifications.showAudioReminder(scientist, current)
    }

    private suspend fun chooseScientist(current: UserSettings): Scientist {
        if (current.alarmSource == AlarmSource.FAVORITES) {
            scientists.observeFavoriteIds().first().randomOrNull()?.let { scientists.get(it) }?.let { return it }
        }
        return daily.scientistOfTheDay().scientist
    }
}

/** Alarms are lost on reboot, and go stale when the clock, time zone or exact-alarm permission changes. */
@AndroidEntryPoint
class RescheduleReceiver : BroadcastReceiver() {
    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var scheduler: AlarmScheduler

    override fun onReceive(context: Context, intent: Intent) {
        runAsync { scheduler.apply(settings.current()) }
    }
}

/** Keeps the broadcast alive while [block] runs. */
private fun BroadcastReceiver.runAsync(block: suspend () -> Unit) {
    val pending = goAsync()
    CoroutineScope(Dispatchers.Default).launch {
        try {
            block()
        } catch (e: Exception) {
            Log.e("Reminders", "Reminder failed", e)
        } finally {
            pending.finish()
        }
    }
}
