package com.example.indianscientists.ui.mantras

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.example.indianscientists.R
import com.example.indianscientists.playback.MantraOrigin
import com.example.indianscientists.playback.MantraVoice
import com.example.indianscientists.playback.MantraVoiceState
import com.example.indianscientists.ui.components.PlayButton
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

@HiltViewModel
class MantraMiniPlayerViewModel @Inject constructor(private val voice: MantraVoice) : ViewModel() {
    val state: StateFlow<MantraVoiceState> = voice.state

    fun togglePlayPause() = if (state.value.isPlaying) voice.pause() else voice.resume()
    fun next() = voice.next()
    fun previous() = voice.previous()
    fun stop() = voice.stop()
}

/**
 * Shown above the navigation bar while there are mantras, playing or paused, so they can be followed from any screen.
 * Tapping it opens the screen they came from. Nothing is shown once they are stopped.
 */
@Composable
fun MantraMiniPlayer(viewModel: MantraMiniPlayerViewModel, modifier: Modifier = Modifier, onOpen: (MantraOrigin) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val mantra = state.queue.getOrNull(state.index) ?: return
    val count = state.queue.size
    Surface(color = MaterialTheme.colorScheme.tertiaryContainer, contentColor = MaterialTheme.colorScheme.onTertiaryContainer) {
        Column(Modifier.clickable { state.origin?.let(onOpen) }.then(modifier)) {
            if (count > 1) {
                LinearProgressIndicator(
                    progress = { (state.index + 1f) / count },
                    modifier = Modifier.fillMaxWidth().height(3.dp),
                    color = MaterialTheme.colorScheme.tertiary,
                    drawStopIndicator = {},
                )
            }
            Row(
                Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Artwork(mantra.artworkUri)
                Column(Modifier.weight(1f)) {
                    Text(mantra.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val position = if (count > 1) stringResource(R.string.mantra_position, state.index + 1, count) else null
                    Text(
                        listOfNotNull(position, mantra.subtitle).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (count > 1) {
                    IconButton(onClick = viewModel::previous, enabled = state.index > 0) {
                        Icon(Icons.Rounded.SkipPrevious, stringResource(R.string.previous))
                    }
                }
                PlayButton(
                    state.isPlaying, isBuffering = false, onClick = viewModel::togglePlayPause, size = 44.dp,
                    container = MaterialTheme.colorScheme.tertiary, content = MaterialTheme.colorScheme.onTertiary,
                )
                if (count > 1) {
                    IconButton(onClick = viewModel::next, enabled = state.index < count - 1) {
                        Icon(Icons.Rounded.SkipNext, stringResource(R.string.next))
                    }
                }
                IconButton(onClick = viewModel::stop) { Icon(Icons.Rounded.Close, stringResource(R.string.mantra_close)) }
            }
        }
    }
}

/** The god's picture on a god's page; otherwise a meditation sign. */
@Composable
private fun Artwork(uri: String?) {
    val shape = MaterialTheme.shapes.small
    if (uri != null) {
        AsyncImage(uri, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(44.dp).clip(shape))
    } else {
        Box(
            Modifier.size(44.dp).clip(shape).background(MaterialTheme.colorScheme.tertiary),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.SelfImprovement, null, tint = MaterialTheme.colorScheme.onTertiary) }
    }
}
