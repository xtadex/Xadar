package com.xadar.app.ui

import kotlin.math.exp

/**
 * Softens what [OverlayLayout] decides frame by frame: markers and texts fade in and out instead of
 * popping, and a text that is given another spot glides there. Markers themselves are never delayed,
 * so they stay on their plane or ship.
 */
class MarkFader {
    private class Item(var drawn: Drawn) {
        var alpha = 0f
        var labelAlpha = 0f
        /** Where the text sits, seen from the marker; the last place while it fades out. */
        var label: Box? = null
    }

    private val items = LinkedHashMap<String, Item>()

    /** [now] is nearest first, and so is the answer, with what is fading out at the end. */
    fun step(now: List<Drawn>, seconds: Float): List<Drawn> {
        val change = (seconds / FADE).coerceIn(0f, 1f)
        val glide = 1 - exp(-GLIDE * seconds.coerceAtLeast(0f))
        fun toward(value: Float, on: Boolean) = (if (on) value + change else value - change).coerceIn(0f, 1f)

        val present = LinkedHashMap<String, Item>()
        for (d in now) {
            val key = key(d.mark)
            val item = items[key] ?: Item(d)
            item.drawn = d
            item.alpha = toward(item.alpha, true)
            val goal = d.mark.label?.moved(-d.mark.x, -d.mark.y)
            val from = item.label
            if (goal != null) item.label = if (from == null || item.labelAlpha == 0f) goal else from.toward(goal, glide)
            item.labelAlpha = toward(item.labelAlpha, goal != null)
            present[key] = item
        }
        val leaving = items.filterKeys { it !in present }.filterValues {
            it.alpha = toward(it.alpha, false)
            it.alpha > 0f
        }
        items.clear()
        items.putAll(present)
        items.putAll(leaving)
        return items.map { (key, item) ->
            val m = item.drawn.mark
            val box = if (item.labelAlpha > 0f) item.label?.moved(m.x, m.y) else null
            Drawn(
                mark = when (m) {
                    is Mark.Circle -> m.copy(label = box)
                    is Mark.Arrow -> m.copy(label = box)
                },
                kind = item.drawn.kind, lines = item.drawn.lines, search = item.drawn.search,
                alpha = smooth(item.alpha), labelAlpha = smooth(item.alpha) * smooth(item.labelAlpha),
                leaving = key !in present,
            )
        }
    }

    /** An arrow turning into a circle is a change of marker: one fades out as the other fades in. */
    private fun key(m: Mark) = (if (m is Mark.Circle) "c" else "a") + m.id

    private fun smooth(t: Float) = t * t * (3 - 2 * t)

    private fun Box.moved(dx: Float, dy: Float) = Box(left + dx, top + dy, right + dx, bottom + dy)

    private fun Box.toward(o: Box, part: Float) = Box(
        left + (o.left - left) * part, top + (o.top - top) * part,
        right + (o.right - right) * part, bottom + (o.bottom - bottom) * part,
    )

    private companion object {
        /** Seconds from nothing to fully shown. */
        const val FADE = 0.35f
        const val GLIDE = 11f
    }
}
