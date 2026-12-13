package io.github.cfuuu.gpsdrifter.service

import io.github.cfuuu.gpsdrifter.simulation.RoutePatrolDrift

/**
 * 依路線引擎的狀態發通知：途中抵達各點時發抵達通知，依設定圈數跑完時改發旅程完成通知。
 * 跑完的那一刻引擎同時記了一次抵達（回到終點），這次不發抵達通知，免得出現「繼續前往下一點」。
 */
internal class RouteNotifier(private val notifications: ServiceNotifications) {
    private var notifiedArrivals = 0
    private var finishedNotified = false

    /** 開始新的一次模擬時歸零。 */
    fun reset() {
        notifiedArrivals = 0
        finishedNotified = false
    }

    /** 每次推送位置後呼叫；[paused] 用來還原常駐通知（模擬中調高圈數而不再是完成狀態時）。 */
    fun update(route: RoutePatrolDrift, paused: Boolean) {
        val arrived = route.arrivals != notifiedArrivals
        notifiedArrivals = route.arrivals
        when {
            route.isFinished && !finishedNotified -> {
                finishedNotified = true
                notifications.showFinished(route.maxLaps)
            }
            !route.isFinished && finishedNotified -> {
                // 模擬中把圈數調高，又開始走了：收掉完成通知並還原常駐通知。
                finishedNotified = false
                notifications.cancelArrival()
                notifications.showRunning(paused)
            }
            arrived && !route.isFinished -> notifications.showArrival(route.lastArrivedIndex + 1, route.isWaiting)
        }
    }
}
