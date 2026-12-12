package io.github.cfuuu.gpsdrifter

import io.github.cfuuu.gpsdrifter.ui.state.SegmentPicker
import io.github.cfuuu.gpsdrifter.ui.state.Vec2
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SegmentPickerTest {
    private val square = listOf(Vec2(0.0, 0.0), Vec2(100.0, 0.0), Vec2(100.0, 100.0), Vec2(0.0, 100.0))

    @Test
    fun distanceToSegment_projectsInsideAndClampsAtEnds() {
        val a = Vec2(0.0, 0.0)
        val b = Vec2(10.0, 0.0)
        assertEquals(3.0, SegmentPicker.distanceToSegment(Vec2(5.0, 3.0), a, b), 1e-9)
        assertEquals(5.0, SegmentPicker.distanceToSegment(Vec2(13.0, 4.0), a, b), 1e-9)
        assertEquals(5.0, SegmentPicker.distanceToSegment(Vec2(-3.0, -4.0), a, b), 1e-9)
    }

    @Test
    fun distanceToSegment_degenerateSegmentIsPointDistance() {
        val a = Vec2(1.0, 1.0)
        assertEquals(5.0, SegmentPicker.distanceToSegment(Vec2(4.0, 5.0), a, a), 1e-9)
    }

    @Test
    fun nearestSegment_picksClosestOpenSegment() {
        assertEquals(1, SegmentPicker.nearestSegment(square, false, Vec2(105.0, 50.0), 20.0))
        assertEquals(0, SegmentPicker.nearestSegment(square, false, Vec2(50.0, -5.0), 20.0))
    }

    @Test
    fun nearestSegment_openRouteHasNoClosingSegment() {
        assertNull(SegmentPicker.nearestSegment(square, false, Vec2(-5.0, 50.0), 20.0))
    }

    @Test
    fun nearestSegment_closedRouteIncludesClosingSegment() {
        assertEquals(3, SegmentPicker.nearestSegment(square, true, Vec2(-5.0, 50.0), 20.0))
    }

    @Test
    fun nearestSegment_tooFarOrTooFewPointsIsNull() {
        assertNull(SegmentPicker.nearestSegment(square, true, Vec2(50.0, 50.0), 20.0))
        assertNull(SegmentPicker.nearestSegment(listOf(Vec2(0.0, 0.0)), false, Vec2(0.0, 0.0), 20.0))
        assertNull(SegmentPicker.nearestSegment(emptyList(), true, Vec2(0.0, 0.0), 20.0))
    }

    @Test
    fun anchorGapForPathSegment_mapsRoadSegmentToAnchorGap() {
        val anchors = listOf(Vec2(0.0, 0.0), Vec2(10.0, 0.0), Vec2(10.0, 10.0))
        val path = listOf(Vec2(0.0, 0.0), Vec2(5.0, 1.0), Vec2(10.0, 0.0), Vec2(10.0, 5.0), Vec2(10.0, 10.0))
        assertEquals(0, SegmentPicker.anchorGapForPathSegment(path, anchors, 0))
        assertEquals(0, SegmentPicker.anchorGapForPathSegment(path, anchors, 1))
        assertEquals(1, SegmentPicker.anchorGapForPathSegment(path, anchors, 2))
        assertEquals(1, SegmentPicker.anchorGapForPathSegment(path, anchors, 3))
    }

    @Test
    fun anchorGapForPathSegment_handlesOffRoadAnchorsAndDegenerateInput() {
        val anchors = listOf(Vec2(0.0, 1.0), Vec2(9.0, 1.0))
        val path = listOf(Vec2(0.0, 0.0), Vec2(5.0, 0.0), Vec2(10.0, 0.0))
        assertEquals(0, SegmentPicker.anchorGapForPathSegment(path, anchors, 1))
        assertEquals(0, SegmentPicker.anchorGapForPathSegment(emptyList(), anchors, 0))
        assertEquals(0, SegmentPicker.anchorGapForPathSegment(path, listOf(Vec2(0.0, 0.0)), 0))
    }
}
