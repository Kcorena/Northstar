package com.kcorena.gpsjoystick.data

import com.kcorena.gpsjoystick.domain.GeoPoint
import org.junit.Assert.*
import org.junit.Test

class ExchangeTest {
    private val p = SavedPoint("id", "北门 & <树>", GeoPoint(0.000001, -122.5))
    private val walk = SavedRoute("road", "河边 > 公园", listOf(p.point, GeoPoint(-32.2, 150.0)))

    @Test
    fun roundTripAllFormats() {
        for (format in ExportFormat.entries) {
            val bytes = Exchange.encode(format, listOf(p), listOf(walk))
            val result = LibraryBackupCodec.decode(bytes)
            assertEquals(format.label, result.source.label)
            assertEquals(p.name, result.points.single().name)
            assertEquals(p.point, result.points.single().point)
            assertEquals(walk.name, result.routes.single().name)
            assertEquals(walk.points, result.routes.single().points)
        }
    }

    @Test
    fun readsMixedGpxAndWaypointOnlyFiles() {
        val segment = """<trkseg><trkpt lat="1" lon="2"/><trkpt lat="3" lon="4"/></trkseg>"""
        val route = """<rte><rtept lat="5" lon="6"/><rtept lat="7" lon="8"/></rte>"""
        val xml = """<gpx>$route<trk>$segment</trk></gpx>"""
        val mixed = LibraryBackupCodec.decode(xml.toByteArray())
        assertEquals(LibraryBackupSource.GPX_MIXED, mixed.source)
        assertEquals(2, mixed.routes.size)
        for (format in ExportFormat.entries) {
            val bytes = Exchange.encode(format, listOf(p), emptyList())
            val places = LibraryBackupCodec.decode(bytes)
            assertEquals(p.point, places.points.single().point)
            assertTrue(places.routes.isEmpty())
            val routes = LibraryBackupCodec.decode(Exchange.encode(format, emptyList(), listOf(walk)))
            assertEquals(walk.points, routes.routes.single().points)
            assertTrue(routes.points.isEmpty())
        }
    }

    @Test
    fun disjointSegmentsRemainSeparate() {
        val segment = """<trkseg><trkpt lon="3" lat="4"/><trkpt lon="5" lat="6"/></trkseg>"""
        val xml = """<gpx><trk><name>Trail</name>$segment$segment</trk></gpx>"""
        val decoded = LibraryBackupCodec.decode(xml.toByteArray())
        assertEquals(listOf("Trail", "Trail · 2"), decoded.routes.map { it.name })
        assertEquals(GeoPoint(4.0, 3.0), decoded.routes.first().points.first())
    }

    @Test
    fun kmlUsesLongitudeFirstAndIgnoresHeights() {
        val xml = """<kml xmlns="http://www.opengis.net/kml/2.2"><Document><Placemark>
            <name>A</name><MultiGeometry><Point><coordinates>121,31,8</coordinates></Point>
            <LineString><coordinates>151,-30,0
             152,-31</coordinates></LineString></MultiGeometry></Placemark></Document></kml>"""
        val decoded = LibraryBackupCodec.decode(xml.toByteArray())
        assertEquals(GeoPoint(31.0, 121.0), decoded.points.single().point)
        assertEquals(GeoPoint(-31.0, 152.0), decoded.routes.single().points.last())
    }

    @Test
    fun rejectsUnsafeAndInvalidInputWithoutPartialImport() {
        for (xml in listOf("""<!DOCTYPE gpx><gpx/>""", """<gpx><wpt lat="0" lon="1"/><wpt lat="91" lon="0"/></gpx>""",
            """<kml><Placemark><Point><coordinates>1</coordinates></Point></Placemark></kml>""")) {
            assertTrue(runCatching { LibraryBackupCodec.decode(xml.toByteArray()) }.isFailure)
        }
    }
}
