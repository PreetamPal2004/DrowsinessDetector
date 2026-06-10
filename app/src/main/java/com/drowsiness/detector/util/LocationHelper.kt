package com.drowsiness.detector.util

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.*

/**
 * Helper to get the driver's current GPS location.
 *
 * Uses Android's LocationManager to get the last known location
 * and optionally reverse-geocodes it to get an address.
 * Generates a Google Maps link for inclusion in alert emails.
 */
class LocationHelper(private val context: Context) {

    companion object {
        private const val TAG = "LocationHelper"
    }

    /**
     * Data class holding location details for an alert.
     */
    data class DriverLocation(
        val latitude: Double,
        val longitude: Double,
        val address: String,
        val city: String,
        val state: String,
        val country: String,
        val mapsLink: String
    )

    /**
     * Get the driver's current location.
     * Returns null if permissions are not granted or location is unavailable.
     *
     * Should be called from a coroutine (IO dispatcher).
     */
    suspend fun getDriverLocation(): DriverLocation? = withContext(Dispatchers.IO) {
        try {
            // Check permission
            if (ContextCompat.checkSelfPermission(
                    context, Manifest.permission.ACCESS_FINE_LOCATION
                ) != PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(
                    context, Manifest.permission.ACCESS_COARSE_LOCATION
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                Log.w(TAG, "Location permission not granted")
                return@withContext null
            }

            val locationManager =
                context.getSystemService(Context.LOCATION_SERVICE) as LocationManager

            // Try GPS first, then Network provider
            val location: Location? =
                locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                    ?: locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)

            if (location == null) {
                Log.w(TAG, "No last known location available")
                return@withContext null
            }

            val lat = location.latitude
            val lng = location.longitude
            val mapsLink = "https://www.google.com/maps?q=$lat,$lng"

            // Reverse geocode for address
            var address = "Unknown address"
            var city = ""
            var state = ""
            var country = ""

            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    // Android 13+ has async geocoder, but for simplicity we use the sync one
                    // which still works on IO dispatcher
                    @Suppress("DEPRECATION")
                    val geocoder = Geocoder(context, Locale.getDefault())
                    val addresses = geocoder.getFromLocation(lat, lng, 1)
                    if (!addresses.isNullOrEmpty()) {
                        val addr = addresses[0]
                        address = addr.getAddressLine(0) ?: "Unknown address"
                        city = addr.locality ?: ""
                        state = addr.adminArea ?: ""
                        country = addr.countryName ?: ""
                    }
                } else {
                    @Suppress("DEPRECATION")
                    val geocoder = Geocoder(context, Locale.getDefault())
                    val addresses = geocoder.getFromLocation(lat, lng, 1)
                    if (!addresses.isNullOrEmpty()) {
                        val addr = addresses[0]
                        address = addr.getAddressLine(0) ?: "Unknown address"
                        city = addr.locality ?: ""
                        state = addr.adminArea ?: ""
                        country = addr.countryName ?: ""
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Reverse geocoding failed: ${e.message}")
                // Still return location with coordinates even if geocoding fails
            }

            Log.d(TAG, "Location: $lat, $lng — $address")

            DriverLocation(
                latitude = lat,
                longitude = lng,
                address = address,
                city = city,
                state = state,
                country = country,
                mapsLink = mapsLink
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to get location", e)
            null
        }
    }
}
