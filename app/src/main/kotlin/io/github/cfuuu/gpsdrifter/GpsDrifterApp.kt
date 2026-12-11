package io.github.cfuuu.gpsdrifter

import android.app.Application
import io.github.cfuuu.gpsdrifter.data.map.MapLayer
import io.github.cfuuu.gpsdrifter.data.map.TileWarmup

class GpsDrifterApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Keep enough idle connections for the map's parallel tile downloads (default is 5).
        System.setProperty("http.maxConnections", "10")
        val saved = getSharedPreferences("settings", MODE_PRIVATE).getString("map_layer", null)
        TileWarmup.start(MapLayer.entries.firstOrNull { it.name == saved } ?: MapLayer.GOOGLE_ROAD)
    }
}
