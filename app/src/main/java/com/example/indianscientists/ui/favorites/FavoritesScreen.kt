package com.example.indianscientists.ui.favorites

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.indianscientists.R
import com.example.indianscientists.domain.model.Scientist
import com.example.indianscientists.domain.repository.ScientistRepository
import com.example.indianscientists.ui.components.EmptyMessage
import com.example.indianscientists.ui.components.ScientistRow
import com.example.indianscientists.ui.components.ScreenTopBar
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class FavoritesViewModel @Inject constructor(private val scientists: ScientistRepository) : ViewModel() {
    val favorites: StateFlow<List<Scientist>?> =
        combine(scientists.observeAll(), scientists.observeFavoriteIds()) { all, ids ->
            val byId = all.associateBy { it.id }
            ids.mapNotNull(byId::get)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun remove(id: String) { viewModelScope.launch { scientists.setFavorite(id, false) } }
}

@Composable
fun FavoritesScreen(viewModel: FavoritesViewModel, onOpen: (String) -> Unit) {
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    Scaffold(topBar = { ScreenTopBar(stringResource(R.string.my_favorites)) }) { padding ->
        val list = favorites ?: return@Scaffold
        LazyColumn(
            Modifier.padding(padding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (list.isEmpty()) item { EmptyMessage(stringResource(R.string.favorites_empty)) }
            items(list, key = { it.id }) { scientist ->
                ScientistRow(scientist, { onOpen(scientist.id) }) {
                    IconButton({ viewModel.remove(scientist.id) }) {
                        Icon(Icons.Rounded.Favorite, stringResource(R.string.remove_favorite), tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}
