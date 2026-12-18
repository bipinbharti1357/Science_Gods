package com.example.indianscientists.ui

import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.net.Uri
import android.text.format.DateFormat
import com.example.indianscientists.R
import com.example.indianscientists.domain.model.AppLanguage
import com.example.indianscientists.domain.model.ClockTime
import com.example.indianscientists.domain.model.Scientist
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

fun LocalDate.format(language: AppLanguage, pattern: String = "d MMMM yyyy"): String =
    format(DateTimeFormatter.ofPattern(pattern, language.locale))

/** A full date, or "c. 476 CE" when only the year is known. */
fun formatLifeDate(value: String, language: AppLanguage, resources: Resources): String =
    Scientist.parseFullDate(value)?.format(language)
        // "CE" helps for ancient years such as 476 but looks odd on 1948.
        ?: value.trimStart('0').let { if (it.length < 4) resources.getString(R.string.year_ce, it) else it }

/** Follows the phone's 12 or 24 hour setting. */
fun ClockTime.format(context: Context, language: AppLanguage): String {
    val pattern = if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a"
    return LocalTime.of(hour, minute).format(DateTimeFormatter.ofPattern(pattern, language.locale))
}

fun formatDuration(millis: Long): String {
    val seconds = millis / 1000
    return "%d:%02d".format(java.util.Locale.ROOT, seconds / 60, seconds % 60)
}

fun Context.openUrl(url: String) {
    runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
}
