package com.example.indianscientists.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.indianscientists.R
import com.example.indianscientists.domain.model.Category
import com.example.indianscientists.domain.model.Section
import com.example.indianscientists.playback.MantraOrigin
import com.example.indianscientists.ui.baby.BabyMantrasScreen
import com.example.indianscientists.ui.detail.DetailScreen
import com.example.indianscientists.ui.downloads.DownloadsScreen
import com.example.indianscientists.ui.explore.ExploreScreen
import com.example.indianscientists.ui.favorites.FavoritesScreen
import com.example.indianscientists.ui.history.HistoryScreen
import com.example.indianscientists.ui.home.HomeActions
import com.example.indianscientists.ui.home.HomeScreen
import com.example.indianscientists.ui.mantras.MantraMiniPlayer
import com.example.indianscientists.ui.mantras.MantraMiniPlayerViewModel
import com.example.indianscientists.ui.mantras.MantraPartScreen
import com.example.indianscientists.ui.mantras.MantrasScreen
import com.example.indianscientists.ui.player.MiniPlayer
import com.example.indianscientists.ui.player.PlayerScreen
import com.example.indianscientists.ui.player.PlayerViewModel
import com.example.indianscientists.ui.settings.SettingsScreen
import kotlinx.serialization.Serializable

@Serializable data object HomeRoute
@Serializable data class ExploreRoute(val section: Section = Section.SCIENTISTS, val category: Category? = null)
@Serializable data object FavoritesRoute
@Serializable data object DownloadsRoute
@Serializable data class DetailRoute(val id: String)
@Serializable data object PlayerRoute
@Serializable data object HistoryRoute
@Serializable data object BabyMantrasRoute
@Serializable data object MantrasRoute
@Serializable data class MantraPartRoute(val id: String)
@Serializable data object SettingsRoute

private class Tab(val route: Any, val label: Int, val icon: ImageVector)

private val tabs = listOf(
    Tab(HomeRoute, R.string.nav_home, Icons.Rounded.Home),
    Tab(ExploreRoute(), R.string.nav_explore, Icons.Rounded.Explore),
    Tab(FavoritesRoute, R.string.nav_favorites, Icons.Rounded.Favorite),
    Tab(DownloadsRoute, R.string.nav_downloads, Icons.Rounded.Download),
)

/**
 * @param requestedScientist set when a notification was tapped
 */
@Composable
fun AppNavigation(requestedScientist: String?, onRequestHandled: () -> Unit) {
    val nav = rememberNavController()
    val player: PlayerViewModel = hiltViewModel()
    val mantraPlayer: MantraMiniPlayerViewModel = hiltViewModel()
    val mantras by mantraPlayer.state.collectAsStateWithLifecycle()
    val entry by nav.currentBackStackEntryAsState()
    val destination = entry?.destination
    val isTab = destination != null && tabs.any { destination.hasRoute(it.route::class) }
    val isPlayer = destination?.hasRoute<PlayerRoute>() == true

    LaunchedEffect(requestedScientist) {
        if (requestedScientist != null) {
            nav.navigate(DetailRoute(requestedScientist)) { launchSingleTop = true }
            onRequestHandled()
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            Column {
                if (!isPlayer) {
                    // The navigation bar covers the gesture area on tab screens; elsewhere this has to.
                    val inset = if (isTab) Modifier else Modifier.navigationBarsPadding()
                    // Only one at a time: mantras, while there are any, otherwise a story.
                    if (mantras.queue.isNotEmpty()) {
                        MantraMiniPlayer(mantraPlayer, inset) { nav.navigate(it.route) { launchSingleTop = true } }
                    } else {
                        MiniPlayer(player, inset) { nav.navigate(PlayerRoute) { launchSingleTop = true } }
                    }
                }
                if (isTab) NavigationBar {
                    tabs.forEach { tab ->
                        NavigationBarItem(
                            selected = destination.hasRoute(tab.route::class),
                            onClick = { nav.openTab(tab.route) },
                            icon = { Icon(tab.icon, null) },
                            label = { Text(stringResource(tab.label), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(nav, HomeRoute, Modifier.padding(padding).consumeWindowInsets(padding)) {
            val openScientist: (String) -> Unit = { nav.navigate(DetailRoute(it)) }
            val back: () -> Unit = { nav.navigateUp() }
            composable<HomeRoute> {
                HomeScreen(
                    hiltViewModel(), player,
                    HomeActions(
                        openScientist = openScientist,
                        // Opened from Home, the list must show what was asked for rather than its last state.
                        openExplore = { section, category -> nav.openTab(ExploreRoute(section, category), restore = false) },
                        openFavorites = { nav.openTab(FavoritesRoute) },
                        openDownloads = { nav.openTab(DownloadsRoute) },
                        openMantras = { nav.navigate(MantrasRoute) },
                        openBabyMantras = { nav.navigate(BabyMantrasRoute) },
                        openHistory = { nav.navigate(HistoryRoute) },
                        openSettings = { nav.navigate(SettingsRoute) },
                    ),
                )
            }
            composable<ExploreRoute> { ExploreScreen(hiltViewModel(), openScientist) }
            composable<FavoritesRoute> { FavoritesScreen(hiltViewModel(), openScientist) }
            composable<DownloadsRoute> { DownloadsScreen(hiltViewModel(), player, openScientist) }
            composable<DetailRoute> { DetailScreen(hiltViewModel(), player, back) }
            composable<PlayerRoute> { PlayerScreen(player, back, openScientist) }
            composable<HistoryRoute> { HistoryScreen(hiltViewModel(), back, openScientist) }
            composable<BabyMantrasRoute> { BabyMantrasScreen(hiltViewModel(), back) }
            composable<MantrasRoute> { MantrasScreen(hiltViewModel(), back) { nav.navigate(MantraPartRoute(it)) } }
            composable<MantraPartRoute> { MantraPartScreen(hiltViewModel(), back) }
            composable<SettingsRoute> { SettingsScreen(hiltViewModel(), back) { nav.openTab(DownloadsRoute) } }
        }
    }
}

private val MantraOrigin.route: Any
    get() = when (this) {
        is MantraOrigin.CollectionPart -> MantraPartRoute(partId)
        MantraOrigin.Children -> BabyMantrasRoute
        is MantraOrigin.God -> DetailRoute(id)
    }

private fun NavHostController.openTab(route: Any, restore: Boolean = true) = navigate(route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = restore
}
