package io.github.cfuuu.gpsdrifter.service

import android.app.Activity
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts

/**
 * 透明的中繼畫面：跳出系統的「允許擷取畫面」，把結果交給 [MockLocationService] 後立刻關閉。
 * 由懸浮窗的「記錄蘑菇」啟動（使用者剛按下按鈕，且 App 有懸浮窗權限，可以從背景開啟）。
 */
class CaptureConsentActivity : ComponentActivity() {
    private val consent = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            MockLocationService.captureGranted(this, result.resultCode, data)
        } else {
            MockLocationService.captureDenied(this)
        }
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            consent.launch(getSystemService(MediaProjectionManager::class.java).createScreenCaptureIntent())
        }
    }
}
