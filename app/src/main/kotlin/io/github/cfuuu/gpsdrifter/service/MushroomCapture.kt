package io.github.cfuuu.gpsdrifter.service

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.data.settings.SettingsStore
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import io.github.cfuuu.gpsdrifter.simulation.MushroomScreenParser
import io.github.cfuuu.gpsdrifter.simulation.RecordGate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 懸浮窗上記錄蘑菇的狀態：按鈕文字、提示訊息，以及是否在等使用者選「新增／略過」。 */
internal data class CaptureUi(val buttonRes: Int, val notice: String?, val choosing: Boolean)

/** [MushroomCapture] 需要服務提供的東西。 */
internal interface CaptureHost {
    /** 目前的模擬位置；不在模擬中為 null。 */
    fun position(): GeoPoint?

    /** 懸浮控制窗在螢幕上的範圍，辨識時略過那一塊；沒顯示時為 null。 */
    fun overlayBounds(): Rect?

    /** 開始或結束擷取畫面時切換前景服務類型；切換失敗回傳 false。 */
    fun setCapturing(capturing: Boolean): Boolean

    /** 蘑菇點被修改後通知（重新載入靠近提醒用的清單）。 */
    fun onMushroomsChanged()
}

/**
 * 從遊戲的蘑菇詳細頁記錄戰鬥剩餘時間：擷取畫面 → 文字辨識 → 解析 → 寫入蘑菇點。
 * 只看畫面、不操作遊戲。單次模式每按一次擷取一張；自動模式每 [AUTO_INTERVAL_MS] 擷取一次，
 * 看到詳細頁（有「參加」）才記錄。所有方法都在主執行緒呼叫。
 */
