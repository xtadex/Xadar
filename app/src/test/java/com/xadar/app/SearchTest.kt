package com.xadar.app

import com.xadar.app.data.Kind
import com.xadar.app.data.Target
import com.xadar.app.ui.Box
import com.xadar.app.ui.Drawn
import com.xadar.app.ui.Mark
import com.xadar.app.ui.Search
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SearchTest {
    private fun target(kind: Kind, name: String?) =
        Target("id", kind, "Boeing 737-800", name, 0.0, 0.0, 0L, 0.0, null, null, size = 40.0)

    private fun circle(id: String, x: Float, y: Float, label: Box? = null) =
        Drawn(Mark.Circle(id, x, y, 20f, label), Kind.PLANE, emptyList(), id)

    @Test fun searchesForTheName() {
        assertEquals("KLM39Y flight", Search.words(target(Kind.PLANE, "KLM39Y")))
        assertEquals("YM RESPECT ship", Search.words(target(Kind.SHIP, "YM RESPECT")))
        assertEquals("Boeing 737-800", Search.words(target(Kind.PLANE, null)))
    }

    @Test fun findsWhatWasTapped() {
        val near = circle("near", 100f, 100f, Box(300f, 300f, 500f, 400f))
        val far = circle("far", 160f, 100f)
        val under = circle("under", 400f, 350f)
        val arrow = Drawn(Mark.Arrow("arrow", 1000f, 800f, 1f, 0f, null), Kind.SHIP, emptyList(), "arrow")
        val all = listOf(near, far, under, arrow)
        fun at(x: Float, y: Float) = Search.marker(all, x, y, 50f)?.search
        assertEquals("near", at(110f, 100f))
        assertEquals("far", at(150f, 100f))
        assertEquals("near", at(400f, 350f)) // the text covers the circle under it
        assertEquals("arrow", at(970f, 810f))
        assertNull(at(700f, 1500f))
    }
}
