package io.github.cfuuu.gpsdrifter.service

import android.content.Context
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.util.DisplayMetrics
import android.view.WindowManager

/**
 * 用 MediaProjection 擷取整個畫面，只在記憶體裡保留最新一張，不存檔。
 * 畫面靜止時系統不會送新的影格，所以一直留著最後一張，要用時再轉成 Bitmap。
 * 寬度超過 [MAX_WIDTH] 時等比例縮小，[scale] 是擷取影像相對螢幕的比例。
 */
internal class ScreenCapture(context: Context, private val projection: MediaProjection, onStopped: () -> Unit) {
    private val thread = HandlerThread("screen-capture").apply { start() }
    private val handler = Handler(thread.looper)
    private val width: Int
    private val height: Int
    val scale: Float
    private val reader: ImageReader
    private val display: VirtualDisplay?
    private var latest: Image? = null

    init {
        val metrics = screenMetrics(context)
        scale = if (metrics.widthPixels > MAX_WIDTH) MAX_WIDTH.toFloat() / metrics.widthPixels else 1f
        width = (metrics.widthPixels * scale).toInt()
        height = (metrics.heightPixels * scale).toInt()
        reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, MAX_IMAGES)
        reader.setOnImageAvailableListener({ keepLatest(it) }, handler)
        // Android 14 起必須先註冊 callback 才能建立 VirtualDisplay；使用者從系統列停止分享時會收到 onStop。
        projection.registerCallback(
            object : MediaProjection.Callback() {
                override fun onStop() = onStopped()
            },
            handler
        )
        display = projection.createVirtualDisplay(
            "mushroom-capture",
            width,
            height,
            metrics.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface,
            null,
            handler
        )
    }

    /** 最新畫面；還沒有影格時為 null。在擷取執行緒外呼叫也安全。 */
    fun snapshot(): Bitmap? = synchronized(this) { latest?.let(::toBitmap) }

    fun release() {
        synchronized(this) {
            latest?.close()
            latest = null
        }
        display?.release()
        projection.stop()
        reader.close()
        thread.quitSafely()
    }

    private fun keepLatest(source: ImageReader) {
        val image = try {
            source.acquireLatestImage()
        } catch (_: IllegalStateException) {
            null
        } ?: return
        synchronized(this) {
            latest?.close()
            latest = image
        }
    }

    // 每列結尾可能有補齊用的位元組，先建較寬的 Bitmap 再裁掉。
    private fun toBitmap(image: Image): Bitmap {
        val plane = image.planes[0]
        val rowWidth = plane.rowStride / plane.pixelStride
        val padded = Bitmap.createBitmap(rowWidth, height, Bitmap.Config.ARGB_8888)
        plane.buffer.rewind()
        padded.copyPixelsFromBuffer(plane.buffer)
        return if (rowWidth == width) padded else Bitmap.createBitmap(padded, 0, 0, width, height)
    }

    private companion object {
        const val MAX_WIDTH = 1080

        // 自己留一張，acquireLatestImage 還要再拿兩張才能丟掉舊的。
        const val MAX_IMAGES = 3

        fun screenMetrics(context: Context): DisplayMetrics {
            val metrics = DisplayMetrics().apply { setTo(context.resources.displayMetrics) }
            val windowManager = context.getSystemService(WindowManager::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val bounds = windowManager.maximumWindowMetrics.bounds
                metrics.widthPixels = bounds.width()
                metrics.heightPixels = bounds.height()
            } else {
                @Suppress("DEPRECATION")
                windowManager.defaultDisplay.getRealMetrics(metrics)
            }
            return metrics
        }
    }
}
