package io.github.cfuuu.gpsdrifter.widget

import android.content.Context
import androidx.core.content.edit

/** 每個桌面小工具各自選的收藏地點 id。 */
internal class FavoriteWidgetPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("widget_favorites", Context.MODE_PRIVATE)

    /** 回傳小工具綁定的地點 id；還沒設定時為 null。 */
    fun placeId(widgetId: Int): Long? = if (prefs.contains(key(widgetId))) prefs.getLong(key(widgetId), 0L) else null

    fun save(widgetId: Int, placeId: Long) {
        prefs.edit { putLong(key(widgetId), placeId) }
    }

    fun remove(widgetIds: IntArray) {
        prefs.edit { widgetIds.forEach { remove(key(it)) } }
    }

    private fun key(widgetId: Int) = "place_$widgetId"
}
