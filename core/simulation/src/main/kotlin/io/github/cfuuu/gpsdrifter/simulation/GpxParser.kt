package io.github.cfuuu.gpsdrifter.simulation

import java.io.IOException
import java.io.StringReader
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.parsers.ParserConfigurationException
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource
import org.xml.sax.SAXException

/** GPX 的安全 DOM 解析；輸入已由 [Gpx.read] 檢查過大小與 DOCTYPE。 */
internal object GpxParser {
    private const val MIN_ROUTE_POINTS = 2

    fun parse(text: String): GpxFile = try {
        val root = newFactory().newDocumentBuilder().parse(InputSource(StringReader(text))).documentElement
        GpxFile(
            routes = elements(root, "rte").mapNotNull { route(it, "rtept") } +
                elements(root, "trk").mapNotNull { track(it) },
            waypoints = elements(root, "wpt").mapNotNull { waypoint(it) }
        )
    } catch (_: SAXException) {
        GpxFile()
    } catch (_: IOException) {
        GpxFile()
    } catch (_: ParserConfigurationException) {
        GpxFile()
    }

    private fun newFactory(): DocumentBuilderFactory {
        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = true
        factory.isXIncludeAware = false
        factory.isExpandEntityReferences = false
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
        // 以下功能旗標並非每個 XML 實作都支援（例如 Android），不支援時略過；DOCTYPE 另在 read() 預先擋下
        for (feature in HARDENING_FEATURES) {
            try {
                factory.setFeature(feature.first, feature.second)
            } catch (_: ParserConfigurationException) {
                continue
            }
        }
        return factory
    }

    private val HARDENING_FEATURES = listOf(
        "http://apache.org/xml/features/disallow-doctype-decl" to true,
        "http://xml.org/sax/features/external-general-entities" to false,
        "http://xml.org/sax/features/external-parameter-entities" to false,
        "http://apache.org/xml/features/nonvalidating/load-external-dtd" to false
    )

    private fun elements(parent: Element, tag: String): List<Element> {
        val nodes = parent.getElementsByTagNameNS("*", tag)
        return List(nodes.length) { nodes.item(it) as Element }
    }

    private fun children(parent: Element, tag: String): List<Element> {
        val result = mutableListOf<Element>()
        var node: Node? = parent.firstChild
        while (node != null) {
            if (node is Element && node.localName == tag) result.add(node)
            node = node.nextSibling
        }
        return result
    }

    private fun nameOf(element: Element, fallback: String = ""): String {
        val raw = children(element, "name").firstOrNull()?.textContent.orEmpty()
        return Gpx.clean(raw).ifEmpty { fallback }
    }

    private fun pointOf(element: Element): GeoPoint? =
        GeoPoint.parseOrNull(element.getAttribute("lat"), element.getAttribute("lon"))

    private fun toRoute(name: String, points: List<GeoPoint>): GpxRoute? =
        if (points.size < MIN_ROUTE_POINTS) null else GpxRoute(name, Gpx.downsample(points))

    private fun route(element: Element, pointTag: String): GpxRoute? =
        toRoute(nameOf(element), children(element, pointTag).mapNotNull(::pointOf))

    private fun track(element: Element): GpxRoute? {
        val points = children(element, "trkseg").flatMap { seg -> children(seg, "trkpt").mapNotNull(::pointOf) }
        return toRoute(nameOf(element), points)
    }

    private fun waypoint(element: Element): GpxWaypoint? = pointOf(element)?.let { GpxWaypoint(nameOf(element), it) }
}
