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
 * 「多點循環」與「多點來回」的專用圖示。內建圖示庫裡的循環與來回箭頭長得太像，所以自己畫：
 * 循環是幾個點連成一圈，來回是一條兩端都有箭頭的直線。座標都是 24x24 畫布上的位置。
 */
@Suppress("MagicNumber")
internal object ModeIcons {
    /** 多點循環：三個路徑點連成一圈。 */
    val Loop: ImageVector by lazy {
        ImageVector.Builder("ModeLoop", 24.dp, 24.dp, 24f, 24f).apply {
            outline {
                moveTo(12f, 5f)
                lineTo(19f, 17f)
                lineTo(5f, 17f)
                close()
            }
            dot(12f, 5f)
            dot(19f, 17f)
            dot(5f, 17f)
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
