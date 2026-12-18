package com.example.indianscientists.ui.downloads

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.indianscientists.R
import com.example.indianscientists.data.ConnectivityObserver
import com.example.indianscientists.domain.model.AppLanguage
import com.example.indianscientists.domain.model.AudioDownload
import com.example.indianscientists.domain.model.DownloadStatus
import com.example.indianscientists.domain.model.Scientist
import com.example.indianscientists.domain.repository.DownloadRepository
import com.example.indianscientists.domain.repository.ScientistRepository
import com.example.indianscientists.playback.StoryId
import com.example.indianscientists.ui.components.EmptyMessage
import com.example.indianscientists.ui.components.PlayButton
import com.example.indianscientists.ui.components.Portrait
import com.example.indianscientists.ui.components.ScreenTopBar
import com.example.indianscientists.ui.player.PlayerViewModel
import com.example.indianscientists.ui.theme.LocalAppLanguage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

interface DownloadActions {
    /** Also resumes a paused download and retries a failed one. */
    fun download(scientistId: String, language: AppLanguage)
    fun pause(scientistId: String, language: AppLanguage)
    fun delete(scientistId: String, language: AppLanguage)
}

@Composable
fun statusText(download: AudioDownload): String {
    val size = Formatter.formatShortFileSize(LocalContext.current, download.totalBytes)
    return when (download.status) {
        DownloadStatus.QUEUED -> stringResource(R.string.status_queued)
        DownloadStatus.RUNNING -> when {
            download.isNarrated -> stringResource(R.string.status_preparing)
            else -> listOfNotNull(stringResource(R.string.status_running), download.progress?.let { "${(it * 100).toInt()}%" }).joinToString(" · ")
        }
        DownloadStatus.PAUSED -> stringResource(R.string.status_paused)
        DownloadStatus.COMPLETED -> "${stringResource(R.string.status_completed)} · $size"
        DownloadStatus.FAILED -> stringResource(R.string.status_failed)
    }
}

@Composable
fun DownloadControls(scientistId: String, language: AppLanguage, download: AudioDownload?, actions: DownloadActions) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        val start = { actions.download(scientistId, language) }
        when (download?.status) {
            null -> IconButton(start) { Icon(Icons.Rounded.Download, stringResource(R.string.download)) }
            DownloadStatus.QUEUED, DownloadStatus.RUNNING -> {
                if (download.status == DownloadStatus.RUNNING) Box(Modifier.padding(horizontal = 8.dp)) {
                    val progress = download.progress
                    if (progress == null) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 3.dp)
                    else CircularProgressIndicator({ progress }, Modifier.size(22.dp), strokeWidth = 3.dp)
                }
                if (!download.isNarrated) {
                    IconButton({ actions.pause(scientistId, language) }) { Icon(Icons.Rounded.Pause, stringResource(R.string.pause_download)) }
                }
            }
            DownloadStatus.PAUSED -> IconButton(start) { Icon(Icons.Rounded.PlayArrow, stringResource(R.string.resume_download)) }
            DownloadStatus.FAILED -> IconButton(start) { Icon(Icons.Rounded.Refresh, stringResource(R.string.retry_download)) }
            DownloadStatus.COMPLETED -> Unit
        }
        if (download != null) {
            IconButton({ actions.delete(scientistId, language) }) { Icon(Icons.Rounded.Delete, stringResource(R.string.delete_download)) }
        }
    }
}

data class DownloadsState(
    val items: List<Pair<Scientist, AudioDownload>>,
    val usedBytes: Long,
    val availableBytes: Long,
    val isOnline: Boolean,
)

@HiltViewModel
class DownloadsViewModel @Inject constructor(
    private val downloads: DownloadRepository,
    scientists: ScientistRepository,
    connectivity: ConnectivityObserver,
) : ViewModel(), DownloadActions {
    val state: StateFlow<DownloadsState?> =
        combine(downloads.observeAll(), scientists.observeAll(), connectivity.online) { list, all, online ->
            val byId = all.associateBy { it.id }
            DownloadsState(
                items = list.mapNotNull { download -> byId[download.scientistId]?.let { it to download } },
                usedBytes = list.sumOf { it.downloadedBytes },
                availableBytes = downloads.availableBytes(),
                isOnline = online,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    override fun download(scientistId: String, language: AppLanguage) { viewModelScope.launch { downloads.resume(scientistId, language) } }
    override fun pause(scientistId: String, language: AppLanguage) { viewModelScope.launch { downloads.pause(scientistId, language) } }
    override fun delete(scientistId: String, language: AppLanguage) { viewModelScope.launch { downloads.delete(scientistId, language) } }
}

@Composable
fun DownloadsScreen(viewModel: DownloadsViewModel, playerViewModel: PlayerViewModel, onOpen: (String) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val player by playerViewModel.state.collectAsStateWithLifecycle()
    Scaffold(topBar = { ScreenTopBar(stringResource(R.string.my_downloads)) }) { padding ->
        val downloads = state ?: return@Scaffold
        LazyColumn(
            Modifier.padding(padding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item { StorageSummary(downloads) }
            if (downloads.items.isEmpty()) item { EmptyMessage(stringResource(R.string.downloads_empty)) }
            items(downloads.items, key = { (scientist, download) -> "${scientist.id}-${download.language}" }) { (scientist, download) ->
                Surface(onClick = { onOpen(scientist.id) }, shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Column {
                        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Portrait(scientist, Modifier.size(52.dp).clip(MaterialTheme.shapes.small))
                            Column(Modifier.weight(1f)) {
                                Text(scientist.name[LocalAppLanguage.current], style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "${download.language.nativeName} · ${statusText(download)}",
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (download.status == DownloadStatus.COMPLETED) {
                                val isCurrent = player.story == StoryId(scientist.id, download.language)
                                PlayButton(isCurrent && player.isPlaying, isCurrent && player.isBuffering, onClick = {
                                    if (isCurrent) playerViewModel.controller.togglePlayPause()
                                    else playerViewModel.controller.play(scientist.id, download.language)
                                }, size = 40.dp)
                            }
                            DownloadControls(scientist.id, download.language, download, viewModel)
                        }
                        if (download.status == DownloadStatus.RUNNING || download.status == DownloadStatus.PAUSED) {
                            download.progress?.let { LinearProgressIndicator({ it }, Modifier.fillMaxWidth()) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StorageSummary(state: DownloadsState) {
    val context = LocalContext.current
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(if (state.isOnline) Icons.Rounded.Cloud else Icons.Rounded.CloudOff, null, tint = MaterialTheme.colorScheme.primary)
        Column {
            Text(stringResource(if (state.isOnline) R.string.status_online else R.string.status_offline), style = MaterialTheme.typography.titleSmall)
            Text(
                stringResource(R.string.storage_used, Formatter.formatShortFileSize(context, state.usedBytes)) + " · " +
                    stringResource(R.string.storage_available, Formatter.formatShortFileSize(context, state.availableBytes)),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
