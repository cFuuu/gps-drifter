package io.github.cfuuu.gpsdrifter.ui.settings

import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.data.map.MapLayer
import io.github.cfuuu.gpsdrifter.data.settings.RoutePlanning
import io.github.cfuuu.gpsdrifter.data.settings.SettingsStore
import io.github.cfuuu.gpsdrifter.data.settings.ThemeMode
import io.github.cfuuu.gpsdrifter.simulation.DriftStrength

internal fun DriftStrength.labelRes() = when (this) {
    DriftStrength.OFF -> R.string.drift_off
    DriftStrength.LOW -> R.string.drift_low
    DriftStrength.NORMAL -> R.string.drift_normal
    DriftStrength.HIGH -> R.string.drift_high
}

internal fun ThemeMode.labelRes() = when (this) {
    ThemeMode.SYSTEM -> R.string.theme_system
    ThemeMode.LIGHT -> R.string.theme_light
    ThemeMode.DARK -> R.string.theme_dark
}

internal fun MapLayer.labelRes() = when (this) {
    MapLayer.GOOGLE_ROAD -> R.string.layer_google_road
    MapLayer.GOOGLE_HYBRID -> R.string.layer_google_hybrid
    MapLayer.GOOGLE_SATELLITE -> R.string.layer_google_satellite
    MapLayer.OPEN_STREET_MAP -> R.string.layer_osm_full
}

/** 目前生效的規劃方式；null 代表自動（依交通方式）。直線與路線面板的開關共用，所以優先於自動。 */
internal fun SettingsStore.fixedPlanning(): RoutePlanning? =
    routePlanning.takeIf { !routePlanningAuto || it == RoutePlanning.STRAIGHT }

internal fun planningLabelRes(fixed: RoutePlanning?) = when (fixed) {
    null -> R.string.route_planning_auto
    RoutePlanning.FOOT -> R.string.route_planning_foot
    RoutePlanning.BIKE -> R.string.route_planning_bike
    RoutePlanning.CAR -> R.string.route_planning_car
    RoutePlanning.STRAIGHT -> R.string.route_planning_straight
}
