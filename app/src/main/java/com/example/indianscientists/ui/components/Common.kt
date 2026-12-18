package com.example.indianscientists.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.indianscientists.R
import com.example.indianscientists.domain.model.AppLanguage
import com.example.indianscientists.domain.model.Category
import com.example.indianscientists.domain.model.Mantra
import com.example.indianscientists.domain.model.Scientist
import com.example.indianscientists.domain.model.Section
import com.example.indianscientists.ui.theme.LocalAppLanguage

@get:StringRes
val Category.label: Int
    get() = when (this) {
        Category.PHYSICS -> R.string.category_physics
        Category.SPACE -> R.string.category_space
        Category.MATHEMATICS -> R.string.category_mathematics
        Category.CHEMISTRY -> R.string.category_chemistry
        Category.BIOLOGY -> R.string.category_biology
        Category.AGRICULTURE -> R.string.category_agriculture
        Category.ASTRONOMY -> R.string.category_astronomy
        Category.MEDICINE -> R.string.category_medicine
        Category.ENGINEERING -> R.string.category_engineering
        Category.DEVA -> R.string.category_deva
        Category.DEVI -> R.string.category_devi
        Category.AVATAR -> R.string.category_avatar
        Category.SHIVA_AVATAR -> R.string.category_shiva_avatar
        Category.DEVI_AVATAR -> R.string.category_devi_avatar
        Category.DURGA_FORM -> R.string.category_durga_form
        Category.MAHAVIDYA -> R.string.category_mahavidya
    }

@get:StringRes
val Section.label: Int
    get() = when (this) {
        Section.SCIENTISTS -> R.string.section_scientists
        Section.GODS -> R.string.section_gods
    }

/** Each language is written in its own script, so it can be found whatever the app is set to. */
@Composable
fun LanguageSelector(selected: AppLanguage?, onSelect: (AppLanguage) -> Unit, modifier: Modifier = Modifier) {
    ChoiceRow(AppLanguage.entries, selected, { it.nativeName }, onSelect, modifier)
}

@Composable
fun <T> ChoiceRow(options: List<T>, selected: T?, label: @Composable (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    SingleChoiceSegmentedButtonRow(modifier.fillMaxWidth()) {
        options.forEachIndexed { index, option ->
            SegmentedButton(
                selected = option == selected,
                onClick = { onSelect(option) },
                shape = SegmentedButtonDefaults.itemShape(index, options.size),
                icon = {},
                colors = SegmentedButtonDefaults.colors(
                    activeContainerColor = MaterialTheme.colorScheme.primary,
                    activeContentColor = MaterialTheme.colorScheme.onPrimary,
                    inactiveContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
            ) { Text(label(option), maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, action: String? = null, onAction: () -> Unit = {}) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        if (action != null) TextButton(onClick = onAction) { Text(action) }
    }
}

@Composable
fun ContentCard(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    border: BorderStroke? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = color),
        border = border,
    ) { Column(Modifier.padding(18.dp), content = content) }
}

@Composable
fun MantraCard(mantra: Mantra, modifier: Modifier = Modifier, speaker: (@Composable () -> Unit)? = null, speaking: Boolean = false) {
    val language = LocalAppLanguage.current
    val border = if (speaking) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
    ContentCard(modifier, MaterialTheme.colorScheme.tertiaryContainer, border) {
        mantra.title?.let {
            Text(
                it[language], Modifier.padding(bottom = 6.dp).semantics { heading() },
                style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.tertiary,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(mantra.text[language], Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            speaker?.invoke()
        }
        Text(
            stringResource(R.string.mantra_meaning), Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary,
        )
        Text(mantra.meaning[language], style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun ScientistRow(scientist: Scientist, onClick: () -> Unit, modifier: Modifier = Modifier, overline: String? = null, trailing: @Composable RowScope.() -> Unit = {}) {
    val language = LocalAppLanguage.current
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Portrait(scientist, Modifier.size(64.dp, 76.dp).clip(MaterialTheme.shapes.small))
            Column(Modifier.weight(1f)) {
                if (overline != null) {
                    Text(overline, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.tertiary)
                }
                Text(scientist.name[language], style = MaterialTheme.typography.titleMedium)
                Text(
                    scientist.contribution[language],
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            trailing()
        }
    }
}

@Composable
fun PlayButton(isPlaying: Boolean, isBuffering: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 52.dp, container: Color = MaterialTheme.colorScheme.primary, content: Color = MaterialTheme.colorScheme.onPrimary) {
    FilledIconButton(
        onClick = onClick,
        modifier = modifier.size(size),
        colors = IconButtonDefaults.filledIconButtonColors(containerColor = container, contentColor = content),
    ) {
        if (isBuffering) {
            CircularProgressIndicator(Modifier.size(size * 0.45f), color = content, strokeWidth = 3.dp)
        } else {
            Icon(
                if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = stringResource(if (isPlaying) R.string.pause else R.string.play),
                modifier = Modifier.size(size * 0.55f),
            )
        }
    }
}

@Composable
fun EmptyMessage(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreenTopBar(title: String, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    TopAppBar(
        title = { Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = {
            if (onBack != null) IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back))
            }
        },
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
    )
}

@Composable
fun SettingRow(title: String, modifier: Modifier = Modifier, detail: String? = null, onClick: (() -> Unit)? = null, trailing: @Composable () -> Unit = {}) {
    Row(
        modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            if (detail != null) {
                Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        trailing()
    }
}
