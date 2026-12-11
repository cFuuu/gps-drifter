package io.github.cfuuu.gpsdrifter.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import io.github.cfuuu.gpsdrifter.data.library.LibraryStore
import io.github.cfuuu.gpsdrifter.data.settings.SettingsStore
import io.github.cfuuu.gpsdrifter.ui.library.FavoritesScreen
import io.github.cfuuu.gpsdrifter.ui.map.MapScreen
import io.github.cfuuu.gpsdrifter.ui.settings.SettingsScreen
import io.github.cfuuu.gpsdrifter.ui.state.DriftViewModel

private enum class Page { MAP, FAVORITES, SETTINGS }

/**
 * The map screen stays composed underneath the other pages, so its map view (and loaded tiles)
 * is not rebuilt each time the user comes back.
 */
@Composable
fun AppRoot(vm: DriftViewModel) {
    val context = LocalContext.current.applicationContext
    val settings = remember { SettingsStore(context) }
    val library = remember { LibraryStore(context) }
    var page by rememberSaveable { mutableStateOf(Page.MAP) }

    Box(modifier = Modifier.fillMaxSize()) {
        MapScreen(
            vm = vm,
            settings = settings,
            library = library,
            onOpenFavorites = { page = Page.FAVORITES },
            onOpenSettings = { page = Page.SETTINGS },
        )
        when (page) {
            Page.MAP -> Unit
            Page.FAVORITES -> {
                BackHandler { page = Page.MAP }
                FavoritesScreen(
                    store = library,
                    onLoadPlace = { vm.loadPlace(it.point); page = Page.MAP },
                    onLoadRoute = { vm.loadRoute(it.waypoints, it.patrol); page = Page.MAP },
                    onBack = { page = Page.MAP },
                )
            }
            Page.SETTINGS -> {
                BackHandler { page = Page.MAP }
                SettingsScreen(settings = settings, onBack = { page = Page.MAP })
            }
        }
    }
}
