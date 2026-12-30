package com.xadar.app

import com.xadar.app.data.Kind
import com.xadar.app.geo.Vec3
import com.xadar.app.ui.Box
import com.xadar.app.ui.Mark
import com.xadar.app.ui.OverlayItem
import com.xadar.app.ui.OverlayLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class OverlayLayoutTest {
    private val safe = Box(0f, 100f, 1080f, 2250f)
    private val up = Vec3(0.0, 1.0, 0.0)

    private fun item(id: String, x: Double, y: Double, z: Double, km: Double = 10.0, kind: Kind = Kind.PLANE) =
        OverlayItem(id, kind, Vec3(x, y, z), km * 1000, 0.004, 500f, 150f)

    private fun place(items: List<OverlayItem>, layout: OverlayLayout = OverlayLayout()) =
        layout.place(items, 1080f, 2400f, safe, 1700.0, up, 2.75f)

    @Test fun circleInViewArrowOutside() {
        val m = place(listOf(item("a", 0.0, 0.0, 1.0), item("b", 0.9, 0.0, 0.1), item("c", 0.0, 0.0, -1.0)))
        val a = m.first { it.id == "a" } as Mark.Circle
        assertEquals(540f, a.x, 0.1f)
        assertEquals(1200f, a.y, 0.1f)
        assertNotNull(a.label)
        val b = m.first { it.id == "b" } as Mark.Arrow
        assertTrue(b.dx > 0.99f && b.x > 1000f)
        assertNotNull(b.label)
        assertTrue(m.first { it.id == "c" } is Mark.Arrow)
    }

    @Test fun nearbyShipsDoNotCrowdOutPlanes() {
        val ships = (0 until 20).map { item("s$it", 1.0, 0.0, -0.2, 0.1 * it, Kind.SHIP) }
        val m = place(ships + item("p", 1.0, 0.0, -0.2, 40.0))
        assertNotNull(m.first { it.id == "p" }.label)
        assertNotNull(m.first { it.id == "s0" }.label)

        val inView = (0 until 20).map { item("s$it", 0.01 * it, 0.0, 1.0, 0.1 * it, Kind.SHIP) }
        assertNotNull(place(inView + item("p", 0.05, 0.02, 1.0, 40.0)).first { it.id == "p" }.label)
    }

    @Test fun circleIsALittleBiggerThanTheObject() {
        // A 180 m ship across the view, from 15 km down to 1 km.
        val km = listOf(1.0, 2.0, 5.0, 10.0, 15.0)
        val widths = km.map { 0.18 / it * 1700 }
        val radii = km.mapIndexed { i, d -> OverlayLayout.radius(widths[i], d * 1000, 2.75f) }
        radii.forEachIndexed { i, x -> assertTrue(x > widths[i] / 2) }
        assertTrue(radii[0] < widths[0] / 2 * 1.3)
        assertEquals(radii.sortedDescending(), radii)
        // A plane that is only a dot still gets a circle, larger when near.
        assertEquals(8 * 2.75f, OverlayLayout.radius(0.0, 20_000.0, 2.75f), 0.01f)
        assertEquals(18 * 2.75f, OverlayLayout.radius(0.0, 500.0, 2.75f), 0.01f)
    }

    @Test fun nearestPlaneOutsideGetsTextBeforeShipsInView() {
        val ships = (0 until 25).map { item("s$it", -0.3 + 0.025 * it, 0.0, 1.0, 0.1 * it, Kind.SHIP) }
        assertNotNull(place(ships + item("p", -1.0, 0.05, -0.2, 12.0)).first { it.id == "p" }.label)
    }

    @Test fun textsNeverOverlapOrLeaveTheSafeArea() {
        val random = Random(7)
        repeat(300) {
            val items = (0 until 40).map {
                item("i$it", random.nextDouble(-1.0, 1.0), random.nextDouble(-1.0, 1.0), random.nextDouble(-1.0, 1.0), it + 1.0)
            }
            val labels = place(items).mapNotNull { it.label }
            assertTrue(labels.isNotEmpty())
            labels.forEachIndexed { i, a ->
                assertTrue("$a", safe.contains(a))
                for (b in labels.drop(i + 1)) assertTrue("$a $b", !a.overlaps(b))
            }
        }
    }
}
