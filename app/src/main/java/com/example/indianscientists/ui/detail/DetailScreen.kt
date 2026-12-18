package com.example.indianscientists.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.indianscientists.R
import com.example.indianscientists.domain.model.Aarti
import com.example.indianscientists.domain.model.AppLanguage
import com.example.indianscientists.domain.model.AudioDownload
import com.example.indianscientists.domain.model.DownloadStatus
import com.example.indianscientists.domain.model.LocalizedText
import com.example.indianscientists.domain.model.Mantra
import com.example.indianscientists.domain.model.Scientist
import com.example.indianscientists.domain.model.Section
import com.example.indianscientists.domain.model.UserSettings
import com.example.indianscientists.domain.repository.DownloadRepository
import com.example.indianscientists.domain.repository.ScientistRepository
import com.example.indianscientists.domain.repository.SettingsRepository
import com.example.indianscientists.playback.MantraOrigin
import com.example.indianscientists.playback.MantraVoice
import com.example.indianscientists.playback.MantraVoiceState
import com.example.indianscientists.playback.SpokenMantra
import com.example.indianscientists.playback.StoryId
import com.example.indianscientists.ui.components.ContentCard
import com.example.indianscientists.ui.components.LanguageSelector
import com.example.indianscientists.ui.components.MantraCard
import com.example.indianscientists.ui.components.PlayButton
import com.example.indianscientists.ui.components.ScreenTopBar
import com.example.indianscientists.ui.components.SectionTitle
import com.example.indianscientists.ui.components.StampPortrait
import com.example.indianscientists.ui.components.label
import com.example.indianscientists.ui.downloads.DownloadActions
import com.example.indianscientists.ui.downloads.DownloadControls
import com.example.indianscientists.ui.downloads.statusText
import com.example.indianscientists.ui.formatLifeDate
import com.example.indianscientists.ui.home.QuoteText
import com.example.indianscientists.ui.mantras.ListenBar
import com.example.indianscientists.ui.mantras.ListeningViewModel
import com.example.indianscientists.ui.mantras.SpeakButton
import com.example.indianscientists.ui.openUrl
import com.example.indianscientists.ui.player.PlayerErrorMessage
import com.example.indianscientists.ui.player.PlayerViewModel
import com.example.indianscientists.ui.theme.LocalAppLanguage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class DetailState(
    val scientist: Scientist,
    val isFavorite: Boolean,
    val downloads: Map<AppLanguage, AudioDownload>,
    val audioLanguage: AppLanguage,
)

