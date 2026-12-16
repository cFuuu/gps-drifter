package io.github.cfuuu.gpsdrifter.service

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.edit
import io.github.cfuuu.gpsdrifter.R
import io.github.cfuuu.gpsdrifter.simulation.MushroomEvent
import io.github.cfuuu.gpsdrifter.ui.map.Formatting
import kotlin.math.hypot

private const val ICON_DP = 44
private const val ICON_PADDING_DP = 10

// 展開時的暫停／繼續鈕：放大並加圓形底，比較好按。
private const val BIG_TOGGLE_DP = 48
private const val BIG_TOGGLE_PADDING_DP = 10
private const val BIG_TOGGLE_MARGIN_DP = 6
private const val PILL_CORNER_DP = 22f
private const val PANEL_CORNER_DP = 16f
private const val CHIP_CORNER_DP = 12f
private const val PADDING_DP = 12
private const val CHIP_PADDING_H_DP = 12
private const val CHIP_PADDING_V_DP = 6
private const val CHIP_MIN_WIDTH_DP = 48
private const val GAP_DP = 6
private const val START_X_DP = 16
private const val START_Y_DP = 96
private const val TEXT_SP = 14f
private const val NOTICE_MAX_WIDTH_DP = 220
private const val NOTICE_SP = 12f
private const val NOTICE_MAX_LINES = 2

// 背景約 88% 不透明（閒置淡出時再乘上 OverlayDimming.DIMMED_ALPHA），文字與圖示維持不透明。
private const val PANEL_COLOR = 0xE0202124.toInt()
private const val CHIP_COLOR = 0x33FFFFFF
private const val STOP_ARMED_COLOR = 0xFFD93025.toInt()
private const val TEXT_COLOR = 0xFFFFFFFF.toInt()
private const val FADE_MS = 250L
private const val STOP_CONFIRM_MS = 3_000L
private const val MS_PER_SECOND = 1_000L
private const val KMH_PER_MPS = 3.6

// 記住上次的位置與展開狀態。
private const val PREFS = "overlay"
private const val KEY_X = "x"
private const val KEY_Y = "y"
private const val KEY_EXPANDED = "expanded"

/** 懸浮控制窗的動作，由服務實作。 */
internal interface OverlayActions {
    fun togglePause()
    fun continueRoute()
    fun stop()

    /** 設定速度往上（[faster] 為 true）或往下調一格。 */
    fun stepSpeed(faster: Boolean)

    /** 比對不到蘑菇點時：新增在目前位置（[add] 為 true）或略過。 */
    fun resolveMushroom(add: Boolean)
}

/**
 * 模擬中顯示在其他 App 上方的半透明控制窗。
 * 收合時是膠囊鈕（暫停／繼續、展開）；展開後多出狀態、調速與停止（按兩下確認）。
 * 可拖曳；閒置一段時間會淡出（見 [OverlayDimming]）；記住位置與展開狀態。
 * App 在前景時隱藏，免得擋住 App 自己的面板。
 * 需要「顯示在其他應用程式上層」權限，沒有權限時不顯示、模擬照常進行。
 */
