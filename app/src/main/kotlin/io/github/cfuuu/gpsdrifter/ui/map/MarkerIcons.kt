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

// 路徑點旁的距離標籤：白底圓角、深灰字。尺寸為 dp／sp。
private const val LABEL_TEXT_SP = 11f
private const val LABEL_PAD_H_DP = 5f
private const val LABEL_PAD_V_DP = 2f
private const val LABEL_GAP_DP = 2f
private const val LABEL_BORDER_DP = 1f
private const val LABEL_FILL = 0xF2FFFFFF.toInt()
private const val LABEL_BORDER = 0x33000000
private const val LABEL_TEXT = 0xFF202124.toInt()

// 蘑菇點：菌傘＋菌柄，菌傘上有白色斑點；可打是橘色、重生倒數中是灰色。座標皆為 dp，圖示邊長 MUSHROOM_SIZE_DP。
private const val MUSHROOM_SIZE_DP = 28f
private const val MUSHROOM_CAP_LEFT_DP = 2f
private const val MUSHROOM_CAP_TOP_DP = 2f
private const val MUSHROOM_CAP_RIGHT_DP = 26f
private const val MUSHROOM_CAP_BOTTOM_DP = 26f
private const val MUSHROOM_STEM_LEFT_DP = 9.5f
private const val MUSHROOM_STEM_TOP_DP = 11f
private const val MUSHROOM_STEM_RIGHT_DP = 18.5f
private const val MUSHROOM_STEM_BOTTOM_DP = 25f
private const val MUSHROOM_STEM_CORNER_DP = 3f
private const val MUSHROOM_STROKE_DP = 1.5f
private const val MUSHROOM_SPOT_A_X_DP = 9f
private const val MUSHROOM_SPOT_A_Y_DP = 8f
private const val MUSHROOM_SPOT_A_R_DP = 2.2f
private const val MUSHROOM_SPOT_B_X_DP = 16f
private const val MUSHROOM_SPOT_B_Y_DP = 5.5f
private const val MUSHROOM_SPOT_B_R_DP = 2.6f
private const val MUSHROOM_SPOT_C_X_DP = 21f
private const val MUSHROOM_SPOT_C_Y_DP = 10f
private const val MUSHROOM_SPOT_C_R_DP = 1.6f
private const val MUSHROOM_READY_CAP = 0xFFFB8C00.toInt()
private const val MUSHROOM_READY_EDGE = 0xFFB34700.toInt()
private const val MUSHROOM_WAIT_CAP = 0xFF9E9E9E.toInt()
private const val MUSHROOM_WAIT_EDGE = 0xFF555555.toInt()
private const val MUSHROOM_STEM = 0xFFFFF3E0.toInt()
private const val LEFT_DEG = 180f
private const val HALF_DEG = 180f

/** 蘑菇點圖示，錨點在正中央；[ready] 決定菌傘顏色。 */
internal fun mushroomIcon(res: Resources, ready: Boolean): BitmapDrawable {
    val d = res.displayMetrics.density
    val size = (MUSHROOM_SIZE_DP * d).toInt()
    val bitmap = createBitmap(size, size)
    val canvas = Canvas(bitmap)
    val edge = if (ready) MUSHROOM_READY_EDGE else MUSHROOM_WAIT_EDGE
    val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = MUSHROOM_STROKE_DP * d
        strokeJoin = Paint.Join.ROUND
        color = edge
    }

    // 先畫菌柄，菌傘蓋在上面。
    val stem = RectF(
        MUSHROOM_STEM_LEFT_DP * d,
        MUSHROOM_STEM_TOP_DP * d,
        MUSHROOM_STEM_RIGHT_DP * d,
        MUSHROOM_STEM_BOTTOM_DP * d
    )
    val corner = MUSHROOM_STEM_CORNER_DP * d
    fill.color = MUSHROOM_STEM
    canvas.drawRoundRect(stem, corner, corner, fill)
    canvas.drawRoundRect(stem, corner, corner, outline)

    // 菌傘：橢圓的上半部。
    val capOval = RectF(
        MUSHROOM_CAP_LEFT_DP * d,
        MUSHROOM_CAP_TOP_DP * d,
        MUSHROOM_CAP_RIGHT_DP * d,
        MUSHROOM_CAP_BOTTOM_DP * d
    )
    val cap = Path().apply {
        arcTo(capOval, LEFT_DEG, HALF_DEG)
        close()
    }
    fill.color = if (ready) MUSHROOM_READY_CAP else MUSHROOM_WAIT_CAP
    canvas.drawPath(cap, fill)
    canvas.drawPath(cap, outline)

    fill.color = Color.WHITE
    canvas.drawCircle(MUSHROOM_SPOT_A_X_DP * d, MUSHROOM_SPOT_A_Y_DP * d, MUSHROOM_SPOT_A_R_DP * d, fill)
    canvas.drawCircle(MUSHROOM_SPOT_B_X_DP * d, MUSHROOM_SPOT_B_Y_DP * d, MUSHROOM_SPOT_B_R_DP * d, fill)
    canvas.drawCircle(MUSHROOM_SPOT_C_X_DP * d, MUSHROOM_SPOT_C_Y_DP * d, MUSHROOM_SPOT_C_R_DP * d, fill)
    return bitmap.toDrawable(res)
}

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

