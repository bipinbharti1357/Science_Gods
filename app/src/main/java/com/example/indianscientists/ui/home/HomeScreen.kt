package com.example.indianscientists.ui.home

import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.indianscientists.R
import com.example.indianscientists.data.ConnectivityObserver
import com.example.indianscientists.domain.model.AppLanguage
import com.example.indianscientists.domain.model.DownloadStatus
import com.example.indianscientists.domain.model.KnowledgeItem
import com.example.indianscientists.domain.model.Category
import com.example.indianscientists.domain.model.Scientist
import com.example.indianscientists.domain.model.ScientistOfTheDay
import com.example.indianscientists.domain.model.Section
import com.example.indianscientists.domain.model.UserSettings
import com.example.indianscientists.domain.model.VerifiedQuote
import com.example.indianscientists.domain.repository.DailyRepository
import com.example.indianscientists.domain.repository.DownloadRepository
import com.example.indianscientists.domain.repository.ScientistRepository
import com.example.indianscientists.domain.repository.SettingsRepository
import com.example.indianscientists.playback.StoryId
import com.example.indianscientists.ui.components.ContentCard
import com.example.indianscientists.ui.components.LanguageSelector
import com.example.indianscientists.ui.components.PlayButton
import com.example.indianscientists.ui.components.Portrait
import com.example.indianscientists.ui.components.SectionTitle
import com.example.indianscientists.ui.components.StampPortrait
import com.example.indianscientists.ui.components.label
import com.example.indianscientists.ui.format
import com.example.indianscientists.ui.openUrl
import com.example.indianscientists.ui.player.PlayerErrorMessage
import com.example.indianscientists.ui.player.PlayerViewModel
import com.example.indianscientists.ui.theme.LocalAppLanguage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject

data class HomeState(
    val today: ScientistOfTheDay,
    val total: Int,
    val popular: List<Scientist>,
    val popularGods: List<Scientist>,
    val favorites: List<Scientist>,
    val savedStories: Int,
    val savedBytes: Long,
    val settings: UserSettings,
    val isOnline: Boolean,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val daily: DailyRepository,
    private val settings: SettingsRepository,
    scientists: ScientistRepository,
    downloads: DownloadRepository,
    connectivity: ConnectivityObserver,
) : ViewModel() {
    private val today = MutableStateFlow<ScientistOfTheDay?>(null)

    private val collections = combine(scientists.observeAll(), scientists.observeFavoriteIds()) { all, favoriteIds ->
        // The set keeps the order favorites were added in.
        val byId = all.associateBy { it.id }
        val (gods, scientists) = all.partition { it.section == Section.GODS }
        Collections(scientists.size, scientists.filter { it.isPopular }, gods.filter { it.isPopular }, favoriteIds.mapNotNull(byId::get))
    }

    val state: StateFlow<HomeState?> = combine(
        today, collections, downloads.observeAll(), settings.settings, connectivity.online,
    ) { today, (total, popular, popularGods, favorites), downloads, settings, online ->
        today ?: return@combine null
        val saved = downloads.filter { it.status == DownloadStatus.COMPLETED }
        HomeState(today, total, popular, popularGods, favorites, saved.size, saved.sumOf { it.totalBytes }, settings, online)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Called whenever the screen comes back, because midnight may have passed in between. */
    fun refreshToday() {
        viewModelScope.launch { if (today.value?.date != LocalDate.now()) today.value = daily.scientistOfTheDay() }
    }

    fun setAppLanguage(language: AppLanguage) = update { it.copy(language = language) }
    fun setAudioLanguage(language: AppLanguage) = update { it.copy(audioLanguageOverride = language) }
    private fun update(change: (UserSettings) -> UserSettings) {
        viewModelScope.launch { settings.update(change) }
    }
}

private data class Collections(
    val total: Int, val popular: List<Scientist>, val popularGods: List<Scientist>, val favorites: List<Scientist>,
)

class HomeActions(
    val openScientist: (String) -> Unit,
    val openExplore: (Section, Category?) -> Unit,
    val openFavorites: () -> Unit,
    val openDownloads: () -> Unit,
    val openMantras: () -> Unit,
    val openBabyMantras: () -> Unit,
    val openHistory: () -> Unit,
    val openSettings: () -> Unit,
)

@Composable
fun HomeScreen(viewModel: HomeViewModel, playerViewModel: PlayerViewModel, actions: HomeActions) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) {
        viewModel.refreshToday()
        onPauseOrDispose {}
    }
    Scaffold { padding ->
        val home = state ?: return@Scaffold
        val side = Modifier.padding(horizontal = 20.dp)
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(top = 12.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            item { Header(home.isOnline, actions.openSettings, side) }
            item { LanguageSelector(home.settings.appLanguage, viewModel::setAppLanguage, side) }
            item { TodayCard(home.today.scientist, { actions.openScientist(home.today.scientist.id) }, actions.openHistory, side) }
            item { KnowledgeCard(home.today.knowledge, side) }
            item { ListenCard(home.today.scientist, home.settings.audioLanguage, viewModel::setAudioLanguage, playerViewModel, side) }
            item { ExploreCard(home.total, { actions.openExplore(Section.SCIENTISTS, null) }, side) }
            item {
                SectionTitle(stringResource(R.string.popular_scientists), side, stringResource(R.string.see_all)) { actions.openExplore(Section.SCIENTISTS, null) }
                Spacer(Modifier.height(8.dp))
                PortraitStrip(home.popular, actions.openScientist)
            }
            item {
                SectionTitle(stringResource(R.string.categories), side)
                CategoryChips(Section.SCIENTISTS, actions.openExplore, side)
            }
            // Empty if a content server still sends only scientists.
            if (home.popularGods.isNotEmpty()) item {
                SectionTitle(stringResource(Section.GODS.label), side, stringResource(R.string.see_all)) { actions.openExplore(Section.GODS, null) }
                Spacer(Modifier.height(8.dp))
                PortraitStrip(home.popularGods, actions.openScientist)
                Spacer(Modifier.height(8.dp))
                CategoryChips(Section.GODS, actions.openExplore, side)
            }
            item { MantrasCard(actions.openMantras, side) }
            item { BabyMantrasCard(actions.openBabyMantras, side) }
            item {
                val hasFavorites = home.favorites.isNotEmpty()
                SectionTitle(
                    stringResource(R.string.my_favorites), side,
                    if (hasFavorites) stringResource(R.string.see_all) else null, actions.openFavorites,
                )
                Spacer(Modifier.height(8.dp))
                if (hasFavorites) {
                    PortraitStrip(home.favorites, actions.openScientist)
                } else {
                    Text(
                        stringResource(R.string.favorites_empty), side,
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            item {
                SectionTitle(stringResource(R.string.my_downloads), side)
                Spacer(Modifier.height(8.dp))
                DownloadsCard(home.savedStories, home.savedBytes, actions.openDownloads, side)
            }
        }
    }
}

@Composable
private fun MantrasCard(onOpen: () -> Unit, modifier: Modifier) {
    Surface(onClick = onOpen, modifier = modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.secondaryContainer) {
        Row(Modifier.padding(18.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.SelfImprovement, null)
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.mantra_collection), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.mantra_collection_detail), style = MaterialTheme.typography.bodySmall)
            }
            Icon(Icons.AutoMirrored.Rounded.ArrowForward, null)
        }
    }
}

