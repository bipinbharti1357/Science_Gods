package com.example.indianscientists.ui.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.indianscientists.R
import com.example.indianscientists.domain.model.AppLanguage

/** Shown before a language is known, so the question is asked in all three. */
@Composable
fun OnboardingScreen(suggested: AppLanguage, onDone: (AppLanguage) -> Unit) {
    var selected by rememberSaveable { mutableStateOf(suggested) }
    Surface(color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp)) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).selectableGroup(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Spacer(Modifier.height(20.dp))
                Icon(painterResource(R.drawable.ic_stat_atom), null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
                Text(
                    when (selected) {
                        AppLanguage.ENGLISH -> "Indian Scientists & Gods"
                        AppLanguage.GUJARATI -> "ભારતીય વૈજ્ઞાનિકો અને દેવી-દેવતા"
                        AppLanguage.HINDI -> "भारतीय वैज्ञानिक और देवी-देवता"
                    },
                    style = MaterialTheme.typography.displaySmall,
                )
                Text(
                    "Choose your language\nતમારી ભાષા પસંદ કરો\nअपनी भाषा चुनें",
                    style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                AppLanguage.entries.forEach { language ->
                    val isSelected = language == selected
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        Row(
                            Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)
                                .selectable(isSelected, role = Role.RadioButton) { selected = language }
                                .padding(horizontal = 16.dp, vertical = 18.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(isSelected, onClick = null)
                            Text(language.nativeName, style = MaterialTheme.typography.titleLarge)
                        }
                    }
                }
            }
            Button(onClick = { onDone(selected) }, modifier = Modifier.fillMaxWidth().height(54.dp)) {
                Text(
                    when (selected) {
                        AppLanguage.ENGLISH -> "Continue"
                        AppLanguage.GUJARATI -> "આગળ વધો"
                        AppLanguage.HINDI -> "आगे बढ़ें"
                    },
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
}
