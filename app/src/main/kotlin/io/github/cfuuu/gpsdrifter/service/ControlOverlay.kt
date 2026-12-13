package io.github.cfuuu.gpsdrifter.service

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.ui.map.Formatting
import java.util.Locale
import kotlin.math.hypot

private const val BUBBLE_DP = 52
private const val CORNER_DP = 16f
private const val CHIP_CORNER_DP = 12f
private const val PADDING_DP = 12
private const val CHIP_PADDING_H_DP = 12
private const val CHIP_PADDING_V_DP = 6
private const val GAP_DP = 6
private const val START_X_DP = 16
private const val START_Y_DP = 96
private const val TEXT_SP = 14f
private const val BUBBLE_TEXT_SP = 13f
private const val PANEL_COLOR = 0xEE202124.toInt()
private const val BUBBLE_COLOR = 0xEE4285F4.toInt()
private const val CHIP_COLOR = 0x33FFFFFF
private const val STOP_ARMED_COLOR = 0xFFD93025.toInt()
private const val TEXT_COLOR = 0xFFFFFFFF.toInt()
private const val STOP_CONFIRM_MS = 3_000L
private const val MS_PER_SECOND = 1_000L
private const val KMH_PER_MPS = 3.6

/** 懸浮控制窗的動作，由服務實作。 */
internal interface OverlayActions {
    fun togglePause()
    fun continueRoute()
    fun stop()

    /** 設定速度往上（[faster] 為 true）或往下調一格。 */
    fun stepSpeed(faster: Boolean)
}

/**
 * 模擬中顯示在其他 App 上方的控制窗：狀態、暫停或繼續、停止（按兩下確認）、調速度。
 * 可縮成小圓鈕、可拖曳；App 在前景時隱藏，免得擋住 App 自己的面板。
 * 需要「顯示在其他應用程式上層」權限，沒有權限時不顯示、模擬照常進行。
 */
internal class ControlOverlay(private val context: Context, private val actions: OverlayActions) {
    private val windowManager = context.getSystemService(WindowManager::class.java)
    private var views: OverlayViews? = null
    private var expanded = false
    private var stopArmedUntil = 0L
    private var last: Pair<MockLocationStatus.Running, Double?>? = null

    fun show(): Boolean = views != null || (Settings.canDrawOverlays(context) && attach())

    // DragToMove 在沒拖動時會呼叫 performClick，點擊仍走 OnClickListener，無障礙服務可正常觸發。
    @SuppressLint("ClickableViewAccessibility")
    private fun attach(): Boolean {
        val density = context.resources.displayMetrics.density
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            // 搖桿在左下角，控制窗從左上角開始，兩者不會重疊。
            gravity = Gravity.TOP or Gravity.START
            x = (START_X_DP * density).toInt()
            y = (START_Y_DP * density).toInt()
        }
        val built = OverlayViews(context)
        val drag = DragToMove(windowManager, built.root, params)
        built.bubble.setOnTouchListener(drag)
        built.info.setOnTouchListener(drag)
        built.bubble.setOnClickListener { setExpanded(true) }
        built.info.setOnClickListener { setExpanded(false) }
        built.collapse.setOnClickListener { setExpanded(false) }
        built.pause.setOnClickListener { onPauseTapped() }
        built.stop.setOnClickListener { onStopTapped() }
        built.slower.setOnClickListener { actions.stepSpeed(faster = false) }
        built.faster.setOnClickListener { actions.stepSpeed(faster = true) }
        return try {
            windowManager.addView(built.root, params)
            views = built
            true
        } catch (_: WindowManager.BadTokenException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    /** 每秒由服務呼叫；[speedKmh] 為 null 代表原地停留，不顯示調速。 */
    fun update(status: MockLocationStatus.Running, speedKmh: Double?, appVisible: Boolean) {
        last = status to speedKmh
        val current = views ?: return
        current.root.visibility = if (appVisible) View.GONE else View.VISIBLE
        if (!appVisible) render(current)
    }

    private fun render(current: OverlayViews) {
        val (status, speedKmh) = last ?: return
        current.render(status, speedKmh, expanded, SystemClock.elapsedRealtime() < stopArmedUntil)
    }

    private fun setExpanded(value: Boolean) {
        expanded = value
        views?.let { render(it) }
    }

    /** 停在路徑點等待（且沒有暫停）時是「繼續」往下一點，否則切換暫停。 */
    private fun onPauseTapped() {
        val status = last?.first
        if (status != null && status.waiting && !status.paused) actions.continueRoute() else actions.togglePause()
    }

    /** 停止後位置會跳回真實位置，先變色提示，[STOP_CONFIRM_MS] 內再按一次才停止。 */
    private fun onStopTapped() {
        val now = SystemClock.elapsedRealtime()
        if (now < stopArmedUntil) {
            actions.stop()
        } else {
            stopArmedUntil = now + STOP_CONFIRM_MS
            views?.let { render(it) }
        }
    }

    fun hide() {
        views?.let {
            try {
                windowManager.removeView(it.root)
            } catch (_: IllegalArgumentException) {
                // 視窗已經被系統移除。
            }
        }
        views = null
    }
}

/** 控制窗的版面：收合時只有圓鈕，展開時是狀態、調速與按鈕。 */
private class OverlayViews(private val context: Context) {
    private val density = context.resources.displayMetrics.density
    val root = LinearLayout(context)
    val bubble = text(BUBBLE_TEXT_SP).apply {
        gravity = Gravity.CENTER
        background = rounded(BUBBLE_COLOR, BUBBLE_DP / 2f)
        layoutParams = LinearLayout.LayoutParams(px(BUBBLE_DP), px(BUBBLE_DP))
    }
    val info = text(TEXT_SP)
    private val speed = text(TEXT_SP).apply { gravity = Gravity.CENTER }
    val slower = chip(context.getString(R.string.overlay_slower))
    val faster = chip(context.getString(R.string.overlay_faster))
    private val speedRow = row(slower, speed, faster)
    val pause = chip("")
    val stop = chip(context.getString(R.string.overlay_stop))
    val collapse = chip(context.getString(R.string.overlay_collapse))
    private val panel = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        background = rounded(PANEL_COLOR, CORNER_DP)
        setPadding(px(PADDING_DP), px(PADDING_DP), px(PADDING_DP), px(PADDING_DP))
        addView(info)
        addView(speedRow, spaced())
        addView(row(pause, stop, collapse), spaced())
    }

