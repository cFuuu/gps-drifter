package io.github.cfuuu.gpsdrifter

import io.github.cfuuu.gpsdrifter.ui.settings.NumberInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NumberInputTest {
    @Test
    fun parseInt_acceptsValuesInRangeAndTrimsSpaces() {
        assertEquals(1, NumberInput.parseInt("1", 1..1440))
        assertEquals(1440, NumberInput.parseInt(" 1440 ", 1..1440))
    }

    @Test
    fun parseInt_rejectsBlankTextAndOutOfRange() {
        assertNull(NumberInput.parseInt("", 1..1440))
        assertNull(NumberInput.parseInt("abc", 1..1440))
        assertNull(NumberInput.parseInt("0", 1..1440))
        assertNull(NumberInput.parseInt("1441", 1..1440))
        assertNull(NumberInput.parseInt("1.5", 1..1440))
    }

    @Test
    fun parseDouble_acceptsBoundsAndRejectsOutside() {
        assertEquals(0.3, NumberInput.parseDouble("0.3", 0.3..1.5)!!, 1e-9)
        assertEquals(1.5, NumberInput.parseDouble("1.50", 0.3..1.5)!!, 1e-9)
        assertNull(NumberInput.parseDouble("0.29", 0.3..1.5))
        assertNull(NumberInput.parseDouble("2", 0.3..1.5))
        assertNull(NumberInput.parseDouble("", 0.3..1.5))
    }
}
