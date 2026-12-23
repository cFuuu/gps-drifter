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
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.data.library.LibraryStore
import io.github.cfuuu.gpsdrifter.data.settings.SettingsStore
import io.github.cfuuu.gpsdrifter.simulation.PatrolMode
import io.github.cfuuu.gpsdrifter.ui.library.FavoritesScreen
import io.github.cfuuu.gpsdrifter.ui.library.PageLoaders
import io.github.cfuuu.gpsdrifter.ui.library.TAB_MUSHROOMS
import io.github.cfuuu.gpsdrifter.ui.map.LocalControlsHidden
import io.github.cfuuu.gpsdrifter.ui.map.LocalOpenFavorites
import io.github.cfuuu.gpsdrifter.ui.map.MapScreen
import io.github.cfuuu.gpsdrifter.ui.map.SheetLevel
import io.github.cfuuu.gpsdrifter.ui.map.SheetState
import io.github.cfuuu.gpsdrifter.ui.settings.SettingsScreen
import io.github.cfuuu.gpsdrifter.ui.state.DriftViewModel
import io.github.cfuuu.gpsdrifter.ui.theme.GpsDrifterTheme
import io.github.cfuuu.gpsdrifter.ui.theme.isAppDark
import kotlinx.coroutines.CoroutineScope

/** 底部列的分頁；[openLevel] 為從底部列點入時面板停的高度（地圖沒有面板）。 */
private enum class Tab(val label: Int, val icon: ImageVector, val openLevel: SheetLevel) {
    MAP(R.string.tab_map, Icons.Filled.Map, SheetLevel.PEEK),
    FAVORITES(R.string.tab_favorites, Icons.Filled.Bookmarks, SheetLevel.HALF),
    SETTINGS(R.string.tab_settings, Icons.Filled.Settings, SheetLevel.FULL)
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
    val nav = rememberNavigation()
    val notices = rememberNotices()
    // 以 State 傳下去，只在擺放階段讀取：開關面板時地圖頁不重組。
    val controlsHidden = remember(nav) { derivedStateOf { nav.panelOpen } }

    BackHandler(enabled = nav.panelOpen, onBack = nav::closePanel)

    val dark = isAppDark(settings.themeMode)
    GpsDrifterTheme(dark = dark) {
        // 提示列疊在最上層，才能蓋在底部導覽列上。
        CompositionLocalProvider(LocalNotices provides notices) {
            Box(modifier = Modifier.fillMaxSize()) {
                Scaffold(
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    bottomBar = {
                        AppNavigationBar {
                            Tab.entries.forEach { t ->
                                AppNavigationItem(t.icon, stringResource(t.label), selected = nav.tab == t) {
                                    nav.onTabClick(t)
                                }
                            }
                        }
                    }
                ) { inner ->
                    Box(modifier = Modifier.fillMaxSize().padding(bottom = inner.calculateBottomPadding())) {
                        // 資料夾鈕或儲存後按「查看」：收藏面板半開在對應分頁。
                        val openFavorites: (Int) -> Unit = { nav.openFavorites(it) }
                        CompositionLocalProvider(
                            LocalOpenFavorites provides openFavorites,
                            LocalControlsHidden provides controlsHidden
                        ) {
                            MapScreen(vm = vm, settings = settings, library = library, darkMap = dark)
                        }
                        if (nav.panelOpen) TabPanel(nav, vm, settings, library, inner.calculateBottomPadding())
                    }
                }
                NoticeHost(notices, Modifier.align(Alignment.BottomCenter))
            }
        }
    }
}

/**
 * 目前的分頁與面板的開法（比照 Google Maps 實測）：喜好點與設定都是蓋在地圖上的面板，點底部列時直接出現或消失、
 * 不播滑動動畫，選取也立即切換；只有拖曳時面板跟著手指移動，拉到底才關閉。
 * 喜好點一律先半開，往上拉才到近全開：從底部列進入是蘑菇分頁，資料夾鈕或「查看」是對應的分頁。設定從近全開開始。
 */
@Stable
private class Navigation(private val saved: MutableState<Tab>, private val scope: CoroutineScope) {
    val tab get() = saved.value
    val panelOpen get() = tab != Tab.MAP
    var favoritesPage by mutableIntStateOf(TAB_MUSHROOMS)
        private set
    var sheet by mutableStateOf(SheetState(SheetLevel.FULL))
        private set

    fun onTabClick(target: Tab) {
        when (target) {
            Tab.MAP -> closePanel()
            tab -> sheet.settle(target.openLevel, scope)
            else -> {
                if (target == Tab.FAVORITES) favoritesPage = TAB_MUSHROOMS
                open(target, target.openLevel)
            }
        }
    }

    fun openFavorites(page: Int) {
        favoritesPage = page
        open(Tab.FAVORITES, Tab.FAVORITES.openLevel)
    }

    /** 新的面板狀態直接停在 [level]，不從 0 升起。 */
    private fun open(target: Tab, level: SheetLevel) {
        sheet = SheetState(level)
        saved.value = target
    }

    /** 直接回到地圖（點底部列、返回鍵、載入項目）；拖到底關閉時由面板呼叫。 */
    fun closePanel() {
        saved.value = Tab.MAP
    }
}

@Composable
private fun rememberNavigation(): Navigation {
    val saved = rememberSaveable { mutableStateOf(Tab.MAP) }
    val scope = rememberCoroutineScope()
    return remember(saved, scope) { Navigation(saved, scope) }
}

/** 喜好點或設定的面板，依目前分頁換內容。 */
@Composable
private fun TabPanel(
    nav: Navigation,
    vm: DriftViewModel,
    settings: SettingsStore,
    library: LibraryStore,
    bottomInset: Dp
) {
    OverlayPanel(
        state = nav.sheet,
        bottomInset = bottomInset,
        onClosed = nav::closePanel
    ) { dragArea ->
        if (nav.tab == Tab.SETTINGS) {
            SettingsScreen(settings = settings)
        } else {
            FavoritesScreen(
                store = library,
                loaders = favoritesLoaders(vm, nav::closePanel),
                defaultPoint = { settings.savedCamera()?.first },
                initialPage = nav.favoritesPage,
                modifier = dragArea
            )
        }
    }
}

/** 點收藏頁的項目時載入到地圖（鏡頭移到該處），載入後呼叫 [onLoaded]（收起面板）。 */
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
