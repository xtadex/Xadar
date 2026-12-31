package com.xadar.app

import com.xadar.app.data.Kind
import com.xadar.app.data.Limits
import com.xadar.app.data.Observer
import com.xadar.app.data.Target
import com.xadar.app.data.Visibility
import com.xadar.app.geo.CameraPose
import com.xadar.app.geo.Geo
import com.xadar.app.sky.Celestial
import com.xadar.app.sky.SkyCatalog
import com.xadar.app.sky.SkyDome
import com.xadar.app.ui.SkyPainter
import com.xadar.app.ui.SkyPicture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.Instant

class SkyTest {
    private val bundled = SkyCatalog.parse(File("src/main/assets/${SkyCatalog.ASSET}").readText())

    @Test fun julianDateAndSiderealTime() {
        assertEquals(2_451_545.0, Celestial.julianDate(Instant.parse("2000-01-01T12:00:00Z")), 1e-9)
        // Meeus, example 12.b: 8h 34m 57.0896s.
        val gmst = Celestial.gmst(Celestial.julianDate(Instant.parse("1987-04-10T19:21:00Z")))
        assertEquals(128.7378734, gmst, 1e-5)
        assertEquals(gmst - 77 + 0.0, Celestial.localSiderealTime(gmst, -77.0), 1e-9)
        assertEquals(350.0, Celestial.hourAngle(10.0, 20.0), 1e-9)
    }

    /** Meeus, example 13.b: Venus from Washington. He counts azimuth from the south. */
    @Test fun horizontalCoordinates() {
        val h = Celestial.toHorizontal(347.3193375, -6.719892, 38.921389, -77.065556, Instant.parse("1987-04-10T19:21:00Z"))
        assertEquals(68.0337 + 180, h.azimuth, 0.01)
        assertEquals(15.1249, h.altitude, 0.01)
    }

    /** Meeus, example 21.b: theta Persei, without its own motion, to 2028 November 13.19. */
    @Test fun precession() {
        val p = Celestial.precess(41.054063, 49.227750, Instant.parse("2028-11-13T04:33:36Z"))
        assertEquals(41.547214, p.ra, 1e-4)
        assertEquals(49.348483, p.dec, 1e-4)
    }

    @Test fun poleStarMarksNorthAndLatitude() {
        val polaris = bundled.stars.first { it.id == 11767 }
        for (hour in 0..23 step 6) {
            val h = Celestial.toHorizontal(polaris.ra, polaris.dec, 52.0, 21.0, Instant.parse("2026-12-31T00:00:00Z").plusSeconds(hour * 3600L))
            assertEquals(52.0, h.altitude, 0.8)
            assertTrue(h.azimuth < 1.5 || h.azimuth > 358.5)
        }
    }

    @Test fun bundledCatalogIsComplete() {
        assertEquals(88, bundled.constellations.size)
        assertTrue(bundled.stars.size > 4_500)
        for (catalog in listOf(bundled, SkyCatalog.SAMPLE)) {
            val ids = catalog.stars.map { it.id }.toSet()
            assertEquals(ids.size, catalog.stars.size)
            for (c in catalog.constellations) {
                assertTrue(c.name, c.starIdPairs.isNotEmpty() && c.starIdPairs.all { it.first in ids && it.second in ids })
            }
        }
        val known = bundled.stars.associateBy { it.id }
        for (s in SkyCatalog.SAMPLE.stars) assertEquals(s, known[s.id])
    }

    /** Orion is due south from Warsaw around 23:00 UTC at the end of December, and set at noon. */
    @Test fun skyDomeCullsBelowTheHorizon() {
        val night = Instant.parse("2026-12-31T21:30:00Z")
        val dome = SkyDome(SkyCatalog.SAMPLE, night)
        val up = dome.at(52.23, 21.01, night, 6.0, true)
        assertTrue(up.stars.any { it.star.name == "Betelgeuse" } && up.names.any { it.text == "Orion" })
        assertTrue(up.stars.all { it.direction.z >= 0 })
        assertEquals(17, up.lines.size)
        val noon = dome.at(52.23, 21.01, Instant.parse("2026-12-31T11:00:00Z"), 6.0, true)
        assertTrue(noon.stars.none { it.star.name == "Rigel" } && noon.names.none { it.text == "Orion" })
        assertEquals(7, noon.lines.size)
        val bright = dome.at(52.23, 21.01, night, 1.0, false)
        assertEquals(setOf("Rigel", "Betelgeuse"), bright.stars.map { it.star.name }.toSet())
        assertTrue(bright.lines.isEmpty())
    }

    /** A star and a plane in the same direction must land on the same pixel, whatever the compass error. */
    @Test fun starsUseTheSameProjectionAsPlanes() {
        val night = Instant.parse("2026-12-31T21:30:00Z")
        val sky = SkyDome(SkyCatalog.SAMPLE, night).at(52.23, 21.01, night, 6.0, true)
        val rigel = sky.stars.first { it.star.name == "Rigel" }
        val v = rigel.direction
        val azimuth = (Math.toDegrees(kotlin.math.atan2(v.x, v.y)) + 360) % 360
        val elevation = Math.toDegrees(kotlin.math.asin(v.z))
        val turn = 6.5
        // An upright phone looking a few degrees beside the star.
        val a = Math.toRadians(azimuth - turn - 4)
        val sin = kotlin.math.sin(a)
        val cos = kotlin.math.cos(a)
        val pose = CameraPose(doubleArrayOf(cos, 0.0, -sin, -sin, 0.0, -cos, 0.0, 1.0, 0.0), 0)
        val plane = com.xadar.app.geo.Projection.project(pose.toCamera(Geo.direction(azimuth - turn, elevation)), 1500.0)!!
        val dot = SkyPicture.of(sky, pose, turn, 1500.0, 1080f, 2400f).stars.first { it.name == "Rigel" }
        assertEquals(540 + plane.first, dot.x.toDouble(), 0.01)
        assertEquals(1200 + plane.second, dot.y.toDouble(), 0.01)
        assertTrue(dot.x > 540 && dot.y < 1200)
    }

    @Test fun brighterStarsAreBigger() {
        assertTrue(SkyPainter.radius(-1.44) > SkyPainter.radius(2.0))
        assertTrue(SkyPainter.radius(2.0) > SkyPainter.radius(5.0))
    }

    @Test fun chosenRangeReplacesTheDefault() {
        val o = Observer(52.0, 4.0, 2.0, 0.0)
        val (lat, lon) = Geo.move(o.lat, o.lon, 270.0, 30_000.0)
        val plane = Target("p", Kind.PLANE, "A320", null, lat, lon, 0, 0.0, null, 10_000.0, size = 38.0)
        assertNull(Visibility.sight(plane, o, 0))
        assertNull(Visibility.sight(plane, o, 0, Limits(planeRange = 40_000.0)))
        assertNotNull(Visibility.sight(plane, o, 0, Limits(planeRange = 40_000.0, minAngle = 0.0)))
    }
}
