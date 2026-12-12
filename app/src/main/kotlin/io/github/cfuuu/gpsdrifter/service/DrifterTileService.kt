package io.github.cfuuu.gpsdrifter.service

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import io.github.cfuuu.gpsdrifter.MainActivity
import io.github.cfuuu.gpsdrifter.R

/**
 * 快速設定磁貼：模擬中點一下就停止，沒在模擬時點一下開啟 App。
 * Android 限制從背景啟動前景服務，所以磁貼不直接開始模擬。
 */
class DrifterTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        refresh()
    }

    override fun onClick() {
        super.onClick()
        if (MockLocationState.status is MockLocationStatus.Running) {
            MockLocationService.stop(applicationContext)
            refresh(running = false)
        } else {
            openApp()
        }
    }

    private fun refresh(running: Boolean = MockLocationState.status is MockLocationStatus.Running) {
        val tile = qsTile ?: return
        tile.label = getString(R.string.app_name)
        tile.state = if (running) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = getString(if (running) R.string.tile_stop else R.string.tile_open)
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
