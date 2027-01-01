package com.xadar.app.update

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.xadar.app.BuildConfig
import com.xadar.app.R
import com.xadar.app.ui.Tima
import com.xadar.app.ui.behindGlass
import com.xadar.app.ui.glass
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Wraps the whole app. Looks for a new version every time the app is opened and, if there is one,
 * says so over everything else, again on every opening until it is installed.
 */
@Composable
fun UpdateHost(content: @Composable () -> Unit) {
    val updater = Updater.get(LocalContext.current)
    val state by updater.state.collectAsStateWithLifecycle()
    var dismissed by remember { mutableStateOf(false) }

    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        if (!updater.isBackSoon()) {
            if (updater.autoCheck.value) dismissed = false
            updater.checkOnOpen()
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { updater.resumeAfterPermission() }
    // A check by hand and a failed download are worth showing even after "Later".
    LaunchedEffect(state) { if (state is UpdateState.Checking || state is UpdateState.Failed) dismissed = false }

    val showing = remember { MutableTransitionState(false) }
    showing.targetState = state.isActionable && !dismissed
    // Keep drawing the last state while the popup fades out.
    var shown by remember { mutableStateOf(state) }
    if (showing.targetState) shown = state

    val app = rememberLayerBackdrop()
    Box(Modifier.fillMaxSize()) {
        val covered = showing.currentState || showing.targetState
        // Screen readers must not wander into the app under the popup.
        Box(Modifier.fillMaxSize().then(if (covered) Modifier.behindGlass(app).clearAndSetSemantics { } else Modifier)) { content() }
        AnimatedVisibility(showing, enter = fadeIn(tween(120)), exit = fadeOut(tween(380))) {
            Popup(shown, updater, app) { dismissed = true }
        }
    }
}

@Composable
private fun Popup(state: UpdateState, updater: Updater, app: Backdrop, onDismiss: () -> Unit) {
    BackHandler(onBack = onDismiss)
    val view = LocalView.current
    val size = remember { Animatable(0.2f) }
    val shake = remember { Animatable(0f) }
    val flash = remember { Animatable(0.5f) }
    val ring = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { flash.animateTo(0f, tween(450)) }
        launch { size.animateTo(1f, spring(dampingRatio = 0.38f, stiffness = 320f)) }
        launch {
            repeat(4) {
                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                delay(130)
            }
        }
        delay(160)
        shake.animateTo(0f, rattle(5f))
        // After that only the icon keeps ringing, so the text can be read and the buttons hit.
        while (true) {
            ring.animateTo(0f, rattle(16f))
            delay(1_100)
        }
    }

    val waves = rememberLayerBackdrop()
    val title = stringResource(R.string.update_headline)
    Box(Modifier.fillMaxSize().pointerInput(Unit) { }.semantics { paneTitle = title }, Alignment.Center) {
        Waves({ flash.value }, Modifier.fillMaxSize().behindGlass(waves))
        Column(
            Modifier.safeDrawingPadding().padding(20.dp).widthIn(max = 400.dp).fillMaxWidth()
                .glass(
                    rememberCombinedBackdrop(app, waves), RoundedCornerShape(36.dp), shade = 0.6f, blur = 10.dp, solid = 1f,
                    layer = {
                        scaleX = size.value
                        scaleY = size.value
                        rotationZ = shake.value
                    },
                )
                .verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier.graphicsLayer { rotationZ = ring.value }.size(72.dp).background(Tima.accent, CircleShape), Alignment.Center,
            ) { Icon(painterResource(R.drawable.ic_update), null, Modifier.size(36.dp), tint = Tima.ink) }
            Spacer(Modifier.height(16.dp))
            AnimatedContent(state, contentKey = { it::class }, label = "update") { now ->
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (now is UpdateState.Available) {
                        Announcement(now.release, title)
                        Spacer(Modifier.height(20.dp))
                        Button({ updater.downloadAndInstall(now.release) }, Modifier.fillMaxWidth().heightIn(min = 54.dp)) {
                            Text(stringResource(R.string.update_now), fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        }
                    } else {
                        // Glass, unlike a Card, does not set the text colour.
                        CompositionLocalProvider(LocalContentColor provides Tima.ink) {
                            Column(Modifier.fillMaxWidth()) { UpdateCardContent(now, updater) }
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            TextButton(onDismiss, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(if (state is UpdateState.Available) R.string.update_later else R.string.update_hide), color = Tima.ink)
            }
        }
    }
}

@Composable
private fun Announcement(release: ReleaseInfo, title: String) {
    val beat by rememberInfiniteTransition("beat").animateFloat(
        1f, 1.06f, infiniteRepeatable(tween(420), RepeatMode.Reverse), label = "beat",
    )
    Text(
        title,
        Modifier.graphicsLayer { scaleX = beat; scaleY = beat }.semantics { heading() },
        style = TextStyle(
            fontSize = 36.sp, lineHeight = 38.sp, fontWeight = FontWeight.Black, color = Tima.ink,
            letterSpacing = (-0.5).sp, textAlign = TextAlign.Center,
        ),
    )
    Spacer(Modifier.height(10.dp))
    Text(
        stringResource(R.string.update_from_to, BuildConfig.VERSION_NAME, release.versionName),
        style = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Tima.ink, textAlign = TextAlign.Center),
    )
    if (release.apkSize > 0) {
        Text(
            stringResource(R.string.update_download_size, sizeText(release.apkSize)),
            style = TextStyle(fontSize = 13.sp, color = Color(Tima.SILVER_2)),
        )
    }
    if (release.notes.isNotBlank()) {
        Spacer(Modifier.height(12.dp))
        Text(
            release.notes, Modifier.fillMaxWidth().heightIn(max = 160.dp).verticalScroll(rememberScrollState()),
            style = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, color = Color(Tima.SILVER_2)),
        )
    }
}

/** Radar pings racing outwards over the darkened app, after one flash. */
@Composable
private fun Waves(flash: () -> Float, modifier: Modifier) {
    val phase by rememberInfiniteTransition("waves").animateFloat(
        0f, 1f, infiniteRepeatable(tween(2_400, easing = LinearEasing)), label = "phase",
    )
    Canvas(modifier) {
        drawRect(Tima.stage, alpha = 0.6f)
        val middle = Offset(size.width / 2, size.height / 2)
        val reach = size.maxDimension * 0.65f
        for (i in 0 until RINGS) {
            val t = (phase + i.toFloat() / RINGS) % 1f
            val fade = 1f - t
            drawCircle(Tima.accent, reach * t, middle, alpha = 0.16f * fade)
            drawCircle(Tima.accentText, reach * t, middle, alpha = fade, style = Stroke((2 + 8 * fade).dp.toPx()))
        }
        drawRect(Color.White, alpha = flash())
    }
}

private const val RINGS = 4

/** Back and forth by up to [degrees], dying down. */
private fun rattle(degrees: Float) = keyframes<Float> {
    durationMillis = 560
    for (i in 1..7) (if (i % 2 == 0) degrees else -degrees) * (8 - i) / 7f at i * 70
    0f at 560
}
