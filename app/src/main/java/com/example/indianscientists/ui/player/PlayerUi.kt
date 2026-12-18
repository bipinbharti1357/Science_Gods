package com.example.indianscientists.ui.player

import android.content.Intent
import android.speech.tts.TextToSpeech
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.indianscientists.R
import com.example.indianscientists.domain.model.Scientist
import com.example.indianscientists.domain.repository.ScientistRepository
import com.example.indianscientists.playback.PlayerController
import com.example.indianscientists.playback.PlayerError
import com.example.indianscientists.playback.PlayerState
import com.example.indianscientists.ui.components.LanguageSelector
import com.example.indianscientists.ui.components.PlayButton
import com.example.indianscientists.ui.components.Portrait
import com.example.indianscientists.ui.components.ScreenTopBar
import com.example.indianscientists.ui.components.StampPortrait
import com.example.indianscientists.ui.formatDuration
import com.example.indianscientists.ui.theme.LocalAppLanguage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** One instance is shared by every screen, so they all show the same playback. */
@HiltViewModel
class PlayerViewModel @Inject constructor(
    val controller: PlayerController,
    scientists: ScientistRepository,
) : ViewModel() {
    val state: StateFlow<PlayerState> = controller.state

    val scientist: StateFlow<Scientist?> =
        combine(controller.state.map { it.story?.scientistId }.distinctUntilChanged(), scientists.observeAll()) { id, all ->
            all.firstOrNull { it.id == id }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

@Composable
fun MiniPlayer(viewModel: PlayerViewModel, modifier: Modifier = Modifier, onOpen: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val scientist by viewModel.scientist.collectAsStateWithLifecycle()
    val story = state.story ?: return
    val current = scientist ?: return
    Surface(color = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer) {
        Column(Modifier.clickable(onClick = onOpen).then(modifier)) {
            if (state.durationMs > 0) {
                LinearProgressIndicator(
                    progress = { (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(3.dp),
                    drawStopIndicator = {},
                )
            }
            Row(
                Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Portrait(current, Modifier.size(44.dp).clip(MaterialTheme.shapes.small))
                Column(Modifier.weight(1f)) {
                    Text(current.name[LocalAppLanguage.current], style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val error = state.error
                    Text(
                        when {
                            error != null -> errorText(error)
                            state.isBuffering -> stringResource(R.string.preparing_audio)
                            else -> story.language.nativeName
                        },
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                PlayButton(state.isPlaying, state.isBuffering, viewModel.controller::togglePlayPause, size = 44.dp)
                IconButton(onClick = viewModel.controller::stop) { Icon(Icons.Rounded.Close, stringResource(R.string.close_player)) }
            }
        }
    }
}

@Composable
fun PlayerScreen(viewModel: PlayerViewModel, onBack: () -> Unit, onOpenScientist: (String) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val scientist by viewModel.scientist.collectAsStateWithLifecycle()
    val controller = viewModel.controller
    val language = LocalAppLanguage.current
    Scaffold(topBar = { ScreenTopBar(stringResource(R.string.now_playing), onBack) }) { padding ->
        val current = scientist ?: return@Scaffold
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            StampPortrait(current, width = 210.dp)
            Spacer(Modifier.height(20.dp))
            Text(
                current.name[language],
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.clickable { onOpenScientist(current.id) },
            )
            Text(
                current.contribution[language],
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))
            state.error?.let { PlayerErrorMessage(it) }
            SeekBar(state, controller::seekTo)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                IconButton(controller::previous, enabled = state.hasPrevious) { Icon(Icons.Rounded.SkipPrevious, stringResource(R.string.previous), Modifier.size(34.dp)) }
                IconButton({ controller.skipBy(-10_000) }) { Icon(Icons.Rounded.Replay10, stringResource(R.string.rewind_10), Modifier.size(30.dp)) }
                PlayButton(state.isPlaying, state.isBuffering, controller::togglePlayPause, size = 72.dp)
                IconButton({ controller.skipBy(10_000) }) { Icon(Icons.Rounded.Forward10, stringResource(R.string.forward_10), Modifier.size(30.dp)) }
                IconButton(controller::next, enabled = state.hasNext) { Icon(Icons.Rounded.SkipNext, stringResource(R.string.next), Modifier.size(34.dp)) }
            }
            Spacer(Modifier.height(24.dp))
            Text(stringResource(R.string.audio_language), style = MaterialTheme.typography.titleSmall, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(6.dp))
            LanguageSelector(state.story?.language, { controller.play(current.id, it) })
            Spacer(Modifier.height(18.dp))
            Text(stringResource(R.string.playback_speed), style = MaterialTheme.typography.titleSmall, modifier = Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f).forEach { speed ->
                    FilterChip(
                        selected = state.speed == speed,
                        onClick = { controller.setSpeed(speed) },
                        label = { Text("${speed.toString().removeSuffix(".0")}×") },
                    )
                }
            }
        }
    }
}

@Composable
private fun SeekBar(state: PlayerState, onSeek: (Long) -> Unit) {
    // While dragging, the thumb follows the finger rather than the player.
    var dragged by remember(state.story) { mutableStateOf<Float?>(null) }
    val position = dragged ?: if (state.durationMs > 0) state.positionMs.toFloat() / state.durationMs else 0f
    val description = stringResource(R.string.playback_position)
    Slider(
        value = position.coerceIn(0f, 1f),
        onValueChange = { dragged = it },
        onValueChangeFinished = {
            dragged?.let { onSeek((it * state.durationMs).toLong()) }
            dragged = null
        },
        enabled = state.durationMs > 0,
        modifier = Modifier.semantics { contentDescription = description },
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(formatDuration((position * state.durationMs).toLong()), style = MaterialTheme.typography.labelMedium)
        Text(formatDuration(state.durationMs), style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun errorText(error: PlayerError): String = when (error) {
    is PlayerError.VoiceMissing -> stringResource(R.string.error_voice_missing, error.language.nativeName)
    PlayerError.Unavailable -> stringResource(R.string.error_playback)
}

@Composable
fun PlayerErrorMessage(error: PlayerError, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Column(modifier.fillMaxWidth()) {
        Text(errorText(error), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        if (error is PlayerError.VoiceMissing) {
            TextButton(onClick = {
                runCatching { context.startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)) }
            }) { Text(stringResource(R.string.install_voice)) }
        }
    }
}
