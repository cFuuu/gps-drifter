package io.github.cfuuu.gpsdrifter

import io.github.cfuuu.gpsdrifter.ui.map.Formatting
import org.junit.Assert.assertEquals
import org.junit.Test

class FormattingTest {
    @Test
    fun durationUnderAnHour() {
        assertEquals("00:00", Formatting.duration(0))
        assertEquals("00:59", Formatting.duration(59))
        assertEquals("05:12", Formatting.duration(312))
        assertEquals("59:59", Formatting.duration(3_599))
    }

    @Test
    fun durationWithHours() {
        assertEquals("1:00:00", Formatting.duration(3_600))
        assertEquals("2:05:09", Formatting.duration(7_509))
    }

    @Test
    fun negativeDurationIsZero() = assertEquals("00:00", Formatting.duration(-5))

    @Test
    fun unbrokenValueHasNoBreakPoints() {
        assertEquals("17.0\u00A0km\u2060/\u2060h", Formatting.unbroken("17.0 km/h"))
    }

    @Test
    fun distanceUnits() {
        assertEquals("0 m", Formatting.distance(0.0))
        assertEquals("850 m", Formatting.distance(850.4))
        assertEquals("1.0 km", Formatting.distance(1_000.0))
        assertEquals("12.3 km", Formatting.distance(12_340.0))
    }
}
