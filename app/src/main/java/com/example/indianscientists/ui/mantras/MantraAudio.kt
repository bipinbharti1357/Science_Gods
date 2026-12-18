package com.example.indianscientists.ui.mantras

import android.content.Intent
import android.speech.tts.TextToSpeech
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import com.example.indianscientists.R
import com.example.indianscientists.domain.model.AppLanguage
import com.example.indianscientists.playback.MantraOrigin
import com.example.indianscientists.playback.MantraVoice
import com.example.indianscientists.playback.MantraVoiceState
import com.example.indianscientists.playback.SpokenMantra
import com.example.indianscientists.ui.components.ContentCard
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import androidx.lifecycle.viewModelScope

/** How many times each mantra is read. Children learn by hearing the same mantra again and again. */
val REPEAT_CHOICES = listOf(1, 3, 11)

/**
 * What a screen that plays mantras needs. Playback continues when the screen is left: the mini player shows it, and
 * stops it.
 */
abstract class ListeningViewModel(private val voice: MantraVoice) : ViewModel() {
    val voiceState: StateFlow<MantraVoiceState> = voice.state

    private val _repeat = MutableStateFlow(1)
    val repeat: StateFlow<Int> = _repeat.asStateFlow()

    /** The keys this screen last asked to play. Keys are unique across screens. */
    private val started = MutableStateFlow<List<String>>(emptyList())

    /** Paused, e.g. from the lock screen, partway through mantras this screen started. */
    val canResume: StateFlow<Boolean> = combine(voice.state, started) { state, keys ->
        !state.isPlaying && !state.ended && state.queue.isNotEmpty() && state.queue.map { it.key } == keys
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** This screen, for the mini player to come back to. */
    protected abstract val origin: MantraOrigin

    /** Every mantra on the screen, in order, titled in [language] for the notification and lock screen. */
    protected abstract fun spoken(language: AppLanguage): List<SpokenMantra>

    fun setRepeat(times: Int) {
        _repeat.value = times
    }

    fun playAll(language: AppLanguage) = play(spoken(language))

    fun playOne(key: String, language: AppLanguage) {
        play(listOfNotNull(spoken(language).firstOrNull { it.key == key }))
    }

    fun resume() = voice.resume()

    private fun play(mantras: List<SpokenMantra>) {
        if (mantras.isEmpty()) return
        started.value = mantras.map { it.key }
        voice.play(mantras, origin, repeat = _repeat.value)
    }

    fun stop() = voice.stop()

    fun dismissVoiceMissing() = voice.dismissVoiceMissing()

}

/** The button on each mantra card. */
@Composable
fun SpeakButton(speaking: Boolean, onSpeak: () -> Unit, onStop: () -> Unit, modifier: Modifier = Modifier) {
    FilledTonalIconButton(onClick = if (speaking) onStop else onSpeak, modifier = modifier) {
        Icon(
            if (speaking) Icons.Rounded.Stop else Icons.AutoMirrored.Rounded.VolumeUp,
            contentDescription = stringResource(if (speaking) R.string.mantra_stop else R.string.mantra_listen),
        )
    }
}

/** Shown at the top of a mantra screen: listen to every mantra in turn, and how often to repeat each one. */
@Composable
fun ListenBar(
    state: MantraVoiceState,
    repeat: Int,
    canResume: Boolean,
    onResume: () -> Unit,
    onPlayAll: () -> Unit,
    onStop: () -> Unit,
    onRepeat: (Int) -> Unit,
    onDismissVoiceMissing: () -> Unit,
) {
    val context = LocalContext.current
    ContentCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val speaking = state.speakingKey != null
            Button(onClick = if (speaking) onStop else onPlayAll) {
                Icon(if (speaking) Icons.Rounded.Stop else Icons.AutoMirrored.Rounded.PlaylistPlay, null)
                Text(stringResource(if (speaking) R.string.mantra_stop else R.string.mantra_listen_all), Modifier.padding(start = 6.dp))
            }
            if (!speaking && canResume) {
                OutlinedButton(onClick = onResume) {
                    Icon(Icons.Rounded.PlayArrow, null)
                    Text(stringResource(R.string.mantra_continue), Modifier.padding(start = 6.dp))
                }
            }
        }
        Text(
            stringResource(R.string.mantra_repeat), Modifier.padding(top = 10.dp),
            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            REPEAT_CHOICES.forEach { times ->
                FilterChip(
                    selected = repeat == times,
                    onClick = { onRepeat(times) },
                    label = { Text(stringResource(R.string.mantra_repeat_times, times)) },
                )
            }
        }
        if (state.voiceMissing) {
            Column(Modifier.padding(top = 6.dp)) {
                Text(
                    stringResource(R.string.mantra_voice_missing),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error,
                )
                Row {
                    TextButton(onClick = {
                        runCatching { context.startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)) }
                        onDismissVoiceMissing()
                    }) { Text(stringResource(R.string.install_voice)) }
                }
            }
        }
    }
}
