package com.xadar.app.sky

import com.xadar.app.geo.Geo
import com.xadar.app.geo.Vec3
import java.time.Instant

/**
 * The sky above the horizon at one moment. Directions are unit vectors (true east, north, up),
 * the same as [Geo.direction] gives for planes and ships.
 */
class SkyView(val stars: List<Placed>, val lines: List<Line>, val names: List<Name>) {
    class Placed(val star: Star, val direction: Vec3)
    class Line(val from: Vec3, val to: Vec3)
    class Name(val text: String, val direction: Vec3)
}

/** Works out where each star of [catalog] is; [now] sets the date its coordinates are moved to. */
class SkyDome(catalog: SkyCatalog, now: Instant) {
    private val stars = catalog.stars.map { s -> Celestial.precess(s.ra, s.dec, now).let { s.copy(ra = it.ra, dec = it.dec) } }
    private val figures = catalog.constellations.map { c ->
        Celestial.precess(c.centerRa, c.centerDec, now).let { c.copy(centerRa = it.ra, centerDec = it.dec) }
    }
    private val inFigures = figures.flatMap { c -> c.starIdPairs.flatMap { it.toList() } }.toSet()

    /**
     * What is above the horizon at ([lat], [lon]). Stars fainter than [faintest] are left out,
     * except those the lines run between when [withLines].
     */
    fun at(lat: Double, lon: Double, utc: Instant, faintest: Double, withLines: Boolean): SkyView {
        val lst = Celestial.localSiderealTime(Celestial.gmst(Celestial.julianDate(utc)), lon)
        fun direction(ra: Double, dec: Double): Vec3? {
            val h = Celestial.toHorizontal(ra, dec, lat, lst)
            return if (h.altitude < 0) null else Geo.direction(h.azimuth, h.altitude)
        }

        val up = HashMap<Int, Vec3>()
        val placed = ArrayList<SkyView.Placed>()
        for (s in stars) {
            val inFigure = s.id in inFigures
            if (s.mag > faintest && !inFigure) continue
            val d = direction(s.ra, s.dec) ?: continue
            if (inFigure) up[s.id] = d
            if (s.mag <= faintest || withLines) placed += SkyView.Placed(s, d)
        }
        val lines = if (!withLines) emptyList() else figures.flatMap { it.starIdPairs }.mapNotNull { (a, b) ->
            val from = up[a]
            val to = up[b]
            if (from == null || to == null) null else SkyView.Line(from, to)
        }
        val names = figures.mapNotNull { c -> direction(c.centerRa, c.centerDec)?.let { SkyView.Name(c.name, it) } }
        return SkyView(placed, lines, names)
    }
}
