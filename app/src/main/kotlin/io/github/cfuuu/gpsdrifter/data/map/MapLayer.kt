package io.github.cfuuu.gpsdrifter.data.map

import org.osmdroid.tileprovider.tilesource.ITileSource
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.MapTileIndex

/** Base map styles the user can switch between. */
enum class MapLayer(private val googleLayerCode: String?) {
    GOOGLE_ROAD("m"),
    GOOGLE_HYBRID("y"),
    GOOGLE_SATELLITE("s"),
    OPEN_STREET_MAP(null),
    ;

    fun tileSource(): ITileSource = googleLayerCode?.let { googleTiles(name, it) } ?: TileSourceFactory.MAPNIK

    private companion object {
        val GOOGLE_TILE_HOSTS = Array(4) { "https://mt$it.google.com/vt/" }

        fun googleTiles(name: String, code: String): ITileSource =
            object : OnlineTileSourceBase(name, 0, 20, 512, ".png", GOOGLE_TILE_HOSTS) {
                override fun getTileURLString(pMapTileIndex: Long): String =
                    "${baseUrl}lyrs=$code&hl=zh-TW" +
                        "&x=${MapTileIndex.getX(pMapTileIndex)}" +
                        "&y=${MapTileIndex.getY(pMapTileIndex)}" +
                        "&z=${MapTileIndex.getZoom(pMapTileIndex)}&scale=2" // 512 px tiles: sharp on high-density screens
            }
    }
}
