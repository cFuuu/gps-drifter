package io.github.cfuuu.gpsdrifter.widget

import android.app.Activity
import android.os.Bundle
import android.widget.Toast
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.data.cooldown.CooldownStore
import io.github.cfuuu.gpsdrifter.data.library.FavoritePlace
import io.github.cfuuu.gpsdrifter.data.library.LibraryStore
import io.github.cfuuu.gpsdrifter.data.settings.SettingsStore
import io.github.cfuuu.gpsdrifter.service.MockLocationService
import io.github.cfuuu.gpsdrifter.simulation.DriftSpec
import io.github.cfuuu.gpsdrifter.ui.map.Formatting
import io.github.cfuuu.gpsdrifter.ui.map.hasLocationPermission

/**
 * 桌面小工具的透明跳板：檢查冷卻後以前景身分啟動模擬服務，然後立刻結束。
 * 從前景 Activity 啟動前景服務是允許的；任何錯誤（例如沒選模擬定位 App）由服務自己回報。
 */
class WidgetTeleportActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val message = teleport(intent.getLongExtra(EXTRA_PLACE_ID, -1L))
        if (message != null) Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        finish()
    }

    /** 回傳要顯示的提示；成功開始時為 null。 */
    private fun teleport(placeId: Long): String? {
        val place = LibraryStore(this).library.places.firstOrNull { it.id == placeId }
        return when {
            place == null -> {
                FavoriteWidgetProvider.refreshAll(this)
                getString(R.string.widget_place_deleted)
            }
            !hasLocationPermission(this) -> getString(R.string.widget_need_permission)
            else -> startOrCooldownMessage(place)
        }
    }

    private fun startOrCooldownMessage(place: FavoritePlace): String? {
        val settings = SettingsStore(this)
        val remaining = TeleportPlan.remainingSeconds(
            settings.cooldownEnabled,
            CooldownStore(this).lastFix(),
            place.point,
            System.currentTimeMillis()
        )
        if (remaining > 0L) return getString(R.string.widget_cooldown, Formatting.duration(remaining))
        // 與 SpecBuilder 相同：半徑 0 的「停在這裡」只做微小抖動
        val spec = DriftSpec.Stationary(place.point, settings.driftStrength.stationarySigmaMeters)
        MockLocationService.start(applicationContext, spec)
        return null
    }

    companion object {
        const val EXTRA_PLACE_ID = "place_id"
    }
}
