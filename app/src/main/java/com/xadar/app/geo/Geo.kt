package com.xadar.app.geo

import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/** Distances are metres, angles degrees, heights metres above mean sea level. */
object Geo {
    const val EARTH_RADIUS = 6_371_000.0

    /** Light bends slightly around the Earth; the usual model is a planet 7/6 the real size. */
    private const val OPTICAL_RADIUS = EARTH_RADIUS * 7.0 / 6.0

    const val KNOT = 0.514444
    const val FOOT = 0.3048

    fun groundDistance(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val p1 = Math.toRadians(lat1)
        val p2 = Math.toRadians(lat2)
        val sLat = sin((p2 - p1) / 2)
        val sLon = sin(Math.toRadians(lon2 - lon1) / 2)
        val a = sLat * sLat + cos(p1) * cos(p2) * sLon * sLon
        return 2 * EARTH_RADIUS * asin(sqrt(a.coerceIn(0.0, 1.0)))
    }

    /** Initial true bearing from point 1 to point 2, 0..360. */
    fun bearing(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val p1 = Math.toRadians(lat1)
        val p2 = Math.toRadians(lat2)
        val dLon = Math.toRadians(lon2 - lon1)
        val y = sin(dLon) * cos(p2)
        val x = cos(p1) * sin(p2) - sin(p1) * cos(p2) * cos(dLon)
        return (Math.toDegrees(atan2(y, x)) + 360) % 360
    }

    /** Where something ends up after [distance] metres on [track]. */
    fun move(lat: Double, lon: Double, track: Double, distance: Double): Pair<Double, Double> {
        val d = distance / EARTH_RADIUS
        val t = Math.toRadians(track)
        val p1 = Math.toRadians(lat)
        val p2 = asin(sin(p1) * cos(d) + cos(p1) * sin(d) * cos(t))
        val l2 = Math.toRadians(lon) + atan2(sin(t) * sin(d) * cos(p1), cos(d) - sin(p1) * sin(p2))
        return Math.toDegrees(p2) to ((Math.toDegrees(l2) + 540) % 360 - 180)
    }

    /** Apparent elevation of a target above the observer's horizontal plane. */
    fun elevation(ground: Double, observerHeight: Double, targetHeight: Double): Double {
        val rise = targetHeight - observerHeight - ground * ground / (2 * OPTICAL_RADIUS)
        return Math.toDegrees(atan2(rise, max(ground, 1.0)))
    }

    fun slantDistance(ground: Double, observerHeight: Double, targetHeight: Double): Double =
        hypot(ground, targetHeight - observerHeight)

    /** How much of a target, measured up from sea level, the Earth's curve hides. */
    fun hiddenHeight(ground: Double, observerHeight: Double): Double {
        val beyond = ground - sqrt(2 * OPTICAL_RADIUS * max(observerHeight, 0.0))
        return if (beyond <= 0) 0.0 else beyond * beyond / (2 * OPTICAL_RADIUS)
    }

    /** Farthest ground distance at which the top of a target can still be seen. */
    fun maxVisibleDistance(observerHeight: Double, targetHeight: Double): Double =
        sqrt(2 * OPTICAL_RADIUS * max(observerHeight, 0.0)) + sqrt(2 * OPTICAL_RADIUS * targetHeight)

    /** Unit vector (east, north, up) for a direction. */
    fun direction(azimuth: Double, elevation: Double): Vec3 {
        val a = Math.toRadians(azimuth)
        val e = Math.toRadians(elevation)
        return Vec3(sin(a) * cos(e), cos(a) * cos(e), sin(e))
    }
}

data class Vec3(val x: Double, val y: Double, val z: Double)
