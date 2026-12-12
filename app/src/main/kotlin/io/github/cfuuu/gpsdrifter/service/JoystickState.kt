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
