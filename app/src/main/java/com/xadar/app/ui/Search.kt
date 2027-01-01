package com.xadar.app.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.xadar.app.data.Kind
import com.xadar.app.data.Target
import com.xadar.app.update.Updater
import kotlin.math.hypot

/** Looks up what was tapped on the camera picture on the web. */
object Search {
    /** The name as shown, and a word that tells a ship called Orion from the constellation. */
    fun words(t: Target): String {
        val name = t.name?.trim().orEmpty()
        return if (name.isEmpty()) t.type else "$name ${if (t.kind == Kind.PLANE) "flight" else "ship"}"
    }

    fun star(name: String) = "$name star"

    fun constellation(name: String) = "$name constellation"

    /**
     * The marker at ([x], [y]), or null. Texts come first, as they are drawn on top; otherwise it is the
     * closest circle or arrow no more than [reach] away. [all] are nearest first, as for drawing.
     */
    fun marker(all: List<Drawn>, x: Float, y: Float, reach: Float): Drawn? {
        val items = all.filterNot { it.leaving }
        items.firstOrNull { d -> d.mark.label?.let { x in it.left..it.right && y in it.top..it.bottom } == true }?.let { return it }
        return items.map { d ->
            d to when (val m = d.mark) {
                is Mark.Circle -> hypot(x - m.x, y - m.y).let { if (it <= m.radius + reach) it else Float.MAX_VALUE }
                is Mark.Arrow -> hypot(x - m.x, y - m.y).let { if (it <= reach) it else Float.MAX_VALUE }
            }
        }.filter { it.second < Float.MAX_VALUE }.minByOrNull { it.second }?.first
    }

    /** Opens the search in the default browser, not in an app that claims links to the search site. */
    fun open(context: Context, words: String) {
        Updater.get(context).leavingBriefly()
        val page = Uri.parse("https://www.google.com/search").buildUpon().appendQueryParameter("q", words).build()
        val browser = Intent(Intent.ACTION_VIEW, Uri.fromParts("https", "", null)).addCategory(Intent.CATEGORY_BROWSABLE)
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, page).apply { selector = browser })
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "No browser found", Toast.LENGTH_SHORT).show()
        }
    }
}
