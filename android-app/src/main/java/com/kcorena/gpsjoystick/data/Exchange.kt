package com.kcorena.gpsjoystick.data

import com.kcorena.gpsjoystick.localized
import com.kcorena.gpsjoystick.R
import com.kcorena.gpsjoystick.domain.GeoPoint
import java.io.StringReader
import java.math.BigDecimal
import javax.xml.parsers.SAXParserFactory
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.SAXException
import org.xml.sax.helpers.DefaultHandler

enum class ExportFormat(val label: Int, val extension: String, val mime: String, val detail: Int) {
    NATIVE(R.string.backup, "northstar_bak", "application/json", R.string.backup_detail),
    GPX(R.string.gpx_routes, "gpx", "application/gpx+xml", R.string.routes_detail),
    TRACK(R.string.gpx_tracks, "gpx", "application/gpx+xml", R.string.tracks_detail),
    KML(R.string.kml, "kml", "application/vnd.google-earth.kml+xml", R.string.kml_detail),
}

internal object Exchange {
    private fun decimal(value: Double) = BigDecimal.valueOf(value).toPlainString()
    private fun name(text: String) = "<name>" + text.filter { it >= ' ' || it in "\t\n\r" }
        .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;") + "</name>"

    fun encode(format: ExportFormat, points: List<SavedPoint>, routes: List<SavedRoute>): ByteArray {
        if (format == ExportFormat.NATIVE) return LibraryBackupCodec.encode(points, routes)
        return buildString {
            append("""<?xml version="1.0" encoding="UTF-8"?>""")
            if (format == ExportFormat.KML) {
                append("""<kml xmlns="http://www.opengis.net/kml/2.2"><Document>""")
                fun coordinate(p: GeoPoint) = "${decimal(p.longitude)},${decimal(p.latitude)}"
                for (place in points) {
                    append("<Placemark>${name(place.name)}<Point><coordinates>")
                    append(coordinate(place.point))
                    append("</coordinates></Point></Placemark>")
                }
                for (route in routes) {
                    append("<Placemark>${name(route.name)}<LineString><coordinates>")
                    route.points.joinTo(this, " ", transform = ::coordinate)
                    append("</coordinates></LineString></Placemark>")
                }
                append("</Document></kml>")
            } else {
                append("""<gpx xmlns="http://www.topografix.com/GPX/1/1" version="1.1" creator="Northstar">""")
                fun attrs(p: GeoPoint) = """lat="${decimal(p.latitude)}" lon="${decimal(p.longitude)}""""
                for (place in points) append("<wpt ${attrs(place.point)}>${name(place.name)}</wpt>")
                val track = format == ExportFormat.TRACK
                for (route in routes) {
                    append(if (track) "<trk>${name(route.name)}<trkseg>" else "<rte>${name(route.name)}")
                    val tag = if (track) "trkpt" else "rtept"
                    for (p in route.points) append("<$tag ${attrs(p)}/>")
                    append(if (track) "</trkseg></trk>" else "</rte>")
                }
                append("</gpx>")
            }
        }.toByteArray()
    }

    fun decode(xml: String): DecodedLibraryBackup {
        require(!xml.contains("<!DOCTYPE", true) && !xml.contains("<!ENTITY", true)) { localized("External declarations aren’t supported.", "不支持含外部声明的文件") }
        val handler = Reader()
        try {
            val factory = SAXParserFactory.newInstance().apply { isNamespaceAware = true }
            factory.newSAXParser().parse(InputSource(StringReader(xml)), handler)
        } catch (_: SAXException) {
            error(localized("Incomplete file. Check the GPX or KML data.", "文件不完整，请检查 GPX 或 KML 内容"))
        }
        return handler.result()
    }

    private class Reader : DefaultHandler() {
        private val path = mutableListOf<String>()
        private val places = mutableListOf<SavedPoint>()
        private val walks = mutableListOf<SavedRoute>()
        private val text = StringBuilder()
        private val whitespace = Regex("""\s+""")
        private var title = ""
        private var root = ""
        private var hasRoutes = false
        private var hasTracks = false
        private var segment = 0
        private var coords = mutableListOf<GeoPoint>()

