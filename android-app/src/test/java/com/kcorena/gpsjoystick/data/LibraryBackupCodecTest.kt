package com.kcorena.gpsjoystick.data

import com.kcorena.gpsjoystick.domain.GeoPoint
import java.nio.charset.StandardCharsets
import com.kcorena.gpsjoystick.domain.WalkMode
import com.kcorena.gpsjoystick.domain.WalkPlan
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class LibraryBackupCodecTest {
    @Test fun nativeBackupsKeepRepeatSettingsAndIgnoreInvalidCounts() {
        val plan = WalkPlan(WalkMode.RESTART, 17)
        val route = SavedRoute("id", "Loop", listOf(GeoPoint(0.0, 0.0), GeoPoint(0.0, .5)), plan)
        val backup = LibraryBackupCodec.encode(emptyList(), listOf(route))
        assertEquals(route, LibraryBackupCodec.decode(backup).routes.single())
        val damaged = JSONObject(String(backup))
        damaged.getJSONArray("routes").getJSONObject(0).put("trips", -1)
        assertEquals(WalkPlan(), LibraryBackupCodec.decode(damaged.toString().toByteArray()).routes.single().plan)
    }

    @Test
    fun northstarBackupRoundTripsPointsAndRoutes() {
        val point = SavedPoint("point-id", "Home", GeoPoint(-36.85, 174.76))
        val route = SavedRoute(
            "route-id",
            "Walk",
            listOf(GeoPoint(-36.85, 174.76), GeoPoint(-36.86, 174.77)),
        )

        val decoded = LibraryBackupCodec.decode(LibraryBackupCodec.encode(listOf(point), listOf(route)))

        assertEquals(LibraryBackupSource.NORTHSTAR, decoded.source)
        assertEquals(listOf(point), decoded.points)
        assertEquals(listOf(route), decoded.routes)
    }

    @Test
    fun mocPogoJsonImportsFavoritesAndCountsIgnoredHistory() {
        val payload = JSONObject().apply {
            put("appName", "MocPOGO")
            put("deliverFavorites", JSONArray().put(JSONObject().apply {
                put("name", "Point")
                put("lat", "-36.85")
                put("lng", "174.76")
            }))
            put("walkFavorites", JSONArray().put(JSONObject().apply {
                put("name", "Route")
                put("coordinates", JSONArray()
                    .put(JSONObject().put("lat", -36.85).put("lng", 174.76))
                    .put(JSONObject().put("lat", -36.86).put("lng", 174.77)))
            }))
            put("deliverHistories", JSONArray().put(JSONObject()))
            put("walkHistories", JSONArray().put(JSONObject()).put(JSONObject()))
        }

        val decoded = LibraryBackupCodec.decode(payload.toString().toByteArray(StandardCharsets.UTF_8))

        assertEquals(LibraryBackupSource.MOCPOGO, decoded.source)
        assertEquals(1, decoded.points.size)
        assertEquals(1, decoded.routes.size)
        assertEquals(3, decoded.ignoredHistoryCount)
    }

    @Test
    fun plainFavoritesWithoutAppLabelAndWithBomAreRecognized() {
        val text = """{"deliverFavorites":[{"name":"A","lat":1,"lng":2}]}"""
        val result = LibraryBackupCodec.decode(("\uFEFF" + text).toByteArray())
        assertEquals(GeoPoint(1.0, 2.0), result.points.single().point)
    }

    @Test
    fun invalidFilesExplainSupportedFormats() {
        for (text in listOf("""{"iv":"a","payload":"b"}""", "broken", """{"appName":"MocPOGO"}""")) {
            val error = assertThrows(IllegalStateException::class.java) {
                LibraryBackupCodec.decode(text.toByteArray())
            }
            assertEquals(true, error.message!!.contains(".northstar_bak"))
        }
    }

    @Test
    fun unknownBackupIsRejected() {
        assertThrows(IllegalStateException::class.java) {
            LibraryBackupCodec.decode("{\"version\":1}".toByteArray())
        }
    }
}
