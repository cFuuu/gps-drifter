package io.github.cfuuu.gpsdrifter.simulation

/** 一段時間（epoch 毫秒），[startMs] 含、[endMs] 不含。 */
data class TimeSpan(val startMs: Long, val endMs: Long) {
    init {
        require(endMs > startMs) { "endMs must be after startMs" }
    }

    fun overlaps(other: TimeSpan) = other.startMs < endMs && other.endMs > startMs
}

/** 手動補登步數：依步頻換算時長，從現在往前找一段不和已寫入紀錄重疊的時段。 */
object ManualSteps {
    /** 單次最多補登的步數。 */
    const val MAX_STEPS = 20_000L

    /** 預設步頻（步／分鐘），一般步行的速度。 */
    const val DEFAULT_CADENCE = 100.0

    private const val MS_PER_MINUTE = 60_000.0

    /** [steps] 步以 [cadence] 步頻走完需要的時間（毫秒）。 */
    fun durationMs(steps: Long, cadence: Double = DEFAULT_CADENCE): Long {
        require(steps in 1..MAX_STEPS) { "steps must be in 1..$MAX_STEPS" }
        require(cadence > 0.0) { "cadence must be positive" }
        return (steps / cadence * MS_PER_MINUTE).toLong().coerceAtLeast(1L)
    }

    /**
     * 找出最晚的一段時段：結束不晚於 [nowMs]、開始不早於 [notBeforeMs]，且不和 [busy] 任何一段重疊。
     * 放不下（往前推到 [notBeforeMs] 之前）時回傳 null。
     */
    fun place(
        steps: Long,
        nowMs: Long,
        busy: List<TimeSpan>,
        notBeforeMs: Long,
        cadence: Double = DEFAULT_CADENCE
    ): TimeSpan? {
        val duration = durationMs(steps, cadence)
        var end = nowMs
        while (end - duration >= notBeforeMs) {
            val candidate = TimeSpan(end - duration, end)
            // 和候選時段重疊的紀錄中開始最晚的那一段：結束時間至少要退到它的開始，才可能不重疊。
            val blocker = busy.filter { it.overlaps(candidate) }.maxByOrNull { it.startMs } ?: return candidate
            end = blocker.startMs
        }
        return null
    }
}