        override fun resolveEntity(publicId: String?, systemId: String?): InputSource =
            throw SAXException("External entities are disabled")

        override fun startElement(uri: String, local: String, qName: String, attrs: Attributes) {
            require(path.size < 64) { localized("Too many nested elements", "文件嵌套层数过多") }
            if (path.isEmpty()) {
                require(local == "gpx" || local == "kml") { localized("Choose a GPX or KML file.", "请选择 GPX 或 KML 文件") }
                root = local
            }
            path.add(local)
            text.clear()
            if (root == "gpx") {
                if (path.size == 2 && local in listOf("wpt", "rte", "trk")) {
                    title = ""
                    coords = mutableListOf()
                    segment = 0
                    if (local == "rte") hasRoutes = true
                    if (local == "trk") hasTracks = true
                }
                if (local == "trkseg" && path.getOrNull(path.lastIndex - 1) == "trk") {
                    segment++
                    coords = mutableListOf()
                }
                if (local in listOf("wpt", "rtept", "trkpt")) {
                    coords.add(point(attrs.getValue("lat"), attrs.getValue("lon")))
                }
            } else if (local == "Placemark") title = ""
        }

        private fun point(lat: String?, lon: String?): GeoPoint {
            val x = lat?.toDoubleOrNull()
            val y = lon?.toDoubleOrNull()
            require(x != null && x in -90.0..90.0 && y != null && y in -180.0..180.0) { localized("Invalid coordinates in file", "文件包含无效坐标") }
            return GeoPoint(x, y)
        }

        override fun characters(chars: CharArray, start: Int, length: Int) {
            if (path.lastOrNull() == "name" || path.lastOrNull() == "coordinates") text.append(chars, start, length)
        }

        override fun endElement(uri: String, local: String, qName: String) {
            path.removeAt(path.lastIndex)
            val parent = path.lastOrNull()
            if (local == "name" && parent in listOf("wpt", "rte", "trk", "Placemark")) title = text.toString().trim()
            if (root == "gpx") {
                when (local) {
                    "wpt" -> if (parent == "gpx") savePlace(coords.single())
                    "rte" -> if (parent == "gpx") saveRoute(coords)
                    "trkseg" -> if (parent == "trk") saveRoute(coords)
                }
            } else if (local == "coordinates" && "Placemark" in path && (parent == "Point" || parent == "LineString")) {
                val list = whitespace.split(text.toString().trim()).map {
                    val parts = it.split(',')
                    point(parts.getOrNull(1), parts.firstOrNull())
                }
                if (parent == "Point") savePlace(list.single()) else saveRoute(list)
            }
            text.clear()
        }

        private fun savePlace(p: GeoPoint) {
            places.add(SavedPoint("p${places.size}", title.ifBlank { localized("Unnamed place", "未命名地点") }, p))
        }

        private fun saveRoute(sequence: List<GeoPoint>) {
            if (sequence.isEmpty()) return
            if (sequence.size == 1) return savePlace(sequence.first())
            val label = title.ifBlank { localized("Unnamed route", "未命名路线") } + if (segment > 1) " · $segment" else ""
            walks.add(SavedRoute("r${walks.size}", label, sequence.toList()))
        }

        fun result(): DecodedLibraryBackup {
            require(places.isNotEmpty() || walks.isNotEmpty()) { localized("No places, routes or tracks found", "没有找到可导入的地点、路线或轨迹") }
            val source = when {
                root == "kml" -> LibraryBackupSource.KML
                hasRoutes && hasTracks -> LibraryBackupSource.GPX_MIXED
                hasTracks -> LibraryBackupSource.GPX_TRACK
                hasRoutes -> LibraryBackupSource.GPX_ROUTE
                else -> LibraryBackupSource.GPX
            }
            return DecodedLibraryBackup(source, places, walks, 0)
        }
    }
}
