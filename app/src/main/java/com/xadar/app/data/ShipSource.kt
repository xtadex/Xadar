package com.xadar.app.data

import com.xadar.app.geo.Geo
import org.json.JSONObject
import java.time.Instant
import kotlin.math.cos
import kotlin.math.min

data class ShipReport(val ships: List<Target>, val credits: Set<String>)

/** Live AIS ships from Open Waters, which needs no key. */
class ShipSource {
    suspend fun fetch(lat: Double, lon: Double, observerHeight: Double, range: Double = Kind.SHIP.maxDistance): ShipReport {
        // The extra kilometre covers the rounding.
        val reach = min(range, Geo.maxVisibleDistance(observerHeight, MAX_HEIGHT)) + 1_000
        val dLat = Math.toDegrees(reach / Geo.EARTH_RADIUS)
        val dLon = dLat / cos(Math.toRadians(lat)).coerceAtLeast(0.05)
        val box = listOf(
            (lat - dLat).coerceAtLeast(-90.0),
            (lon - dLon).coerceAtLeast(-180.0),
            (lat + dLat).coerceAtMost(90.0),
            (lon + dLon).coerceAtMost(180.0),
        ).joinToString(",", transform = ::coordinate)
        return parse(Http.get("https://ais.openwaters.io/v1/vessels?bbox=$box&max_age=30m&kind=vessel"))
    }

    companion object {
        private const val MAX_HEIGHT = 60.0

        fun parse(body: String): ShipReport {
            val root = JSONObject(body)
            val features = root.optJSONArray("features")
            val ships = (0 until (features?.length() ?: 0)).mapNotNull { ship(features!!.getJSONObject(it)) }
            val credits = root.optJSONObject("attribution")
                ?.let { a -> a.keys().asSequence().map { a.optString(it) }.filter { it.isNotBlank() }.toSet() }
                .orEmpty()
            return ShipReport(ships, credits)
        }

        private fun ship(f: JSONObject): Target? {
            val at = f.optJSONObject("geometry")?.optJSONArray("coordinates") ?: return null
            val p = f.optJSONObject("properties") ?: return null
            val time = p.text("position_at")?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }
                ?: return null
            val type = p.number("type")?.toInt() ?: 0
            val length = p.number("length")?.takeIf { it in 2.0..460.0 }
            val speed = (p.number("sog") ?: 0.0) * Geo.KNOT
            val course = p.number("cog")
            val heading = p.number("heading") ?: course.takeIf { speed > 1 }
            // The position is the antenna's, often near the stern, so shift it to the middle.
            val bow = p.number("to_bow")
            val stern = p.number("to_stern")
            val (lat, lon) = if (length != null && heading != null && bow != null && stern != null) {
                Geo.move(at.getDouble(1), at.getDouble(0), heading, (bow - stern) / 2)
            } else {
                at.getDouble(1) to at.getDouble(0)
            }
            return Target(
                id = "s" + p.optLong("mmsi"),
                kind = Kind.SHIP,
                type = typeName(type),
                name = p.text("name"),
                lat = lat,
                lon = lon,
                positionTime = time,
                speed = speed,
                track = course,
                altitude = null,
                size = length ?: 12.0,
                heading = heading,
                beam = p.number("beam")?.takeIf { it in 1.0..80.0 },
                height = heightOf(type, length),
                route = p.text("destination")?.let(::parseRoute),
            )
        }

        /**
         * AIS carries only a destination, typed by the crew. The recommended form is "NLRTM>GBHUL",
         * which includes the origin, but most crews enter just where they are going.
         */
        fun parseRoute(raw: String): Route? {
            val parts = raw.split('>').map { it.trim(' ', '=', '-', '<', '.') }
            val from = if (parts.size > 1) parts.first().ifEmpty { null } else null
            val to = parts.last().ifEmpty { null }
            return if (from == null && to == null) null else Route(from, to)
        }

        /** AIS does not report height, so estimate it from the length and kind of ship. */
        private fun heightOf(type: Int, length: Double?): Double = when {
            length == null -> 6.0
            type == 36 -> (length * 1.2).coerceIn(4.0, 50.0)
            type in 60..89 -> (length * 0.2).coerceIn(5.0, MAX_HEIGHT)
            else -> (length * 0.3).coerceIn(2.5, 35.0)
        }

        fun typeName(type: Int): String = when (type) {
            30 -> "Fishing vessel"
            31, 32 -> "Towing vessel"
            33 -> "Dredger"
            34 -> "Diving vessel"
            35 -> "Military ship"
            36 -> "Sailing vessel"
            37 -> "Pleasure craft"
            in 40..49 -> "High-speed craft"
            50 -> "Pilot vessel"
            51 -> "Search and rescue"
            52 -> "Tug"
            53 -> "Port tender"
            54 -> "Anti-pollution vessel"
            55 -> "Law enforcement"
            58 -> "Medical transport"
            in 60..69 -> "Passenger ship"
            in 70..79 -> "Cargo ship"
            in 80..89 -> "Tanker"
            else -> "Ship"
        }
    }
}
