package io.github.cfuuu.gpsdrifter.data.settings

import android.content.Context
import androidx.core.content.edit
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.cfuuu.gpsdrifter.data.map.MapLayer
import io.github.cfuuu.gpsdrifter.simulation.DriftStrength
import io.github.cfuuu.gpsdrifter.simulation.StepCounter

/** User preferences, backed by SharedPreferences and observable from Compose. */
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var mapLayer by mutableStateOf(enumPref("map_layer", MapLayer.GOOGLE_ROAD))
        private set
    var driftStrength by mutableStateOf(enumPref("drift_strength", DriftStrength.NORMAL))
        private set
    var routePlanning by mutableStateOf(enumPref("route_planning", RoutePlanning.FOOT))
        private set
    var themeMode by mutableStateOf(enumPref("theme_mode", ThemeMode.SYSTEM))
        private set
    var stepSyncEnabled by mutableStateOf(prefs.getBoolean("step_sync", false))
        private set
    var strideMeters by mutableDoubleStateOf(prefs.getFloat("stride", StepCounter.DEFAULT_STRIDE_METERS.toFloat()).toDouble())
        private set

    fun updateMapLayer(value: MapLayer) { mapLayer = value; prefs.edit { putString("map_layer", value.name) } }
    fun updateDriftStrength(value: DriftStrength) { driftStrength = value; prefs.edit { putString("drift_strength", value.name) } }
    fun updateRoutePlanning(value: RoutePlanning) { routePlanning = value; prefs.edit { putString("route_planning", value.name) } }
    fun updateThemeMode(value: ThemeMode) { themeMode = value; prefs.edit { putString("theme_mode", value.name) } }
    fun updateStepSync(value: Boolean) { stepSyncEnabled = value; prefs.edit { putBoolean("step_sync", value) } }

    /** Ignores values outside a believable stride (0.3 to 1.5 m). */
    fun updateStride(value: Double) {
        if (value !in 0.3..1.5) return
        strideMeters = value
        prefs.edit { putFloat("stride", value.toFloat()) }
    }

    private inline fun <reified E : Enum<E>> enumPref(key: String, default: E): E =
        prefs.getString(key, null)?.let { name -> enumValues<E>().firstOrNull { it.name == name } } ?: default
}
