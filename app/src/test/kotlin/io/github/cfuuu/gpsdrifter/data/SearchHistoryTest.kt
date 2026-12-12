package io.github.cfuuu.gpsdrifter.data

import io.github.cfuuu.gpsdrifter.data.search.SearchHistoryLogic
import org.junit.Assert.assertEquals
import org.junit.Test

class SearchHistoryTest {
    @Test
    fun newestFirstAndDeduped() {
        val h = SearchHistoryLogic.add(SearchHistoryLogic.add(listOf("a", "b"), "b"), "c")
        assertEquals(listOf("c", "b", "a"), h)
    }

    @Test
    fun blankIsIgnoredAndTextTrimmed() {
        assertEquals(listOf("a"), SearchHistoryLogic.add(listOf("a"), "   "))
        assertEquals(listOf("x", "a"), SearchHistoryLogic.add(listOf("a"), "  x "))
    }

    @Test
    fun capsAtMaxEntries() {
        var h = emptyList<String>()
        for (i in 1..(SearchHistoryLogic.MAX_ENTRIES + 5)) h = SearchHistoryLogic.add(h, "q$i")
        assertEquals(SearchHistoryLogic.MAX_ENTRIES, h.size)
        assertEquals("q15", h.first())
        assertEquals("q6", h.last())
    }

    @Test
    fun removeDropsOnlyThatEntry() {
        assertEquals(listOf("a", "c"), SearchHistoryLogic.remove(listOf("a", "b", "c"), "b"))
    }

    @Test
    fun encodeDecodeRoundTrip() {
        val h = listOf("台北 101", "25.033, 121.565")
        assertEquals(h, SearchHistoryLogic.decode(SearchHistoryLogic.encode(h)))
        assertEquals(emptyList<String>(), SearchHistoryLogic.decode(null))
        assertEquals(emptyList<String>(), SearchHistoryLogic.decode(""))
    }
}