@HiltViewModel
class DetailViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val scientists: ScientistRepository,
    private val downloads: DownloadRepository,
    private val settings: SettingsRepository,
    voice: MantraVoice,
) : ListeningViewModel(voice), DownloadActions {
    private val id: String = checkNotNull(savedState["id"])
    val godId: String get() = id

    override val origin = MantraOrigin.God(id)

    override fun spoken(language: AppLanguage): List<SpokenMantra> {
        val god = state.value?.scientist ?: return emptyList()
        return god.mantras.mapIndexed { i, mantra ->
            SpokenMantra(
                key = mantraKey(i),
                hindiText = mantra.text.hi,
                recording = mantra.recording,
                title = mantra.title?.get(language) ?: mantra.text[language].lineSequence().first(),
                subtitle = god.name[language],
                artworkUri = god.imageUrl.ifEmpty { null },
            )
        }
    }

    val state: StateFlow<DetailState?> = combine(
        scientists.observe(id), scientists.observeFavoriteIds(), downloads.observeAll(), settings.settings,
    ) { scientist, favorites, downloads, settings: UserSettings ->
        scientist?.let {
            DetailState(it, id in favorites, downloads.filter { d -> d.scientistId == id }.associateBy { d -> d.language }, settings.audioLanguage)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun toggleFavorite() = launch { state.value?.let { scientists.setFavorite(id, !it.isFavorite) } }
    fun setAudioLanguage(language: AppLanguage) = launch { settings.update { it.copy(audioLanguageOverride = language) } }
    fun downloadAll() = launch { downloads.download(id, AppLanguage.entries) }

    override fun download(scientistId: String, language: AppLanguage) = launch { downloads.download(scientistId, listOf(language)) }
    override fun pause(scientistId: String, language: AppLanguage) = launch { downloads.pause(scientistId, language) }
    override fun delete(scientistId: String, language: AppLanguage) = launch { downloads.delete(scientistId, language) }

    private fun launch(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }
}

@Composable
fun DetailScreen(viewModel: DetailViewModel, playerViewModel: PlayerViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val language = LocalAppLanguage.current
    Scaffold(
        topBar = {
            ScreenTopBar("", onBack) {
                state?.let {
                    IconButton(onClick = viewModel::toggleFavorite) {
                        Icon(
                            if (it.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            stringResource(if (it.isFavorite) R.string.remove_favorite else R.string.add_favorite),
                            tint = if (it.isFavorite) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        },
    ) { padding ->
        val detail = state ?: return@Scaffold
        val scientist = detail.scientist
        val isGod = scientist.section == Section.GODS
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            Profile(scientist)
            AudioCard(detail, viewModel, playerViewModel)
            TextSection(if (isGod) R.string.god_known_for else R.string.contribution, scientist.contribution[language])
            TextSection(if (isGod) R.string.god_story else R.string.biography, scientist.biography[language])
            if (scientist.mantras.isNotEmpty()) MantraSection(scientist.mantras, viewModel)
            scientist.aarti?.let { AartiSection(it) }
            ListSection(if (isGod) R.string.god_symbols else R.string.achievements, scientist.achievements)
            ListSection(if (isGod) R.string.god_festivals else R.string.awards, scientist.awards)
            ListSection(if (isGod) R.string.god_facts else R.string.facts, scientist.facts)
            scientist.quotes.forEach { quote ->
                Column {
                    SectionTitle(stringResource(R.string.verified_quotes))
                    Spacer(Modifier.height(8.dp))
                    ContentCard(color = MaterialTheme.colorScheme.tertiaryContainer) { QuoteText(quote) }
                }
            }
            if (scientist.imageUrl.isNotEmpty()) {
                val context = LocalContext.current
                Column {
                    Text(
                        stringResource(R.string.image_credit, scientist.imageCredit),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = { context.openUrl(scientist.imageSourceUrl) }) { Text(stringResource(R.string.view_source)) }
                }
            }
        }
    }
}

@Composable
private fun Profile(scientist: Scientist) {
    val language = LocalAppLanguage.current
    val resources = LocalResources.current
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
            StampPortrait(scientist, width = 148.dp)
            Column(Modifier.weight(1f)) {
                Text(scientist.categories.map { stringResource(it.label) }.joinToString(" · "), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.tertiary)
                Text(scientist.name[language], style = MaterialTheme.typography.headlineMedium)
            }
        }
        Text(scientist.summary[language], style = MaterialTheme.typography.titleMedium)
        Column {
            FactLine(if (scientist.section == Section.GODS) R.string.god_place else R.string.birthplace, scientist.birthplace[language])
            if (scientist.birthDate.isNotEmpty()) FactLine(R.string.born, formatLifeDate(scientist.birthDate, language, resources))
            scientist.deathDate?.let { FactLine(R.string.died, formatLifeDate(it, language, resources)) }
            scientist.age(LocalDate.now())?.let {
                FactLine(if (scientist.deathDate == null) R.string.age else R.string.age_at_death, stringResource(R.string.age_years, it))
            }
        }
    }
}

@Composable
private fun FactLine(label: Int, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(label), Modifier.width(112.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun AudioCard(detail: DetailState, viewModel: DetailViewModel, playerViewModel: PlayerViewModel) {
    val player by playerViewModel.state.collectAsStateWithLifecycle()
    val id = detail.scientist.id
    val isCurrent = player.story == StoryId(id, detail.audioLanguage)
    ContentCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.listen_story), style = MaterialTheme.typography.titleMedium)
                if (isCurrent && player.isBuffering) {
                    Text(stringResource(R.string.preparing_audio), style = MaterialTheme.typography.bodySmall)
                }
            }
            PlayButton(isCurrent && player.isPlaying, isCurrent && player.isBuffering, onClick = {
                if (isCurrent) playerViewModel.controller.togglePlayPause()
                else playerViewModel.controller.play(id, detail.audioLanguage)
            })
        }
        if (isCurrent) player.error?.let { PlayerErrorMessage(it, Modifier.padding(top = 8.dp)) }
        Spacer(Modifier.height(12.dp))
        LanguageSelector(detail.audioLanguage, viewModel::setAudioLanguage)
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.download_heading), style = MaterialTheme.typography.titleSmall)
        AppLanguage.entries.forEach { language ->
            val download = detail.downloads[language]
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(language.nativeName, style = MaterialTheme.typography.bodyMedium)
                    if (download != null) {
                        Text(statusText(download), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                DownloadControls(id, language, download, viewModel)
            }
        }
        if (detail.downloads.count { it.value.isActive || it.value.status == DownloadStatus.COMPLETED } < AppLanguage.entries.size) {
            OutlinedButton(onClick = viewModel::downloadAll, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.download_all_languages))
            }
        }
    }
}

