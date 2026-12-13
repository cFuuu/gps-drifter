package io.github.cfuuu.gpsdrifter.ui.map

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * 各模式的專用圖示。內建圖示庫裡的循環與來回箭頭長得太像，所以自己畫，風格一致（細線加圓點）：
 * 固定周邊是中心點加範圍圈，循環是幾個點連成一圈，來回是一條兩端都有箭頭的直線。
 * 座標都是 24x24 畫布上的位置。
 */
@Suppress("MagicNumber")
internal object ModeIcons {
    /** 固定周邊：中心點與外圍的漂移範圍。 */
    val Around: ImageVector by lazy {
        ImageVector.Builder("ModeAround", 24.dp, 24.dp, 24f, 24f).apply {
            outline {
                moveTo(4f, 12f)
                arcToRelative(8f, 8f, 0f, true, true, 16f, 0f)
                arcToRelative(8f, 8f, 0f, true, true, -16f, 0f)
                close()
            }
            dot(12f, 12f)
        }.build()
    }

    /** 多點循環：四個路徑點連成四方形。 */
    val Loop: ImageVector by lazy {
        ImageVector.Builder("ModeLoop", 24.dp, 24.dp, 24f, 24f).apply {
            outline {
                moveTo(6f, 6f)
                lineTo(18f, 6f)
                lineTo(18f, 18f)
                lineTo(6f, 18f)
                close()
            }
            dot(6f, 6f)
            dot(18f, 6f)
            dot(18f, 18f)
            dot(6f, 18f)
        }.build()
    }

    /** 多點來回：一條線，兩端都有箭頭。 */
    val PingPong: ImageVector by lazy {
        ImageVector.Builder("ModePingPong", 24.dp, 24.dp, 24f, 24f).apply {
            outline {
                moveTo(4f, 12f)
                lineTo(20f, 12f)
            }
            outline {
                moveTo(8f, 8f)
                lineTo(4f, 12f)
                lineTo(8f, 16f)
            }
            outline {
                moveTo(16f, 8f)
                lineTo(20f, 12f)
                lineTo(16f, 16f)
            }
        }.build()
    }
}

private const val STROKE_WIDTH = 2f
private const val DOT_RADIUS = 2.2f
private const val DOT_DIAMETER = DOT_RADIUS * 2

private fun ImageVector.Builder.outline(draw: PathBuilder.() -> Unit) {
    path(
        stroke = SolidColor(Color.Black),
        strokeLineWidth = STROKE_WIDTH,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
        pathBuilder = draw
    )
}

private fun ImageVector.Builder.dot(cx: Float, cy: Float) {
    path(fill = SolidColor(Color.Black)) {
        moveTo(cx - DOT_RADIUS, cy)
        arcToRelative(DOT_RADIUS, DOT_RADIUS, 0f, true, true, DOT_DIAMETER, 0f)
        arcToRelative(DOT_RADIUS, DOT_RADIUS, 0f, true, true, -DOT_DIAMETER, 0f)
        close()
    }
}
