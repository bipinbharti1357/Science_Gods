package com.example.indianscientists.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.indianscientists.domain.model.ClockTime
import com.example.indianscientists.domain.model.UserSettings
import com.example.indianscientists.domain.nextOccurrence
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.ZonedDateTime
import javax.inject.Inject
import javax.inject.Singleton

enum class Reminder { KNOWLEDGE, AUDIO }

/** Each alarm fires once. [DailyAlarmReceiver] sets the next one. */
@Singleton
class AlarmScheduler @Inject constructor(@ApplicationContext private val context: Context) {
    private val alarmManager = context.getSystemService(AlarmManager::class.java)

    fun canBeExact(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()

    /**
     * @param onlyIfMissing leaves alarms that are already set alone. Used when the process starts, because
     * rescheduling then could push an alarm that is just about to be delivered to tomorrow.
     */
    fun apply(settings: UserSettings, onlyIfMissing: Boolean = false) {
        Reminder.entries.forEach { apply(it, settings, onlyIfMissing) }
    }

    fun apply(reminder: Reminder, settings: UserSettings, onlyIfMissing: Boolean = false) {
        val time = settings.timeOf(reminder)
        val existing = pendingIntent(reminder, PendingIntent.FLAG_NO_CREATE)
        when {
            time == null -> existing?.let {
                alarmManager.cancel(it)
                it.cancel()
            }
            onlyIfMissing && existing != null -> Unit
            else -> set(reminder, time)
        }
    }

    private fun set(reminder: Reminder, time: ClockTime) {
        val at = nextOccurrence(ZonedDateTime.now(), time).toInstant().toEpochMilli()
        val intent = checkNotNull(pendingIntent(reminder, PendingIntent.FLAG_UPDATE_CURRENT))
        if (canBeExact()) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
        } else {
            // Without the permission the system may deliver this a little late.
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
        }
    }

    private fun UserSettings.timeOf(reminder: Reminder): ClockTime? = when (reminder) {
        Reminder.KNOWLEDGE -> knowledgeTime.takeIf { knowledgeEnabled && language != null }
        Reminder.AUDIO -> alarmTime.takeIf { alarmEnabled }
    }

    private fun pendingIntent(reminder: Reminder, flag: Int): PendingIntent? = PendingIntent.getBroadcast(
        context, reminder.ordinal,
        Intent(context, DailyAlarmReceiver::class.java).setAction(reminder.name),
        flag or PendingIntent.FLAG_IMMUTABLE,
    )
}
