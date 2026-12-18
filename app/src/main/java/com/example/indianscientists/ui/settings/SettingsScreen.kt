package com.example.indianscientists.ui.settings

import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.indianscientists.R
import com.example.indianscientists.domain.model.AlarmSource
import com.example.indianscientists.domain.model.AppLanguage
import com.example.indianscientists.domain.model.ClockTime
import com.example.indianscientists.domain.model.ThemeMode
import com.example.indianscientists.domain.model.UserSettings
import com.example.indianscientists.domain.repository.DownloadRepository
import com.example.indianscientists.domain.repository.SettingsRepository
import com.example.indianscientists.ui.components.ChoiceRow
import com.example.indianscientists.ui.components.ContentCard
import com.example.indianscientists.ui.components.LanguageSelector
import com.example.indianscientists.ui.components.ScreenTopBar
import com.example.indianscientists.ui.components.SectionTitle
import com.example.indianscientists.ui.components.SettingRow
import com.example.indianscientists.ui.format
import com.example.indianscientists.ui.theme.LocalAppLanguage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repository: SettingsRepository,
    private val downloads: DownloadRepository,
) : ViewModel() {
    val settings: StateFlow<UserSettings?> = repository.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun update(change: (UserSettings) -> UserSettings) {
        viewModelScope.launch { repository.update(change) }
    }

    fun setWifiOnly(value: Boolean) {
        viewModelScope.launch {
            repository.update { it.copy(downloadOnWifiOnly = value) }
            downloads.reapplyNetworkPreference()
        }
    }

    fun clearDownloads() {
        viewModelScope.launch { downloads.deleteAll() }
    }
}

private enum class OpenDialog { ALARM_TIME, KNOWLEDGE_TIME, CLEAR_DOWNLOADS }

