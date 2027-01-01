package com.xadar.app.ui

import com.xadar.app.data.Kind
import com.xadar.app.geo.Projection
import com.xadar.app.geo.Vec3
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

data class Box(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width get() = right - left
    val height get() = bottom - top
    val centerX get() = (left + right) / 2
    val centerY get() = (top + bottom) / 2

    fun overlaps(o: Box) = left < o.right && o.left < right && top < o.bottom && o.top < bottom
    fun contains(o: Box) = o.left >= left && o.right <= right && o.top >= top && o.bottom <= bottom
}

class OverlayItem(
    val id: String,
    val kind: Kind,
    /** Direction to the target; see [com.xadar.app.geo.CameraPose.toCamera]. */
    val camera: Vec3,
    val distance: Double,
    /** How wide it looks, in radians. */
    val apparentWidth: Double,
    val labelWidth: Float,
    val labelHeight: Float,
)

sealed interface Mark {
    val id: String
    val x: Float
    val y: Float
    /** Null when there was no free room for the text. */
    val label: Box?

    data class Circle(
        override val id: String,
        override val x: Float,
        override val y: Float,
        val radius: Float,
        override val label: Box?,
    ) : Mark

    /** ([dx], [dy]) is the unit direction the arrow points, y down. */
    data class Arrow(
        override val id: String,
        override val x: Float,
        override val y: Float,
        val dx: Float,
        val dy: Float,
        override val label: Box?,
    ) : Mark
}

/** Decides where every circle, arrow and text goes, keeping texts from covering each other. */
class OverlayLayout {
    /** Where each label sat last frame; reusing the spot stops labels from hopping about. */
    private var lastSlot = HashMap<String, Int>()

    /**
     * @param items nearest first; when room runs out the farthest lose their text.
     * @param safe the part of the view not covered by system bars or controls.
     * @param dp pixels per density-independent pixel.
     */
    fun place(items: List<OverlayItem>, width: Float, height: Float, safe: Box, focalPx: Double, up: Vec3, dp: Float): List<Mark> {
        val taken = ArrayList<Box>()
        val slots = HashMap<String, Int>()
        val marks = ArrayList<Mark>(items.size)

        class Spot(val x: Float, val y: Float, val r: Float)
        val spots = HashMap<String, Spot>()
        for (item in items) {
            val p = Projection.project(item.camera, focalPx) ?: continue
            val x = width / 2 + p.first.toFloat()
            val y = height / 2 + p.second.toFloat()
            if (x !in 0f..width || y !in 0f..height) continue
            val r = radius(item.apparentWidth * focalPx, item.distance, dp).coerceAtMost(min(width, height) * 0.45f)
            spots[item.id] = Spot(x, y, r)
            // Keep texts off the middle of every circle, where the object itself is.
            val core = min(r, 14 * dp)
            taken += Box(x - core, y - core, x + core, y + core)
        }

        val m = ARROW * dp
        val edge = Box(safe.left + m, safe.top + m, safe.right - m, safe.bottom - m)
        var labelled = 0
        // Circles and arrows share one queue, so the nearest plane and ship always get their text.
        for (item in takeTurns(items)) {
            val spot = spots[item.id]
            if (spot != null) {
                val options = aroundCircle(spot.x, spot.y, spot.r, item.labelWidth, item.labelHeight, 6 * dp)
                marks += Mark.Circle(item.id, spot.x, spot.y, spot.r, choose(item.id, options, safe, taken, slots))
                continue
            }
            val (dx, dy) = Projection.turnDirection(item.camera, up).let { it.first.toFloat() to it.second.toFloat() }
            val (x, y) = onEdge(edge, dx, dy)
            var ax = x
            var ay = y
            var label: Box? = null
            if (labelled < MAX_ARROW_LABELS) {
                val sideways = x <= edge.left + 1 || x >= edge.right - 1
                val starts = arrowSpots(edge, x, y, sideways, item, dp)
                val gap = m + 2 * dp
                val options = starts.map { (sx, sy) -> besideArrow(edge, sx, sy, sideways, item, gap) }
                val index = pickIndex(item.id, options, safe, taken)
                if (index >= 0) {
                    slots[item.id] = index
                    label = options[index]
                    ax = starts[index].first
                    ay = starts[index].second
                    taken += label
                    labelled++
                }
            }
            taken += Box(ax - m, ay - m, ax + m, ay + m)
            marks += Mark.Arrow(item.id, ax, ay, dx, dy, label)
        }
        lastSlot = slots
        return marks
    }

