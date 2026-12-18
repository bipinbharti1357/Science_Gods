package com.example.indianscientists.ui.mantras

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.indianscientists.R
import com.example.indianscientists.domain.model.AppLanguage
import com.example.indianscientists.domain.model.MantraCollection
import com.example.indianscientists.domain.model.MantraCollection.Entry
import com.example.indianscientists.domain.repository.MantraRepository
import com.example.indianscientists.playback.MantraOrigin
import com.example.indianscientists.playback.MantraVoice
import com.example.indianscientists.playback.SpokenMantra
import com.example.indianscientists.ui.components.ContentCard
import com.example.indianscientists.ui.components.ScreenTopBar
import com.example.indianscientists.ui.components.SectionTitle
import com.example.indianscientists.ui.theme.LocalAppLanguage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class MantrasViewModel @Inject constructor(repository: MantraRepository) : ViewModel() {
    val parts: StateFlow<List<MantraCollection.Part>?> =
        flow { emit(repository.get().parts) }.stateIn(viewModelScope, SharingStarted.Lazily, null)
}

@HiltViewModel
class MantraPartViewModel @Inject constructor(
    savedState: SavedStateHandle,
    repository: MantraRepository,
    voice: MantraVoice,
) : ListeningViewModel(voice) {
    private val id: String = checkNotNull(savedState["id"])

    val part: StateFlow<MantraCollection.Part?> =
        flow { emit(repository.get().parts.first { it.id == id }) }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    override val origin = MantraOrigin.CollectionPart(id)

    override fun spoken(language: AppLanguage): List<SpokenMantra> {
        val page = part.value ?: return emptyList()
        return page.groups.flatMapIndexed { g, group ->
            group.entries.mapIndexedNotNull { e, entry ->
                val text = entry.text ?: return@mapIndexedNotNull null
                val firstLine = text[language].lineSequence().first()
                SpokenMantra(
                    key = entryKey(page.id, g, e),
                    hindiText = text.hi,
                    recording = entry.recording,
                    title = entry.name?.get(language) ?: firstLine,
                    // A named entry shows its mantra beneath; an unnamed one, where it comes from.
                    subtitle = if (entry.name != null) firstLine else (group.title ?: page.title)[language],
                )
            }
        }
    }
}

/** Unique across screens: see [ListeningViewModel]. */
private fun entryKey(part: String, group: Int, entry: Int) = "collection:$part:$group:$entry"

