package com.xadar.app.ui

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import com.xadar.app.data.Kind

class Drawn(val mark: Mark, val kind: Kind, val lines: List<String>)

/** Draws circles, arrows and their texts. Everything is outlined so it reads on sky or sea. */
class OverlayPainter(private val dp: Float, fontScale: Float) {
    private val title = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        textSize = 13 * dp * fontScale
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val body = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFE6EBF0.toInt()
        textSize = 12 * dp * fontScale
        // Digits of equal width, so changing distances do not make the text shiver.
        fontFeatureSettings = "tnum"
    }
    private val panel = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xC40B1118.toInt() }
    private val halo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0x99000000.toInt()
        strokeJoin = Paint.Join.ROUND
    }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()

    private val padX = 8 * dp
    private val padY = 5 * dp
    private val lineHeight = body.fontSpacing
    private val titleHeight = title.fontSpacing

    /** Cuts lines that are too long and returns the space the text needs. */
    fun fit(lines: List<String>, maxWidth: Float): Triple<List<String>, Float, Float> {
        val room = maxWidth - 2 * padX
        val cut = lines.mapIndexed { i, s ->
            TextUtils.ellipsize(s, if (i == 0) title else body, room, TextUtils.TruncateAt.END).toString()
        }
        var w = 0f
        cut.forEachIndexed { i, s -> w = maxOf(w, (if (i == 0) title else body).measureText(s)) }
        // Rounded up to steps so labels do not resize with every digit.
        val step = 8 * dp
        val stepped = kotlin.math.ceil(w / step) * step
        return Triple(cut, minOf(stepped + 2 * padX, maxWidth), titleHeight + lineHeight * (lines.size - 1) + 2 * padY)
    }

    fun draw(canvas: Canvas, items: List<Drawn>) {
        // Farthest first, so the nearest ends up on top.
        for (d in items.asReversed()) shape(canvas, d)
        for (d in items.asReversed()) leader(canvas, d)
        for (d in items.asReversed()) text(canvas, d)
    }

    private fun shape(canvas: Canvas, d: Drawn) {
        val color = colorOf(d.kind)
        when (val m = d.mark) {
            is Mark.Circle -> {
                // Circles without room for text step back, so the described ones stand out.
                val stroke = if (m.label == null) 1.5f * dp else 3 * dp
                halo.strokeWidth = stroke + 2.5f * dp
                canvas.drawCircle(m.x, m.y, m.radius, halo)
                ring.strokeWidth = stroke
                ring.color = color
                ring.alpha = if (m.label == null) 0x99 else 0xFF
                canvas.drawCircle(m.x, m.y, m.radius, ring)
            }
            is Mark.Arrow -> {
                val a = 13 * dp
                val px = -m.dy
                val py = m.dx
                path.rewind()
                path.moveTo(m.x + m.dx * a, m.y + m.dy * a)
                path.lineTo(m.x - m.dx * a * 0.8f + px * a * 0.8f, m.y - m.dy * a * 0.8f + py * a * 0.8f)
                path.lineTo(m.x - m.dx * a * 0.35f, m.y - m.dy * a * 0.35f)
                path.lineTo(m.x - m.dx * a * 0.8f - px * a * 0.8f, m.y - m.dy * a * 0.8f - py * a * 0.8f)
                path.close()
                val alpha = if (m.label == null) 0x8C else 0xFF
                halo.strokeWidth = 3 * dp
                canvas.drawPath(path, halo)
                fill.color = color
                fill.alpha = alpha
                canvas.drawPath(path, fill)
            }
        }
    }

    /** Ties a text to its circle when it had to be placed away from it. */
    private fun leader(canvas: Canvas, d: Drawn) {
        val m = d.mark as? Mark.Circle ?: return
        val b = m.label ?: return
        val x = m.x.coerceIn(b.left, b.right)
        val y = m.y.coerceIn(b.top, b.bottom)
        val gap = kotlin.math.hypot(x - m.x, y - m.y)
        if (gap <= m.radius + 8 * dp) return
        val sx = m.x + (x - m.x) / gap * m.radius
        val sy = m.y + (y - m.y) / gap * m.radius
        halo.strokeWidth = 3.5f * dp
        canvas.drawLine(sx, sy, x, y, halo)
        ring.strokeWidth = 1.5f * dp
        ring.color = colorOf(d.kind)
        canvas.drawLine(sx, sy, x, y, ring)
    }

    private fun text(canvas: Canvas, d: Drawn) {
        val b = d.mark.label ?: return
        val r = 6 * dp
        canvas.drawRoundRect(b.left, b.top, b.right, b.bottom, r, r, panel)
        if (d.mark is Mark.Circle) {
            fill.color = colorOf(d.kind)
            canvas.drawRoundRect(b.left, b.top, b.left + 3 * dp, b.bottom, 1.5f * dp, 1.5f * dp, fill)
        }
        var y = b.top + padY
        d.lines.forEachIndexed { i, s ->
            val p = if (i == 0) title else body
            canvas.drawText(s, b.left + padX, y - p.fontMetrics.top * 0.95f, p)
            y += if (i == 0) titleHeight else lineHeight
        }
    }

    companion object {
        const val BLUE = 0xFF2E8BFF.toInt()
        const val RED = 0xFFFF3B36.toInt()
        fun colorOf(k: Kind) = if (k == Kind.PLANE) BLUE else RED
    }
}
