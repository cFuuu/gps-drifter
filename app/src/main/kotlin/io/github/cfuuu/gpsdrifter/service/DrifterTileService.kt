package io.github.cfuuu.gpsdrifter.service

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import io.github.cfuuu.gpsdrifter.MainActivity
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.ui.map.Formatting

/**
 * 快速設定磁貼：模擬中點一下就停止（位置停在最後的模擬點），停留中點一下回到真實位置，其他時候點一下開啟 App。
 * 回到真實位置會讓位置跳回時，改成兩段式：第一次點只顯示提醒，時限內再點一次才解除。
 * Android 限制從背景啟動前景服務，所以磁貼不直接開始模擬。
 */
class DrifterTileService : TileService() {
    private val handler = Handler(Looper.getMainLooper())
    private val restore = Runnable { refresh() }

    override fun onStartListening() {
        super.onStartListening()
        refresh()
    }

    override fun onStopListening() {
        handler.removeCallbacks(restore)
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        when (val status = MockLocationState.status) {
            is MockLocationStatus.Running -> {
                MockLocationService.stop(applicationContext)
                // 服務稍後才會切換狀態，先依預期的停留狀態顯示。
                refresh(MockLocationStatus.Holding(status.point))
            }
            is MockLocationStatus.Holding -> {
                val needsConfirm = StopGuard.pendingJump(applicationContext) != null
                handler.removeCallbacks(restore)
                if (StopGuard.gate.request(needsConfirm)) {
                    MockLocationService.release(applicationContext)
                    refresh(MockLocationStatus.Stopped)
                } else {
                    // 時限到了自動回到一般顯示
                    handler.postDelayed(restore, StopConfirmGate.DEFAULT_WINDOW_MS)
                    refresh()
                }
            }
            else -> openApp()
        }
    }

    private fun refresh(status: MockLocationStatus = MockLocationState.status) {
        val tile = qsTile ?: return
        val holding = status is MockLocationStatus.Holding
        val active = holding || status is MockLocationStatus.Running
        val jump = if (holding && StopGuard.gate.isArmed()) StopGuard.pendingJump(applicationContext) else null
        val subtitle = when {
            jump != null -> getString(R.string.tile_stop_confirm, Formatting.distance(jump.first))
            holding -> getString(R.string.tile_release)
            active -> getString(R.string.tile_stop)
            else -> getString(R.string.tile_open)
        }
        tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.label = getString(R.string.app_name)
            tile.subtitle = subtitle
        } else {
            // Android 10 以前磁貼沒有副標題，提醒直接顯示在標題。
            tile.label = if (jump != null) subtitle else getString(R.string.app_name)
        }
        tile.updateTile()
    }

    private fun openApp() {
        val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pending = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE)
            startActivityAndCollapse(pending)
        } else {
            // Android 14 以前只有 Intent 版本可用；Android 14 以上走上面的 PendingIntent 版本。
            @Suppress("DEPRECATION")
            @SuppressLint("StartActivityAndCollapseDeprecated")
            startActivityAndCollapse(intent)
        }
    }
}
