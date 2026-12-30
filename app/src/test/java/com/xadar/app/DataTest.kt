package com.xadar.app

import com.xadar.app.data.Kind
import com.xadar.app.data.Observer
import com.xadar.app.data.PlaneSource
import com.xadar.app.data.Route
import com.xadar.app.data.RouteSource
import com.xadar.app.data.ShipSource
import com.xadar.app.data.Target
import com.xadar.app.data.Visibility
import com.xadar.app.data.coordinate
import com.xadar.app.geo.Geo
import com.xadar.app.ui.Labels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class DataTest {
    private val now = 1_798_591_500_000L
    private val beach = Observer(52.0, 4.0, 2.0, 40.0)

    @Test fun parsesPlanes() {
        val list = PlaneSource.parse(
            """{"ac":[
            {"hex":"440bc1","flight":"BCS2210 ","t":"B752","desc":"BOEING 757-200","alt_baro":38000,"alt_geom":37575,"gs":314.5,"track":273.1,"geom_rate":32,"category":"A4","lat":51.95,"lon":3.52,"seen_pos":2.0},
            {"hex":"1","t":"TWR","alt_baro":"ground","lat":51.9,"lon":3.5},
            {"hex":"2","flight":"@@@@@@@@","alt_baro":"ground","lat":51.9,"lon":3.5},
            {"hex":"3","flight":"NOPOS","alt_baro":1000},
            {"hex":"4","t":"C172","alt_baro":1500,"category":"A1","lat":51.9,"lon":3.5}]}""",
            now,
        )
        assertEquals(listOf("p440bc1", "p4"), list.map { it.id })
        val p = list[0]
        assertEquals("Boeing 757-200", p.type)
        assertEquals("BCS2210", p.name)
        assertEquals(now - 2000, p.positionTime)
        assertEquals(11_452.9, p.altitude!!, 0.1)
        assertTrue(p.altitudeIsEllipsoid)
        assertFalse(list[1].altitudeIsEllipsoid)
    }

    @Test fun parsesShips() {
        val r = ShipSource.parse(
            """{"attribution":{"aishub":"Credit A","station":"Credit B"},"features":[
            {"geometry":{"coordinates":[4.05,51.99],"type":"Point"},"properties":{"mmsi":215078000,"name":"ELDIA","type":80,"length":183,"sog":10.0,"cog":90,"destination":"NLRTM>GBHUL","position_at":"2026-12-30T00:42:26Z"}},
            {"geometry":null,"properties":{"mmsi":1,"position_at":"2026-12-30T00:42:26Z"}}]}""",
        )
        assertEquals(1, r.ships.size)
        assertEquals("Tanker", r.ships[0].type)
        assertEquals(Route("NLRTM", "GBHUL"), r.ships[0].route)
        assertEquals(5.14, r.ships[0].speed, 0.01)
        assertEquals(setOf("Credit A", "Credit B"), r.credits)
    }

    @Test fun shipsAreCentredAndLookNarrowEndOn() {
        // Antenna 160 m behind the bow of a 200 m ship pointing north: its middle is 60 m further on.
        val t = ShipSource.parse(
            """{"features":[{"geometry":{"coordinates":[4.0,52.1]},"properties":{"mmsi":1,"type":70,"length":200,"beam":30,
            "to_bow":160,"to_stern":40,"heading":0,"sog":0,"position_at":"2026-12-30T00:42:26Z"}}]}""",
        ).ships[0]
        assertEquals(60.0, Geo.groundDistance(52.1, 4.0, t.lat, t.lon), 0.1)
        assertTrue(t.lat > 52.1)
        val south = Visibility.sight(t, beach, t.positionTime)!!
        assertEquals(30.0, south.apparentWidth * south.distance, 0.5)
        val west = Visibility.sight(t, beach.copy(lat = t.lat, lon = 3.9), t.positionTime)!!
        assertEquals(200.0, west.apparentWidth * west.distance, 0.5)
    }

    @Test fun shipDestinations() {
        assertEquals(Route(null, "ROTTERDAM"), ShipSource.parseRoute("ROTTERDAM"))
        assertEquals(Route("DEHAM", "NLRTM"), ShipSource.parseRoute("DEHAM => NLRTM"))
        assertNull(ShipSource.parseRoute(">"))
    }

    @Test fun parsesRoutesAndRejectsImplausibleOnes() {
        val f = RouteSource.parse(
            """{"response":{"flightroute":{"origin":{"iata_code":"LHR","latitude":51.47,"longitude":-0.46,"municipality":"London"},
            "destination":{"iata_code":"JFK","latitude":40.64,"longitude":-73.78,"municipality":"New York"}}}}""",
        )!!
        assertEquals("London LHR", f.from.label)
        assertTrue(RouteSource.plausible(f, 53.0, -10.0))
        assertFalse(RouteSource.plausible(f, 1.35, 103.9))
        assertNull(RouteSource.parse("""{"response":"unknown callsign"}"""))
    }

    @Test fun looksUpOnlyAirlineCallsigns() {
        val r = RouteSource()
        assertTrue(r.needsLookup("BAW117", now))
        assertTrue(r.needsLookup("BCS5NR", now))
        assertFalse(r.needsLookup("GEJCH", now))
        assertFalse(r.needsLookup("../x", now))
    }

    private fun ship(km: Double, length: Double, height: Double, age: Long = 0, speed: Double = 0.0): Target {
        val (lat, lon) = Geo.move(beach.lat, beach.lon, 270.0, km * 1000)
        return Target("s", Kind.SHIP, "Cargo ship", null, lat, lon, now - age, speed, 90.0, null, size = length, height = height)
    }

    private fun plane(km: Double, altitude: Double, size: Double = 38.0, age: Long = 0): Target {
        val (lat, lon) = Geo.move(beach.lat, beach.lon, 270.0, km * 1000)
        return Target("p", Kind.PLANE, "A320", null, lat, lon, now - age, 200.0, 90.0, altitude, true, size = size)
    }

    @Test fun onlyWhatCanBeSeen() {
        assertNotNull(Visibility.sight(ship(14.5, 200.0, 40.0), beach, now))
        assertNull(Visibility.sight(ship(15.5, 200.0, 40.0), beach.copy(height = 150.0), now))
        // Below the horizon from a beach, but in view from a cliff.
        assertNull(Visibility.sight(ship(14.0, 40.0, 4.0), beach, now))
        assertNotNull(Visibility.sight(ship(14.0, 40.0, 4.0), beach.copy(height = 150.0), now))
        // The range is the straight line to the plane, height included.
        assertNotNull(Visibility.sight(plane(17.0, 10_000.0), beach, now))
        assertNull(Visibility.sight(plane(18.0, 10_000.0), beach, now))
        // Too small to make out at that distance.
        assertNull(Visibility.sight(plane(10.0, 1_000.0, size = 11.0), beach, now))
        assertNotNull(Visibility.sight(plane(6.0, 1_000.0, size = 11.0), beach, now))
        assertNull(Visibility.sight(plane(10.0, 3_000.0, age = 61_000), beach, now))
    }

    @Test fun carriesMovingTargetsForward() {
        // 19 km west, flying east at 200 m/s for 10 seconds.
        val s = Visibility.sight(plane(19.0, 1_040.0, age = 10_000), beach, now)!!
        assertEquals(1_000.0, s.altitude!!, 0.1)
        assertEquals(17_028.0, s.distance, 15.0)
        assertEquals(270.0, s.azimuth, 0.2)
    }

    @Test fun labelText() {
        Locale.setDefault(Locale.US)
        val s = Visibility.sight(plane(15.0, 10_040.0), beach, now)!!
        assertEquals(listOf("A320", "London LHR → New York JFK", "18.0 km away · altitude 10,000 m"), Labels.lines(s, Route("London LHR", "New York JFK")))
        assertEquals("Route unknown", Labels.lines(s, null)[1])
    }

    @Test fun sharesOnlyARoughPositionInAnyLanguage() {
        Locale.setDefault(Locale.GERMANY)
        assertEquals("51.95", coordinate(51.954321))
        Locale.setDefault(Locale.US)
    }
}
