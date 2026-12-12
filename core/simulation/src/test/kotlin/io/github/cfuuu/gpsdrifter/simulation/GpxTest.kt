package io.github.cfuuu.gpsdrifter.simulation

import java.io.ByteArrayInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GpxTest {
    private val a = GeoPoint(25.033, 121.5654)
    private val b = GeoPoint(25.04, 121.57)
    private val c = GeoPoint(-33.8688, 151.2093)

    private fun wrap(body: String) =
        "<?xml version=\"1.0\"?><gpx version=\"1.1\" xmlns=\"http://www.topografix.com/GPX/1/1\">$body</gpx>"

    @Test
    fun roundTripRoute() {
        val file = Gpx.read(Gpx.write("夜跑 & <路線>", listOf(a, b, c)))
        assertEquals(1, file.routes.size)
        assertEquals("夜跑 & <路線>", file.routes[0].name)
        assertEquals(listOf(a, b, c), file.routes[0].points)
    }

    @Test
    fun roundTripWaypoint() {
        val file = Gpx.read(Gpx.writeWaypoint("家", a))
        assertEquals(listOf(GpxWaypoint("家", a)), file.waypoints)
        assertTrue(file.routes.isEmpty())
    }

    @Test
    fun readsRteTrkAndWpt() {
        val xml = wrap(
            "<wpt lat=\"1\" lon=\"2\"><name>W</name></wpt>" +
                "<rte><name>R</name><rtept lat=\"1\" lon=\"1\"/><rtept lat=\"2\" lon=\"2\"/></rte>" +
                "<trk><name>T</name><trkseg><trkpt lat=\"3\" lon=\"3\"/><trkpt lat=\"4\" lon=\"4\"/></trkseg>" +
                "<trkseg><trkpt lat=\"5\" lon=\"5\"/></trkseg></trk>"
        )
        val file = Gpx.read(xml)
        assertEquals(listOf("R", "T"), file.routes.map { it.name })
        assertEquals(3, file.routes[1].points.size)
        assertEquals(GpxWaypoint("W", GeoPoint(1.0, 2.0)), file.waypoints.single())
    }

    @Test
    fun readsWithoutNamespace() {
        val xml = "<gpx><rte><rtept lat=\"1\" lon=\"1\"/><rtept lat=\"2\" lon=\"2\"/></rte></gpx>"
        assertEquals(1, Gpx.read(xml).routes.size)
    }

    @Test
    fun invalidCoordinatesSkipped() {
        val xml = wrap(
            "<wpt lat=\"91\" lon=\"0\"/><wpt lat=\"abc\" lon=\"0\"/><wpt lon=\"0\"/><wpt lat=\"NaN\" lon=\"0\"/>" +
                "<wpt lat=\"0\" lon=\"181\"/><wpt lat=\"10\" lon=\"10\"/>" +
                "<rte><rtept lat=\"1\" lon=\"1\"/><rtept lat=\"99\" lon=\"1\"/><rtept lat=\"2\" lon=\"2\"/></rte>" +
                "<rte><rtept lat=\"1\" lon=\"1\"/><rtept lat=\"99\" lon=\"1\"/></rte>"
        )
        val file = Gpx.read(xml)
        assertEquals(1, file.waypoints.size)
        assertEquals(1, file.routes.size)
        assertEquals(2, file.routes[0].points.size)
    }

    @Test
    fun doctypeAndXxeRejected() {
        val xxe = "<?xml version=\"1.0\"?><!DOCTYPE gpx [<!ENTITY x SYSTEM \"file:///etc/passwd\">]>" +
            "<gpx><wpt lat=\"1\" lon=\"1\"><name>&x;</name></wpt></gpx>"
        assertTrue(Gpx.read(xxe).isEmpty)
        val bomb = "<!DOCTYPE lolz [<!ENTITY a \"aaaa\"><!ENTITY b \"&a;&a;&a;\">]>" +
            "<gpx><wpt lat=\"1\" lon=\"1\"/></gpx>"
        assertTrue(Gpx.read(bomb).isEmpty)
    }

    @Test
    fun oversizeRejected() {
        val big = wrap("<wpt lat=\"1\" lon=\"1\"/>" + " ".repeat(Gpx.MAX_BYTES))
        assertTrue(Gpx.read(big).isEmpty)
        assertTrue(Gpx.read(ByteArrayInputStream(big.toByteArray())).isEmpty)
        val ok = wrap("<wpt lat=\"1\" lon=\"1\"/>")
        assertEquals(1, Gpx.read(ByteArrayInputStream(ok.toByteArray())).waypoints.size)
    }

    @Test
    fun malformedReturnsEmpty() {
        assertTrue(Gpx.read("<gpx><wpt lat=\"1\"").isEmpty)
        assertTrue(Gpx.read("").isEmpty)
        assertTrue(Gpx.read("not xml at all").isEmpty)
    }

    @Test
    fun downsampleKeepsEndpointsAndCap() {
        val pts = List(12_345) { GeoPoint((it % 90).toDouble(), (it % 180).toDouble()) }
        val out = Gpx.downsample(pts)
        assertEquals(Gpx.MAX_POINTS, out.size)
        assertEquals(pts.first(), out.first())
        assertEquals(pts.last(), out.last())
        val rtepts = pts.joinToString("") { "<rtept lat=\"${it.latitude}\" lon=\"${it.longitude}\"/>" }
        val read = Gpx.read(wrap("<rte>$rtepts</rte>")).routes.single().points
        assertEquals(Gpx.MAX_POINTS, read.size)
        assertEquals(pts.last(), read.last())
    }

    @Test
    fun shortRoutesUntouched() {
        assertEquals(listOf(a, b), Gpx.downsample(listOf(a, b)))
    }

    @Test
    fun namesCappedAndEscaped() {
        val xml = Gpx.write("x".repeat(100) + "<", listOf(a, b))
        assertTrue(xml.contains("<name>" + "x".repeat(60) + "</name>"))
        assertEquals(60, Gpx.read(xml).routes.single().name.length)
        val tricky = Gpx.write("a\"b'c&d\u0001", listOf(a, b))
        assertTrue(tricky.contains("a&quot;b&apos;c&amp;d<"))
        assertEquals("a\"b'c&d", Gpx.read(tricky).routes.single().name)
    }
}