internal class ControlOverlay(private val context: Context, private val actions: OverlayActions) {
    private val windowManager = context.getSystemService(WindowManager::class.java)
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private var views: OverlayViews? = null
    private var expanded = prefs.getBoolean(KEY_EXPANDED, false)
    private var stopArmedUntil = 0L
    private var lastTouchMs = 0L
    private var last: Pair<MockLocationStatus.Running, Double?>? = null
    private var mushroom: MushroomCountdown? = null
    private var capture: CaptureUi? = null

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
            // 搖桿在左下角，控制窗預設從左上角開始，兩者不會重疊。
            gravity = Gravity.TOP or Gravity.START
            x = prefs.getInt(KEY_X, (START_X_DP * density).toInt())
            y = prefs.getInt(KEY_Y, (START_Y_DP * density).toInt())
        }
        val built = OverlayViews(context)
        val drag = DragToMove(windowManager, built.root, params, onTouch = ::touched) {
            prefs.edit {
                putInt(KEY_X, params.x)
                putInt(KEY_Y, params.y)
            }
        }
        // 根元件也掛上拖曳：展開時按住空白處（標題列中間、面板背景）也能移動；按鈕仍各自處理點擊。
        listOf(built.root, built.toggle, built.expand, built.info).forEach { it.setOnTouchListener(drag) }
        built.toggle.setOnClickListener { onPauseTapped() }
        built.expand.setOnClickListener { setExpanded(!expanded) }
        built.info.setOnClickListener { setExpanded(false) }
        built.stop.onTap { onStopTapped() }
        built.slower.onTap { actions.stepSpeed(faster = false) }
        built.faster.onTap { actions.stepSpeed(faster = true) }
        built.addHere.onTap { actions.resolveMushroom(add = true) }
        built.skip.onTap { actions.resolveMushroom(add = false) }
        return try {
            windowManager.addView(built.root, params)
            views = built
            touched()
            true
        } catch (_: WindowManager.BadTokenException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    /**
     * 每秒由服務呼叫；[speedKmh] 為 null 代表原地停留，不顯示調速；[countdown] 是最快到期的蘑菇倒數；
     * [captureUi] 是截圖記錄蘑菇的結果提示，null 代表沒有要顯示的提示。
     */
    fun update(
        status: MockLocationStatus.Running,
        speedKmh: Double?,
        appVisible: Boolean,
        countdown: MushroomCountdown? = null,
        captureUi: CaptureUi? = null
    ) {
        last = status to speedKmh
        mushroom = countdown
        capture = captureUi
        val current = views ?: return
        current.root.visibility = if (appVisible) View.GONE else View.VISIBLE
        if (!appVisible) render(current)
    }

    private fun render(current: OverlayViews) {
        val (status, speedKmh) = last ?: return
        val now = SystemClock.elapsedRealtime()
        val stopArmed = now < stopArmedUntil
        current.render(OverlayState(status, speedKmh, mushroom, capture), expanded, stopArmed)
        val keepOpaque = OverlayDimming.keepOpaque(expanded, status.paused, status.waiting, stopArmed)
        current.fadeTo(OverlayDimming.alpha(now, lastTouchMs, keepOpaque))
    }

    /** 碰到控制窗：重新計算閒置時間並立刻恢復不透明。 */
    private fun touched() {
        lastTouchMs = SystemClock.elapsedRealtime()
        views?.let { render(it) }
    }

    private fun View.onTap(block: () -> Unit) = setOnClickListener {
        touched()
        block()
    }

    private fun setExpanded(value: Boolean) {
        expanded = value
        prefs.edit { putBoolean(KEY_EXPANDED, value) }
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

    /** 控制窗在螢幕上的範圍；沒顯示時為 null。 */
    val bounds: Rect?
        get() = views?.root?.takeIf { it.isShown }?.let { root ->
            val at = IntArray(2)
            root.getLocationOnScreen(at)
            Rect(at[0], at[1], at[0] + root.width, at[1] + root.height)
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

/**
 * 控制窗的版面：第一列是暫停／繼續與展開／收合。收合時兩鈕相鄰成膠囊鈕；
 * 展開時第一列成為標題列（暫停置中、收合在右），下方多出狀態、調速與停止。
 */
private class OverlayViews(private val context: Context) {
    private val density = context.resources.displayMetrics.density
    val toggle = icon()
    val expand = icon()

    // 以下三個只在展開時出現，讓暫停鈕在面板正中央：左側隱形占位與收合鈕等寬互相抵銷，
    // 兩側空白等寬。收合時都必須 GONE，否則會把膠囊撐到整個螢幕寬。
    private val balance = View(context)
    private val leftSpace = View(context)
    private val rightSpace = View(context)
    private val bar = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        addView(balance, LinearLayout.LayoutParams(px(ICON_DP), 0))
        addView(leftSpace, LinearLayout.LayoutParams(0, 0, 1f))
        addView(toggle)
        addView(rightSpace, LinearLayout.LayoutParams(0, 0, 1f))
        addView(expand)
    }
    val info = text(TEXT_SP)
    private val speed = text(TEXT_SP).apply {
        gravity = Gravity.CENTER
        maxLines = 1
    }
    val slower = chip(context.getString(R.string.overlay_slower))
    val faster = chip(context.getString(R.string.overlay_faster))

    // －、＋ 只佔需要的寬度，其餘留給速度文字，避免「5 km/h」被擠成兩行。
    private val speedRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        val wrap = LinearLayout.LayoutParams.WRAP_CONTENT
        addView(slower, LinearLayout.LayoutParams(wrap, wrap))
        addView(
            speed,
            LinearLayout.LayoutParams(0, wrap, 1f).apply {
                marginStart = px(GAP_DP)
                marginEnd = px(GAP_DP)
            }
        )
        addView(faster, LinearLayout.LayoutParams(wrap, wrap))
    }

    // 提示用小字、限制寬度且最多兩行（過長的地點名稱以…截斷），免得把控制窗撐得太大。
    val notice = text(NOTICE_SP).apply {
        maxWidth = px(NOTICE_MAX_WIDTH_DP)
        maxLines = NOTICE_MAX_LINES
        ellipsize = TextUtils.TruncateAt.END
    }

    val addHere = chip(context.getString(R.string.capture_add_here))
    val skip = chip(context.getString(R.string.capture_skip))

    // 比對不到蘑菇點時的兩個選項，左右各占一半。
    val choiceRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        val wrap = LinearLayout.LayoutParams.WRAP_CONTENT
        addView(addHere, LinearLayout.LayoutParams(0, wrap, 1f).apply { marginEnd = px(GAP_DP) })
        addView(skip, LinearLayout.LayoutParams(0, wrap, 1f))
    }

    // 截圖記錄的結果與「新增／略過」，收合時也顯示，免得錯過。
    val capturePanel = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(px(PADDING_DP), 0, px(PADDING_DP), px(PADDING_DP))
        addView(notice)
        addView(choiceRow, spaced())
    }

    val stop = chip(context.getString(R.string.overlay_stop))
    private val details = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(px(PADDING_DP), 0, px(PADDING_DP), px(PADDING_DP))
        addView(info)
        addView(speedRow, spaced())
        addView(stop, spaced())
    }
    val root = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        // 寬度在 render 依收合／展開切換：收合只包住兩鈕，展開時跟著下方內容的寬度。
        addView(
            bar,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        )
        // 寬度依內容決定；若用預設的填滿父層，不會參與計算視窗寬度，會被第一列的寬度限制住。
        addView(
            details,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        )
        addView(
            capturePanel,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        )
    }
    private var targetAlpha = 1f

    fun render(state: OverlayState, expanded: Boolean, stopArmed: Boolean) {
        val status = state.status
        val speedKmh = state.speedKmh
        val resume = status.paused || status.waiting
        toggle.setImageResource(if (resume) R.drawable.ic_overlay_play else R.drawable.ic_overlay_pause)
        toggle.contentDescription = context.getString(if (resume) R.string.resume else R.string.pause)
        expand.setImageResource(if (expanded) R.drawable.ic_overlay_collapse else R.drawable.ic_overlay_expand)
        layoutBar(expanded)
        expand.contentDescription =
            context.getString(if (expanded) R.string.overlay_collapse else R.string.overlay_expand)
        root.background = rounded(PANEL_COLOR, (if (expanded) PANEL_CORNER_DP else PILL_CORNER_DP) * density)
        details.visibility = if (expanded) View.VISIBLE else View.GONE
        renderCapture(state.capture)
        if (!expanded) return
        info.text = statusText(status, state.mushroom)
        speedRow.visibility = if (speedKmh == null) View.GONE else View.VISIBLE
        speedKmh?.let { speed.text = context.getString(R.string.overlay_speed, it) }
        stop.text = context.getString(if (stopArmed) R.string.overlay_stop_confirm else R.string.overlay_stop)
        stop.background = rounded(if (stopArmed) STOP_ARMED_COLOR else CHIP_COLOR, CHIP_CORNER_DP * density)
    }

    // 展開時第一列填滿面板寬度、暫停／繼續鈕放大並置中；收合時只包住兩個一般大小的鈕。
    private fun layoutBar(expanded: Boolean) {
        val width = if (expanded) LinearLayout.LayoutParams.MATCH_PARENT else LinearLayout.LayoutParams.WRAP_CONTENT
        balance.visibility = if (expanded) View.INVISIBLE else View.GONE
        leftSpace.visibility = if (expanded) View.VISIBLE else View.GONE
        rightSpace.visibility = leftSpace.visibility
        if (bar.layoutParams.width != width) {
            bar.layoutParams = bar.layoutParams.apply { this.width = width }
        }
        val size = px(if (expanded) BIG_TOGGLE_DP else ICON_DP)
        if (toggle.layoutParams.width != size) {
            val pad = px(if (expanded) BIG_TOGGLE_PADDING_DP else ICON_PADDING_DP)
            val margin = if (expanded) px(BIG_TOGGLE_MARGIN_DP) else 0
            toggle.setPadding(pad, pad, pad, pad)
            toggle.layoutParams = LinearLayout.LayoutParams(size, size).apply { setMargins(0, margin, 0, margin) }
            toggle.background = if (expanded) rounded(CHIP_COLOR, size / 2f) else null
        }
    }

    /** 漸變到指定的不透明度；目標沒變就不重新開始動畫。 */
    fun fadeTo(alpha: Float) {
        if (alpha == targetAlpha) return
        targetAlpha = alpha
        root.animate().alpha(alpha).setDuration(FADE_MS).start()
    }

    /** 經過時間、距離、速度，路線另加圈數與等待提示，最後是蘑菇倒數。 */
    private fun statusText(status: MockLocationStatus.Running, mushroom: MushroomCountdown?): String {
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
        mushroom?.let { lines += mushroomText(context, it) }
        return lines.joinToString("\n")
    }

    private fun lapText(progress: MockLocationStatus.Progress): String = when {
        progress.finished -> context.getString(R.string.run_finished, progress.maxLaps)
        progress.maxLaps > 0 -> context.getString(R.string.run_lap_of, progress.lap, progress.maxLaps)
        else -> context.getString(R.string.run_lap, progress.lap)
    }

    private fun icon() = ImageView(context).apply {
        layoutParams = LinearLayout.LayoutParams(px(ICON_DP), px(ICON_DP))
        setPadding(px(ICON_PADDING_DP), px(ICON_PADDING_DP), px(ICON_PADDING_DP), px(ICON_PADDING_DP))
        isClickable = true
    }

    private fun text(sp: Float) = TextView(context).apply {
        setTextColor(TEXT_COLOR)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
    }

    private fun chip(label: String) = text(TEXT_SP).apply {
        text = label
        maxLines = 1
        gravity = Gravity.CENTER
        background = rounded(CHIP_COLOR, CHIP_CORNER_DP * density)
        minWidth = px(CHIP_MIN_WIDTH_DP)
        setPadding(px(CHIP_PADDING_H_DP), px(CHIP_PADDING_V_DP), px(CHIP_PADDING_H_DP), px(CHIP_PADDING_V_DP))
    }

    private fun spaced() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT
    ).apply { topMargin = px(GAP_DP) }

    private fun px(dp: Int) = (dp * density).toInt()
}

