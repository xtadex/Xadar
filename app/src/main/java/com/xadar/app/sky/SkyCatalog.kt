package com.xadar.app.sky

import org.json.JSONObject

/** [id] is the Hipparcos (HIP) number, [ra] and [dec] are degrees, a smaller [mag] is brighter. */
data class Star(val id: Int, val ra: Double, val dec: Double, val mag: Double, val name: String? = null)

/** [starIdPairs] are the line segments, each between two [Star.id]s. */
data class Constellation(
    val name: String,
    val centerRa: Double,
    val centerDec: Double,
    val starIdPairs: List<Pair<Int, Int>>,
)

data class SkyCatalog(val stars: List<Star>, val constellations: List<Constellation>) {
    companion object {
        /** The file in assets/, made by scripts/build-sky.py. */
        const val ASSET = "sky.json"

        fun parse(json: String): SkyCatalog {
            val root = JSONObject(json)
            val stars = root.getJSONArray("stars")
            val figures = root.getJSONArray("constellations")
            return SkyCatalog(
                stars = List(stars.length()) { i ->
                    val o = stars.getJSONObject(i)
                    Star(
                        id = o.getInt("id"),
                        ra = o.getDouble("ra"),
                        dec = o.getDouble("dec"),
                        mag = o.getDouble("mag"),
                        name = if (o.has("name")) o.getString("name") else null,
                    )
                },
                constellations = List(figures.length()) { i ->
                    val o = figures.getJSONObject(i)
                    val lines = o.getJSONArray("lines")
                    Constellation(
                        name = o.getString("name"),
                        centerRa = o.getDouble("ra"),
                        centerDec = o.getDouble("dec"),
                        starIdPairs = List(lines.length()) { j -> lines.getJSONArray(j).let { it.getInt(0) to it.getInt(1) } },
                    )
                },
            )
        }

        /** Orion and the Plough of Ursa Major: for tests, and in case the bundled file cannot be read. */
        val SAMPLE = SkyCatalog(
            stars = listOf(
                Star(24436, 78.6345, -8.2016, 0.18, "Rigel"),
                Star(25336, 81.2828, 6.3497, 1.64, "Bellatrix"),
                Star(25930, 83.0017, -0.2991, 2.25, "Mintaka"),
                Star(26207, 83.7845, 9.9342, 3.39, "Meissa"),
                Star(26311, 84.0534, -1.2019, 1.69, "Alnilam"),
                Star(26727, 85.1897, -1.9426, 1.74, "Alnitak"),
                Star(27366, 86.9391, -9.6696, 2.07, "Saiph"),
                Star(27989, 88.7929, 7.4071, 0.45, "Betelgeuse"),
                Star(53910, 165.4602, 56.3824, 2.34, "Merak"),
                Star(54061, 165.9323, 61.7510, 1.81, "Dubhe"),
                Star(58001, 178.4575, 53.6948, 2.41, "Phecda"),
                Star(59774, 183.8563, 57.0326, 3.32, "Megrez"),
                Star(62956, 193.5071, 55.9598, 1.76, "Alioth"),
                Star(65378, 200.9812, 54.9254, 2.23, "Mizar"),
                Star(67301, 206.8853, 49.3133, 1.85, "Alkaid"),
            ),
            constellations = listOf(
                Constellation(
                    "Orion", 84.0, 0.3,
                    listOf(
                        26207 to 27989, 26207 to 25336, 27989 to 25336, 27989 to 26727, 25336 to 25930,
                        26727 to 26311, 26311 to 25930, 26727 to 27366, 25930 to 24436, 27366 to 24436,
                    ),
                ),
                Constellation(
                    "Ursa Major", 184.0, 56.5,
                    listOf(
                        67301 to 65378, 65378 to 62956, 62956 to 59774, 59774 to 54061,
                        54061 to 53910, 53910 to 58001, 58001 to 59774,
                    ),
                ),
            ),
        )
    }
}