@Composable
private fun BabyMantrasCard(onOpen: () -> Unit, modifier: Modifier) {
    Surface(onClick = onOpen, modifier = modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.tertiaryContainer) {
        Row(Modifier.padding(18.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.ChildCare, null)
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.baby_mantras), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.baby_mantras_detail), style = MaterialTheme.typography.bodySmall)
            }
            Icon(Icons.AutoMirrored.Rounded.ArrowForward, null)
        }
    }
}

@Composable
private fun Header(isOnline: Boolean, onSettings: () -> Unit, modifier: Modifier) {
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    LocalDate.now().format(LocalAppLanguage.current, "EEEE, d MMMM"),
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val greeting = when (LocalTime.now().hour) {
                    in 4..11 -> R.string.welcome_morning
                    in 12..16 -> R.string.welcome_afternoon
                    else -> R.string.welcome_evening
                }
                Text(stringResource(greeting), style = MaterialTheme.typography.headlineMedium)
            }
            IconButton(onClick = onSettings) { Icon(Icons.Rounded.Settings, stringResource(R.string.settings)) }
        }
        if (!isOnline) {
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.CloudOff, null, tint = MaterialTheme.colorScheme.tertiary)
                Text(stringResource(R.string.offline_notice), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun TodayCard(scientist: Scientist, onOpen: () -> Unit, onHistory: () -> Unit, modifier: Modifier) {
    val language = LocalAppLanguage.current
    val content = MaterialTheme.colorScheme.onPrimaryContainer
    Surface(onClick = onOpen, modifier = modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.primaryContainer, contentColor = content) {
        Column(Modifier.padding(start = 18.dp, top = 8.dp, end = 10.dp, bottom = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.scientist_of_the_day), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                TextButton(onClick = onHistory) { Text(stringResource(R.string.previous_scientists)) }
            }
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                StampPortrait(scientist, width = 124.dp)
                Column(Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(scientist.name[language], style = MaterialTheme.typography.headlineSmall)
                    Text(scientist.birthplace[language], style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(8.dp))
                    Text(scientist.contribution[language], style = MaterialTheme.typography.titleSmall)
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(scientist.summary[language], style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(end = 8.dp))
            Spacer(Modifier.height(12.dp))
            Button(onClick = onOpen) {
                Text(stringResource(R.string.read_story))
                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, Modifier.height(ButtonDefaults.IconSize))
            }
        }
    }
}

