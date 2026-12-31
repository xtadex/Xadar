package com.xadar.app.data

import com.xadar.app.geo.Geo
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * [maxDistance] is how far away, in metres, a large one can typically be made out with the naked
 * eye in ordinary clear weather. Ships get less because sea haze is thickest near the surface.
 */
enum class Kind(val maxDistance: Double) { PLANE(20_000.0), SHIP(15_000.0) }

/** How far to look, in metres, and the smallest apparent size worth marking, in radians. */
data class Limits(
    val planeRange: Double = Kind.PLANE.maxDistance,
    val shipRange: Double = Kind.SHIP.maxDistance,
    val minAngle: Double = Visibility.MIN_ANGLE,
) {
    fun range(kind: Kind) = if (kind == Kind.PLANE) planeRange else shipRange
}

data class Route(val from: String?, val to: String?)

/** One aircraft or ship as last reported. Times are System.currentTimeMillis(). */
data class Target(
    val id: String,
    val kind: Kind,
    val type: String,
    val name: String?,
    val lat: Double,
    val lon: Double,
    val positionTime: Long,
    /** Metres per second over ground. */
    val speed: Double,
    val track: Double?,
    /** Metres above the WGS84 ellipsoid when [altitudeIsEllipsoid], else above sea level. */
    val altitude: Double?,
    val altitudeIsEllipsoid: Boolean = false,
    val climbRate: Double = 0.0,
    val onGround: Boolean = false,
    /** Rough largest dimension in metres, used to judge whether it is big enough to see. */
    val size: Double,
    /** Which way a ship points and how wide it is, when known; it looks narrower end-on. */
    val heading: Double? = null,
    val beam: Double? = null,
    /** Height above the waterline; ships only. */
    val height: Double = 0.0,
    val route: Route? = null,
)

data class Observer(
    val lat: Double,
    val lon: Double,
    /** Metres above mean sea level. */
    val height: Double,
    /** Ellipsoid height minus sea level height here. */
    val geoidOffset: Double,
)

/** A target placed relative to the observer at one instant. */
data class Sighting(
    val target: Target,
    val distance: Double,
    val azimuth: Double,
    val elevation: Double,
    /** Height above sea level, for aircraft in flight. */
    val altitude: Double?,
) {
    val apparentSize get() = target.size / max(distance, 1.0)

    /** How wide it looks from here, in radians. */
    val apparentWidth: Double get() {
        val heading = target.heading ?: return apparentSize
        val angle = Math.toRadians(heading - azimuth)
        val width = target.size * abs(sin(angle)) + (target.beam ?: (target.size / 7)) * abs(cos(angle))
        return width / max(distance, 1.0)
    }
}

object Visibility {
    /**
     * Smallest apparent size, in radians, that people actually notice: about five arc minutes.
     * The eye can resolve one, but only in perfect contrast. This keeps a light aircraft to about
     * 7 km while an airliner reaches the full range.
     */
    const val MIN_ANGLE = 0.0015

    private const val PLANE_MAX_AGE = 60_000L
    private const val SHIP_MAX_AGE = 10 * 60_000L
    private const val MOORED_MAX_AGE = 40 * 60_000L

    /** Places [t] as of [now], or returns null if it cannot be seen from [o]. */
    fun sight(t: Target, o: Observer, now: Long, limits: Limits = Limits()): Sighting? {
        val range = limits.range(t.kind)
        val age = max(0L, now - t.positionTime)
        val moving = t.speed > 0.5 && t.track != null
        val maxAge = when {
            t.kind == Kind.PLANE -> PLANE_MAX_AGE
            moving -> SHIP_MAX_AGE
            else -> MOORED_MAX_AGE
        }
        if (age > maxAge) return null

        // Reports are seconds to minutes old, so carry the target along its course to now.
        val seconds = age / 1000.0
        val (lat, lon) =
            if (moving) Geo.move(t.lat, t.lon, t.track, t.speed * seconds) else t.lat to t.lon
        val ground = Geo.groundDistance(o.lat, o.lon, lat, lon)
        if (ground > range) return null

        val hidden = Geo.hiddenHeight(ground, o.height)
        val aimHeight: Double
        val altitude: Double?
        if (t.kind == Kind.SHIP) {
            if (hidden >= t.height) return null
            // Aim at the middle of the part that shows above the horizon.
            aimHeight = (hidden + t.height) / 2
            altitude = null
        } else if (t.onGround || t.altitude == null) {
            aimHeight = o.height
            altitude = null
        } else {
            val climb = t.climbRate * min(seconds, 20.0)
            aimHeight = t.altitude - (if (t.altitudeIsEllipsoid) o.geoidOffset else 0.0) + climb
            altitude = aimHeight
            if (hidden >= aimHeight) return null
        }

        val distance = Geo.slantDistance(ground, o.height, aimHeight)
        if (distance > range || t.size / max(distance, 1.0) < limits.minAngle) return null
        return Sighting(
            target = t,
            distance = distance,
            azimuth = Geo.bearing(o.lat, o.lon, lat, lon),
            elevation = Geo.elevation(ground, o.height, aimHeight),
            altitude = altitude,
        )
    }
}
