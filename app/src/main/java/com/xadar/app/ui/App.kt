package com.xadar.app.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.view.Surface
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box as LayoutBox
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.xadar.app.ArViewModel
import com.xadar.app.data.Kind
import com.xadar.app.data.Visibility
import com.xadar.app.geo.CameraPose
import com.xadar.app.geo.Geo
import com.xadar.app.geo.Lens
import com.xadar.app.geo.Vec3
import com.xadar.app.sky.SkyView
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val PERMISSIONS = arrayOf(
    Manifest.permission.CAMERA,
    Manifest.permission.ACCESS_FINE_LOCATION,
    Manifest.permission.ACCESS_COARSE_LOCATION,
)

@Composable
fun App() {
    val context = LocalContext.current
    fun has(p: String) = ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED
    fun ready() = has(Manifest.permission.CAMERA) && has(Manifest.permission.ACCESS_COARSE_LOCATION)

    var granted by remember { mutableStateOf(ready()) }
    var refused by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        granted = ready()
        // Android stops showing the dialog after repeated refusals; then only Settings helps.
        refused = !granted && PERMISSIONS.none { p ->
            !has(p) && (context as Activity).shouldShowRequestPermissionRationale(p)
        }
    }
    // The user may come back from Settings having allowed it there.
    LifecycleResumeEffect(Unit) {
        granted = ready()
        onPauseOrDispose { }
    }

    Crossfade(granted, animationSpec = tween(600), label = "screen") { ready ->
        if (ready) ArScreen() else PermissionScreen(refused) {
            if (refused) {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                )
            } else {
                ask.launch(PERMISSIONS)
            }
        }
    }
}

