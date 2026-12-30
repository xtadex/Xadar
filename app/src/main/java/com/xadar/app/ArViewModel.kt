package com.xadar.app

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.xadar.app.data.HttpException
import com.xadar.app.data.Kind
import com.xadar.app.data.Observer
import com.xadar.app.data.PlaneSource
import com.xadar.app.data.Route
import com.xadar.app.data.RouteSource
import com.xadar.app.data.ShipSource
import com.xadar.app.data.Target
import com.xadar.app.data.Visibility
import com.xadar.app.sensor.Fix
import com.xadar.app.sensor.LocationTracker
import com.xadar.app.sensor.OrientationTracker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class Feed(
    val on: Boolean = true,
    /** Everything last reported nearby, seen or not. */
    val all: List<Target> = emptyList(),
    val loaded: Boolean = false,
    val failed: Boolean = false,
)

data class Scene(
    /** The targets worth drawing now. */
    val shown: List<Target> = emptyList(),
    val planesVisible: Int = 0,
    val shipsVisible: Int = 0,
)

class ArViewModel(app: Application) : AndroidViewModel(app) {
    val orientation = OrientationTracker(app)
    val location = LocationTracker(app)

    private val planeSource = PlaneSource()
    private val shipSource = ShipSource()
    private val routes = RouteSource()

    private val _fix = MutableStateFlow<Fix?>(null)
    val fix: StateFlow<Fix?> = _fix
    private val _planes = MutableStateFlow(Feed())
    val planes: StateFlow<Feed> = _planes
    private val _ships = MutableStateFlow(Feed())
    val ships: StateFlow<Feed> = _ships
    private val _scene = MutableStateFlow(Scene())
    val scene: StateFlow<Scene> = _scene
    private val _credits = MutableStateFlow<Set<String>>(emptySet())
    /** Credit lines the ship data licences ask to be shown. */
    val credits: StateFlow<Set<String>> = _credits

    /** Compass correction set by hand, in degrees. Not saved: the error differs by place. */
    val headingOffset = MutableStateFlow(0.0)

    fun toggle(kind: Kind) {
        val feed = if (kind == Kind.PLANE) _planes else _ships
        feed.update { it.copy(on = !it.on) }
    }

    fun route(t: Target): Route? {
        val f = routes.cached(t.name) ?: return null
        return if (RouteSource.plausible(f, t.lat, t.lon)) Route(f.from.label, f.to.label) else null
    }

    /** Runs for as long as the screen is showing. */
    suspend fun run() = coroutineScope {
        launch { location.fixes().collect { _fix.value = it } }
        launch {
            poll(_planes, 5_000) { o -> planeSource.fetch(o.lat, o.lon) }
        }
        launch {
            poll(_ships, 30_000) { o ->
                val report = shipSource.fetch(o.lat, o.lon, o.height)
                _credits.value = report.credits
                report.ships
            }
        }
        launch { pickLoop() }
        launch { routeLoop() }
    }

    private suspend fun poll(feed: MutableStateFlow<Feed>, period: Long, fetch: suspend (Observer) -> List<Target>) {
        while (true) {
            val observer = _fix.filterNotNull().first().observer
            feed.first { it.on }
            var wait = period
            try {
                val list = withContext(Dispatchers.Default) { fetch(observer) }
                feed.update { it.copy(all = list, loaded = true, failed = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Keep what we have; positions expire by themselves.
                feed.update { it.copy(failed = true) }
                wait = maxOf(period, 15_000L, ((e as? HttpException)?.retryAfterSeconds ?: 0) * 1000L)
            }
            delay(wait)
        }
    }

    private suspend fun pickLoop() {
        while (true) {
            val observer = _fix.value?.observer
            if (observer != null) {
                val p = _planes.value
                val s = _ships.value
                _scene.value = withContext(Dispatchers.Default) {
                    val now = System.currentTimeMillis()
                    fun visible(feed: Feed) =
                        if (!feed.on) emptyList()
                        else feed.all.mapNotNull { Visibility.sight(it, observer, now) }
                            .sortedByDescending { it.apparentSize }
                    val planes = visible(p)
                    val ships = visible(s)
                    Scene(
                        shown = (planes.take(MAX_EACH) + ships.take(MAX_EACH)).map { it.target },
                        planesVisible = planes.size,
                        shipsVisible = ships.size,
                    )
                }
            }
            delay(500)
        }
    }

    private suspend fun routeLoop() {
        while (true) {
            val now = System.currentTimeMillis()
            val next = _scene.value.shown
                .firstOrNull { it.kind == Kind.PLANE && it.name != null && routes.needsLookup(it.name, now) }
            if (next != null) {
                try {
                    routes.lookup(next.name!!, now)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Tried again in a minute.
                }
            }
            delay(if (next != null) 250 else 1_000)
        }
    }

    private companion object {
        /** More than this and the picture disappears behind the markers. */
        const val MAX_EACH = 25
    }
}
