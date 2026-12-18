package com.example.indianscientists

import android.Manifest
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewModelScope
import com.example.indianscientists.domain.model.AppLanguage
import com.example.indianscientists.domain.model.UserSettings
import com.example.indianscientists.domain.repository.SettingsRepository
import com.example.indianscientists.playback.PlayerController
import com.example.indianscientists.ui.AppNavigation
import com.example.indianscientists.ui.onboarding.OnboardingScreen
import com.example.indianscientists.ui.theme.IndianScientistsTheme
import com.example.indianscientists.ui.theme.isDark
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(private val repository: SettingsRepository) : ViewModel() {
    /** Null only until the stored settings have been read. */
    val settings: StateFlow<UserSettings?> = repository.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** A scientist to open because a notification was tapped. */
    val requestedScientist = MutableStateFlow<String?>(null)

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch { repository.update { it.copy(language = language) } }
    }

    /** On Android 13+ the app's language can also be changed in system settings. Returns once that is stored. */
    suspend fun adoptSystemChoice(systemChoice: AppLanguage?) {
        if (systemChoice == null) return
        repository.update { if (it.language == null) it else it.copy(language = systemChoice) }
    }
}

// AppCompatActivity, because it applies the per-app language on every supported Android version.
@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    @Inject lateinit var player: PlayerController
    private val viewModel: MainViewModel by viewModels()
    private val askForNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) handle(intent)

        lifecycleScope.launch {
            viewModel.adoptSystemChoice(appliedLanguage())
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.settings.mapNotNull { it?.language }.distinctUntilChanged().collect(::applyLanguage)
            }
        }

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val current = settings ?: return@setContent
            val dark = isDark(current.theme)
            DisposableEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(style, style)
                onDispose {}
            }
            IndianScientistsTheme(current.appLanguage, dark) {
                if (current.language == null) {
                    OnboardingScreen(suggested = deviceLanguage()) { language ->
                        viewModel.setLanguage(language)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            askForNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                } else {
                    val requested by viewModel.requestedScientist.collectAsStateWithLifecycle()
                    AppNavigation(requested) { viewModel.requestedScientist.value = null }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        player.connect()
    }

    override fun onStop() {
        player.release()
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent) {
        intent.getStringExtra(EXTRA_SCIENTIST)?.let { viewModel.requestedScientist.value = it }
    }

    private fun appliedLanguage(): AppLanguage? = AppLanguage.fromCode(AppCompatDelegate.getApplicationLocales()[0]?.language)

    /** Recreates the activity when the language differs, which reloads every string. */
    private fun applyLanguage(language: AppLanguage) {
        if (appliedLanguage() != language) {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(language.code))
        }
    }

    private fun deviceLanguage(): AppLanguage =
        AppLanguage.fromCode(resources.configuration.locales[0].language) ?: AppLanguage.ENGLISH

    companion object {
        private const val EXTRA_SCIENTIST = "scientistId"

        fun openScientistIntent(context: Context, scientistId: String): Intent =
            Intent(context, MainActivity::class.java)
                .putExtra(EXTRA_SCIENTIST, scientistId)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }
}