/** 蘑菇倒數：名稱與戰鬥剩多久或多久後重生（無條件進位到秒）。 */
private fun mushroomText(context: Context, countdown: MushroomCountdown): String {
    val left = Formatting.duration((countdown.remainingMs + MS_PER_SECOND - 1) / MS_PER_SECOND)
    val res = if (countdown.event == MushroomEvent.BATTLE_END) {
        R.string.mushroom_battle_left
    } else {
        R.string.mushroom_respawn_in
    }
    return context.getString(R.string.overlay_mushroom, countdown.name, context.getString(res, left))
}

/** 截圖記錄的提示與「新增／略過」；[capture] 為 null 時整塊不顯示。 */
private fun OverlayViews.renderCapture(capture: CaptureUi?) {
    capturePanel.visibility = if (capture == null) View.GONE else View.VISIBLE
    notice.text = capture?.notice
    choiceRow.visibility = if (capture?.choosing == true) View.VISIBLE else View.GONE
}

/** 控制窗一次更新要顯示的內容。 */
private data class OverlayState(
    val status: MockLocationStatus.Running,
    val speedKmh: Double?,
    val mushroom: MushroomCountdown?,
    val capture: CaptureUi?
)

/** 圓角背景；[radiusPx] 已換算成像素。 */
private fun rounded(color: Int, radiusPx: Float) = GradientDrawable().apply {
    setColor(color)
    cornerRadius = radiusPx
}

/** 拖曳移動整個視窗；沒拖動就當成點一下。按下時呼叫 [onTouch]，拖曳結束時呼叫 [onMoved]。 */
private class DragToMove(
    private val windowManager: WindowManager,
    private val root: View,
    private val params: WindowManager.LayoutParams,
    private val onTouch: () -> Unit,
    private val onMoved: () -> Unit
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
                onTouch()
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
            MotionEvent.ACTION_UP -> if (dragging) onMoved() else view.performClick()
        }
        return true
    }
}
