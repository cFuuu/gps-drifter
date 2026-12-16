package io.github.cfuuu.gpsdrifter.service

import android.content.Context
import android.content.Intent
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
import io.github.cfuuu.gpsdrifter.data.library.LibraryStore
import io.github.cfuuu.gpsdrifter.data.library.addMushroom
import io.github.cfuuu.gpsdrifter.data.library.setMushroomCleared
import io.github.cfuuu.gpsdrifter.data.settings.SettingsStore
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import io.github.cfuuu.gpsdrifter.simulation.MushroomScreen
import io.github.cfuuu.gpsdrifter.simulation.MushroomScreenParser
import io.github.cfuuu.gpsdrifter.simulation.PlaceNames
import io.github.cfuuu.gpsdrifter.simulation.RecordGate
import io.github.cfuuu.gpsdrifter.ui.library.formatCountdown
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

    /** 使用者在系統對話框允許擷取畫面。 */
    fun onGranted(resultCode: Int, data: Intent) {
        if (!host.setCapturing(true)) return show(context.getString(R.string.capture_failed))
        val projection = try {
            context.getSystemService(MediaProjectionManager::class.java).getMediaProjection(resultCode, data)
        } catch (e: SecurityException) {
            Log.w(TAG, "media projection refused", e)
            null
        }
        if (projection == null) {
            host.setCapturing(false)
            return show(context.getString(R.string.capture_failed))
        }
        capture = try {
            ScreenCapture(context, projection) { handler.post { stop(keepForeground = true) } }
        } catch (e: SecurityException) {
            // 例如同一份同意結果被重複使用。
            Log.w(TAG, "virtual display refused", e)
            projection.stop()
            host.setCapturing(false)
            return show(context.getString(R.string.capture_failed))
        }
        // 等系統對話框關掉、遊戲畫面回來再擷取。
        handler.postDelayed({ if (autoRequested) startAuto() else recognize(manual = true) }, AFTER_CONSENT_MS)
    }

    fun onDenied() = show(context.getString(R.string.capture_denied))

    /** 比對不到既有點時，使用者選「新增在目前位置」（[add] 為 true）或「略過」。 */
    fun resolve(add: Boolean) {
        val target = pending ?: return
        pending = null
        val position = host.position()
        if (!add) return show(null)
        if (position == null) return show(context.getString(R.string.capture_no_position))
        scope.launch(Dispatchers.IO) {
            val store = LibraryStore(context)
            store.addMushroom(target.name, position)
            store.library.mushrooms.lastOrNull()?.let { save(store, it.id, target.battleEndMs) }
            withContext(Dispatchers.Main) { show(context.getString(R.string.capture_added, target.name)) }
        }
    }

    /** 停止擷取畫面；[keepForeground] 為 false 表示服務正在結束，不必切換前景類型。 */
    fun stop(keepForeground: Boolean) {
        handler.removeCallbacksAndMessages(null)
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
        val screen = MushroomScreenParser.parse(lines)
        when {
            screen == null -> if (manual) show(context.getString(R.string.capture_no_timer))
            !manual && !screen.hasJoin -> Unit
            else -> {
                val battleEnd = capturedAt + screen.remainingMs
                if (gate.allow(screen.place, battleEnd, capturedAt) || manual) record(screen, battleEnd)
            }
        }
    }

    // 地點名稱比對到既有蘑菇點就直接記錄，否則讓使用者決定。
    private fun record(screen: MushroomScreen, battleEndMs: Long) {
        scope.launch(Dispatchers.IO) {
            val store = LibraryStore(context)
            val spots = store.library.mushrooms
            val id = screen.place?.let { PlaceNames.match(it, spots.associate { spot -> spot.id to spot.name }) }
            val left = formatCountdown(battleEndMs - System.currentTimeMillis())
            if (id != null) save(store, id, battleEndMs)
            withContext(Dispatchers.Main) {
                val name = spots.firstOrNull { it.id == id }?.name
                if (name != null) {
                    show(context.getString(R.string.capture_recorded, name, left))
                } else {
                    val fallback = context.getString(R.string.mushroom_default_name, spots.size + 1)
                    val newName = screen.place ?: screen.kind ?: fallback
                    pending = Pending(newName, battleEndMs)
                    show(context.getString(R.string.capture_unknown, newName, left))
                }
            }
        }
    }

    // 寫入戰鬥結束時刻並排定倒數；在背景執行緒呼叫。
    private suspend fun save(store: LibraryStore, id: Long, battleEndMs: Long) {
        store.setMushroomCleared(id, battleEndMs)
        store.library.mushrooms.firstOrNull { it.id == id }?.let { MushroomAlarms.schedule(context, it) }
        withContext(Dispatchers.Main) { host.onMushroomsChanged() }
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
