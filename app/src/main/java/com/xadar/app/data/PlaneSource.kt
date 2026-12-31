package com.xadar.app.data

import com.xadar.app.geo.Geo
import kotlinx.coroutines.CancellationException
import org.json.JSONObject
import java.util.Locale
import kotlin.math.ceil

/** Live ADS-B aircraft from adsb.fi, with adsb.lol as backup. Neither needs a key. */
class PlaneSource {
    suspend fun fetch(lat: Double, lon: Double, range: Double = Kind.PLANE.maxDistance): List<Target> {
        // The service counts in nautical miles. The extra kilometre covers the rounded position.
        val reach = ceil((range + 1_000) / 1_852).toInt()
        val la = coordinate(lat)
        val lo = coordinate(lon)
        val body = try {
            Http.get("https://opendata.adsb.fi/api/v3/lat/$la/lon/$lo/dist/$reach")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Http.get("https://api.adsb.lol/v2/point/$la/$lo/$reach")
        }
        return parse(body, System.currentTimeMillis())
    }

    companion object {
        fun parse(body: String, now: Long): List<Target> {
            val list = JSONObject(body).optJSONArray("ac") ?: return emptyList()
            return (0 until list.length()).mapNotNull { plane(list.getJSONObject(it), now) }
        }

        private fun plane(o: JSONObject, now: Long): Target? {
            val lat = o.number("lat") ?: return null
            val lon = o.number("lon") ?: return null
            val code = o.text("t")
            val category = o.text("category")
            val onGround = o.opt("alt_baro") == "ground"
            // Airports also broadcast tugs, fire trucks and fixed transmitters.
            if (category?.startsWith("C") == true || code in GROUND_CODES) return null
            if (onGround && code == null) return null

            val geometric = o.number("alt_geom")
            val altitudeFeet = geometric ?: o.number("alt_baro")
            if (!onGround && altitudeFeet == null) return null
            val climbFeetPerMinute = o.number("geom_rate") ?: o.number("baro_rate") ?: 0.0

            return Target(
                id = "p" + o.getString("hex"),
                kind = Kind.PLANE,
                type = o.text("desc")?.let(::prettyType) ?: code ?: categoryName(category),
                name = o.text("flight") ?: o.text("r"),
                lat = lat,
                lon = lon,
                positionTime = now - ((o.number("seen_pos") ?: 0.0) * 1000).toLong(),
                speed = (o.number("gs") ?: 0.0) * Geo.KNOT,
                track = o.number("track"),
                altitude = altitudeFeet?.times(Geo.FOOT),
                altitudeIsEllipsoid = geometric != null,
                climbRate = climbFeetPerMinute * Geo.FOOT / 60,
                onGround = onGround,
                size = sizeOf(category),
            )
        }

        private val GROUND_CODES = setOf("GND", "SERV", "TWR")

        /** "BOEING 757-200" to "Boeing 757-200", leaving model names such as "A-321neo" alone. */
        fun prettyType(raw: String): String = raw.split(' ').filter { it.isNotEmpty() }.joinToString(" ") { w ->
            if (w.length > 3 && w.all { it.isUpperCase() || it == '-' }) {
                w.split('-').joinToString("-") { p ->
                    p.lowercase(Locale.ROOT).replaceFirstChar { it.titlecase(Locale.ROOT) }
                }
            } else {
                w
            }
        }

        private fun categoryName(category: String?) = when (category) {
            "A7" -> "Helicopter"
            "B1" -> "Glider"
            "B2" -> "Balloon"
            "B4" -> "Ultralight"
            "B6" -> "Drone"
            else -> "Aircraft"
        }

        private fun sizeOf(category: String?) = when (category) {
            "A1" -> 11.0
            "A2" -> 20.0
            "A3" -> 38.0
            "A4" -> 48.0
            "A5" -> 65.0
            "A6" -> 18.0
            "A7" -> 14.0
            "B1", "B2" -> 16.0
            "B3", "B4", "B6" -> 6.0
            else -> 25.0
        }
    }
}

/**
 * About 1 km of precision is all this search needs, so the exact position never leaves the
 * phone. Everything finer is worked out on the device.
 */
internal fun coordinate(value: Double): String = String.format(Locale.ROOT, "%.2f", value)

internal fun JSONObject.number(key: String): Double? =
    (opt(key) as? Number)?.toDouble()?.takeIf { !it.isNaN() }

/** Trimmed text, or null when missing or just padding. */
internal fun JSONObject.text(key: String): String? =
    (opt(key) as? String)?.trim(' ', '@')?.takeIf { it.isNotEmpty() }
