package com.example.indianscientists.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import com.example.indianscientists.domain.model.ScientistOfTheDay
import com.example.indianscientists.domain.repository.DailyRepository
import com.example.indianscientists.ui.components.EmptyMessage
import com.example.indianscientists.ui.components.ScientistRow
import com.example.indianscientists.ui.components.ScreenTopBar
import com.example.indianscientists.ui.format
import com.example.indianscientists.ui.theme.LocalAppLanguage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class HistoryViewModel @Inject constructor(daily: DailyRepository) : ViewModel() {
    val days: StateFlow<List<ScientistOfTheDay>?> =
        daily.observePrevious().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

@Composable
fun HistoryScreen(viewModel: HistoryViewModel, onBack: () -> Unit, onOpen: (String) -> Unit) {
    val days by viewModel.days.collectAsStateWithLifecycle()
    Scaffold(topBar = { ScreenTopBar(stringResource(R.string.history_title), onBack) }) { padding ->
        val list = days ?: return@Scaffold
        LazyColumn(
            Modifier.padding(padding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (list.isEmpty()) item { EmptyMessage(stringResource(R.string.history_empty)) }
            items(list, key = { it.date.toString() }) { day ->
                ScientistRow(day.scientist, { onOpen(day.scientist.id) }, overline = day.date.format(LocalAppLanguage.current))
            }
        }
    }
}
