package com.xadar.app

import com.xadar.app.data.Kind
import com.xadar.app.ui.Box
import com.xadar.app.ui.Drawn
import com.xadar.app.ui.Mark
import com.xadar.app.ui.MarkFader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkFaderTest {
    private val frame = 1 / 60f

    private fun circle(x: Float, label: Box?) = Drawn(Mark.Circle("a", x, 100f, 20f, label), Kind.PLANE, listOf("A"), "A")

    private fun MarkFader.run(frames: Int, d: List<Drawn>): List<Drawn> {
        var out = emptyList<Drawn>()
        repeat(frames) { out = step(d, frame) }
        return out
    }

    @Test fun fadesInAndOut() {
        val f = MarkFader()
        val d = listOf(circle(100f, Box(0f, 0f, 50f, 20f)))
        assertTrue(f.step(d, frame).single().alpha < 0.1f)
        assertEquals(1f, f.run(60, d).single().alpha, 0f)
        val going = f.step(emptyList(), frame).single()
        assertTrue(going.leaving && going.alpha > 0.9f)
        assertTrue(f.run(60, emptyList()).isEmpty())
    }

    @Test fun textGlidesButTheMarkerDoesNotLag() {
        val f = MarkFader()
        f.run(60, listOf(circle(100f, Box(0f, 0f, 50f, 20f))))
        // The marker moves 30 px and its text gets a spot 200 px further right.
        val to = listOf(circle(130f, Box(230f, 0f, 280f, 20f)))
        val first = f.step(to, frame).single().mark as Mark.Circle
        assertEquals(130f, first.x, 0f)
        assertTrue(first.label!!.left in 30f..90f)
        assertEquals(230f, f.run(90, to).single().mark.label!!.left, 0.5f)
    }

    @Test fun textWithoutRoomFadesOut() {
        val f = MarkFader()
        f.run(60, listOf(circle(100f, Box(0f, 0f, 50f, 20f))))
        val next = f.step(listOf(circle(100f, null)), frame).single()
        assertNotNull(next.mark.label)
        assertTrue(next.labelAlpha < 1f && next.alpha == 1f)
        assertEquals(null, f.run(60, listOf(circle(100f, null))).single().mark.label)
    }
}
