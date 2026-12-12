package io.github.cfuuu.gpsdrifter.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import androidx.core.net.toUri
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.data.library.LibraryStore

/** 桌面小工具：顯示一個收藏地點，點一下就傳送過去（由 [WidgetTeleportActivity] 處理）。 */
class FavoriteWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { update(context, appWidgetManager, it) }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        FavoriteWidgetPrefs(context).remove(appWidgetIds)
    }

    companion object {
        /** 重新繪製所有已放到桌面的小工具（收藏被改名或刪除後呼叫）。 */
        fun refreshAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, FavoriteWidgetProvider::class.java))
            ids.forEach { update(context, manager, it) }
        }

        fun update(context: Context, manager: AppWidgetManager, widgetId: Int) {
            val placeId = FavoriteWidgetPrefs(context).placeId(widgetId)
            val place = LibraryStore(context).library.places.firstOrNull { it.id == placeId }
            val views = RemoteViews(context.packageName, R.layout.widget_favorite)
            val tap = if (place != null) {
                views.setTextViewText(R.id.widget_name, place.name)
                teleportIntent(context, widgetId, place.id)
            } else {
                // 地點被刪掉或還沒設定：顯示提示，點一下重新選擇
                views.setTextViewText(R.id.widget_name, context.getString(R.string.widget_place_deleted))
                configIntent(context, widgetId)
            }
            views.setOnClickPendingIntent(R.id.widget_root, tap)
            manager.updateAppWidget(widgetId, views)
        }

        private fun teleportIntent(context: Context, widgetId: Int, placeId: Long): PendingIntent {
            val intent = Intent(context, WidgetTeleportActivity::class.java)
                .putExtra(WidgetTeleportActivity.EXTRA_PLACE_ID, placeId)
                // 以 data 區分各個小工具，避免 PendingIntent 互相覆蓋
                .setData("gpsdrifter://widget/$widgetId".toUri())
            return PendingIntent.getActivity(
                context,
                widgetId,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        }

        private fun configIntent(context: Context, widgetId: Int): PendingIntent {
            val intent = Intent(context, FavoriteWidgetConfigActivity::class.java)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                .setData("gpsdrifter://widget-config/$widgetId".toUri())
            return PendingIntent.getActivity(
                context,
                widgetId,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        }
    }
}