@Composable
private fun PermissionScreen(refused: Boolean, onClick: () -> Unit) {
    val radar = rememberLayerBackdrop()
    LayoutBox(Modifier.fillMaxSize().background(Tima.stage), Alignment.Center) {
        Radar(Modifier.fillMaxSize().behindGlass(radar))
        Column(
            Modifier.safeDrawingPadding().padding(20.dp).widthIn(max = 420.dp)
                .glass(radar, RoundedCornerShape(36.dp), shade = 0.45f)
                .verticalScroll(rememberScrollState()).padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("See what is flying and sailing around you", color = Tima.ink, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            Spacer(Modifier.height(16.dp))
            Text(
                "Xadar needs the camera to show the view, and your precise location to work out where each plane and ship is. " +
                    "Pictures stay on your phone. Only your position to about 1 km is sent, to look up traffic nearby.",
                color = Color(Tima.SILVER_2), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(24.dp))
            Button(onClick, Modifier.fillMaxWidth().heightIn(min = 54.dp)) { Text(if (refused) "Open settings" else "Allow camera and location") }
        }
    }
}

/** A turning radar screen. */
@Composable
private fun Radar(modifier: Modifier) {
    val angle by rememberInfiniteTransition("radar").animateFloat(
        0f, 360f, infiniteRepeatable(tween(6_000, easing = LinearEasing)), label = "angle",
    )
    Canvas(modifier.background(Tima.stage)) {
        val middle = Offset(size.width / 2, size.height / 2)
        val reach = size.maxDimension * 0.6f
        rotate(angle, middle) {
            drawCircle(Brush.sweepGradient(0f to Color.Transparent, 0.7f to Color.Transparent, 1f to Tima.accent, center = middle), reach, middle)
        }
        for (i in 1..5) drawCircle(Tima.accentText, reach * i / 5, middle, alpha = 0.5f, style = Stroke(1.5.dp.toPx()))
    }
}

@Composable
private fun ArScreen(vm: ArViewModel = viewModel()) {
    val owner = LocalLifecycleOwner.current
    val context = LocalContext.current
    val view = LocalView.current
    val density = LocalDensity.current

    val planes by vm.planes.collectAsStateWithLifecycle()
    val ships by vm.ships.collectAsStateWithLifecycle()
    val fix by vm.fix.collectAsStateWithLifecycle()
    val scene by vm.scene.collectAsStateWithLifecycle()
    val reliable by vm.orientation.reliable.collectAsStateWithLifecycle()
    val offset by vm.headingOffset.collectAsStateWithLifecycle()
    val settings by vm.settings.state.collectAsStateWithLifecycle()

    var lens by remember { mutableStateOf(Lens.TYPICAL) }
    var cameraFailed by remember { mutableStateOf(false) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    var safe by remember { mutableStateOf<Box?>(null) }
    var topBar by remember { mutableStateOf(0f) }
    var bottomBar by remember { mutableStateOf(0f) }
    var aligning by remember { mutableStateOf(false) }
    var showInfo by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var drawn by remember { mutableStateOf<List<Drawn>>(emptyList()) }
    var stars by remember { mutableStateOf(SkyPicture.EMPTY) }
    var skyAlpha by remember { mutableFloatStateOf(0f) }
    var picture by remember { mutableStateOf(false) }
    val veil by animateFloatAsState(if (picture) 0f else 1f, tween(900), label = "veil")
    val scope = rememberCoroutineScope()
    val ripple = remember { Animatable(1f) }
    var rippleAt by remember { mutableStateOf(Offset.Zero) }

    LaunchedEffect(owner) {
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            vm.orientation.start()
            try {
                vm.run()
            } finally {
                vm.orientation.stop()
            }
        }
    }

    fun displayDegrees() = when (view.display?.rotation) {
        Surface.ROTATION_90 -> 90
        Surface.ROTATION_180 -> 180
        Surface.ROTATION_270 -> 270
        else -> 0
    }

    val painter = remember(density) { OverlayPainter(density.density, density.fontScale) }
    val skyPainter = remember(density) { SkyPainter(density.density, density.fontScale) }
    val layout = remember { OverlayLayout() }
    val behind = rememberLayerBackdrop()
    LaunchedEffect(painter) {
        val fader = MarkFader()
        var lastSky: SkyView? = null
        var before = 0L
        while (true) {
            val frame = withFrameNanos { it }
            // After a pause there is nothing to catch up with.
            val seconds = if (before == 0L) 0f else ((frame - before) / 1e9f).coerceIn(0f, 0.1f)
            before = frame
            val here = vm.fix.value
            val matrix = vm.orientation.frame()
            val s = safe
            if (here == null || matrix == null || s == null || size == IntSize.Zero) {
                if (drawn.isNotEmpty()) drawn = fader.step(emptyList(), seconds)
                stars = SkyPicture.EMPTY
                continue
            }
            val degrees = displayDegrees()
            val pose = CameraPose(matrix, degrees)
            val w = size.width.toFloat()
            val h = size.height.toFloat()
            // The sensor measures from magnetic north, so turn true bearings into that frame.
            val turn = here.declination + vm.headingOffset.value
            val now = System.currentTimeMillis()
            val chosen = vm.settings.state.value
            val focal = lens.focalPx(w.toDouble(), h.toDouble(), degrees)
            // Switched off, the stars stay until they have faded.
            val sky = vm.sky.value
            skyAlpha = (skyAlpha + (if (sky != null) seconds else -seconds) / 0.6f).coerceIn(0f, 1f)
            lastSky = sky ?: lastSky.takeIf { skyAlpha > 0f }
            stars = lastSky?.let { SkyPicture.of(it, pose, turn, focal, w, h) } ?: SkyPicture.EMPTY
            val maxLabel = minOf(240 * density.density * density.fontScale.coerceAtMost(1.4f), w * 0.62f)
            val sights = vm.scene.value.shown
                .mapNotNull { Visibility.sight(it, here.observer, now, chosen.limits) }
                .sortedBy { it.distance }
            val texts = sights.map { painter.fit(Labels.lines(it, vm.route(it.target), chosen.units), maxLabel) }
            val items = sights.mapIndexed { i, it ->
                OverlayItem(
                    id = it.target.id,
                    kind = it.target.kind,
                    camera = pose.toCamera(Geo.direction(it.azimuth - turn, it.elevation)),
                    distance = it.distance,
                    apparentWidth = it.apparentWidth,
                    labelWidth = texts[i].second,
                    labelHeight = texts[i].third,
                )
            }
            val marks = layout.place(
                items, w, h, s,
                focal,
                pose.toCamera(Vec3(0.0, 0.0, 1.0)),
                density.density,
            ).associateBy { it.id }
            val marked = sights.mapIndexedNotNull { i, it ->
                marks[it.target.id]?.takeIf { m -> chosen.arrows || m is Mark.Circle }?.let { m -> Drawn(m, it.target.kind, texts[i].first, Search.words(it.target)) }
            }
            drawn = fader.step(marked, seconds)
        }
    }

    LayoutBox(Modifier.fillMaxSize().background(Color.Black)) {
        val touch = if (!aligning) Modifier.pointerInput(skyPainter) {
            detectTapGestures { at ->
                val reach = 24.dp.toPx()
                val words = Search.marker(drawn, at.x, at.y, reach)?.search
                    ?: if (vm.sky.value == null) null else skyPainter.search(stars, vm.settings.state.value, at.x, at.y, reach)
                if (words != null && !ripple.isRunning) scope.launch {
                    rippleAt = at
                    launch { delay(220); Search.open(context, words) }
                    ripple.snapTo(0f)
                    ripple.animateTo(1f, tween(520, easing = LinearOutSlowInEasing))
                }
            }
        } else Modifier.pointerInput(Unit) {
            detectHorizontalDragGestures { change, dx ->
                change.consume()
                val f = lens.focalPx(size.width.toDouble(), size.height.toDouble(), displayDegrees())
                // Moving markers right means they lie further right than the compass thought.
                val next = vm.headingOffset.value - Math.toDegrees(dx / f)
                vm.headingOffset.value = (next + 540) % 360 - 180
            }
        }
        LayoutBox(Modifier.fillMaxSize().behindGlass(behind)) {
            CameraView(onLens = { lens = it }, onPicture = { picture = it }, onError = { cameraFailed = true }, Modifier.fillMaxSize())
            Canvas(Modifier.fillMaxSize().onSizeChanged { size = it }.then(touch)) {
                val now = drawn
                val sky = stars
                // The picture comes up out of the dark.
                if (veil > 0f) drawRect(Color.Black, alpha = veil)
                drawIntoCanvas {
                    skyPainter.draw(it.nativeCanvas, sky, settings, skyAlpha)
                    painter.draw(it.nativeCanvas, now)
                }
                val t = ripple.value
                if (t < 1f) {
                    drawCircle(Tima.ink, 44.dp.toPx() * t, rippleAt, alpha = 0.22f * (1 - t))
                    drawCircle(Tima.ink, 44.dp.toPx() * t, rippleAt, alpha = 0.8f * (1 - t), style = Stroke(2.dp.toPx()))
                }
            }
        }

        // Markers keep clear of the cutout, the status line and the buttons.
        LayoutBox(Modifier.fillMaxSize().safeDrawingPadding()) {
            LayoutBox(
                Modifier.fillMaxSize().onGloballyPositioned {
                    val b = it.boundsInRoot()
                    safe = Box(b.left, b.top + topBar, b.right, b.bottom - bottomBar)
                },
            )
            Column(
                Modifier.align(Alignment.TopCenter).padding(8.dp)
                    .onGloballyPositioned {
                        val h = it.size.height + 12 * density.density
                        if (h != topBar) {
                            safe = safe?.let { s -> s.copy(top = s.top - topBar + h) }
                            topBar = h
                        }
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val message = when {
                    cameraFailed -> "The camera could not be started. Close other camera apps and reopen Xadar."
                    !vm.orientation.available -> "This phone has no compass, so Xadar cannot tell where it points."
                    fix == null && !vm.location.enabled -> null
                    fix == null -> "Finding your location…"
                    aligning -> "Drag sideways until a marker sits on its plane or ship"
                    !reliable -> "Compass is unsure. Move the phone in a figure 8."
                    planes.on && planes.failed && ships.on && ships.failed -> "No connection to traffic data. Trying again…"
                    planes.on && planes.failed -> "Plane data is unavailable. Trying again…"
                    ships.on && ships.failed -> "Ship data is unavailable. Trying again…"
                    planes.on && !planes.loaded || ships.on && !ships.loaded -> "Looking for traffic…"
                    (planes.on || ships.on) && scene.shown.isEmpty() -> "Nothing in sight right now"
                    else -> null
                }
                // Keeps the last words while they fade out.
                var said by remember { mutableStateOf("") }
                if (message != null) said = message
                AnimatedVisibility(
                    message != null,
                    enter = fadeIn(tween(350)) + slideInVertically(tween(450)) { -it / 2 },
                    exit = fadeOut(tween(300)) + slideOutVertically(tween(400)) { -it / 2 },
                ) {
                    AnimatedContent(
                        said,
                        Modifier.glass(behind, RoundedCornerShape(20.dp)),
                        transitionSpec = { fadeIn(tween(300, 120)) togetherWith fadeOut(tween(180)) using SizeTransform { _, _ -> tween(350) } },
                        contentAlignment = Alignment.Center, label = "message",
                    ) {
                        Text(
                            it, color = Color.White, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                        )
                    }
                }
                if (message == null && fix == null) {
                    Button({ context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }) { Text("Turn on location") }
                }
            }
            val arrived = remember { MutableTransitionState(false) }.apply { targetState = true }
            AnimatedVisibility(
                arrived, Modifier.align(Alignment.BottomCenter),
                enter = fadeIn(tween(600, 250)) + slideInVertically(tween(750, 250, FastOutSlowInEasing)) { it / 2 },
            ) { ControlBar(
                backdrop = behind,
                aligning = aligning,
                offset = offset,
                planes = planes, planeCount = scene.planesVisible,
                ships = ships, shipCount = scene.shipsVisible,
                stars = settings.sky,
                onPlanes = { vm.toggle(Kind.PLANE) },
                onShips = { vm.toggle(Kind.SHIP) },
                onStars = { vm.settings.update { it.copy(sky = !it.sky) } },
                onSettings = { showSettings = true },
                onResetAlign = { vm.headingOffset.value = 0.0 },
                onDoneAlign = { aligning = false },
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 26.dp)
                    .onGloballyPositioned {
                        val h = it.size.height + 34 * density.density
                        if (h != bottomBar) {
                            safe = safe?.let { s -> s.copy(bottom = s.bottom + bottomBar - h) }
                            bottomBar = h
                        }
                    },
            ) }
        }
    }
    AnimatedVisibility(
        showSettings,
        enter = fadeIn(tween(320)) + slideInVertically(tween(420, easing = FastOutSlowInEasing)) { it / 14 },
        exit = fadeOut(tween(260)) + slideOutVertically(tween(320, easing = FastOutSlowInEasing)) { it / 14 },
    ) {
        SettingsScreen(
            vm.settings, behind,
            onAlign = { showSettings = false; aligning = true },
            onAbout = { showInfo = true },
        ) { showSettings = false }
    }
    if (showInfo) InfoDialog(vm) { showInfo = false }
}

@Composable
private fun InfoDialog(vm: ArViewModel, onClose: () -> Unit) {
    val credits by vm.credits.collectAsStateWithLifecycle()
    val settings by vm.settings.state.collectAsStateWithLifecycle()
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = { TextButton(onClose) { Text("Close") } },
        title = { Text("About") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Shows aircraft within ${settings.planeRangeKm} km and ships within ${settings.shipRangeKm} km that are above the horizon${if (settings.tiny) "" else " and big enough to see with the naked eye"}. Buildings, hills and clouds can still hide them.")
                Text("Tap a plane, ship, star or constellation name to search for it in your browser.")
                Text("Markers off to one side? The compass is easily disturbed by metal and magnets. Open Settings, tap Align compass and drag them into place.")
                Text("Ships broadcast where they are going, but usually not where they came from. Not every aircraft or ship is received.")
                Text("Not for navigation.")
                Text("Liquid glass: Backdrop by Kyant (Apache License 2.0)")
                Text("Data sources", style = MaterialTheme.typography.titleSmall)
                Text("Aircraft: adsb.fi and adsb.lol contributors (ODbL)\nFlight routes: adsbdb.com")
                Text("Ships: " + credits.ifEmpty { setOf("Open Waters AIS (https://openwaters.io/ais/)") }.joinToString("\n"))
            }
        },
    )
}