@Composable
fun KnowledgeCard(item: KnowledgeItem, modifier: Modifier = Modifier) {
    val language = LocalAppLanguage.current
    ContentCard(modifier, MaterialTheme.colorScheme.tertiaryContainer) {
        val isQuote = item is KnowledgeItem.Quote
        Text(
            stringResource(if (isQuote) R.string.quote_of_the_day else R.string.fact_of_the_day),
            style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.tertiary,
        )
        Spacer(Modifier.height(6.dp))
        when (item) {
            is KnowledgeItem.Fact -> Text(item.text[language], style = MaterialTheme.typography.titleMedium)
            is KnowledgeItem.Quote -> QuoteText(item.quote)
        }
    }
}

/** Always shows where the words come from, and says so when the reader is seeing a translation. */
@Composable
fun QuoteText(quote: VerifiedQuote) {
    val language = LocalAppLanguage.current
    val context = LocalContext.current
    Text("“${quote.text[language]}”", style = MaterialTheme.typography.titleMedium)
    Spacer(Modifier.height(6.dp))
    Text("— ${quote.attribution[language]}", style = MaterialTheme.typography.bodySmall)
    if (language != AppLanguage.ENGLISH) {
        Text(stringResource(R.string.translated_from_english), style = MaterialTheme.typography.bodySmall)
    }
    TextButton(onClick = { context.openUrl(quote.sourceUrl) }, contentPadding = PaddingValues(0.dp)) {
        Text(stringResource(R.string.view_source))
    }
}

@Composable
private fun ListenCard(
    scientist: Scientist, audioLanguage: AppLanguage, onAudioLanguage: (AppLanguage) -> Unit,
    playerViewModel: PlayerViewModel, modifier: Modifier,
) {
    val player by playerViewModel.state.collectAsStateWithLifecycle()
    val isCurrent = player.story == StoryId(scientist.id, audioLanguage)
    ContentCard(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.listen_today), style = MaterialTheme.typography.titleMedium)
                Text(
                    if (isCurrent && player.isBuffering) stringResource(R.string.preparing_audio) else scientist.name[LocalAppLanguage.current],
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            PlayButton(isCurrent && player.isPlaying, isCurrent && player.isBuffering, onClick = {
                if (isCurrent) playerViewModel.controller.togglePlayPause()
                else playerViewModel.controller.play(scientist.id, audioLanguage)
            })
        }
        if (isCurrent) player.error?.let { PlayerErrorMessage(it, Modifier.padding(top = 8.dp)) }
        Spacer(Modifier.height(14.dp))
        Text(stringResource(R.string.audio_language), style = MaterialTheme.typography.labelMedium)
        Spacer(Modifier.height(4.dp))
        LanguageSelector(audioLanguage, onAudioLanguage)
    }
}

@Composable
private fun ExploreCard(total: Int, onClick: () -> Unit, modifier: Modifier) {
    Surface(onClick = onClick, modifier = modifier.fillMaxWidth(), shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Search, null)
            Column {
                Text(stringResource(R.string.explore_title), style = MaterialTheme.typography.titleSmall)
                Text(stringResource(R.string.total_scientists, total), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoryChips(section: Section, onOpen: (Section, Category?) -> Unit, modifier: Modifier) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        section.categories.forEach { category ->
            AssistChip(onClick = { onOpen(section, category) }, label = { Text(stringResource(category.label)) })
        }
    }
}

@Composable
private fun PortraitStrip(scientists: List<Scientist>, onOpen: (String) -> Unit) {
    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(scientists, key = { it.id }) { scientist ->
            Column(
                Modifier.width(112.dp).clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .clickable { onOpen(scientist.id) },
            ) {
                Portrait(scientist, Modifier.fillMaxWidth().aspectRatio(0.9f))
                Text(
                    scientist.name[LocalAppLanguage.current],
                    Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.labelMedium, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun DownloadsCard(count: Int, bytes: Long, onClick: () -> Unit, modifier: Modifier) {
    Surface(onClick = onClick, modifier = modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.DownloadDone, null, tint = MaterialTheme.colorScheme.primary)
            Column {
                Text(stringResource(R.string.downloads_count, count), style = MaterialTheme.typography.titleSmall)
                Text(
                    if (count == 0) stringResource(R.string.downloads_empty)
                    else stringResource(R.string.storage_used, Formatter.formatShortFileSize(LocalContext.current, bytes)),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
