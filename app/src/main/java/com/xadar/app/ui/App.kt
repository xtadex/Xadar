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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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

    if (granted) {
        ArScreen()
    } else {
        PermissionScreen(refused) {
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
        while (true) {
            withFrameNanos { }
            val here = vm.fix.value
            val matrix = vm.orientation.frame()
            val s = safe
            if (here == null || matrix == null || s == null || size == IntSize.Zero) {
                if (drawn.isNotEmpty()) drawn = emptyList()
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
            stars = vm.sky.value?.let { SkyPicture.of(it, pose, turn, focal, w, h) } ?: SkyPicture.EMPTY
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
            drawn = sights.mapIndexedNotNull { i, it ->
                marks[it.target.id]?.takeIf { m -> chosen.arrows || m is Mark.Circle }?.let { m -> Drawn(m, it.target.kind, texts[i].first) }
            }
        }
    }

    LayoutBox(Modifier.fillMaxSize().background(Color.Black)) {
        val drag = if (!aligning) Modifier else Modifier.pointerInput(Unit) {
            detectHorizontalDragGestures { change, dx ->
                change.consume()
                val f = lens.focalPx(size.width.toDouble(), size.height.toDouble(), displayDegrees())
                // Moving markers right means they lie further right than the compass thought.
                val next = vm.headingOffset.value - Math.toDegrees(dx / f)
                vm.headingOffset.value = (next + 540) % 360 - 180
            }
        }
        LayoutBox(Modifier.fillMaxSize().behindGlass(behind)) {
            CameraView(onLens = { lens = it }, onError = { cameraFailed = true }, Modifier.fillMaxSize())
            Canvas(Modifier.fillMaxSize().onSizeChanged { size = it }.then(drag)) {
                val now = drawn
                val sky = stars
                drawIntoCanvas {
                    skyPainter.draw(it.nativeCanvas, sky, settings)
                    painter.draw(it.nativeCanvas, now)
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
                if (message != null) {
                    Text(
                        message, color = Color.White, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
                        modifier = Modifier.glass(behind, RoundedCornerShape(20.dp)).padding(horizontal = 18.dp, vertical = 10.dp),
                    )
                } else if (fix == null) {
                    Button({ context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }) { Text("Turn on location") }
                }
            }
            ControlBar(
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
                modifier = Modifier.align(Alignment.BottomCenter).padding(start = 12.dp, end = 12.dp, bottom = 16.dp)
                    .onGloballyPositioned {
                        val h = it.size.height + 24 * density.density
                        if (h != bottomBar) {
                            safe = safe?.let { s -> s.copy(bottom = s.bottom + bottomBar - h) }
                            bottomBar = h
                        }
                    },
            )
        }
    }
    AnimatedVisibility(
        showSettings,
        enter = fadeIn() + slideInVertically { it / 6 },
        exit = fadeOut() + slideOutVertically { it / 6 },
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
