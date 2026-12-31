package com.kcorena.gpsjoystick.data

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import com.kcorena.gpsjoystick.domain.GeoPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

internal fun localMatches(query: String, places: List<PlaceSearchResult>): List<PlaceSearchResult> {
    if (query.isBlank()) return emptyList()
    return places.filter { it.name.contains(query, ignoreCase = true) }
        .sortedBy { !it.name.startsWith(query, ignoreCase = true) }
        .distinctBy { it.point }.take(5)
}

internal fun looksLikeCoordinate(text: String) =
    text.all { it.isDigit() || it.isWhitespace() || it in "，,．.-+－−" }

internal class PlaceSuggestions(private val context: Context) {
    // Session only. Never store every partial address in preferences.
    private val recent = android.util.LruCache<String, List<PlaceSearchResult>>(32)

    fun matches(query: String, saved: List<SavedPoint>) = localMatches(
        query, saved.map { PlaceSearchResult(it.name, it.point) } + recent.snapshot().values.flatten(),
    )

    @Suppress("DEPRECATION")
    suspend fun lookup(query: String): List<PlaceSearchResult> {
        recent.get(query)?.let { return it }
        if (!Geocoder.isPresent()) return emptyList()
        val geocoder = Geocoder(context)
        val addresses = withTimeoutOrNull(4500L) {
            if (Build.VERSION.SDK_INT >= 33) {
                suspendCancellableCoroutine<List<Address>> { pending ->
                    geocoder.getFromLocationName(query, 5, object : Geocoder.GeocodeListener {
                        override fun onGeocode(addresses: MutableList<Address>) {
                            if (pending.isActive) pending.resume(addresses)
                        }

                        override fun onError(errorMessage: String?) {
                            if (pending.isActive) pending.resume(emptyList())
                        }
                    })
                }
            } else {
                runInterruptible(Dispatchers.IO) { geocoder.getFromLocationName(query, 5).orEmpty() }
            }
        }.orEmpty()
        val results = addresses.mapNotNull { address ->
            if (!address.hasLatitude() || !address.hasLongitude()) return@mapNotNull null
            val name = address.getAddressLine(0) ?: address.featureName ?: return@mapNotNull null
            PlaceSearchResult(name, GeoPoint(address.latitude, address.longitude))
        }
        if (results.isNotEmpty()) recent.put(query, results)
        return results
    }
}
