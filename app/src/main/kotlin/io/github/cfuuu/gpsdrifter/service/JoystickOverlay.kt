package io.github.cfuuu.gpsdrifter.service

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import kotlin.math.hypot

private const val SIZE_DP = 180
private const val MARGIN_DP = 24
private const val THUMB_RATIO = 0.35f
private const val BASE_ALPHA = 90
private const val THUMB_ALPHA = 200
private const val STROKE_DP = 2
private const val GRAY = 0x808080
private const val WHITE = 0xFFFFFF

/** 顯示在其他 App 上方的搖桿視窗；需要「顯示在其他應用程式上層」權限。 */
internal class JoystickOverlay(private val context: Context) {
    private val windowManager = context.getSystemService(WindowManager::class.java)
    private var view: JoystickView? = null

    /** 顯示搖桿；沒有權限或系統拒絕時回傳 false。 */
    fun show(): Boolean = view != null || (Settings.canDrawOverlays(context) && attach())

    private fun attach(): Boolean {
        val density = context.resources.displayMetrics.density
        val size = (SIZE_DP * density).toInt()
        val margin = (MARGIN_DP * density).toInt()
        val params = WindowManager.LayoutParams(
            size,
            size,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.START
            x = margin
            y = bottomOffset(size, margin)
        }
        val joystick = JoystickView(context)
        return try {
            windowManager.addView(joystick, params)
            view = joystick
            JoystickPlacement.onChange = {
                params.y = bottomOffset(size, margin)
                joystick.shown = !JoystickPlacement.hidden
                windowManager.updateViewLayout(joystick, params)
            }
            true
        } catch (_: WindowManager.BadTokenException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    private fun bottomOffset(size: Int, margin: Int) =
        joystickBottom(JoystickPlacement.coveredPx, margin, size, context.resources.displayMetrics.heightPixels)

    fun hide() {
        JoystickPlacement.onChange = null
        view?.let {
            try {
                windowManager.removeView(it)
            } catch (_: IllegalArgumentException) {
                // 視窗已經被系統移除。
            }
        }
        view = null
        JoystickState.reset()
    }
}

/** 圓形底盤加一顆可拖曳的搖桿頭；放開就回到中央。 */
private class JoystickView(context: Context) : View(context) {
    private val density = context.resources.displayMetrics.density
    private val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(GRAY, BASE_ALPHA) }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = withAlpha(WHITE, THUMB_ALPHA)
        style = Paint.Style.STROKE
        strokeWidth = STROKE_DP * density
    }
    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(WHITE, THUMB_ALPHA) }
    private var thumbX = 0f
    private var thumbY = 0f

    /** 隱藏時視窗也不接收觸控；正在推的搖桿一併放開，不會繼續移動。 */
    var shown = true
        set(value) {
            if (value == field) return
            field = value
            if (!value) releaseThumb()
            visibility = if (value) VISIBLE else GONE
        }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val radius = width / 2f - ringPaint.strokeWidth
        canvas.drawCircle(cx, cy, radius, basePaint)
        canvas.drawCircle(cx, cy, radius, ringPaint)
        canvas.drawCircle(cx + thumbX, cy + thumbY, radius * THUMB_RATIO, thumbPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> moveThumb(event.x, event.y)
            MotionEvent.ACTION_UP -> {
                releaseThumb()
                performClick()
            }
            MotionEvent.ACTION_CANCEL -> releaseThumb()
        }
        return true
    }

    override fun performClick(): Boolean = super.performClick()

    private fun moveThumb(x: Float, y: Float) {
        val radius = width / 2f - ringPaint.strokeWidth
        var dx = x - width / 2f
        var dy = y - height / 2f
        val length = hypot(dx, dy)
        if (length > radius) {
            dx = dx / length * radius
            dy = dy / length * radius
        }
        thumbX = dx
        thumbY = dy
        // 螢幕座標的 y 向下，搖桿的「北」是向上。
        JoystickState.set((dx / radius).toDouble(), (-dy / radius).toDouble())
        invalidate()
    }

    private fun releaseThumb() {
        thumbX = 0f
        thumbY = 0f
        JoystickState.reset()
        invalidate()
    }

    private fun withAlpha(rgb: Int, alpha: Int) = (alpha shl ALPHA_SHIFT) or rgb

    private companion object {
        const val ALPHA_SHIFT = 24
    }
}
