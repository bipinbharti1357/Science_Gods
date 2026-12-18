package com.example.indianscientists.ui.explore

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.indianscientists.R
import com.example.indianscientists.domain.model.LocalizedText
import com.example.indianscientists.domain.model.Category
import com.example.indianscientists.domain.model.Scientist
import com.example.indianscientists.domain.model.Section
import com.example.indianscientists.domain.repository.ScientistRepository
import com.example.indianscientists.ui.components.ChoiceRow
import com.example.indianscientists.ui.components.EmptyMessage
import com.example.indianscientists.ui.components.ScientistRow
import com.example.indianscientists.ui.components.ScreenTopBar
import com.example.indianscientists.ui.components.label
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class ExploreViewModel @Inject constructor(
    private val savedState: SavedStateHandle,
    scientists: ScientistRepository,
) : ViewModel() {
    val query: StateFlow<String> = savedState.getStateFlow("query", "")

    /** The route arguments of the same names provide the first values. */
    val section: StateFlow<Section> = savedState.getStateFlow("section", Section.SCIENTISTS)
    val category: StateFlow<Category?> = savedState.getStateFlow("category", null)

    private val inSection = combine(scientists.observeAll(), section) { all, section -> all.filter { it.section == section } }

    val results: StateFlow<List<Scientist>?> = combine(inSection, query, category) { all, query, category ->
        all.filter { (category == null || category in it.categories) && it.matches(query.trim()) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val total: StateFlow<Int> = inSection.map { it.size }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    fun setQuery(value: String) { savedState["query"] = value }
    fun setSection(value: Section) {
        if (value == section.value) return
        savedState["category"] = null // Categories belong to one section.
        savedState["section"] = value
    }
    fun setCategory(value: Category?) { savedState["category"] = value }

    /** Searches all three languages, whichever one is on screen. */
    private fun Scientist.matches(query: String): Boolean {
        fun LocalizedText.has() = listOf(en, gu, hi).any { it.contains(query, ignoreCase = true) }
        return query.isEmpty() || name.has() || contribution.has() || birthplace.has()
    }
}

@Composable
fun ExploreScreen(viewModel: ExploreViewModel, onOpen: (String) -> Unit) {
    val query by viewModel.query.collectAsStateWithLifecycle()
    val section by viewModel.section.collectAsStateWithLifecycle()
    val category by viewModel.category.collectAsStateWithLifecycle()
    val results by viewModel.results.collectAsStateWithLifecycle()
    val total by viewModel.total.collectAsStateWithLifecycle()
    Scaffold(topBar = { ScreenTopBar(stringResource(R.string.nav_explore)) }) { padding ->
        Column(Modifier.padding(padding)) {
            ChoiceRow(
                Section.entries, section, { stringResource(it.label) }, viewModel::setSection,
                Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
            )
            OutlinedTextField(
                value = query,
                onValueChange = viewModel::setQuery,
                placeholder = { Text(stringResource(R.string.search_hint)) },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                trailingIcon = {
                    if (query.isNotEmpty()) IconButton({ viewModel.setQuery("") }) { Icon(Icons.Rounded.Close, stringResource(R.string.clear_search)) }
                },
                singleLine = true,
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            )
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(category == null, { viewModel.setCategory(null) }, { Text(stringResource(R.string.category_all)) })
                section.categories.forEach {
                    FilterChip(category == it, { viewModel.setCategory(it) }, { Text(stringResource(it.label)) })
                }
            }
            val list = results ?: return@Column
            if (total > 0) Text(
                if (list.size == total) stringResource(if (section == Section.GODS) R.string.total_gods else R.string.total_scientists, total)
                else stringResource(if (section == Section.GODS) R.string.matching_gods else R.string.matching_scientists, list.size, total),
                Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (list.isEmpty()) EmptyMessage(stringResource(R.string.no_results))
            LazyColumn(
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                itemsIndexed(list, key = { _, it -> it.id }) { index, it ->
                    // A search leaves gaps, so the numbers would be wrong.
                    val number = if (category?.isOrdered == true && query.isBlank()) "${index + 1}" else null
                    ScientistRow(it, { onOpen(it.id) }, overline = number)
                }
            }
        }
    }
}
