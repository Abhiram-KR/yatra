package com.echo.yatra.security

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.Locale

object SecureLocationManager {

    private const val PREFS_NAME = "spot_secure_location_prefs"
    private const val KEY_LOCATION_SHARING = "key_encrypted_location_sharing_enabled"

    @Volatile
    private var cachedLocationPayload: SecureLocationPayload? = null

    fun isLocationSharingEnabled(context: Context): Boolean {
        val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return sp.getBoolean(KEY_LOCATION_SHARING, true) // Default to true if user has granted permission
    }

    fun setLocationSharingEnabled(context: Context, enabled: Boolean) {
        val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        sp.edit().putBoolean(KEY_LOCATION_SHARING, enabled).apply()
        if (!enabled) {
            cachedLocationPayload = null
        }
    }

    fun hasLocationPermission(context: Context): Boolean {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun getCachedPayload(): SecureLocationPayload? {
        val payload = cachedLocationPayload ?: return null
        // Expire cache after 15 minutes
        if (System.currentTimeMillis() - payload.timestampMs > 15 * 60 * 1000) {
            cachedLocationPayload = null
            return null
        }
        return payload
    }

    /**
     * Obtains the user's current or last known GPS location, reverse-geocodes locality,
     * and updates memory cache.
     */
    suspend fun getSecureLocationPayload(context: Context): SecureLocationPayload? = withContext(Dispatchers.IO) {
        if (!isLocationSharingEnabled(context) || !hasLocationPermission(context)) {
            return@withContext null
        }

        val cached = getCachedPayload()
        if (cached != null) {
            return@withContext cached
        }

        val fusedClient = LocationServices.getFusedLocationProviderClient(context)
        var location: Location? = null

        try {
            // Fast path: check lastLocation
            location = fusedClient.lastLocation.await()
        } catch (e: Exception) {
            // Continue to fresh fix
        }

        if (location == null) {
            try {
                val cts = CancellationTokenSource()
                location = fusedClient.getCurrentLocation(
                    Priority.PRIORITY_BALANCED_POWER_ACCURACY,
                    cts.token
                ).await()
            } catch (e: Exception) {
                // Ignore failure
            }
        }

        if (location == null) return@withContext null

        val locality = reverseGeocode(context, location.latitude, location.longitude)

        val payload = SecureLocationPayload(
            latitude = location.latitude,
            longitude = location.longitude,
            locality = locality,
            accuracyMeters = location.accuracy,
            timestampMs = System.currentTimeMillis()
        )
        cachedLocationPayload = payload
        payload
    }

    private fun reverseGeocode(context: Context, lat: Double, lng: Double): String? {
        return try {
            val geocoder = Geocoder(context, Locale.getDefault())
            val list = geocoder.getFromLocation(lat, lng, 1)
            if (!list.isNullOrEmpty()) {
                val addr = list[0]
                val city = addr.locality ?: addr.subAdminArea ?: addr.adminArea
                val state = addr.adminArea
                if (!city.isNullOrBlank() && !state.isNullOrBlank() && city != state) {
                    "$city, $state"
                } else {
                    city ?: state ?: addr.countryName
                }
            } else {
                null
            }
        } catch (e: Exception) {
            null
        }
    }
}
