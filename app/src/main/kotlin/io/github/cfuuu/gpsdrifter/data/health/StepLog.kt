package io.github.cfuuu.gpsdrifter.data.health

import android.content.Context
import androidx.core.content.edit
import io.github.cfuuu.gpsdrifter.simulation.TimeSpan

/**
 * 本 App 寫入 Health Connect 的步數時段（模擬與手動補登），手動補登時用來避開重疊。
 * 自己記錄就不需要再申請 Health Connect 的讀取權限；只保留最近兩天。
 */
class StepLog(context: Context) {
    private val prefs = context.getSharedPreferences("step_log", Context.MODE_PRIVATE)

    @Synchronized
    fun record(span: TimeSpan, nowMs: Long = System.currentTimeMillis()) {
        val kept = recent(nowMs) + span
        prefs.edit { putString(KEY, kept.joinToString(SEPARATOR) { "${it.startMs},${it.endMs}" }) }
    }

    @Synchronized
    fun recent(nowMs: Long = System.currentTimeMillis()): List<TimeSpan> = prefs.getString(KEY, null).orEmpty()
        .split(SEPARATOR)
        .mapNotNull(::parse)
        .filter { it.endMs > nowMs - KEEP_MS }

    private fun parse(text: String): TimeSpan? {
        val parts = text.split(',').mapNotNull(String::toLongOrNull)
        return if (parts.size == 2 && parts[1] > parts[0]) TimeSpan(parts[0], parts[1]) else null
    }

    private companion object {
        const val KEY = "spans"
        const val SEPARATOR = ";"
        const val KEEP_MS = 2 * 24 * 60 * 60 * 1000L
    }
}
