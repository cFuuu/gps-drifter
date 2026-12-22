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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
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
import io.github.cfuuu.gpsdrifter.ui.library.PageLoaders
import io.github.cfuuu.gpsdrifter.ui.library.TAB_PLACES
import io.github.cfuuu.gpsdrifter.ui.map.LocalOpenFavorites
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
    RememberMode(vm, settings)
    var tab by rememberSaveable { mutableStateOf(Tab.MAP) }

    // 收藏頁開啟時的分頁：從底部列進入是地點，地圖儲存後按「查看」則是剛存的那一類。
    var favoritesPage by rememberSaveable { mutableIntStateOf(TAB_PLACES) }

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
                            onClick = {
                                if (t == Tab.FAVORITES) favoritesPage = TAB_PLACES
                                tab = t
                            },
                            icon = { Icon(t.icon, contentDescription = null) },
                            label = { Text(stringResource(t.label)) }
                        )
                    }
                }
            }
        ) { inner ->
            Box(modifier = Modifier.fillMaxSize().padding(bottom = inner.calculateBottomPadding())) {
                // 地圖頁儲存後按「查看」：切到收藏頁的對應分頁。
                val openFavorites: (Int) -> Unit = { page ->
                    favoritesPage = page
                    tab = Tab.FAVORITES
                }
                CompositionLocalProvider(LocalOpenFavorites provides openFavorites) {
                    MapScreen(vm = vm, settings = settings, library = library, darkMap = dark)
                }
                when (tab) {
                    Tab.MAP -> Unit
                    Tab.FAVORITES -> FavoritesScreen(
                        store = library,
                        loaders = favoritesLoaders(vm) { tab = Tab.MAP },
                        defaultPoint = { settings.savedCamera()?.first },
                        initialPage = favoritesPage
                    )
                    Tab.SETTINGS -> SettingsScreen(settings = settings)
                }
            }
        }
    }
}

/** 點收藏頁的項目時載入到地圖，載入後呼叫 [onLoaded]（回到地圖頁）。 */
private fun favoritesLoaders(vm: DriftViewModel, onLoaded: () -> Unit) = PageLoaders(
    place = {
        vm.loadPlace(it.point)
        onLoaded()
    },
    route = {
        vm.loadRoute(it.waypoints, it.patrol == PatrolMode.PING_PONG)
        onLoaded()
    },
    recent = { recent ->
        val patrol = recent.patrol
        if (patrol == null) {
            vm.loadPlace(recent.waypoints.first())
        } else {
            vm.loadRoute(recent.waypoints, patrol == PatrolMode.PING_PONG)
        }
        onLoaded()
    }
)

/** 模式一有變動（切換、載入喜好點、還原執行中的路線）就記下來，下次開啟時由 MainActivity 還原。 */
@Composable
private fun RememberMode(vm: DriftViewModel, settings: SettingsStore) {
    LaunchedEffect(vm) { snapshotFlow { vm.mode }.collect { settings.lastModeName = it.name } }
}

/** 在背景時服務可能改過蘑菇點（懸浮窗記錄），回到前景時重新讀取。 */
@Composable
private fun ReloadOnResume(library: LibraryStore) {
    LifecycleResumeEffect(library) {
        library.reload()
        onPauseOrDispose {}
    }
}
