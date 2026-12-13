package io.github.cfuuu.gpsdrifter.data.track

import android.content.Context
import io.github.cfuuu.gpsdrifter.simulation.CoverageResult
import io.github.cfuuu.gpsdrifter.simulation.FlowerCoverage
import io.github.cfuuu.gpsdrifter.simulation.GeoMath
import io.github.cfuuu.gpsdrifter.simulation.GeoPoint
import io.github.cfuuu.gpsdrifter.simulation.PlantingArea
import io.github.cfuuu.gpsdrifter.simulation.TrackPoint
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 模擬軌跡紀錄，供種花覆蓋分析使用。只存在 App 私有儲存空間（App 已關閉備份）。
 * 每筆固定 24 bytes（緯度、經度、時間），以附加方式寫入；讀取時清掉超過 7 天的點。
 * 服務寫入與畫面讀取可能同時發生，檔案操作共用同一把鎖。
 */
class TrackLog(context: Context) {
    private val file = File(context.filesDir, FILE_NAME)
    private val pending = mutableListOf<TrackPoint>()
    private var last: GeoPoint? = null

    /** 記下一個移動中的位置；與上一筆太近就略過，控制檔案大小。 */
    fun record(point: GeoPoint, atMs: Long) {
        val previous = last
        if (previous != null && GeoMath.distanceMeters(previous, point) < MIN_SPACING_METERS) return
        last = point
        pending += TrackPoint(point, atMs)
    }

    /** 把尚未寫入的點交給 [scope] 在背景寫入；[record] 與這裡要在同一個執行緒呼叫。 */
    fun flushIn(scope: CoroutineScope) {
        val points = drainPending()
        if (points.isNotEmpty()) scope.launch(Dispatchers.IO) { append(points) }
    }

    /** 立刻寫入尚未寫入的點（停止模擬時用，畫面接著讀取才看得到最後一段）。 */
    fun flush() = append(drainPending())

    private fun drainPending(): List<TrackPoint> = pending.toList().also { pending.clear() }

    private fun append(points: List<TrackPoint>) {
        if (points.isEmpty()) return
        synchronized(LOCK) {
            try {
                DataOutputStream(BufferedOutputStream(FileOutputStream(file, true))).use { out ->
                    points.forEach { out.write(it) }
                }
            } catch (_: IOException) {
                // 寫不進去就放棄這批，只影響分析結果，不影響模擬。
            }
        }
    }

    /** 讀出 [nowMs] 時 7 天內的點；有過期的點就順便改寫檔案。 */
    fun load(nowMs: Long): List<TrackPoint> = synchronized(LOCK) {
        val all = read()
        val fresh = all.filter { nowMs - it.atMs in 0..FlowerCoverage.LIFETIME_MS }
        if (fresh.size != all.size) rewrite(fresh)
        fresh
    }

    /** 近 7 天軌跡的種花覆蓋（會讀檔，請在背景執行緒呼叫）。 */
    fun coverage(nowMs: Long, area: PlantingArea): CoverageResult = FlowerCoverage.cover(load(nowMs), area, nowMs)

    /** 清除所有軌跡。 */
    fun clear() {
        synchronized(LOCK) {
            pending.clear()
            last = null
            file.delete()
        }
    }

    // 只讀完整的筆數（最後一筆寫到一半就略過）；座標不合法的筆數丟掉。
    private fun read(): List<TrackPoint> {
        if (!file.exists()) return emptyList()
        val count = (file.length() / RECORD_BYTES).toInt()
        return try {
            DataInputStream(BufferedInputStream(FileInputStream(file))).use { input ->
                List(count) { input.readRecord() }.filterNotNull()
            }
        } catch (_: IOException) {
            emptyList()
        }
    }

    private fun rewrite(points: List<TrackPoint>) {
        val temp = File(file.parentFile, "$FILE_NAME.tmp")
        try {
            DataOutputStream(BufferedOutputStream(FileOutputStream(temp))).use { out ->
                points.forEach { out.write(it) }
            }
            if (!temp.renameTo(file)) temp.delete()
        } catch (_: IOException) {
            temp.delete()
        }
    }

    private companion object {
        const val FILE_NAME = "track.bin"

        /** 一筆：緯度、經度（double）與時間（long）。 */
        const val RECORD_BYTES = Double.SIZE_BYTES * 2 + Long.SIZE_BYTES

        /** 約一格的距離；更密的點對覆蓋分析沒有幫助。 */
        const val MIN_SPACING_METERS = 4.0
        val LOCK = Any()
    }
}

private fun DataOutputStream.write(point: TrackPoint) {
    writeDouble(point.point.latitude)
    writeDouble(point.point.longitude)
    writeLong(point.atMs)
}

private fun DataInputStream.readRecord(): TrackPoint? {
    val lat = readDouble()
    val lon = readDouble()
    val at = readLong()
    return try {
        TrackPoint(GeoPoint(lat, lon), at)
    } catch (_: IllegalArgumentException) {
        null
    }
}
