package com.xadar.app.ui

import android.graphics.Canvas
import android.graphics.Paint
import com.xadar.app.geo.CameraPose
import com.xadar.app.geo.Projection
import com.xadar.app.geo.Vec3
import com.xadar.app.settings.Settings
import com.xadar.app.sky.SkyView
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/** The part of the sky on screen in one frame, in view pixels. */
class SkyPicture(val stars: List<Dot>, val lines: List<Segment>, val names: List<Text>) {
    class Dot(val x: Float, val y: Float, val mag: Double, val name: String?)
    class Segment(val x1: Float, val y1: Float, val x2: Float, val y2: Float)
    class Text(val x: Float, val y: Float, val text: String)

    companion object {
        val EMPTY = SkyPicture(emptyList(), emptyList(), emptyList())

        /** [turn] is how far the sensor's north is turned from true north, as for planes and ships. */
        fun of(sky: SkyView, pose: CameraPose, turn: Double, focalPx: Double, width: Float, height: Float): SkyPicture {
            val c = cos(Math.toRadians(turn))
            val s = sin(Math.toRadians(turn))
            fun turned(v: Vec3) = Vec3(v.x * c - v.y * s, v.y * c + v.x * s, v.z)

            // Most of the sky is out of view, and one product with the viewing direction tells.
            val ahead = Vec3(
                pose.toCamera(Vec3(1.0, 0.0, 0.0)).z,
                pose.toCamera(Vec3(0.0, 1.0, 0.0)).z,
                pose.toCamera(Vec3(0.0, 0.0, 1.0)).z,
            )
            val corner = hypot(width, height) / 2 + MARGIN
            val edge = focalPx / sqrt(focalPx * focalPx + corner * corner)

            fun onView(direction: Vec3, anywhere: Boolean = false): Pair<Float, Float>? {
                val v = turned(direction)
                if (!anywhere && v.x * ahead.x + v.y * ahead.y + v.z * ahead.z < edge) return null
                val p = Projection.project(pose.toCamera(v), focalPx) ?: return null
                return width / 2 + p.first.toFloat() to height / 2 + p.second.toFloat()
            }
            return SkyPicture(
                stars = sky.stars.mapNotNull { onView(it.direction)?.let { (x, y) -> Dot(x, y, it.star.mag, it.star.name) } },
                lines = sky.lines.mapNotNull {
                    // One end may be off screen, so the ends are only required to be ahead.
                    val a = onView(it.from, anywhere = true)
                    val b = onView(it.to, anywhere = true)
                    if (a == null || b == null) null else Segment(a.first, a.second, b.first, b.second)
                },
                names = sky.names.mapNotNull { onView(it.direction)?.let { (x, y) -> Text(x, y, it.text) } },
            )
        }

        private const val MARGIN = 40f
    }
}

/** Draws stars, constellation lines and names, under the plane and ship markers. */
class SkyPainter(private val dp: Float, fontScale: Float) {
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Tima.WHITE_SMOKE }
    private val shade = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Tima.ONYX; alpha = 0x80 }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Tima.ACCENT_HI
        strokeWidth = 1.5f * dp
        strokeCap = Paint.Cap.ROUND
    }
    private val lineShade = Paint(shade).apply { strokeWidth = 3.5f * dp; strokeCap = Paint.Cap.ROUND }
    private val figure = text(13 * dp * fontScale, Tima.WHITE_SMOKE).apply {
        textAlign = Paint.Align.CENTER
        letterSpacing = 0.04f
        isFakeBoldText = true
    }
    private val star = text(11 * dp * fontScale, Tima.SILVER_2)

    private fun text(size: Float, ink: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ink
        textSize = size
        setShadowLayer(3 * dp, 0f, 0f, Tima.ONYX)
    }

    fun draw(canvas: Canvas, sky: SkyPicture, settings: Settings, alpha: Float) {
        if (alpha <= 0f) return
        val whole = if (alpha < 1f) canvas.saveLayerAlpha(null, (alpha * 255).toInt()) else canvas.save()
        draw(canvas, sky, settings)
        canvas.restoreToCount(whole)
    }

    private fun draw(canvas: Canvas, sky: SkyPicture, settings: Settings) {
        for (l in sky.lines) canvas.drawLine(l.x1, l.y1, l.x2, l.y2, lineShade)
        for (l in sky.lines) canvas.drawLine(l.x1, l.y1, l.x2, l.y2, line)
        for (s in sky.stars) {
            val r = radius(s.mag) * dp
            canvas.drawCircle(s.x, s.y, r + dp, shade)
            canvas.drawCircle(s.x, s.y, r, dot)
        }
        if (settings.starNames) for (s in sky.stars) {
            if (s.name != null && s.mag <= NAMED) canvas.drawText(s.name, s.x + radius(s.mag) * dp + 5 * dp, s.y + 4 * dp, star)
        }
        if (settings.constellationNames) for (n in sky.names) canvas.drawText(n.text, n.x, n.y, figure)
    }

    /** What to look up for a tap at ([x], [y]): the closest named star or constellation name within [reach], or null. */
    fun search(sky: SkyPicture, settings: Settings, x: Float, y: Float, reach: Float): String? {
        fun off(left: Float, top: Float, right: Float, bottom: Float) =
            hypot(x - x.coerceIn(left, right), y - y.coerceIn(top, bottom))
        val stars = sky.stars.mapNotNull { s ->
            val name = s.name ?: return@mapNotNull null
            val written = settings.starNames && s.mag <= NAMED
            val end = if (written) s.x + radius(s.mag) * dp + 5 * dp + star.measureText(name) else s.x
            off(s.x, s.y, end, s.y) to Search.star(name)
        }
        val figures = if (!settings.constellationNames) emptyList() else sky.names.map { n ->
            val half = figure.measureText(n.text) / 2
            off(n.x - half, n.y - figure.textSize, n.x + half, n.y) to Search.constellation(n.text)
        }
        return (stars + figures).filter { it.first <= reach }.minByOrNull { it.first }?.second
    }

    companion object {
        /** Only stars at least this bright get their name written. */
        private const val NAMED = 2.3

        /** Radius in dp: about 1 for the faintest visible star, 5 for the brightest. */
        fun radius(mag: Double): Float = (0.9 + (6.0 - mag) * 0.55).coerceIn(0.9, 5.0).toFloat()
    }
}