/** The list of parts: deities, goddesses, planets, avatars and so on. */
@Composable
fun MantrasScreen(viewModel: MantrasViewModel, onBack: () -> Unit, openPart: (String) -> Unit) {
    val parts by viewModel.parts.collectAsStateWithLifecycle()
    val language = LocalAppLanguage.current
    Scaffold(topBar = { ScreenTopBar(stringResource(R.string.mantra_collection), onBack) }) { padding ->
        val list = parts ?: return@Scaffold
        LazyColumn(
            Modifier.padding(padding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Text(
                    stringResource(R.string.mantra_collection_intro), Modifier.padding(bottom = 6.dp),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(list, key = { it.id }) { part ->
                Surface(
                    onClick = { openPart(part.id) },
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(part.title[language], style = MaterialTheme.typography.titleMedium)
                            Text(
                                stringResource(R.string.mantra_count, part.mantraCount),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, null)
                    }
                }
            }
        }
    }
}

/** One part, group by group. */
@Composable
fun MantraPartScreen(viewModel: MantraPartViewModel, onBack: () -> Unit) {
    val part by viewModel.part.collectAsStateWithLifecycle()
    val voice by viewModel.voiceState.collectAsStateWithLifecycle()
    val repeat by viewModel.repeat.collectAsStateWithLifecycle()
    val canResume by viewModel.canResume.collectAsStateWithLifecycle()
    val language = LocalAppLanguage.current
    Scaffold(topBar = { ScreenTopBar(part?.title?.get(language) ?: stringResource(R.string.mantra_collection), onBack) }) { padding ->
        val page = part ?: return@Scaffold
        LazyColumn(
            Modifier.padding(padding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            page.intro?.let { item { Paragraph(it[language]) } }
            item {
                ListenBar(voice, repeat, canResume, viewModel::resume, { viewModel.playAll(language) }, viewModel::stop, viewModel::setRepeat, viewModel::dismissVoiceMissing)
            }
            page.groups.forEachIndexed { g, group ->
                group.title?.let { item { SectionTitle(it[language], Modifier.padding(top = 8.dp)) } }
                group.intro?.let { item { Paragraph(it[language]) } }
                // A run of bare names, such as the 28 Yogeshwaras or the tips, shares one card.
                runs(group.entries.withIndex().toList()).forEach { run ->
                    if (run.first().value.isNameOnly) {
                        item { NameList(run.map { it.value }, language) }
                    } else {
                        items(run, key = { entryKey(page.id, g, it.index) }) { (e, entry) ->
                            val key = entryKey(page.id, g, e)
                            val audio = Audio(voice.speakingKey == key, { viewModel.playOne(key, language) }, viewModel::stop)
                            if (entry.isRow) {
                                RowCard(entry, group, language, audio)
                            } else {
                                VerseCard(entry, language, audio)
                            }
                        }
                    }
                }
                group.note?.let { item { Paragraph(it[language], italic = true) } }
            }
        }
    }
}

private val Entry.isNameOnly get() = text == null && meaning == null && detail == null

/** A table row: short mantra, no meaning. Longer mantras with a meaning get a [VerseCard]. */
private val Entry.isRow get() = meaning == null && (number != null || detail != null || name != null)

private fun runs(entries: List<IndexedValue<Entry>>): List<List<IndexedValue<Entry>>> {
    val result = mutableListOf<MutableList<IndexedValue<Entry>>>()
    entries.forEach { entry ->
        val last = result.lastOrNull()
        if (last != null && last.first().value.isNameOnly == entry.value.isNameOnly) last += entry else result += mutableListOf(entry)
    }
    return result
}

/** Whether a card is being read aloud, and how to start or stop it. */
private class Audio(val speaking: Boolean, val onSpeak: () -> Unit, val onStop: () -> Unit)

/** A coloured outline on the card that is being read, so a child can follow along. */
@Composable
private fun speakingBorder(speaking: Boolean) =
    if (speaking) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null

@Composable
private fun Paragraph(text: String, italic: Boolean = false) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        fontStyle = if (italic) FontStyle.Italic else null,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun NameList(entries: List<Entry>, language: AppLanguage) {
    ContentCard {
        entries.forEach { entry ->
            val name = entry.name?.get(language) ?: return@forEach
            Text(
                if (entry.number != null) "${entry.number}. $name" else "• $name",
                Modifier.padding(vertical = 3.dp),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
}

@Composable
private fun RowCard(entry: Entry, group: MantraCollection.Group, language: AppLanguage, audio: Audio) {
    ContentCard(border = speakingBorder(audio.speaking)) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            entry.number?.let { NumberBadge(group.numberLabel?.let { label -> "${label[language]} $it" } ?: "$it") }
            Column(Modifier.weight(1f)) {
                entry.name?.let { Text(it[language], style = MaterialTheme.typography.titleMedium) }
                entry.detail?.let {
                    val label = group.detailLabel?.let { l -> "${l[language]}: " }.orEmpty()
                    Text(
                        label + it[language],
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                entry.text?.let {
                    Text(
                        it[language], Modifier.padding(top = 6.dp),
                        style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.tertiary,
                    )
                }
            }
            if (entry.text != null) SpeakButton(audio.speaking, audio.onSpeak, audio.onStop)
        }
    }
}

@Composable
private fun NumberBadge(text: String) {
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.tertiaryContainer) {
        Box(Modifier.size(36.dp).widthIn(min = 36.dp), contentAlignment = Alignment.Center) {
            Text(text, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}

/** Like the mantra cards on a god's page, but any part may be missing. */
@Composable
private fun VerseCard(entry: Entry, language: AppLanguage, audio: Audio) {
    ContentCard(color = MaterialTheme.colorScheme.tertiaryContainer, border = speakingBorder(audio.speaking)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                entry.name?.get(language).orEmpty(), Modifier.weight(1f).padding(bottom = 2.dp).semantics { heading() },
                style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.tertiary,
            )
            if (entry.text != null) SpeakButton(audio.speaking, audio.onSpeak, audio.onStop)
        }
        entry.detail?.let {
            Text(it[language], Modifier.padding(bottom = 6.dp), style = MaterialTheme.typography.bodySmall)
        }
        entry.text?.let { Text(it[language], Modifier.padding(top = 4.dp), style = MaterialTheme.typography.titleMedium) }
        entry.meaning?.let {
            Text(
                stringResource(R.string.mantra_meaning), Modifier.padding(top = 8.dp),
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary,
            )
            Text(it[language], style = MaterialTheme.typography.bodyMedium)
        }
    }
}
