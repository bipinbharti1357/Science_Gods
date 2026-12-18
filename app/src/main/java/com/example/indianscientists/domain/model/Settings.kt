package com.example.indianscientists.domain.model

enum class ThemeMode { SYSTEM, LIGHT, DARK }

enum class AlarmSource { SCIENTIST_OF_THE_DAY, FAVORITES }

data class ClockTime(val hour: Int, val minute: Int)

data class UserSettings(
    /** Null until the user has chosen a language during onboarding. */
    val language: AppLanguage? = null,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val knowledgeEnabled: Boolean = true,
    val knowledgeTime: ClockTime = ClockTime(9, 0),
    val alarmEnabled: Boolean = false,
    val alarmTime: ClockTime = ClockTime(7, 30),
    val alarmSource: AlarmSource = AlarmSource.SCIENTIST_OF_THE_DAY,
    val autoPlay: Boolean = false,
    /** Null means "same as the app language". */
    val audioLanguageOverride: AppLanguage? = null,
    val downloadOnWifiOnly: Boolean = true,
    val playbackSpeed: Float = 1f,
) {
    val appLanguage: AppLanguage get() = language ?: AppLanguage.ENGLISH
    val audioLanguage: AppLanguage get() = audioLanguageOverride ?: appLanguage
}
