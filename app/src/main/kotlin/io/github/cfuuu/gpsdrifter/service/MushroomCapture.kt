package io.github.cfuuu.gpsdrifter.service

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore
import android.util.Log
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.data.settings.SettingsStore
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import io.github.cfuuu.gpsdrifter.simulation.MushroomScreenParser
import io.github.cfuuu.gpsdrifter.simulation.PlaceNames
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 懸浮窗上記錄蘑菇的狀態：提示訊息，以及是否在等使用者選「新增／略過」。 */
internal data class CaptureUi(val notice: String?, val choosing: Boolean)

/** [MushroomCapture] 需要服務提供的東西。 */
internal interface CaptureHost {
    /** 目前的模擬位置；不在模擬中為 null。 */
    fun position(): GeoPoint?

    /** 懸浮控制窗在螢幕上的範圍，辨識時略過那一塊（截圖裡也有懸浮窗）；沒顯示時為 null。 */
    fun overlayBounds(): Rect?

    /** 蘑菇點被修改後通知（重新載入靠近提醒用的清單）。 */
    fun onMushroomsChanged()
}

/**
 * 從遊戲蘑菇詳細頁的截圖記錄戰鬥剩餘時間：使用者自己截圖，這裡發現新截圖後辨識並寫入蘑菇點。
 * 遊戲偵測到畫面分享（MediaProjection）時會把畫面藏起來，所以改讀一般截圖。
 * 只在模擬進行中、設定開啟且有讀取相片權限時監看；只處理截圖資料夾裡 [RECENT_SECONDS] 秒內新增的圖片，
 * 每張只處理一次。圖片在手機上離線辨識，不另外存檔、不上傳。所有方法都在主執行緒呼叫。
 */
