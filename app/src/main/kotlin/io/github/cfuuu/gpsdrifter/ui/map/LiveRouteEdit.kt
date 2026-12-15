package io.github.cfuuu.gpsdrifter.ui.map

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.res.stringResource
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.data.net.RoutePlanner
import io.github.cfuuu.gpsdrifter.data.settings.SettingsStore
import io.github.cfuuu.gpsdrifter.service.MockLocationService
import io.github.cfuuu.gpsdrifter.service.MockLocationStatus
import io.github.cfuuu.gpsdrifter.simulation.DriftSpec
import io.github.cfuuu.gpsdrifter.simulation.RouteJoin
import io.github.cfuuu.gpsdrifter.ui.state.DriftViewModel
import io.github.cfuuu.gpsdrifter.ui.state.SpecBuilder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** 目前位置離新路線超過這個距離才補一段連接路，否則直接接上。 */
private const val LEAD_IN_MIN_METERS = 20.0

/** 暫停中編輯過路徑點、還沒套用：畫面上的路徑點和執行中的路線不同。 */
internal fun MockLocationStatus.Running.hasRouteEdit(vm: DriftViewModel): Boolean {
    val live = route ?: return false
    return paused && vm.mode.isRoute && vm.anchors != live.anchors
}

/**
 * 畫面上的路徑點跟著執行中的路線：App 重開後畫面上沒有路徑點時取回；
 * 沒套用就從通知或懸浮窗按了繼續，編輯不會生效，也換回執行中的路線。
 */
@Composable
internal fun SyncLiveRoute(vm: DriftViewModel, running: MockLocationStatus.Running?) {
    val live = running?.route
    val paused = running?.paused == true
    LaunchedEffect(live, paused) {
        if (live == null) return@LaunchedEffect
        val resumedWithoutApplying = !paused && vm.anchors != live.anchors
        if (vm.anchors.isEmpty() || resumedWithoutApplying) {
            vm.restoreRoute(live.anchors, live.pingPong)
        }
    }
}

/** 暫停中的路線提示：可以編輯路徑點；編輯後要套用或還原才能繼續，道路還在規劃時先等規劃完成。 */
@Composable
internal fun RouteEditHint(vm: DriftViewModel, running: MockLocationStatus.Running?) {
    val pausedRoute = running?.takeIf { it.paused && it.route != null }
    if (pausedRoute == null || !vm.mode.isRoute) return
    val text = when {
        !pausedRoute.hasRouteEdit(vm) -> R.string.route_edit_hint
        vm.planning -> R.string.route_apply_wait
        else -> R.string.route_edit_pending
    }
    Text(stringResource(text), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
}

/**
 * 把暫停中編輯好的路線送給服務：從目前位置投影到新路線上接過去，離太遠時補一段連接路
 * （沿道路模式先規劃道路，失敗就走直線）。回傳要顯示的訊息；null 代表已送出。
 */
internal fun applyRouteEdit(
    context: Context,
    scope: CoroutineScope,
    vm: DriftViewModel,
    settings: SettingsStore,
    running: MockLocationStatus.Running
): Int? {
    val profile = settings.routePlanning.profile
    val result = vm.buildSpec(settings.driftStrength, roadRequired = profile != null)
    val spec = (result as? SpecBuilder.Result.Ok)?.spec as? DriftSpec.Route
        ?: return problemMessage(result, vm.planFailed)
    val from = running.point
    val join = RouteJoin.find(spec.waypoints, spec.mode, from, running.bearingDegrees)
    if (join.distanceMeters <= LEAD_IN_MIN_METERS) {
        MockLocationService.replaceRoute(context, spec, emptyList(), join.offsetMeters)
    } else {
        scope.launch {
            val road = profile?.let { RoutePlanner.plan(listOf(from, join.point), it) }.orEmpty()
            MockLocationService.replaceRoute(context, spec, listOf(from) + road + join.point, join.offsetMeters)
        }
    }
    return null
}

/** 路線還不能套用的原因。 */
private fun problemMessage(result: SpecBuilder.Result, planFailed: Boolean): Int? = when (result) {
    SpecBuilder.Result.NeedsTwoPoints -> R.string.needs_two_points
    SpecBuilder.Result.BadSpeed -> R.string.bad_speed
    SpecBuilder.NeedsRoad -> if (planFailed) R.string.route_plan_failed_start else R.string.route_apply_wait
    else -> null
}