@Composable
private fun TextSection(title: Int, text: String) {
    Column {
        SectionTitle(stringResource(title))
        Spacer(Modifier.height(4.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun MantraSection(mantras: List<Mantra>, viewModel: DetailViewModel) {
    val voice: MantraVoiceState by viewModel.voiceState.collectAsStateWithLifecycle()
    val repeat by viewModel.repeat.collectAsStateWithLifecycle()
    val canResume by viewModel.canResume.collectAsStateWithLifecycle()
    val language = LocalAppLanguage.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionTitle(stringResource(R.string.god_mantras))
        ListenBar(voice, repeat, canResume, viewModel::resume, { viewModel.playAll(language) }, viewModel::stop, viewModel::setRepeat, viewModel::dismissVoiceMissing)
        mantras.forEachIndexed { i, mantra ->
            val key = viewModel.mantraKey(i)
            val speaking = voice.speakingKey == key
            MantraCard(mantra, speaking = speaking, speaker = { SpeakButton(speaking, { viewModel.playOne(key, language) }, viewModel::stop) })
        }
    }
}

/** Unique across screens: see [ListeningViewModel]. Includes the god, as several god pages can be open at once. */
private fun DetailViewModel.mantraKey(index: Int) = "god:$godId:$index"

/** Closed at first, because some aartis are longer than the rest of the page. */
@Composable
private fun AartiSection(aarti: Aarti) {
    val language = LocalAppLanguage.current
    val context = LocalContext.current
    var isOpen by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionTitle(stringResource(R.string.god_aarti))
        ContentCard {
            Text(aarti.title[language], style = MaterialTheme.typography.titleMedium)
            if (isOpen) {
                Spacer(Modifier.height(10.dp))
                Text(aarti.lyrics[language], style = MaterialTheme.typography.bodyLarge)
                TextButton(onClick = { context.openUrl(aarti.sourceUrl) }) { Text(stringResource(R.string.view_source)) }
            }
            Spacer(Modifier.height(10.dp))
            OutlinedButton(onClick = { isOpen = !isOpen }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(if (isOpen) R.string.hide_aarti else R.string.show_aarti))
            }
        }
    }
}

@Composable
private fun ListSection(title: Int, entries: List<LocalizedText>) {
    if (entries.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SectionTitle(stringResource(title))
        entries.forEach { entry ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("•", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.tertiary)
                Text(entry[LocalAppLanguage.current], style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}
