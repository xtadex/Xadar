package com.xadar.app.settings

import android.content.Context
import androidx.core.content.edit
import com.xadar.app.data.Limits
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class Units { METRIC, IMPERIAL }

/** What the user can change. The defaults are how the app behaves without touching anything. */
data class Settings(
    val planeRangeKm: Int = 20,
    val shipRangeKm: Int = 15,
    /** At most this many planes, and as many ships. More hides the picture behind the markers. */
    val maxEach: Int = 25,
    /** Also mark what is too small to make out with the naked eye. */
    val tiny: Boolean = false,
    /** Arrows at the edge for what is out of view. */
    val arrows: Boolean = true,
    val units: Units = Units.METRIC,
    val sky: Boolean = false,
    /** Magnitude of the faintest stars drawn; a dark sky shows the naked eye about 6. */
    val faintestStar: Float = 4.5f,
    val constellationLines: Boolean = true,
    val constellationNames: Boolean = true,
    val starNames: Boolean = true,
) {
    val limits get() = Limits(planeRangeKm * 1_000.0, shipRangeKm * 1_000.0, if (tiny) 0.0 else Limits().minAngle)

    companion object {
        val PLANE_RANGE = 5..60
        val SHIP_RANGE = 5..40
        val MAX_EACH = 5..50
        val FAINTEST = 1f..6f
    }
}

/** Keeps [Settings] on the phone. */
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(load())
    val state: StateFlow<Settings> = _state

    fun update(change: (Settings) -> Settings) {
        val s = change(_state.value)
        if (s == _state.value) return
        _state.value = s
        prefs.edit {
            putInt("plane_range_km", s.planeRangeKm)
            putInt("ship_range_km", s.shipRangeKm)
            putInt("max_each", s.maxEach)
            putBoolean("tiny", s.tiny)
            putBoolean("arrows", s.arrows)
            putString("units", s.units.name)
            putBoolean("sky", s.sky)
            putFloat("faintest_star", s.faintestStar)
            putBoolean("constellation_lines", s.constellationLines)
            putBoolean("constellation_names", s.constellationNames)
            putBoolean("star_names", s.starNames)
        }
    }

    private fun load(): Settings {
        val d = Settings()
        return Settings(
            planeRangeKm = prefs.getInt("plane_range_km", d.planeRangeKm).coerceIn(Settings.PLANE_RANGE),
            shipRangeKm = prefs.getInt("ship_range_km", d.shipRangeKm).coerceIn(Settings.SHIP_RANGE),
            maxEach = prefs.getInt("max_each", d.maxEach).coerceIn(Settings.MAX_EACH),
            tiny = prefs.getBoolean("tiny", d.tiny),
            arrows = prefs.getBoolean("arrows", d.arrows),
            units = Units.entries.firstOrNull { it.name == prefs.getString("units", null) } ?: d.units,
            sky = prefs.getBoolean("sky", d.sky),
            faintestStar = prefs.getFloat("faintest_star", d.faintestStar).coerceIn(Settings.FAINTEST),
            constellationLines = prefs.getBoolean("constellation_lines", d.constellationLines),
            constellationNames = prefs.getBoolean("constellation_names", d.constellationNames),
            starNames = prefs.getBoolean("star_names", d.starNames),
        )
    }
}
