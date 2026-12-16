package io.github.cfuuu.gpsdrifter.simulation

/** 蘑菇點目前的階段：戰鬥中、等待重生、可打。 */
enum class MushroomPhase { BATTLE, RESPAWNING, READY }

/** 蘑菇倒數上的事件；[RESPAWN_SOON] 是重生前提醒，只在設定了提前量時出現。 */
enum class MushroomEvent { BATTLE_END, RESPAWN_SOON, RESPAWN }

/** 在 [atMs] 發生的 [event]。 */
data class TimedEvent(val event: MushroomEvent, val atMs: Long)

/**
 * 蘑菇點的倒數：[battleEndMs] 是戰鬥結束時刻（可以在未來；標記已打時就是當下），
 * 結束後再等 [respawnMs] 重生。
 */
object MushroomTimeline {
    private const val MS_PER_SECOND = 1_000L

    fun phase(battleEndMs: Long?, respawnMs: Long, nowMs: Long): MushroomPhase = when {
        battleEndMs == null -> MushroomPhase.READY
        nowMs < battleEndMs -> MushroomPhase.BATTLE
        nowMs < battleEndMs + respawnMs -> MushroomPhase.RESPAWNING
        else -> MushroomPhase.READY
    }

    /** 依時間先後的所有事件；[leadMs] 大於 0 時加上重生前提醒。 */
    fun events(battleEndMs: Long, respawnMs: Long, leadMs: Long = 0L): List<TimedEvent> {
        val respawnAt = battleEndMs + respawnMs
        val due =
            listOf(TimedEvent(MushroomEvent.BATTLE_END, battleEndMs), TimedEvent(MushroomEvent.RESPAWN, respawnAt))
        val soon = listOfNotNull(TimedEvent(MushroomEvent.RESPAWN_SOON, respawnAt - leadMs).takeIf { leadMs > 0 })
        return (soon + due).sortedBy { it.atMs }
    }

    /**
     * [nowMs] 之後的下一個事件；沒有標記或已重生為 null。
     * 已經過去的提醒不會出現，所以剩餘時間短於提前量時就不提醒。
     */
    fun next(battleEndMs: Long?, respawnMs: Long, nowMs: Long, leadMs: Long = 0L): TimedEvent? =
        battleEndMs?.let { end -> events(end, respawnMs, leadMs).firstOrNull { it.atMs > nowMs } }

    /**
     * 重生前提醒在 [nowMs] 響起時要顯示「還有幾秒」（無條件進位，至少 1）；
     * [event] 不是重生前提醒，或已經重生（鬧鐘延後）時為 null。
     */
    fun reminderSeconds(event: MushroomEvent, battleEndMs: Long, respawnMs: Long, nowMs: Long): Long? {
        val left = battleEndMs + respawnMs - nowMs
        return if (event != MushroomEvent.RESPAWN_SOON || left <= 0) {
            null
        } else {
            (left + MS_PER_SECOND - 1) / MS_PER_SECOND
        }
    }
}

/**
 * 解析使用者輸入或遊戲畫面上的剩餘時間，回傳毫秒；讀不懂或超過 [MAX_MS] 時為 null。
 * 支援 `1:23:45`、`23:45`、單一數字（分鐘），以及 `1小時2分`、`3分4秒`、`45秒` 這類中文寫法。
 */
object DurationText {
    const val MAX_MS = 24 * 60 * 60 * 1000L

    private const val MS_PER_SECOND = 1000L
    private const val SECONDS_PER_MINUTE = 60L
    private const val SECONDS_PER_HOUR = 3600L
    private val COLON = Regex("""(\d{1,2})(?::(\d{1,2}))?(?::(\d{1,2}))?""")
    private val UNITS = Regex(
        """(?:(\d{1,2})\s*(?:小時|時|h))?\s*(?:(\d{1,4})\s*(?:分鐘|分|m))?\s*(?:(\d{1,4})\s*(?:秒鐘|秒|s))?"""
    )

    fun parse(text: String): Long? {
        val trimmed = normalize(text)
        val seconds = if (trimmed.isEmpty()) null else colon(trimmed) ?: units(trimmed)
        return seconds?.times(MS_PER_SECOND)?.takeIf { it in 1..MAX_MS }
    }

    // 時:分:秒、分:秒，或只有一個數字（分鐘）。
    private fun colon(text: String): Long? {
        val match = COLON.matchEntire(text) ?: return null
        val parts = match.groupValues.drop(1).filter { it.isNotEmpty() }.map { it.toLong() }
        return when (parts.size) {
            1 -> parts[0] * SECONDS_PER_MINUTE
            2 -> if (parts[1] < SECONDS_PER_MINUTE) parts[0] * SECONDS_PER_MINUTE + parts[1] else null
            else -> if (parts[1] < SECONDS_PER_MINUTE && parts[2] < SECONDS_PER_MINUTE) {
                parts[0] * SECONDS_PER_HOUR + parts[1] * SECONDS_PER_MINUTE + parts[2]
            } else {
                null
            }
        }
    }

    // 帶單位的寫法，至少要有一個單位。
    private fun units(text: String): Long? {
        val (h, m, s) = UNITS.matchEntire(text)?.destructured ?: return null
        return if (h.isEmpty() && m.isEmpty() && s.isEmpty()) {
            null
        } else {
            (h.toLongOrNull() ?: 0) * SECONDS_PER_HOUR +
                (m.toLongOrNull() ?: 0) * SECONDS_PER_MINUTE +
                (s.toLongOrNull() ?: 0)
        }
    }

    // 全形數字與冒號轉半形，去掉前後空白與大小寫差異。
    private fun normalize(text: String): String = text.trim().lowercase().map { c ->
        when (c) {
            in '０'..'９' -> '0' + (c - '０')
            '：' -> ':'
            else -> c
        }
    }.joinToString("").replace(Regex("""\s*:\s*"""), ":")
}
