package io.github.cfuuu.gpsdrifter.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.data.library.LibraryStore
import io.github.cfuuu.gpsdrifter.data.settings.SettingsStore
import io.github.cfuuu.gpsdrifter.simulation.PatrolMode
import io.github.cfuuu.gpsdrifter.ui.library.FavoritesScreen
import io.github.cfuuu.gpsdrifter.ui.map.MapScreen
import io.github.cfuuu.gpsdrifter.ui.settings.SettingsScreen
import io.github.cfuuu.gpsdrifter.ui.state.DriftViewModel
import io.github.cfuuu.gpsdrifter.ui.theme.GpsDrifterTheme
import io.github.cfuuu.gpsdrifter.ui.theme.isAppDark

private enum class Tab(val label: Int, val icon: ImageVector) {
    MAP(R.string.tab_map, Icons.Filled.Map),
    FAVORITES(R.string.tab_favorites, Icons.Filled.Bookmarks),
    SETTINGS(R.string.tab_settings, Icons.Filled.Settings)
}

/**
 * Three bottom tabs, like the app this one is modelled on. The map stays composed underneath the other
 * tabs so its view (and loaded tiles) is not rebuilt each time the user comes back.
 */
@Composable
fun AppRoot(vm: DriftViewModel) {
    val context = LocalContext.current.applicationContext
    val settings = remember { SettingsStore(context) }
    val library = remember { LibraryStore(context) }
    ReloadOnResume(library)
    var tab by rememberSaveable { mutableStateOf(Tab.MAP) }

    BackHandler(enabled = tab != Tab.MAP) { tab = Tab.MAP }

    val dark = isAppDark(settings.themeMode)
    GpsDrifterTheme(dark = dark) {
        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                NavigationBar {
                    Tab.entries.forEach { t ->
                        NavigationBarItem(
                            selected = tab == t,
                            onClick = { tab = t },
                            icon = { Icon(t.icon, contentDescription = null) },
                            label = { Text(stringResource(t.label)) }
                        )
                    }
                }
            }
        ) { inner ->
            Box(modifier = Modifier.fillMaxSize().padding(bottom = inner.calculateBottomPadding())) {
                MapScreen(vm = vm, settings = settings, library = library, darkMap = dark)
                when (tab) {
                    Tab.MAP -> Unit
                    Tab.FAVORITES -> FavoritesScreen(
                        store = library,
                        onLoadPlace = {
                            vm.loadPlace(it.point)
                            tab = Tab.MAP
                        },
                        onLoadRoute = {
                            vm.loadRoute(
                                it.waypoints,
                                it.patrol == io.github.cfuuu.gpsdrifter.simulation.PatrolMode.PING_PONG
                            )
                            tab = Tab.MAP
                        },
                        onLoadRecent = { recent ->
                            val patrol = recent.patrol
                            if (patrol == null) {
                                vm.loadPlace(recent.waypoints.first())
                            } else {
                                vm.loadRoute(recent.waypoints, patrol == PatrolMode.PING_PONG)
                            }
                            tab = Tab.MAP
                        },
                        defaultPoint = { settings.savedCamera()?.first }
                    )
                    Tab.SETTINGS -> SettingsScreen(settings = settings)
                }
            }
        }
    }
}

/** 在背景時服務可能改過蘑菇點（懸浮窗記錄），回到前景時重新讀取。 */
@Composable
private fun ReloadOnResume(library: LibraryStore) {
    LifecycleResumeEffect(library) {
        library.reload()
        onPauseOrDispose {}
    }
}
