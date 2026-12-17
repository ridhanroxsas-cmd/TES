package com.example.util

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

object ReverseGeocoder {

    private val cache = ConcurrentHashMap<String, String>()

    suspend fun resolveAddress(context: Context, lat: Double, lng: Double): String? {
        val cacheKey = String.format(Locale.US, "%.6f,%.6f", lat, lng)
        cache[cacheKey]?.let { return it }

        if (!Geocoder.isPresent()) return null

        val resolved = withTimeoutOrNull(4500L) {
            runCatching {
                val idLocale = Locale.Builder().setLanguage("id").setRegion("ID").build()
                val geocoder = Geocoder(context.applicationContext, idLocale)
                val address: Address? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    suspendCancellableCoroutine { cont ->
                        geocoder.getFromLocation(
                            lat,
                            lng,
                            1,
                            object : Geocoder.GeocodeListener {
                                override fun onGeocode(addresses: MutableList<Address>) {
                                    if (cont.isActive) cont.resume(addresses.firstOrNull())
                                }

                                override fun onError(errorMessage: String?) {
                                    if (cont.isActive) cont.resume(null)
                                }
                            }
                        )
                    }
                } else {
                    withContext(Dispatchers.IO) {
                        @Suppress("DEPRECATION")
                        geocoder.getFromLocation(lat, lng, 1)?.firstOrNull()
                    }
                }
                address?.let { formatAddress(it) }
            }.getOrNull()
        }

        if (!resolved.isNullOrBlank()) {
            cache[cacheKey] = resolved
        }
        return resolved
    }

    private fun formatAddress(address: Address): String? {
        val line0 = address.getAddressLine(0)?.trim()
        if (!line0.isNullOrBlank()) return line0

        val parts = listOfNotNull(
            address.thoroughfare?.trim()?.takeIf { it.isNotEmpty() },
            address.subLocality?.trim()?.takeIf { it.isNotEmpty() },
            address.locality?.trim()?.takeIf { it.isNotEmpty() },
            address.subAdminArea?.trim()?.takeIf { it.isNotEmpty() },
            address.adminArea?.trim()?.takeIf { it.isNotEmpty() }
        ).distinct()
        return parts.takeIf { it.isNotEmpty() }?.joinToString(", ")
    }
}