internal class MushroomCapture(
    private val context: Context,
    private val scope: CoroutineScope,
    private val host: CaptureHost
) {
    private val handler = Handler(Looper.getMainLooper())
    private val recognizer by lazy { TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build()) }
    private val recorder = MushroomRecorder(context, scope) { host.onMushroomsChanged() }

    // debug 版把辨識到的文字寫進 logcat，方便實機調整解析規則（release 版不輸出）。
    private val debuggable = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0

    private val seen = mutableSetOf<Long>()
    private var notice: String? = null
    private var noticeUntil = 0L
    private var pending: Pending? = null

    /** 比對不到既有蘑菇點、等使用者決定的一筆。 */
    private class Pending(val name: String, val battleEndMs: Long)

    // 截圖會先建立再寫入完成，連續收到好幾次通知；等一下再一起查。
    private val scan = Runnable { scanRecent() }
    private val observer = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean) {
            handler.removeCallbacks(scan)
            handler.postDelayed(scan, SETTLE_MS)
        }
    }
    private var watching = false

    /** 開始一次模擬時呼叫：設定開啟且有權限才監看。 */
    fun start() {
        if (watching || !SettingsStore(context).mushroomScreenshotCapture || !canReadImages(context)) return
        context.contentResolver.registerContentObserver(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, observer)
        watching = true
    }

    /** 模擬停止或服務結束時呼叫。 */
    fun stop() {
        handler.removeCallbacksAndMessages(null)
        pending = null
        notice = null
        if (!watching) return
        context.contentResolver.unregisterContentObserver(observer)
        watching = false
    }

    /** 給懸浮窗每秒更新用；沒有要顯示的東西時為 null。 */
    fun ui(): CaptureUi? {
        if (SystemClock.elapsedRealtime() > noticeUntil && pending == null) notice = null
        return notice?.let { CaptureUi(it, pending != null) }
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

    // 找截圖資料夾裡最近新增、還沒處理過的圖片，在背景查詢、回主執行緒辨識。
    private fun scanRecent() {
        if (!watching) return
        scope.launch(Dispatchers.IO) {
            val found = recentScreenshots(context).filter { it.id !in seen }
            withContext(Dispatchers.Main) {
                found.forEach { shot ->
                    seen += shot.id
                    recognize(shot.uri, shot.addedMs)
                }
            }
        }
    }

    private fun recognize(uri: Uri, takenAtMs: Long) {
        val image = try {
            InputImage.fromFilePath(context, uri)
        } catch (e: IOException) {
            Log.w(TAG, "cannot open screenshot", e)
            return show(context.getString(R.string.capture_failed))
        }
        val exclude = host.overlayBounds()
        recognizer.process(image)
            .addOnSuccessListener { text -> onText(lines(text, exclude), takenAtMs) }
            .addOnFailureListener { e ->
                Log.w(TAG, "text recognition failed", e)
                show(context.getString(R.string.capture_failed))
            }
    }

    private fun onText(lines: List<String>, takenAtMs: Long) {
        if (debuggable) Log.d(TAG, "OCR ${lines.size} lines: ${lines.joinToString(" | ")}")
        val screen = MushroomScreenParser.parse(lines) ?: return show(context.getString(R.string.capture_no_timer))
        // 剩餘時間是截圖當下的數字，從截圖時間往後算。
        recorder.record(screen, takenAtMs + screen.remainingMs) { outcome ->
            if (outcome is RecordOutcome.Unknown) pending = Pending(outcome.name, outcome.battleEndMs)
            show(noticeFor(context, outcome))
        }
    }

    private fun show(text: String?) {
        notice = text
        noticeUntil = SystemClock.elapsedRealtime() + NOTICE_MS
    }

    private companion object {
        const val TAG = "MushroomCapture"
        const val SETTLE_MS = 800L
        const val NOTICE_MS = 6_000L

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

/** 有沒有讀取相片的權限（Android 13 起是 READ_MEDIA_IMAGES，以前是 READ_EXTERNAL_STORAGE）。 */
internal fun canReadImages(context: Context): Boolean =
    context.checkSelfPermission(imagePermission()) == PackageManager.PERMISSION_GRANTED

/** 這個 Android 版本讀取相片要申請的權限。 */
internal fun imagePermission(): String = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
    Manifest.permission.READ_MEDIA_IMAGES
} else {
    Manifest.permission.READ_EXTERNAL_STORAGE
}

/** 一張新截圖：MediaStore 的 [id]、讀取用的 [uri]、新增時間 [addedMs]。 */
private class Screenshot(val id: Long, val uri: Uri, val addedMs: Long)

/** 查截圖資料夾裡 [RECENT_SECONDS] 秒內新增、已寫入完成的圖片，新的在前；在背景執行緒呼叫。 */
private fun recentScreenshots(context: Context): List<Screenshot> {
    val since = System.currentTimeMillis() / MS_PER_SECOND - RECENT_SECONDS
    val folder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        MediaStore.Images.Media.RELATIVE_PATH
    } else {
        @Suppress("DEPRECATION")
        MediaStore.Images.Media.DATA
    }
    val projection = arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.DATE_ADDED, folder)

    // Android 10 起，寫入中的檔案標為 pending，跳過。
    val pendingFilter = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        " AND ${MediaStore.MediaColumns.IS_PENDING} = 0"
    } else {
        ""
    }

    val result = mutableListOf<Screenshot>()
    context.contentResolver.query(
        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
        projection,
        "${MediaStore.Images.Media.DATE_ADDED} >= ?$pendingFilter",
        arrayOf(since.toString()),
        "${MediaStore.Images.Media.DATE_ADDED} DESC"
    )?.use { cursor ->
        while (cursor.moveToNext()) {
            val path = cursor.getString(2).orEmpty()
            if (!path.contains(SCREENSHOTS, ignoreCase = true)) continue
            val id = cursor.getLong(0)
            val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
            result += Screenshot(id, uri, cursor.getLong(1) * MS_PER_SECOND)
        }
    }
    return result
}

/** 懸浮窗上顯示的記錄結果。 */
private fun noticeFor(context: Context, outcome: RecordOutcome): String = when (outcome) {
    is RecordOutcome.Recorded -> recordedText(context, outcome)
    is RecordOutcome.Unknown -> context.getString(R.string.capture_unknown, outcome.name, outcome.left)
    is RecordOutcome.Added -> context.getString(R.string.capture_added, outcome.name)
}

// 讀到的名稱和存的不一樣（文字辨識讀錯字）時一併顯示，讓使用者確認沒有記錯點。
private fun recordedText(context: Context, outcome: RecordOutcome.Recorded): String {
    val read = outcome.read?.takeIf { PlaceNames.normalize(it) != PlaceNames.normalize(outcome.name) }
    return if (read == null) {
        context.getString(R.string.capture_recorded, outcome.name, outcome.left)
    } else {
        context.getString(R.string.capture_recorded_read, outcome.name, read, outcome.left)
    }
}

private const val RECENT_SECONDS = 60L
private const val MS_PER_SECOND = 1_000L
private const val SCREENSHOTS = "Screenshots"
