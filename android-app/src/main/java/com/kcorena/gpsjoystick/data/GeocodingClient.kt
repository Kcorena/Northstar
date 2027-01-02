package com.kcorena.gpsjoystick.data

import com.kcorena.gpsjoystick.AppLanguage
import com.kcorena.gpsjoystick.tr
import com.kcorena.gpsjoystick.R
import android.content.Context
import com.kcorena.gpsjoystick.domain.GeoPoint
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import org.json.JSONArray

data class PlaceSearchResult(val name: String, val point: GeoPoint, val fromOsm: Boolean = false)

class GeocodingClient(context: Context) {
    private val preferences = context.getSharedPreferences("geocoding", Context.MODE_PRIVATE)
    private var lastRequestMillis = 0L

    @Synchronized
    fun search(query: String): List<PlaceSearchResult> {
        val normalized = query.trim()
        if (normalized.isEmpty()) return emptyList()
        val language = AppLanguage.locale.language
        val cacheKey = "cache:$language:$normalized"
        preferences.getString(cacheKey, null)?.let(::decode)?.let { return it }

        val waitMillis = 1_000L - (System.currentTimeMillis() - lastRequestMillis)
        if (waitMillis > 0L) Thread.sleep(waitMillis)
        val endpoint = preferences.getString("endpoint", DEFAULT_ENDPOINT) ?: DEFAULT_ENDPOINT
        val encoded = URLEncoder.encode(normalized, StandardCharsets.UTF_8.toString())
        val connection = URI("$endpoint?q=$encoded&format=jsonv2&limit=5").toURL()
            .openConnection() as HttpURLConnection
        return try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            connection.setRequestProperty("User-Agent", USER_AGENT)
            connection.setRequestProperty("Accept-Language", if (language == "zh") "zh-CN,zh;q=0.9,en;q=0.7" else "en")
            lastRequestMillis = System.currentTimeMillis()
            check(connection.responseCode in 200..299) { tr(R.string.search_failed) + " (${connection.responseCode})" }
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            decode(body).also {
                preferences.edit().putString(cacheKey, body).apply()
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun decode(value: String): List<PlaceSearchResult> {
        val array = JSONArray(value)
        return List(array.length()) { index ->
            val item = array.getJSONObject(index)
            PlaceSearchResult(
                name = item.getString("display_name"),
                fromOsm = true,
                point = GeoPoint(item.getString("lat").toDouble(), item.getString("lon").toDouble()),
            )
        }
    }

    private companion object {
        const val DEFAULT_ENDPOINT = "https://nominatim.openstreetmap.org/search"
        const val USER_AGENT = "Northstar/0.3.18 (https://github.com/Kcorena/Northstar)"
    }
}