@Composable
fun SettingsScreen(viewModel: SettingsViewModel, onBack: () -> Unit, onOpenDownloads: () -> Unit) {
    val current by viewModel.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val language = LocalAppLanguage.current
    var dialog by remember { mutableStateOf<OpenDialog?>(null) }

    // Both can change in system settings, so they are read again each time the screen returns.
    var notificationsAllowed by remember { mutableStateOf(true) }
    var exactAllowed by remember { mutableStateOf(true) }
    LifecycleResumeEffect(Unit) {
        notificationsAllowed = NotificationManagerCompat.from(context).areNotificationsEnabled()
        exactAllowed = context.canScheduleExactAlarms()
        onPauseOrDispose {}
    }
    val askForNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { notificationsAllowed = it }
    fun ensureNotifications() {
        if (!notificationsAllowed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            askForNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    Scaffold(topBar = { ScreenTopBar(stringResource(R.string.settings), onBack) }) { padding ->
        val settings = current ?: return@Scaffold
        Column(
            Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionTitle(stringResource(R.string.section_appearance))
            ContentCard {
                Label(R.string.app_language)
                LanguageSelector(settings.appLanguage, { choice -> viewModel.update { it.copy(language = choice) } })
                Spacer(Modifier.height(14.dp))
                Label(R.string.theme)
                ChoiceRow(ThemeMode.entries, settings.theme, { stringResource(it.label) }, { choice -> viewModel.update { it.copy(theme = choice) } })
            }

            if (!notificationsAllowed && (settings.knowledgeEnabled || settings.alarmEnabled)) {
                Warning(R.string.notifications_blocked, R.string.notifications_blocked_detail) { context.openNotificationSettings() }
            }

            SectionTitle(stringResource(R.string.section_daily_audio))
            ContentCard {
                SwitchRow(R.string.alarm_enable, R.string.alarm_enable_detail, settings.alarmEnabled) { on ->
                    viewModel.update { it.copy(alarmEnabled = on) }
                    if (on) ensureNotifications()
                }
                if (settings.alarmEnabled) {
                    TimeRow(R.string.alarm_time, settings.alarmTime.format(context, language)) { dialog = OpenDialog.ALARM_TIME }
                    if (!exactAllowed) {
                        Warning(R.string.exact_alarm_needed, R.string.exact_alarm_detail) { context.openExactAlarmSettings() }
                    }
                    SwitchRow(R.string.auto_play, R.string.auto_play_detail, settings.autoPlay) { on -> viewModel.update { it.copy(autoPlay = on) } }
                    Label(R.string.alarm_plays)
                    ChoiceRow(AlarmSource.entries, settings.alarmSource, { stringResource(it.label) }, { choice -> viewModel.update { it.copy(alarmSource = choice) } })
                    Spacer(Modifier.height(14.dp))
                }
                Label(R.string.audio_language)
                LanguageSelector(settings.audioLanguage, { choice -> viewModel.update { it.copy(audioLanguageOverride = choice) } })
            }

            SectionTitle(stringResource(R.string.section_knowledge))
            ContentCard {
                SwitchRow(R.string.knowledge_enable, R.string.knowledge_enable_detail, settings.knowledgeEnabled) { on ->
                    viewModel.update { it.copy(knowledgeEnabled = on) }
                    if (on) ensureNotifications()
                }
                if (settings.knowledgeEnabled) {
                    TimeRow(R.string.notification_time, settings.knowledgeTime.format(context, language)) { dialog = OpenDialog.KNOWLEDGE_TIME }
                }
                SettingRow(stringResource(R.string.notification_settings), onClick = { context.openNotificationSettings() })
            }

            SectionTitle(stringResource(R.string.section_offline))
            ContentCard {
                SwitchRow(R.string.wifi_only, null, settings.downloadOnWifiOnly, viewModel::setWifiOnly)
                SettingRow(stringResource(R.string.manage_downloads), onClick = onOpenDownloads)
                SettingRow(stringResource(R.string.clear_downloads), onClick = { dialog = OpenDialog.CLEAR_DOWNLOADS })
            }
        }

        when (dialog) {
            OpenDialog.ALARM_TIME -> TimeDialog(R.string.alarm_time, settings.alarmTime, { dialog = null }) { time ->
                viewModel.update { it.copy(alarmTime = time) }
            }
            OpenDialog.KNOWLEDGE_TIME -> TimeDialog(R.string.notification_time, settings.knowledgeTime, { dialog = null }) { time ->
                viewModel.update { it.copy(knowledgeTime = time) }
            }
            OpenDialog.CLEAR_DOWNLOADS -> AlertDialog(
                onDismissRequest = { dialog = null },
                title = { Text(stringResource(R.string.clear_downloads)) },
                text = { Text(stringResource(R.string.clear_downloads_confirm)) },
                confirmButton = {
                    TextButton({ viewModel.clearDownloads(); dialog = null }) { Text(stringResource(R.string.delete)) }
                },
                dismissButton = { TextButton({ dialog = null }) { Text(stringResource(R.string.cancel)) } },
            )
            null -> Unit
        }
    }
}

private val ThemeMode.label: Int
    get() = when (this) {
        ThemeMode.SYSTEM -> R.string.theme_system
        ThemeMode.LIGHT -> R.string.theme_light
        ThemeMode.DARK -> R.string.theme_dark
    }

private val AlarmSource.label: Int
    get() = when (this) {
        AlarmSource.SCIENTIST_OF_THE_DAY -> R.string.source_today
        AlarmSource.FAVORITES -> R.string.source_favorites
    }

@Composable
private fun Label(text: Int) {
    Text(stringResource(text), style = MaterialTheme.typography.titleSmall)
    Spacer(Modifier.height(6.dp))
}

@Composable
private fun SwitchRow(title: Int, detail: Int?, checked: Boolean, onChange: (Boolean) -> Unit) {
    SettingRow(stringResource(title), detail = detail?.let { stringResource(it) }, onClick = { onChange(!checked) }) {
        Switch(checked, onCheckedChange = onChange)
    }
}

@Composable
private fun TimeRow(title: Int, time: String, onClick: () -> Unit) {
    SettingRow(stringResource(title), onClick = onClick) {
        Text(time, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun Warning(title: Int, detail: Int, onClick: () -> Unit) {
    SettingRow(stringResource(title), detail = stringResource(detail), onClick = onClick) {
        Icon(Icons.Rounded.Warning, null, tint = MaterialTheme.colorScheme.tertiary)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(title: Int, initial: ClockTime, onDismiss: () -> Unit, onConfirm: (ClockTime) -> Unit) {
    val state = rememberTimePickerState(initial.hour, initial.minute, android.text.format.DateFormat.is24HourFormat(LocalContext.current))
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = { TimePicker(state) },
        confirmButton = {
            TextButton({ onConfirm(ClockTime(state.hour, state.minute)); onDismiss() }) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

private fun Context.canScheduleExactAlarms() =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.S || getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

private fun Context.openNotificationSettings() {
    startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
}

private fun Context.openExactAlarmSettings() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName")))
    }
}
