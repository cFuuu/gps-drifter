package io.github.cfuuu.gpsdrifter.ui.state

import kotlin.math.hypot

/** 平面上的點（螢幕像素或經緯度皆可），讓幾何運算不依賴 Android 型別。 */
data class Vec2(val x: Double, val y: Double)

/** 路線上「在哪一段插入新航點」的純數學運算。 */
object SegmentPicker {
    /** 點 [p] 到線段 [a]-[b] 的最短距離。 */
    fun distanceToSegment(p: Vec2, a: Vec2, b: Vec2): Double {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val lengthSquared = dx * dx + dy * dy
        if (lengthSquared == 0.0) return hypot(p.x - a.x, p.y - a.y)
        val t = (((p.x - a.x) * dx + (p.y - a.y) * dy) / lengthSquared).coerceIn(0.0, 1.0)
        return hypot(p.x - (a.x + t * dx), p.y - (a.y + t * dy))
    }

    /**
     * 找出離 [p] 最近的線段，回傳其索引 i（線段為 points[i] 到 points[i + 1]；[closed] 時最後一段為末點到首點）。
     * 最近距離超過 [maxDistance] 或點數不足時回傳 null。
     */
    fun nearestSegment(points: List<Vec2>, closed: Boolean, p: Vec2, maxDistance: Double): Int? {
        val count = if (closed && points.size > 2) points.size else points.size - 1
        var best: Int? = null
        var bestDistance = maxDistance
        for (i in 0 until count) {
            val d = distanceToSegment(p, points[i], points[(i + 1) % points.size])
            if (d <= bestDistance) {
                bestDistance = d
                best = i
            }
        }
        return best
    }

    /**
     * 道路路徑由航點逐段串接而成：找出路徑線段 [segment] 屬於哪兩個航點之間，回傳前一個航點的索引 g
     * （新航點應插在 anchors 的 g + 1）。每個航點對應到路徑上由前往後最近的頂點。
     */
    fun anchorGapForPathSegment(path: List<Vec2>, anchors: List<Vec2>, segment: Int): Int {
        if (anchors.size < 2 || path.isEmpty()) return 0
        var from = 0
        var gap = 0
        anchors.forEachIndexed { k, anchor ->
            var bestIndex = from
            var bestDistance = Double.MAX_VALUE
            for (i in from until path.size) {
                val d = hypot(anchor.x - path[i].x, anchor.y - path[i].y)
                if (d < bestDistance) {
                    bestDistance = d
                    bestIndex = i
                }
            }
            from = bestIndex
            if (bestIndex <= segment) gap = k
        }
        return gap.coerceAtMost(anchors.size - 2)
    }
}
