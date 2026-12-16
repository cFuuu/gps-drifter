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
    private val UI_WORDS = listOf(REMAINING, JOIN, "前往這裡", "體力", "探險", "工作力")

    // 地點名稱後面的箭頭，文字辨識可能讀成半形或全形。
    private val ARROWS = setOf('>', '＞', '〉', '›')

    fun parse(lines: List<String>): MushroomScreen? {
        val cleaned = lines.map { it.trim() }.filter { it.isNotEmpty() }
        // 文字辨識常在字與字之間多出空白（例如「剩 下」），找關鍵字時先拿掉。
        val compact = cleaned.map(::compact)
        val remaining = remaining(compact) ?: return null
        val remainingIndex = compact.indexOfFirst { REMAINING in it }
        val kind = cleaned.firstOrNull { MUSHROOM in compact(it) && REMAINING !in compact(it) }
        // 地點名稱在剩餘時間上方。遊戲在名稱後面畫一個「>」，有這個記號的那行最可靠；
        // 沒讀到記號時，才取最上面一行像名稱的文字。最後去掉結尾的符號。
        val above = cleaned.take(remainingIndex).filter { it != kind && looksLikeName(it) }
        val place = (above.firstOrNull { it.last() in ARROWS } ?: above.firstOrNull())
            ?.trimEnd { !it.isLetterOrDigit() }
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

    // 至少兩個文字（中日韓或英文字母），且不是介面上的固定文字。
    // 狀態列的時間、電量常被讀成夾雜字母的雜訊（例如「o0:262E。」），所以字母要多於數字。
    private fun looksLikeName(line: String): Boolean {
        val letters = line.count { it.isLetter() }
        return letters >= MIN_NAME_LETTERS &&
            letters > line.count { it.isDigit() } &&
            UI_WORDS.none { it in compact(line) }
    }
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
