package com.xadar.app.sensor

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.GeomagneticField
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Looper
import androidx.core.location.LocationCompat
import androidx.core.location.LocationListenerCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.location.LocationRequestCompat
import androidx.core.location.altitude.AltitudeConverterCompat
import com.xadar.app.data.Observer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlin.math.max

data class Fix(
    val observer: Observer,
    /** Degrees to add to a magnetic bearing to get a true one. */
    val declination: Double,
    val accuracy: Float,
)

/** Uses Android's own location service, so it also works on phones without Google Play. */
class LocationTracker(private val context: Context) {
    private val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    val enabled get() = LocationManagerCompat.isLocationEnabled(manager)

    /** Call only once location permission has been granted. */
    @SuppressLint("MissingPermission")
    fun fixes(): Flow<Fix> = callbackFlow {
        var best: Location? = null
        fun offer(l: Location) {
            val b = best
            // Prefer the more accurate source, unless it has gone quiet.
            val stale = b == null || l.elapsedRealtimeNanos - b.elapsedRealtimeNanos > 15_000_000_000L
            if (stale || l.accuracy <= b.accuracy * 1.5f) {
                // A fix without height keeps the last known one if it is from the same place.
                if (!l.hasAltitude() && b != null && b.hasAltitude() && b.distanceTo(l) < 500) {
                    l.altitude = b.altitude
                }
                best = l
                trySend(l)
            }
        }

        val listener = LocationListenerCompat { offer(it) }
        val request = LocationRequestCompat.Builder(2_000)
            .setQuality(LocationRequestCompat.QUALITY_HIGH_ACCURACY)
            .build()
        val providers = manager.allProviders.filter { it in WANTED }
        providers.mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.elapsedRealtimeNanos }
            ?.let(::offer)
        for (p in providers) {
            // With only approximate location granted, the GPS provider refuses.
            try {
                LocationManagerCompat.requestLocationUpdates(manager, p, request, listener, Looper.getMainLooper())
            } catch (_: SecurityException) {
                // The network provider still gives a rough position.
            }
        }
        awaitClose { LocationManagerCompat.removeUpdates(manager, listener) }
    }.conflate().map(::toFix).flowOn(Dispatchers.IO)

    private fun toFix(l: Location): Fix {
        // GPS height is above an idealised ellipsoid that can be 100 m off from sea level.
        if (l.hasAltitude() && !LocationCompat.hasMslAltitude(l)) {
            try {
                AltitudeConverterCompat.addMslAltitudeToLocation(context, l)
            } catch (_: Exception) {
                // Without it, height above the ellipsoid has to do.
            }
        }
        val sea = if (LocationCompat.hasMslAltitude(l)) LocationCompat.getMslAltitudeMeters(l) else null
        val height = sea ?: if (l.hasAltitude()) l.altitude else 0.0
        val field = GeomagneticField(
            l.latitude.toFloat(), l.longitude.toFloat(), height.toFloat(), System.currentTimeMillis(),
        )
        return Fix(
            observer = Observer(
                lat = l.latitude,
                lon = l.longitude,
                // GPS height is only good to a few metres; nobody's eyes are below the waves.
                height = max(height, MIN_EYE_HEIGHT),
                geoidOffset = if (sea != null) l.altitude - sea else 0.0,
            ),
            declination = field.declination.toDouble(),
            accuracy = l.accuracy,
        )
    }

    private companion object {
        const val MIN_EYE_HEIGHT = 2.0
        val WANTED = buildSet {
            add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
            if (Build.VERSION.SDK_INT >= 31) add(LocationManager.FUSED_PROVIDER)
        }
    }
}
