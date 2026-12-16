package io.github.cfuuu.gpsdrifter.simulation

/**
 * 從遊戲蘑菇詳細頁讀到的內容。
 * [remainingMs] 是畫面上「剩下 X分Y秒」的戰鬥剩餘時間；[place] 是地點名稱；
 * [kind] 是蘑菇種類（例如「一般 ○○蘑菇」）；[hasJoin] 表示畫面上有「參加」按鈕。
 */
data class MushroomScreen(val remainingMs: Long, val place: String?, val kind: String?, val hasJoin: Boolean)

/**
 * 解析文字辨識的結果。[lines] 要依畫面由上到下排列。
 * 只認得蘑菇詳細頁：一定要讀到「剩下」後面的時間，否則回傳 null。
 */
object MushroomScreenParser {
    private const val REMAINING = "剩下"
    private const val JOIN = "參加"
    private const val MUSHROOM = "蘑菇"
    private const val MIN_NAME_LETTERS = 2

    // 不是地點名稱的畫面文字（按鈕、標籤）。
    private val UI_WORDS = listOf(REMAINING, JOIN, "前往這裡", "體力", "探險")

    fun parse(lines: List<String>): MushroomScreen? {
        val cleaned = lines.map { it.trim() }.filter { it.isNotEmpty() }
        // 文字辨識常在字與字之間多出空白（例如「剩 下」），找關鍵字時先拿掉。
        val compact = cleaned.map(::compact)
        val remaining = remaining(compact) ?: return null
        val remainingIndex = compact.indexOfFirst { REMAINING in it }
        val kind = cleaned.firstOrNull { MUSHROOM in compact(it) && REMAINING !in compact(it) }
        // 地點名稱在剩餘時間上方：取最上面一行像名稱的文字。
        val place = cleaned.take(remainingIndex).firstOrNull { it != kind && looksLikeName(it) }
        return MushroomScreen(remaining, place, kind, compact.any { it == JOIN })
    }

    // 「剩下 3分4秒」可能被拆成兩行（「剩下」、「3分4秒」）。
    private fun remaining(lines: List<String>): Long? {
        val index = lines.indexOfFirst { REMAINING in it }
        if (index < 0) return null
        val rest = lines[index].substringAfter(REMAINING)
        return DurationText.parse(rest) ?: lines.getOrNull(index + 1)?.let(DurationText::parse)
    }

    private fun compact(line: String) = line.filterNot { it.isWhitespace() }

    // 至少兩個文字（中日韓或英文字母），且不是介面上的固定文字或狀態列的時間、電量。
    private fun looksLikeName(line: String): Boolean =
        line.count { it.isLetter() } >= MIN_NAME_LETTERS && UI_WORDS.none { it in compact(line) }
}

/** 地點名稱比對：忽略空白、全半形與大小寫差異。 */
object PlaceNames {
    fun normalize(name: String): String = buildString {
        name.forEach { c ->
            val half = if (c in '！'..'～') c - FULL_WIDTH_OFFSET else c
            if (!half.isWhitespace()) append(half.lowercaseChar())
        }
    }

    /**
     * 在 [candidates]（id 對名稱）中找名稱相同的；沒有完全相同時，接受唯一一個互相包含
     * 且長度相近的（文字辨識多讀或少讀一兩個字）。
     */
    fun match(name: String, candidates: Map<Long, String>): Long? {
        val key = normalize(name)
        val normalized = candidates.mapValues { normalize(it.value) }.filterValues { it.isNotEmpty() }
        return when {
            key.isEmpty() -> null
            normalized.containsValue(key) -> normalized.entries.first { it.value == key }.key
            else -> normalized.filterValues { close(key, it) }.keys.singleOrNull()
        }
    }

    // 一個包含另一個，且短的至少是長的 [MIN_OVERLAP]，避免「公園」對到「另一個公園」。
    private fun close(a: String, b: String): Boolean {
        val (short, long) = if (a.length <= b.length) a to b else b to a
        return short in long && short.length >= long.length * MIN_OVERLAP
    }

    private const val FULL_WIDTH_OFFSET = 0xFEE0
    private const val MIN_OVERLAP = 0.7
}

/**
 * 自動辨識時避免同一個蘑菇被連續記錄：[windowMs] 內同一個地點名稱
 * （沒有名稱時看推算出的戰鬥結束時刻是否接近）只放行一次。
 */
class RecordGate(private val windowMs: Long = DEFAULT_WINDOW_MS) {
    private var lastKey: String? = null
    private var lastEndMs = 0L
    private var lastAtMs = Long.MIN_VALUE

    /** [battleEndMs] 是這次推算的戰鬥結束時刻；回傳 true 表示可以記錄。 */
    fun allow(place: String?, battleEndMs: Long, nowMs: Long): Boolean {
        val key = place?.let(PlaceNames::normalize).orEmpty()
        val recent = nowMs - lastAtMs < windowMs
        val same = if (key.isNotEmpty()) key == lastKey else kotlin.math.abs(battleEndMs - lastEndMs) < SAME_END_MS
        if (recent && same) return false
        lastKey = key
        lastEndMs = battleEndMs
        lastAtMs = nowMs
        return true
    }

    companion object {
        const val DEFAULT_WINDOW_MS = 60_000L
        private const val SAME_END_MS = 5_000L
    }
}