/** 大頭針圖示，以及針尖在圖片中的水平位置（0～1），作為標記的水平錨點。 */
internal class PinIcon(val drawable: BitmapDrawable, val anchorU: Float)

/**
 * 第 [number] 個路徑點的大頭針圖示；錨點要設在底部、[PinIcon.anchorU]（針尖）。
 * 有 [distance] 時在圓頭右側加一個白底小標籤，寫與上一點的距離。
 */
internal fun numberedPinIcon(res: Resources, number: Int, distance: String? = null): PinIcon {
    val d = res.displayMetrics.density
    val r = PIN_HEAD_DP * d
    val stroke = PIN_STROKE_DP * d
    val pinWidth = 2 * r + 2 * stroke
    val labelText = distance?.let { labelPaint(res) }
    val labelWidth = if (distance != null && labelText != null) {
        labelText.measureText(distance) + 2 * LABEL_PAD_H_DP * d
    } else {
        0f
    }
    val labelSpace = if (labelWidth > 0f) LABEL_GAP_DP * d + labelWidth else 0f
    val width = (pinWidth + labelSpace).toInt()
    val height = (PIN_HEIGHT_DP * d).toInt()
    val cx = pinWidth * HALF
    val cy = r + stroke
    val bitmap = createBitmap(width, height)
    val canvas = Canvas(bitmap)
    canvas.drawPin(cx, cy, height - stroke, number, res)
    if (distance != null && labelText != null) {
        val half = (labelText.descent() - labelText.ascent()) * HALF + LABEL_PAD_V_DP * d
        val left = pinWidth + LABEL_GAP_DP * d
        canvas.drawLabel(distance, labelText, RectF(left, cy - half, left + labelWidth, cy + half), res)
    }
    return PinIcon(bitmap.toDrawable(res), cx / width)
}

/** 畫水滴形大頭針與圓頭內的編號；(cx, cy) 是圓頭中心，[tipY] 是針尖。 */
private fun Canvas.drawPin(cx: Float, cy: Float, tipY: Float, number: Int, res: Resources) {
    val r = PIN_HEAD_DP * res.displayMetrics.density
    val stroke = PIN_STROKE_DP * res.displayMetrics.density
    // 圓頭＋從針尖到圓的兩條切線，形成水滴形。切點在正下方（90°）左右各 β，cos β = r / 圓心到針尖距離。
    val beta = Math.toDegrees(acos(r / (tipY - cy)).toDouble()).toFloat()
    val path = Path().apply {
        moveTo(cx, tipY)
        arcTo(RectF(cx - r, cy - r, cx + r, cy + r), DOWN_DEG + beta, FULL_DEG - 2 * beta)
        close()
    }
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = PIN_RED
    drawPath(path, paint)
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = stroke
    paint.color = PIN_DARK_RED
    paint.strokeJoin = Paint.Join.ROUND
    drawPath(path, paint)

    val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        typeface = Typeface.DEFAULT_BOLD
        textAlign = Paint.Align.CENTER
        val sp = if (number < TWO_DIGITS) PIN_TEXT_SP else PIN_TEXT_SMALL_SP
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, res.displayMetrics)
    }
    val baseline = cy - (text.descent() + text.ascent()) * HALF
    drawText(number.toString(), cx, baseline, text)
}

private fun labelPaint(res: Resources) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = LABEL_TEXT
    typeface = Typeface.DEFAULT_BOLD
    textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, LABEL_TEXT_SP, res.displayMetrics)
}

/** 在 [rect] 畫白底圓角標籤，文字靠左留白、垂直置中。 */
private fun Canvas.drawLabel(text: String, textPaint: Paint, rect: RectF, res: Resources) {
    val d = res.displayMetrics.density
    val corner = rect.height() * HALF
    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = LABEL_FILL }
    drawRoundRect(rect, corner, corner, fill)
    val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = LABEL_BORDER_DP * d
        color = LABEL_BORDER
    }
    drawRoundRect(rect, corner, corner, border)
    val baseline = rect.centerY() - (textPaint.descent() + textPaint.ascent()) * HALF
    drawText(text, rect.left + LABEL_PAD_H_DP * d, baseline, textPaint)
}