    init {
        root.addView(bubble)
        root.addView(panel)
    }

    fun render(status: MockLocationStatus.Running, speedKmh: Double?, expanded: Boolean, stopArmed: Boolean) {
        bubble.visibility = if (expanded) View.GONE else View.VISIBLE
        panel.visibility = if (expanded) View.VISIBLE else View.GONE
        bubble.text = when {
            status.paused -> "❚❚"
            speedKmh != null -> String.format(Locale.ROOT, "%.0f", speedKmh)
            else -> "●"
        }
        if (!expanded) return
        info.text = statusText(status)
        speedRow.visibility = if (speedKmh == null) View.GONE else View.VISIBLE
        speedKmh?.let { speed.text = context.getString(R.string.overlay_speed, it) }
        pause.text = context.getString(if (status.paused || status.waiting) R.string.resume else R.string.pause)
        stop.text = context.getString(if (stopArmed) R.string.overlay_stop_confirm else R.string.overlay_stop)
        stop.background = rounded(if (stopArmed) STOP_ARMED_COLOR else CHIP_COLOR, CHIP_CORNER_DP)
    }

    /** 經過時間、距離、速度，路線另加圈數與等待提示。 */
    private fun statusText(status: MockLocationStatus.Running): String {
        val progress = status.progress
        val elapsed = (System.currentTimeMillis() - progress.startedAtMs) / MS_PER_SECOND
        val lines = mutableListOf(
            context.getString(
                R.string.run_summary,
                Formatting.duration(elapsed),
                Formatting.distance(progress.distanceMeters),
                progress.speedMetersPerSecond * KMH_PER_MPS
            )
        )
        if (progress.lap > 0) lines += lapText(progress)
        if (status.waiting) lines += context.getString(R.string.status_waiting)
        return lines.joinToString("\n")
    }

    private fun lapText(progress: MockLocationStatus.Progress): String = when {
        progress.finished -> context.getString(R.string.run_finished, progress.maxLaps)
        progress.maxLaps > 0 -> context.getString(R.string.run_lap_of, progress.lap, progress.maxLaps)
        else -> context.getString(R.string.run_lap, progress.lap)
    }

    private fun text(sp: Float) = TextView(context).apply {
        setTextColor(TEXT_COLOR)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
    }

    private fun chip(label: String) = text(TEXT_SP).apply {
        text = label
        maxLines = 1
        gravity = Gravity.CENTER
        background = rounded(CHIP_COLOR, CHIP_CORNER_DP)
        setPadding(px(CHIP_PADDING_H_DP), px(CHIP_PADDING_V_DP), px(CHIP_PADDING_H_DP), px(CHIP_PADDING_V_DP))
    }

    private fun row(vararg children: View) = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        children.forEachIndexed { index, child ->
            val params = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            if (index > 0) params.marginStart = px(GAP_DP)
            addView(child, params)
        }
    }

    private fun spaced() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT
    ).apply { topMargin = px(GAP_DP) }

    private fun rounded(color: Int, radiusDp: Float) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radiusDp * density
    }

    private fun px(dp: Int) = (dp * density).toInt()
}

/** 拖曳移動整個視窗；沒拖動就當成點一下。 */
private class DragToMove(
    private val windowManager: WindowManager,
    private val root: View,
    private val params: WindowManager.LayoutParams
) : View.OnTouchListener {
    private val slop = ViewConfiguration.get(root.context).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var originX = 0
    private var originY = 0
    private var dragging = false

    override fun onTouch(view: View, event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.rawX
                downY = event.rawY
                originX = params.x
                originY = params.y
                dragging = false
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - downX
                val dy = event.rawY - downY
                if (!dragging && hypot(dx, dy) > slop) dragging = true
                if (dragging) {
                    params.x = originX + dx.toInt()
                    params.y = originY + dy.toInt()
                    windowManager.updateViewLayout(root, params)
                }
            }
            MotionEvent.ACTION_UP -> if (!dragging) view.performClick()
        }
        return true
    }
}
