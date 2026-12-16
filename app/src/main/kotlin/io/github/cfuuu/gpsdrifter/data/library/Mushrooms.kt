package io.github.cfuuu.gpsdrifter.data.library

import io.github.cfuuu.gpsdrifter.data.net.CoordinateParser
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint

/** 從匯入文字讀出的一個蘑菇點；名稱可能為空，由呼叫端補上預設名稱。 */
data class ImportedSpot(val name: String, val point: GeoPoint)

/**
 * 解析蘑菇點清單：一行一點，可以是 `名稱,緯度,經度`、`緯度,經度`，或 Google 地圖網址。
 * 空行、`#` 開頭的行與讀不出座標的行（例如標題列）略過。
 */
object MushroomCsv {
    fun parse(text: String): List<ImportedSpot> = text.lineSequence()
        .map { it.trim().trimStart(BOM) }
        .filter { it.isNotEmpty() && !it.startsWith("#") }
        .mapNotNull(::parseLine)
        .toList()

    private fun parseLine(line: String): ImportedSpot? =
        CoordinateParser.parse(line)?.let { ImportedSpot("", it) } ?: parseNamed(line)

    // 第一個逗號前是名稱，後面是座標。
    private fun parseNamed(line: String): ImportedSpot? {
        val comma = line.indexOfFirst { it == ',' || it == '，' }
        val point = if (comma > 0) CoordinateParser.parse(line.substring(comma + 1)) else null
        return point?.let { ImportedSpot(line.substring(0, comma).trim().trim('"').take(MAX_NAME_LENGTH), it) }
    }

    private const val MAX_NAME_LENGTH = 60

    /** 有些編輯器存檔時會在開頭加上 BOM。 */
    private const val BOM = '\uFEFF'
}

/** 併入匯入的蘑菇點；空名稱依序用 `fallback(序號)` 補上。 */
fun Library.withMushrooms(spots: List<ImportedSpot>, fallback: (Int) -> String): Library {
    var nextId = nextId()
    val added = spots.mapIndexed { index, spot ->
        MushroomSpot(nextId++, spot.name.ifBlank { fallback(mushrooms.size + index + 1) }, spot.point)
    }
    return copy(mushrooms = mushrooms + added)
}

fun LibraryStore.addMushroom(name: String, point: GeoPoint) = update {
    it.copy(mushrooms = it.mushrooms + MushroomSpot(it.nextId(), name.trim(), point))
}

fun LibraryStore.importMushrooms(spots: List<ImportedSpot>, fallback: (Int) -> String) =
    update { it.withMushrooms(spots, fallback) }

/** 設定戰鬥結束時刻（標記已打時是當下；[atMs] 為 null 代表取消標記）。 */
fun LibraryStore.setMushroomCleared(id: Long, atMs: Long?) = update { lib ->
    lib.copy(mushrooms = lib.mushrooms.map { if (it.id == id) it.copy(clearedAtMs = atMs) else it })
}

fun LibraryStore.renameMushroom(id: Long, name: String) = update { lib ->
    lib.copy(mushrooms = lib.mushrooms.map { if (it.id == id) it.copy(name = name.trim()) else it })
}

fun LibraryStore.deleteMushroom(id: Long): Removed<MushroomSpot>? {
    val index = library.mushrooms.indexOfFirst { it.id == id }
    if (index < 0) return null
    val item = library.mushrooms[index]
    update { lib -> lib.copy(mushrooms = lib.mushrooms.filterNot { it.id == id }) }
    return Removed(item, index)
}

fun LibraryStore.restoreMushroom(removed: Removed<MushroomSpot>) = update {
    val list = it.mushrooms.toMutableList()
    list.add(removed.index.coerceIn(0, list.size), removed.item)
    it.copy(mushrooms = list)
}
