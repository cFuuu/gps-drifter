package io.github.cfuuu.gpsdrifter.simulation

/** 路線各段的長度：每個路徑點與上一點的距離。 */
object RouteLegs {
    /** 比最近的頂點遠多少以內都算「夠近」（雙向分隔道路兩側車道的寬度量級），與停留點的對應方式一致。 */
    private const val MATCH_SLACK_METERS = 15.0

    /**
     * 回傳與 [anchors] 等長的清單：第 1 點為 null，之後是與上一點的距離（公尺）。
     * 有 [path]（沿道路規劃的路線）時沿路線量；否則量直線距離。
     */
    fun distancesFromPrevious(anchors: List<GeoPoint>, path: List<GeoPoint>?): List<Double?> {
        if (anchors.isEmpty()) return emptyList()
        val legs = if (path == null || path.size < 2) {
            anchors.zipWithNext { a, b -> GeoMath.distanceMeters(a, b) }
        } else {
            offsetsAlong(anchors, path).zipWithNext { a, b -> (b - a).coerceAtLeast(0.0) }
        }
        return listOf<Double?>(null) + legs
    }

    /**
     * 回傳與 [anchors] 等長的清單：各點到下一點的距離（公尺）。最後一點在 [loop] 時是接回第 1 點的距離，
     * 否則為 null；只有一點時也是 null。[path] 的意義同 [distancesFromPrevious]，循環時應含回到起點的那一段。
     */
    fun distancesToNext(anchors: List<GeoPoint>, path: List<GeoPoint>?, loop: Boolean): List<Double?> {
        if (anchors.isEmpty()) return emptyList()
        val between = distancesFromPrevious(anchors, path).drop(1)
        val closing = when {
            !loop || anchors.size < 2 -> null
            path == null || path.size < 2 -> GeoMath.distanceMeters(anchors.last(), anchors.first())
            else -> {
                val total = path.zipWithNext { a, b -> GeoMath.distanceMeters(a, b) }.sum()
                (total - between.sumOf { it ?: 0.0 }).coerceAtLeast(0.0)
            }
        }
        return between + closing
    }

    /**
     * 依序把每個路徑點對到路線上的頂點，回傳各自從起點量起的距離。
     * 每一點只往前找，並取「第一個夠近」的頂點而非最近的，避免折返路段把後面的點對到回程上。
     */
    private fun offsetsAlong(anchors: List<GeoPoint>, path: List<GeoPoint>): List<Double> {
        val cumulative = DoubleArray(path.size)
        for (i in 1 until path.size) cumulative[i] = cumulative[i - 1] + GeoMath.distanceMeters(path[i - 1], path[i])
        var from = 0
        return anchors.map { anchor ->
            val distances = (from until path.size).map { GeoMath.distanceMeters(path[it], anchor) }
            val closest = distances.minOrNull() ?: return@map cumulative[from]
            from += distances.indexOfFirst { it <= closest + MATCH_SLACK_METERS }
            cumulative[from]
        }
    }
}
