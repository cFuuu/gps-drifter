package io.github.cfuuu.gpsdrifter.ui.map

import android.content.res.Resources
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.util.TypedValue
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toDrawable
import kotlin.math.acos

// 中心點：仿 Google 地圖的「我的位置」藍點（半透明光暈＋陰影＋白框＋藍色實心）。尺寸皆為 dp。
private const val DOT_HALO_DP = 26f
private const val DOT_RING_DP = 12f
private const val DOT_CORE_DP = 9f
private const val DOT_SHADOW_DP = 2f
private const val DOT_BLUE = 0xFF4285F4.toInt()
private const val DOT_HALO = 0x1A4285F4
private const val DOT_HALO_EDGE = 0x404285F4
private const val HALO_EDGE_DP = 1f

// 模擬中的位置點：白框藍點，直徑約 20 dp。
private const val LIVE_RING_DP = 10f
private const val LIVE_CORE_DP = 7.5f

// 路徑點：紅色水滴大頭針，圓頭內寫編號，針尖對準位置。
private const val PIN_HEAD_DP = 12f
private const val PIN_HEIGHT_DP = 35f
private const val PIN_STROKE_DP = 2f
private const val PIN_TEXT_SP = 13f
private const val PIN_TEXT_SMALL_SP = 10f
private const val PIN_RED = 0xFFEA4335.toInt()
private const val PIN_DARK_RED = 0xFFB31412.toInt()
private const val SHADOW = 0x55000000
private const val TWO_DIGITS = 10
private const val DOWN_DEG = 90f
private const val FULL_DEG = 360f
private const val HALF = 0.5f

/** 中心點藍點圖示，錨點在正中央。 */
internal fun centerDotIcon(res: Resources): BitmapDrawable {
    val d = res.displayMetrics.density
    val size = (DOT_HALO_DP * 2 * d).toInt()
    val c = size * HALF
    val bitmap = createBitmap(size, size)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    paint.color = DOT_HALO
    canvas.drawCircle(c, c, DOT_HALO_DP * d - HALO_EDGE_DP * d, paint)
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = HALO_EDGE_DP * d
    paint.color = DOT_HALO_EDGE
    canvas.drawCircle(c, c, DOT_HALO_DP * d - HALO_EDGE_DP * d, paint)

    canvas.drawDot(c, DOT_RING_DP * d, DOT_CORE_DP * d, DOT_SHADOW_DP * d)
    return bitmap.toDrawable(res)
}

/** 模擬中的目前位置：同樣是白框藍點，但不畫光暈，和中心點區分。錨點在正中央。 */
internal fun liveDotIcon(res: Resources): BitmapDrawable {
    val d = res.displayMetrics.density
    val size = ((LIVE_RING_DP + DOT_SHADOW_DP) * 2 * d).toInt()
    val c = size * HALF
    val bitmap = createBitmap(size, size)
    Canvas(bitmap).drawDot(c, LIVE_RING_DP * d, LIVE_CORE_DP * d, DOT_SHADOW_DP * d)
    return bitmap.toDrawable(res)
}

/** 在 (c, c) 畫陰影、白框與藍色實心圓。 */
private fun Canvas.drawDot(c: Float, ring: Float, core: Float, shadow: Float) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = SHADOW
    drawCircle(c, c + shadow, ring, paint)
    paint.color = Color.WHITE
    drawCircle(c, c, ring, paint)
    paint.color = DOT_BLUE
    drawCircle(c, c, core, paint)
}

/** 第 [number] 個路徑點的大頭針圖示；錨點要設在底部中央（針尖）。 */
internal fun numberedPinIcon(res: Resources, number: Int): BitmapDrawable {
    val d = res.displayMetrics.density
    val r = PIN_HEAD_DP * d
    val stroke = PIN_STROKE_DP * d
    val width = (2 * r + 2 * stroke).toInt()
    val height = (PIN_HEIGHT_DP * d).toInt()
    val cx = width * HALF
    val cy = r + stroke
    val bitmap = createBitmap(width, height)
    val canvas = Canvas(bitmap)

    // 圓頭＋從針尖到圓的兩條切線，形成水滴形。切點在正下方（90°）左右各 β，cos β = r / 圓心到針尖距離。
    val tipY = height - stroke
    val beta = Math.toDegrees(acos(r / (tipY - cy)).toDouble()).toFloat()
    val path = Path().apply {
        moveTo(cx, tipY)
        arcTo(RectF(cx - r, cy - r, cx + r, cy + r), DOWN_DEG + beta, FULL_DEG - 2 * beta)
        close()
    }
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = PIN_RED
    canvas.drawPath(path, paint)
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = stroke
    paint.color = PIN_DARK_RED
    paint.strokeJoin = Paint.Join.ROUND
    canvas.drawPath(path, paint)

    val label = number.toString()
    val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
        val sp = if (number < TWO_DIGITS) PIN_TEXT_SP else PIN_TEXT_SMALL_SP
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, res.displayMetrics)
    }
    val baseline = cy - (text.descent() + text.ascent()) * HALF
    canvas.drawText(label, cx, baseline, text)
    return bitmap.toDrawable(res)
}