internal class MushroomCapture(
    private val context: Context,
    private val scope: CoroutineScope,
    private val host: CaptureHost
) {
    private val handler = Handler(Looper.getMainLooper())
    private val recognizer by lazy { TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build()) }
    private val gate = RecordGate()
    private var capture: ScreenCapture? = null
    private var auto = false
    private var autoRequested = false
    private var busy = false
    private var notice: String? = null
    private var noticeUntil = 0L
    private var pending: Pending? = null

    // debug 版把辨識到的文字寫進 logcat，方便實機調整解析規則（release 版不輸出）。
    private val debuggable = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0

    private val recorder = MushroomRecorder(context, scope) { host.onMushroomsChanged() }

    init {
        // 同意畫面（[CaptureConsentActivity]）把結果交回來。
        CaptureConsent.listener = ::onResult
    }

    /** 比對不到既有蘑菇點、等使用者決定的一筆。 */
    private class Pending(val name: String, val battleEndMs: Long)

    private val autoTick = object : Runnable {
        override fun run() {
            if (!auto) return
            if (pending == null) recognize(manual = false)
            handler.postDelayed(this, AUTO_INTERVAL_MS)
        }
    }

    /** 給懸浮窗每秒更新用。 */
    fun ui(): CaptureUi {
        if (SystemClock.elapsedRealtime() > noticeUntil && pending == null) notice = null
        val button = when {
            auto -> R.string.overlay_stop_auto_record
            SettingsStore(context).mushroomAutoCapture -> R.string.overlay_auto_record
            else -> R.string.overlay_record_mushroom
        }
        return CaptureUi(button, notice, pending != null)
    }

    /** 懸浮窗的記錄按鈕。 */
    fun onRecordTapped() {
        val wantAuto = SettingsStore(context).mushroomAutoCapture
        when {
            auto -> stop(keepForeground = true)
            capture == null -> requestConsent(wantAuto)
            wantAuto -> startAuto()
            else -> recognize(manual = true)
        }
    }

    /** 系統擷取同意的結果；[data] 為 null 代表使用者拒絕。 */
    fun onResult(resultCode: Int, data: Intent?) {
        val opened = data?.takeIf { host.setCapturing(true) }?.let { granted ->
            openCapture(context, resultCode, granted) { handler.post { stop(keepForeground = true) } }
        }
        when {
            opened != null -> {
                capture = opened
                // 等系統對話框關掉、遊戲畫面回來再擷取。
                handler.postDelayed({ if (autoRequested) startAuto() else recognize(manual = true) }, AFTER_CONSENT_MS)
            }
            data == null -> show(context.getString(R.string.capture_denied))
            else -> {
                host.setCapturing(false)
                show(context.getString(R.string.capture_failed))
            }
        }
    }

    /** 比對不到既有點時，使用者選「新增在目前位置」（[add] 為 true）或「略過」。 */
    fun resolve(add: Boolean) {
        val target = pending
        pending = null
        val position = host.position()
        when {
            target == null || !add -> show(null)
            position == null -> show(context.getString(R.string.capture_no_position))
            else -> recorder.add(target.name, target.battleEndMs, position) { show(noticeFor(context, it)) }
        }
    }

    /** 停止擷取畫面；[keepForeground] 為 false 表示服務正在結束，不必切換前景類型，也不再接收同意結果。 */
    fun stop(keepForeground: Boolean) {
        handler.removeCallbacksAndMessages(null)
        if (!keepForeground) CaptureConsent.listener = null
        auto = false
        pending = null
        val current = capture ?: return
        capture = null
        current.release()
        if (keepForeground) host.setCapturing(false)
    }

    private fun requestConsent(wantAuto: Boolean) {
        autoRequested = wantAuto
        show(context.getString(R.string.capture_need_consent))
        context.startActivity(
            Intent(context, CaptureConsentActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    private fun startAuto() {
        auto = true
        show(context.getString(R.string.capture_auto_on))
        handler.removeCallbacks(autoTick)
        handler.post(autoTick)
    }

    private fun recognize(manual: Boolean) {
        val current = capture ?: return
        if (busy) return
        busy = true
        val capturedAt = System.currentTimeMillis()
        val exclude = host.overlayBounds()?.let { scaled(it, current.scale) }
        scope.launch(Dispatchers.Default) {
            val bitmap = current.snapshot()
            withContext(Dispatchers.Main) {
                if (bitmap == null) {
                    busy = false
                    if (manual) show(context.getString(R.string.capture_failed))
                    return@withContext
                }
                if (debuggable) {
                    Log.d(TAG, "snapshot ${bitmap.width}x${bitmap.height} ${brightness(bitmap)}, manual=$manual")
                }
                recognizer.process(InputImage.fromBitmap(bitmap, 0))
                    .addOnSuccessListener { text -> onText(lines(text, exclude), capturedAt, manual) }
                    .addOnFailureListener { e ->
                        Log.w(TAG, "text recognition failed", e)
                        if (manual) show(context.getString(R.string.capture_failed))
                    }
                    .addOnCompleteListener { busy = false }
            }
        }
    }

    private fun onText(lines: List<String>, capturedAt: Long, manual: Boolean) {
        if (debuggable) Log.d(TAG, "OCR ${lines.size} lines: ${lines.joinToString(" | ")}")
        val screen = MushroomScreenParser.parse(lines)
        when {
            screen == null -> if (manual) show(context.getString(R.string.capture_no_timer))
            !manual && !screen.hasJoin -> Unit
            else -> {
                val battleEnd = capturedAt + screen.remainingMs
                if (gate.allow(screen.place, battleEnd, capturedAt) || manual) {
                    recorder.record(screen, battleEnd) { outcome ->
                        if (outcome is RecordOutcome.Unknown) pending = Pending(outcome.name, outcome.battleEndMs)
                        show(noticeFor(context, outcome))
                    }
                }
            }
        }
    }

    private fun show(text: String?) {
        notice = text
        noticeUntil = SystemClock.elapsedRealtime() + NOTICE_MS
    }

    private companion object {
        const val TAG = "MushroomCapture"
        const val AUTO_INTERVAL_MS = 1_500L
        const val AFTER_CONSENT_MS = 800L
        const val NOTICE_MS = 6_000L

        fun scaled(rect: Rect, scale: Float) = Rect(
            (rect.left * scale).toInt(),
            (rect.top * scale).toInt(),
            (rect.right * scale).toInt(),
            (rect.bottom * scale).toInt()
        )

        // 由上到下排好，並略過懸浮窗範圍內的文字（懸浮窗自己顯示的倒數不能被當成遊戲畫面）。
        fun lines(text: Text, exclude: Rect?): List<String> = text.textBlocks
            .flatMap { it.lines }
            .filter { line ->
                val box = line.boundingBox
                exclude == null || box == null || !exclude.contains(box.centerX(), box.centerY())
            }
            .sortedBy { it.boundingBox?.top ?: 0 }
            .map { it.text }
    }
}

/** 用同意結果建立畫面擷取；系統拒絕（例如同一份結果被重複使用）時為 null。 */
private fun openCapture(context: Context, resultCode: Int, data: Intent, onStopped: () -> Unit): ScreenCapture? {
    val manager = context.getSystemService(MediaProjectionManager::class.java)
    val projection = try {
        manager.getMediaProjection(resultCode, data)
    } catch (e: SecurityException) {
        Log.w("MushroomCapture", "media projection refused", e)
        null
    } ?: return null
    return try {
        ScreenCapture(context, projection, onStopped)
    } catch (e: SecurityException) {
        Log.w("MushroomCapture", "virtual display refused", e)
        projection.stop()
        null
    }
}

/** 懸浮窗上顯示的記錄結果。 */
private fun noticeFor(context: Context, outcome: RecordOutcome): String = when (outcome) {
    is RecordOutcome.Recorded -> context.getString(R.string.capture_recorded, outcome.name, outcome.left)
    is RecordOutcome.Unknown -> context.getString(R.string.capture_unknown, outcome.name, outcome.left)
    is RecordOutcome.Added -> context.getString(R.string.capture_added, outcome.name)
}

/**
 * debug 用：抽樣計算截圖的平均亮度與「不是全黑」的像素比例，
 * 不必存下截圖也能判斷是不是截到黑畫面（例如畫面被系統保護）。
 */
private fun brightness(bitmap: Bitmap): String {
    var sum = 0L
    var lit = 0
    var count = 0
    for (y in 0 until bitmap.height step SAMPLE_STEP) {
        for (x in 0 until bitmap.width step SAMPLE_STEP) {
            val c = bitmap.getPixel(x, y)
            val luma = (Color.red(c) * LUMA_R + Color.green(c) * LUMA_G + Color.blue(c) * LUMA_B) / LUMA_SUM
            sum += luma
            if (luma > DARK_LUMA) lit++
            count++
        }
    }
    return if (count == 0) "empty" else "mean=${sum / count} lit=${lit * PERCENT / count}%"
}

private const val SAMPLE_STEP = 8
private const val LUMA_R = 299
private const val LUMA_G = 587
private const val LUMA_B = 114
private const val LUMA_SUM = 1000
private const val DARK_LUMA = 16
private const val PERCENT = 100
