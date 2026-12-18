package com.example.indianscientists.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.indianscientists.domain.model.AlarmSource
import com.example.indianscientists.domain.model.AppLanguage
import com.example.indianscientists.domain.model.ClockTime
import com.example.indianscientists.domain.model.ThemeMode
import com.example.indianscientists.domain.model.UserSettings
import com.example.indianscientists.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SettingsRepositoryImpl @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : SettingsRepository {

    private object Keys {
        val language = stringPreferencesKey("language")
        val theme = stringPreferencesKey("theme")
        val knowledgeEnabled = booleanPreferencesKey("knowledge_enabled")
        val knowledgeMinutes = intPreferencesKey("knowledge_minutes")
        val alarmEnabled = booleanPreferencesKey("alarm_enabled")
        val alarmMinutes = intPreferencesKey("alarm_minutes")
        val alarmSource = stringPreferencesKey("alarm_source")
        val autoPlay = booleanPreferencesKey("auto_play")
        val audioLanguage = stringPreferencesKey("audio_language")
        val wifiOnly = booleanPreferencesKey("wifi_only")
        val speed = floatPreferencesKey("playback_speed")
    }

    override val settings: Flow<UserSettings> = dataStore.data.map(::read).distinctUntilChanged()

    override suspend fun current(): UserSettings = settings.first()

    override suspend fun update(transform: (UserSettings) -> UserSettings) {
        dataStore.edit { write(it, transform(read(it))) }
    }

    private fun read(prefs: Preferences): UserSettings {
        val defaults = UserSettings()
        return UserSettings(
            language = AppLanguage.fromCode(prefs[Keys.language]),
            theme = enumOr(prefs[Keys.theme], defaults.theme),
            knowledgeEnabled = prefs[Keys.knowledgeEnabled] ?: defaults.knowledgeEnabled,
            knowledgeTime = prefs[Keys.knowledgeMinutes]?.toClockTime() ?: defaults.knowledgeTime,
            alarmEnabled = prefs[Keys.alarmEnabled] ?: defaults.alarmEnabled,
            alarmTime = prefs[Keys.alarmMinutes]?.toClockTime() ?: defaults.alarmTime,
            alarmSource = enumOr(prefs[Keys.alarmSource], defaults.alarmSource),
            autoPlay = prefs[Keys.autoPlay] ?: defaults.autoPlay,
            audioLanguageOverride = AppLanguage.fromCode(prefs[Keys.audioLanguage]),
            downloadOnWifiOnly = prefs[Keys.wifiOnly] ?: defaults.downloadOnWifiOnly,
            playbackSpeed = prefs[Keys.speed] ?: defaults.playbackSpeed,
        )
    }

    private fun write(prefs: MutablePreferences, value: UserSettings) {
        prefs.setOrRemove(Keys.language, value.language?.code)
        prefs[Keys.theme] = value.theme.name
        prefs[Keys.knowledgeEnabled] = value.knowledgeEnabled
        prefs[Keys.knowledgeMinutes] = value.knowledgeTime.toMinutes()
        prefs[Keys.alarmEnabled] = value.alarmEnabled
        prefs[Keys.alarmMinutes] = value.alarmTime.toMinutes()
        prefs[Keys.alarmSource] = value.alarmSource.name
        prefs[Keys.autoPlay] = value.autoPlay
        prefs.setOrRemove(Keys.audioLanguage, value.audioLanguageOverride?.code)
        prefs[Keys.wifiOnly] = value.downloadOnWifiOnly
        prefs[Keys.speed] = value.playbackSpeed
    }

    private fun MutablePreferences.setOrRemove(key: Preferences.Key<String>, value: String?) {
        if (value == null) remove(key) else set(key, value)
    }

    private fun Int.toClockTime() = ClockTime(this / 60, this % 60)
    private fun ClockTime.toMinutes() = hour * 60 + minute
    private inline fun <reified T : Enum<T>> enumOr(name: String?, default: T): T =
        enumValues<T>().firstOrNull { it.name == name } ?: default
}
