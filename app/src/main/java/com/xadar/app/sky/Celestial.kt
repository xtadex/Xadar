package com.xadar.app.sky

import java.time.Instant
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** [azimuth] is 0..360 clockwise from true north, [altitude] -90..90 above the horizon; degrees. */
data class Horizontal(val azimuth: Double, val altitude: Double)

/** Right ascension and declination in degrees. */
data class Equatorial(val ra: Double, val dec: Double)

/** Where the sky is at a given moment. Pure maths; every angle is in degrees, longitude east. */
object Celestial {
    private const val J2000 = 2_451_545.0
    private const val DAYS_PER_CENTURY = 36_525.0

    fun julianDate(utc: Instant): Double =
        utc.epochSecond / 86_400.0 + utc.nano / 86_400e9 + 2_440_587.5

    /** Greenwich mean sidereal time (Meeus, Astronomical Algorithms, 12.4). UTC stands in for UT1. */
    fun gmst(julianDate: Double): Double {
        val d = julianDate - J2000
        val t = d / DAYS_PER_CENTURY
        return wrap(280.46061837 + 360.98564736629 * d + t * t * (0.000387933 - t / 38_710_000))
    }

    fun localSiderealTime(gmst: Double, longitude: Double): Double = wrap(gmst + longitude)

    fun hourAngle(lst: Double, ra: Double): Double = wrap(lst - ra)

    /** Position on the local sky of something at ([raDegrees], [decDegrees]), without refraction. */
    fun toHorizontal(raDegrees: Double, decDegrees: Double, userLat: Double, userLon: Double, utcDate: Instant): Horizontal =
        toHorizontal(raDegrees, decDegrees, userLat, localSiderealTime(gmst(julianDate(utcDate)), userLon))

    /** The same with the sidereal time worked out once for many stars. */
    fun toHorizontal(raDegrees: Double, decDegrees: Double, userLat: Double, lst: Double): Horizontal {
        val h = Math.toRadians(hourAngle(lst, raDegrees))
        val dec = Math.toRadians(decDegrees)
        val lat = Math.toRadians(userLat)
        val east = -cos(dec) * sin(h)
        val north = sin(dec) * cos(lat) - cos(dec) * cos(h) * sin(lat)
        val up = sin(dec) * sin(lat) + cos(dec) * cos(h) * cos(lat)
        return Horizontal(wrap(Math.toDegrees(atan2(east, north))), Math.toDegrees(asin(up.coerceIn(-1.0, 1.0))))
    }

    /**
     * Moves catalogue coordinates of the year 2000 to [utcDate]. The Earth's axis wobbles, which by
     * now shifts stars by about a third of a degree (Meeus 21.2 to 21.4).
     */
    fun precess(raDegrees: Double, decDegrees: Double, utcDate: Instant): Equatorial {
        val t = (julianDate(utcDate) - J2000) / DAYS_PER_CENTURY
        fun angle(a: Double, b: Double, c: Double) = Math.toRadians(t * (a + t * (b + t * c)) / 3_600)
        val zeta = angle(2306.2181, 0.30188, 0.017998)
        val z = angle(2306.2181, 1.09468, 0.018203)
        val theta = angle(2004.3109, -0.42665, -0.041833)
        val ra = Math.toRadians(raDegrees) + zeta
        val dec = Math.toRadians(decDegrees)
        val a = cos(dec) * sin(ra)
        val b = cos(theta) * cos(dec) * cos(ra) - sin(theta) * sin(dec)
        val c = sin(theta) * cos(dec) * cos(ra) + cos(theta) * sin(dec)
        return Equatorial(wrap(Math.toDegrees(atan2(a, b) + z)), Math.toDegrees(asin(c.coerceIn(-1.0, 1.0))))
    }

    private fun wrap(degrees: Double): Double = (degrees % 360 + 360) % 360
}