    private fun choose(id: String, options: List<Box>, safe: Box, taken: MutableList<Box>, slots: HashMap<String, Int>): Box? {
        val i = pickIndex(id, options, safe, taken)
        if (i < 0) return null
        slots[id] = i
        return options[i].also { taken += it }
    }

    private fun pickIndex(id: String, options: List<Box>, safe: Box, taken: List<Box>): Int {
        fun free(b: Box) = safe.contains(b) && taken.none { it.overlaps(b) }
        val last = lastSlot[id]
        if (last != null && last < options.size && free(options[last])) return last
        return options.indexOfFirst(::free)
    }

    companion object {
        /** Half the space an arrow occupies, in dp. */
        const val ARROW = 16f
        const val MAX_ARROW_LABELS = 8
        private const val FAR_RADIUS = 8f
        private const val NEAR_RADIUS = 18f
        private const val NEAR = 500.0
        private const val FAR = 20_000.0

        /**
         * Circle radius in pixels: a little larger than the object looks on screen. Most planes are
         * only dots, so there is a smallest size, which itself grows as the object gets nearer.
         */
        fun radius(widthPx: Double, distance: Double, dp: Float): Float {
            val t = ln(distance.coerceIn(NEAR, FAR) / NEAR) / ln(FAR / NEAR)
            val least = (NEAR_RADIUS + (FAR_RADIUS - NEAR_RADIUS) * t) * dp
            return max(widthPx / 2 * 1.2 + 3 * dp, least).toFloat()
        }

        /** Nearest plane, nearest ship, next plane and so on, so a busy port cannot hide the sky. */
        private fun takeTurns(items: List<OverlayItem>): List<OverlayItem> {
            val seen = HashMap<Kind, Int>()
            return items.map { item -> item to seen.merge(item.kind, 1, Int::plus)!! }
                .sortedBy { it.second }
                .map { it.first }
        }

        /** Where a ray from the middle of [b] leaves it. */
        fun onEdge(b: Box, dx: Float, dy: Float): Pair<Float, Float> {
            val tx = if (abs(dx) < 1e-6f) Float.MAX_VALUE else b.width / 2 / abs(dx)
            val ty = if (abs(dy) < 1e-6f) Float.MAX_VALUE else b.height / 2 / abs(dy)
            val t = min(tx, ty)
            return b.centerX + dx * t to b.centerY + dy * t
        }

        private fun aroundCircle(x: Float, y: Float, r: Float, w: Float, h: Float, gap: Float): List<Box> {
            val out = ArrayList<Box>(16)
            // Beside, under and over the circle, then the same a little farther out.
            for (step in 0..3) {
                val d = r + gap + step * h * 0.75f
                out += Box(x + d, y - h / 2, x + d + w, y + h / 2)
                out += Box(x - d - w, y - h / 2, x - d, y + h / 2)
                out += Box(x - w / 2, y + d, x + w / 2, y + d + h)
                out += Box(x - w / 2, y - d - h, x + w / 2, y - d)
            }
            return out
        }

        /** The arrow's own place first, then steps either way along the same edge. */
        private fun arrowSpots(edge: Box, x: Float, y: Float, sideways: Boolean, item: OverlayItem, dp: Float): List<Pair<Float, Float>> {
            val step = (if (sideways) item.labelHeight else item.labelWidth) / 2 + 3 * dp
            return (0..12).map { i ->
                val shift = (if (i % 2 == 1) 1 else -1) * ((i + 1) / 2) * step
                if (sideways) x to (y + shift).coerceIn(edge.top, edge.bottom)
                else (x + shift).coerceIn(edge.left, edge.right) to y
            }
        }

        private fun besideArrow(edge: Box, x: Float, y: Float, sideways: Boolean, item: OverlayItem, gap: Float): Box {
            val w = item.labelWidth
            val h = item.labelHeight
            return if (sideways) {
                val top = (y - h / 2).coerceIn(edge.top, maxOf(edge.top, edge.bottom - h))
                if (x < edge.centerX) Box(x + gap, top, x + gap + w, top + h) else Box(x - gap - w, top, x - gap, top + h)
            } else {
                val left = (x - w / 2).coerceIn(edge.left, maxOf(edge.left, edge.right - w))
                if (y < edge.centerY) Box(left, y + gap, left + w, y + gap + h) else Box(left, y - gap - h, left + w, y - gap)
            }
        }
    }
}
