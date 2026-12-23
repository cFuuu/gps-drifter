package io.github.cfuuu.gpsdrifter.service

/** 懸浮搖桿目前的偏移量（-1..1），由搖桿視窗寫入、服務每秒讀取。 */
internal object JoystickState {
    @Volatile
    var east = 0.0
        private set

    @Volatile
    var north = 0.0
        private set

    fun set(east: Double, north: Double) {
        this.east = east
        this.north = north
    }

    fun reset() = set(0.0, 0.0)
}

/**
 * App 在前景時控制面板與底部列蓋住的高度（px，從螢幕底部量起），搖桿要避開；
 * App 不在前景時為 0，搖桿回到畫面左下角。都在主執行緒讀寫。
 */
internal object JoystickPlacement {
    var coveredPx = 0
        set(value) {
            if (value == field) return
            field = value
            onChange?.invoke()
        }

    /** 喜好點或設定面板蓋在地圖上時為 true：搖桿會擋住內容，先藏起來。 */
    var hidden = false
        set(value) {
            if (value == field) return
            field = value
            onChange?.invoke()
        }

    /** 高度或顯示狀態改變時呼叫；由搖桿視窗在顯示期間登記。 */
    var onChange: (() -> Unit)? = null
}

/** 搖桿離螢幕底部多遠：在 [coveredPx] 上方留 [margin]，但不超出螢幕上緣。 */
internal fun joystickBottom(coveredPx: Int, margin: Int, size: Int, screenHeight: Int): Int =
    (coveredPx + margin).coerceAtMost(screenHeight - size - margin).coerceAtLeast(margin)
