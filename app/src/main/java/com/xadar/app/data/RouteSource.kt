package com.xadar.app.data

import com.xadar.app.geo.Geo
import org.json.JSONObject

data class Airport(val label: String, val lat: Double, val lon: Double)
data class Flight(val from: Airport, val to: Airport)

/** Looks up a flight's origin and destination by callsign on adsbdb.com, which needs no key. */
class RouteSource {
    private val known = HashMap<String, Flight?>()
    private val retryAt = HashMap<String, Long>()

    /** True for airline flights such as BAW117; private and military callsigns have no route. */
    private fun isAirline(callsign: String) = AIRLINE.matches(callsign)

    fun needsLookup(callsign: String, now: Long) =
        isAirline(callsign) && callsign !in known && now >= (retryAt[callsign] ?: 0L)

    fun cached(callsign: String?): Flight? = callsign?.let { known[it] }

    suspend fun lookup(callsign: String, now: Long) {
        // Set first, so a failure of any kind waits before the next try.
        retryAt[callsign] = now + 60_000
        val flight = try {
            parse(Http.get("https://api.adsbdb.com/v0/callsign/$callsign"))
        } catch (e: HttpException) {
            if (e.code != 404) throw e
            null
        }
        if (known.size > 2_000) known.clear()
        known[callsign] = flight
    }

    companion object {
        private val AIRLINE = Regex("[A-Z]{3}[0-9][A-Z0-9]{0,4}")

        fun parse(body: String): Flight? {
            val r = JSONObject(body).optJSONObject("response")?.optJSONObject("flightroute") ?: return null
            return Flight(airport(r, "origin") ?: return null, airport(r, "destination") ?: return null)
        }

        private fun airport(route: JSONObject, key: String): Airport? {
            val a = route.optJSONObject(key) ?: return null
            val code = a.text("iata_code") ?: a.text("icao_code") ?: return null
            val city = a.text("municipality")
            return Airport(
                label = if (city == null) code else "$city $code",
                lat = a.number("latitude") ?: return null,
                lon = a.number("longitude") ?: return null,
            )
        }

        /**
         * The route database is compiled by volunteers and callsigns get reused, so a route is
         * only believed if the aircraft is roughly between its two airports.
         */
        fun plausible(f: Flight, lat: Double, lon: Double): Boolean {
            val direct = Geo.groundDistance(f.from.lat, f.from.lon, f.to.lat, f.to.lon)
            val via = Geo.groundDistance(f.from.lat, f.from.lon, lat, lon) +
                Geo.groundDistance(lat, lon, f.to.lat, f.to.lon)
            return via < direct * 1.25 + 150_000
        }
    }
}
