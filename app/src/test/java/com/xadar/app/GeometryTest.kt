package com.xadar.app

import com.xadar.app.geo.CameraPose
import com.xadar.app.geo.Geo
import com.xadar.app.geo.Lens
import com.xadar.app.geo.Projection
import com.xadar.app.geo.Quaternion
import com.xadar.app.geo.Vec3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class GeometryTest {
    /** Device-to-world matrix from where the device's x, y and z axes point (east, north, up). */
    private fun axes(x: Vec3, y: Vec3, z: Vec3) = doubleArrayOf(x.x, y.x, z.x, x.y, y.y, z.y, x.z, y.z, z.z)

    private val east = Vec3(1.0, 0.0, 0.0)
    private val west = Vec3(-1.0, 0.0, 0.0)
    private val south = Vec3(0.0, -1.0, 0.0)
    private val up = Vec3(0.0, 0.0, 1.0)
    private val down = Vec3(0.0, 0.0, -1.0)

    private fun assertVec(e: Vec3, a: Vec3) {
        assertEquals(e.x, a.x, 1e-9); assertEquals(e.y, a.y, 1e-9); assertEquals(e.z, a.z, 1e-9)
    }

    /** Upright phone, rear camera facing north: screen faces south. */
    @Test fun portraitFacingNorth() {
        val pose = CameraPose(axes(east, up, south), 0)
        assertVec(Vec3(0.0, 0.0, 1.0), pose.toCamera(Geo.direction(0.0, 0.0)))
        assertVec(Vec3(1.0, 0.0, 0.0), pose.toCamera(Geo.direction(90.0, 0.0)))
        assertVec(Vec3(0.0, 1.0, 0.0), pose.toCamera(up))
        assertTrue(pose.toCamera(Geo.direction(180.0, 0.0)).z < -0.99)
    }

    /** Turned counter-clockwise, Android reports 90: the phone's top points left, its right side up. */
    @Test fun landscapeFacingNorth() {
        val left = CameraPose(axes(up, west, south), 90)
        assertVec(Vec3(1.0, 0.0, 0.0), left.toCamera(east))
        assertVec(Vec3(0.0, 1.0, 0.0), left.toCamera(up))
        val right = CameraPose(axes(down, east, south), 270)
        assertVec(Vec3(1.0, 0.0, 0.0), right.toCamera(east))
        assertVec(Vec3(0.0, 1.0, 0.0), right.toCamera(up))
    }

    /** 90 degrees about x stands a phone lying flat with its top north upright, camera north. */
    @Test fun quaternionMatrixIsDeviceToWorld() {
        val q = Quaternion(cos(PI / 4), sin(PI / 4), 0.0, 0.0)
        assertVec(Vec3(0.0, 0.0, 1.0), CameraPose(q.toMatrix(), 0).toCamera(Geo.direction(0.0, 0.0)))
        val negated = Quaternion(-q.w, -q.x, -q.y, -q.z)
        assertEquals(0.0, q.angleTo(q.towards(negated, 0.5)), 1e-6)
    }

    @Test fun distancesAndBearings() {
        // London Heathrow to New York JFK: about 5,540 km, leaving at about 288 degrees.
        assertEquals(5_540_000.0, Geo.groundDistance(51.4706, -0.4619, 40.6398, -73.7789), 15_000.0)
        assertEquals(288.0, Geo.bearing(51.4706, -0.4619, 40.6398, -73.7789), 1.0)
        val (lat, lon) = Geo.move(60.0, 179.9, 90.0, 20_000.0)
        assertEquals(20_000.0, Geo.groundDistance(60.0, 179.9, lat, lon), 1.0)
        assertTrue(lon < -179.0)
    }

    @Test fun horizon() {
        // From 2 m the sea horizon is a little over 5 km away.
        assertEquals(0.0, Geo.hiddenHeight(5_000.0, 2.0), 1e-9)
        assertTrue(Geo.hiddenHeight(35_000.0, 2.0) in 55.0..65.0)
        assertEquals(20.0, Geo.hiddenHeight(Geo.maxVisibleDistance(2.0, 20.0), 2.0), 1e-6)
        assertEquals(45.0, Geo.elevation(10_000.0, 0.0, 10_000.0), 0.1)
    }

    @Test fun lensFillsTheView() {
        val lens = Lens(5.0, 8.0, 6.0, 16.0 / 9.0, 90)
        // Tall phone: the picture is cropped at the sides, so its length matches the height.
        assertEquals(5.0 / 8.0 * 2400, lens.focalPx(1080.0, 2400.0, 0), 1e-6)
        assertEquals(5.0 / 8.0 * 2400, lens.focalPx(2400.0, 1080.0, 90), 1e-6)
        // Squarer than the picture: cropped at the top and bottom instead.
        assertEquals(5.0 / 8.0 * 1500 * 16 / 9, lens.focalPx(1500.0, 2000.0, 0), 1e-6)
    }

    @Test fun projection() {
        val (x, y) = Projection.project(Vec3(0.1, 0.2, 1.0), 1000.0)!!
        assertEquals(100.0, x, 1e-9)
        assertEquals(-200.0, y, 1e-9)
        assertNull(Projection.project(Vec3(0.0, 0.0, -1.0), 1000.0))
    }

    @Test fun arrowPointsTheWayToTurn() {
        val pose = CameraPose(axes(east, up, south), 0)
        val upInView = pose.toCamera(up)
        fun turn(az: Double, el: Double) = Projection.turnDirection(pose.toCamera(Geo.direction(az, el)), upInView)
        assertTrue(turn(90.0, 0.0).first > 0.99)
        assertTrue(turn(270.0, 0.0).first < -0.99)
        assertTrue(turn(0.0, 60.0).second < -0.99)
        // Behind and high up: turn round rather than bend over backwards.
        assertTrue(turn(170.0, 30.0).first > 0.99)
        assertTrue(turn(190.0, 30.0).first < -0.99)
    }

    @Test fun arrowFollowsRoll() {
        // Phone held sideways while the screen stays in portrait: up is to the right on screen.
        val pose = CameraPose(axes(up, west, south), 0)
        val (dx, dy) = Projection.turnDirection(pose.toCamera(Geo.direction(0.0, 60.0)), pose.toCamera(up))
        assertTrue(dx > 0.99 && kotlin.math.abs(dy) < 0.01)
    }
}
