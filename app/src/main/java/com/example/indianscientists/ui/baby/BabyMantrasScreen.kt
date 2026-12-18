package com.example.indianscientists.ui.baby

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.indianscientists.R
import com.example.indianscientists.domain.model.AppLanguage
import com.example.indianscientists.domain.model.BabyMantras
import com.example.indianscientists.domain.repository.BabyMantraRepository
import com.example.indianscientists.playback.MantraOrigin
import com.example.indianscientists.playback.MantraVoice
import com.example.indianscientists.playback.SpokenMantra
import com.example.indianscientists.ui.components.ContentCard
import com.example.indianscientists.ui.components.MantraCard
import com.example.indianscientists.ui.components.ScreenTopBar
import com.example.indianscientists.ui.components.SectionTitle
import com.example.indianscientists.ui.mantras.ListenBar
import com.example.indianscientists.ui.mantras.ListeningViewModel
import com.example.indianscientists.ui.mantras.SpeakButton
import com.example.indianscientists.ui.theme.LocalAppLanguage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class BabyMantrasViewModel @Inject constructor(repository: BabyMantraRepository, voice: MantraVoice) : ListeningViewModel(voice) {
    val content: StateFlow<BabyMantras?> =
        flow { emit(repository.get()) }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    override val origin = MantraOrigin.Children

    override fun spoken(language: AppLanguage): List<SpokenMantra> = content.value?.groups.orEmpty().flatMapIndexed { g, group ->
        group.mantras.mapIndexed { m, mantra ->
            val firstLine = mantra.text[language].lineSequence().first()
            SpokenMantra(
                key = mantraKey(g, m),
                hindiText = mantra.text.hi,
                recording = mantra.recording,
                title = mantra.title?.get(language) ?: firstLine,
                subtitle = if (mantra.title != null) firstLine else group.title[language],
            )
        }
    }
}

/** Unique across screens: see [ListeningViewModel]. */
private fun mantraKey(group: Int, mantra: Int) = "baby:$group:$mantra"

@Composable
fun BabyMantrasScreen(viewModel: BabyMantrasViewModel, onBack: () -> Unit) {
    val content by viewModel.content.collectAsStateWithLifecycle()
    val voice by viewModel.voiceState.collectAsStateWithLifecycle()
    val repeat by viewModel.repeat.collectAsStateWithLifecycle()
    val canResume by viewModel.canResume.collectAsStateWithLifecycle()
    val language = LocalAppLanguage.current
    Scaffold(topBar = { ScreenTopBar(stringResource(R.string.baby_mantras), onBack) }) { padding ->
        val baby = content ?: return@Scaffold
        LazyColumn(
            Modifier.padding(padding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                ListenBar(voice, repeat, canResume, viewModel::resume, { viewModel.playAll(language) }, viewModel::stop, viewModel::setRepeat, viewModel::dismissVoiceMissing)
            }
            baby.groups.forEachIndexed { g, group ->
                item { SectionTitle(group.title[language], Modifier.padding(top = 8.dp)) }
                itemsIndexed(group.mantras) { m, mantra ->
                    val key = mantraKey(g, m)
                    val speaking = voice.speakingKey == key
                    MantraCard(mantra, speaking = speaking, speaker = { SpeakButton(speaking, { viewModel.playOne(key, language) }, viewModel::stop) })
                }
            }
            item { SectionTitle(stringResource(R.string.baby_mantras_tips), Modifier.padding(top = 8.dp)) }
            item {
                ContentCard {
                    baby.tips.forEach { Text("• ${it[language]}", Modifier.padding(vertical = 3.dp), style = MaterialTheme.typography.bodyLarge) }
                }
            }
        }
    }
}
