package com.xadar.app.ui

import com.xadar.app.data.Kind
import com.xadar.app.data.Route
import com.xadar.app.data.Sighting
import java.util.Locale
import kotlin.math.roundToInt

object Labels {
    /** Three lines: what it is, where it goes, how far away it is. */
    fun lines(s: Sighting, route: Route?): List<String> {
        val t = s.target
        val title = listOfNotNull(t.type, t.name).joinToString(" · ")
        val far = "${distance(s.distance)} away"
        return when (t.kind) {
            Kind.PLANE -> listOf(
                title,
                route(route) ?: "Route unknown",
                when {
                    t.onGround -> "$far · on the ground"
                    s.altitude != null -> "$far · altitude ${metres(s.altitude)}"
                    else -> far
                },
            )
            Kind.SHIP -> listOf(title, route(t.route) ?: "Destination not reported", far)
        }
    }

    private fun route(r: Route?): String? = when {
        r == null -> null
        r.from != null && r.to != null -> "${r.from} → ${r.to}"
        r.to != null -> "To ${r.to}"
        else -> "From ${r.from}"
    }

    fun distance(m: Double): String = when {
        m < 1_000 -> "${(m / 10).roundToInt() * 10} m"
        else -> String.format(Locale.getDefault(), "%.1f km", m / 1_000)
    }

    fun metres(m: Double): String = String.format(Locale.getDefault(), "%,d m", (m / 10).roundToInt() * 10)
}
