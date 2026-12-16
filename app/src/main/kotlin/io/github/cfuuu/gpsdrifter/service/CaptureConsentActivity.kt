package io.github.cfuuu.gpsdrifter.service

import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts

/** 同意結果交給執行中的 [MushroomCapture]；只在主執行緒讀寫。 */
internal object CaptureConsent {
    /** (resultCode, data)：data 為 null 代表使用者拒絕。服務結束時清掉。 */
    var listener: ((Int, Intent?) -> Unit)? = null
}

/**
 * 透明的中繼畫面：跳出系統的「允許擷取畫面」，把結果交給 [CaptureConsent] 後立刻關閉。
 * 由懸浮窗的「記錄蘑菇」啟動（使用者剛按下按鈕，且 App 有懸浮窗權限，可以從背景開啟）。
 */
class CaptureConsentActivity : ComponentActivity() {
    private val consent = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data?.takeIf { result.resultCode == Activity.RESULT_OK }
        CaptureConsent.listener?.invoke(result.resultCode, data)
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            consent.launch(getSystemService(MediaProjectionManager::class.java).createScreenCaptureIntent())
        }
    }
}
