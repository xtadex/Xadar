package com.xadar.app.ui

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.tanh

/** Blur needs Android 12, the bent edges Android 13. Before 12 glass becomes a nearly solid panel. */
private val CanBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/** Makes what this draws available to [glass] lying over it. */
fun Modifier.behindGlass(backdrop: LayerBackdrop): Modifier = if (CanBlur) layerBackdrop(backdrop) else this

/**
 * Liquid glass showing [backdrop] through it. [shade] darkens it, so that light text stays readable
 * over a bright sky. [layer] moves or stretches the glass while the picture behind stays in place.
 * Without [edge] it is a plain blurred sheet, for filling the screen.
 */
fun Modifier.glass(
    backdrop: Backdrop,
    shape: Shape,
    shade: Float = 0.5f,
    blur: Dp = 6.dp,
    edge: Boolean = true,
    solid: Float = 0.92f,
    layer: (GraphicsLayerScope.() -> Unit)? = null,
): Modifier = if (!CanBlur) {
    then(if (layer != null) Modifier.graphicsLayer(layer) else Modifier)
        .clip(shape).background(Tima.tray.copy(alpha = solid))
        .then(if (edge) Modifier.border(1.dp, Tima.ink.copy(alpha = 0.14f), shape) else Modifier)
} else {
    drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            colorControls(brightness = -0.1f, saturation = 1.5f)
            blur(blur.toPx())
            if (edge) lens(20.dp.toPx(), 28.dp.toPx())
        },
        highlight = if (edge) { { Highlight.Default } } else null,
        shadow = if (edge) { { Shadow(color = Color.Black.copy(alpha = 0.25f)) } } else null,
        layerBlock = layer,
        onDrawSurface = { drawRect(Tima.stage, alpha = shade) },
    )
}

/** Glass that swells under a finger, leans after it and lights up where it is touched. */
class LiquidPress(private val scope: CoroutineScope) {
    private val press = Animatable(0f)
    private val at = Animatable(Offset.Zero, Offset.VectorConverter)
    private var start = Offset.Zero

    /** For the `layer` of [glass]. */
    val layer: GraphicsLayerScope.() -> Unit = {
        if (size.minDimension > 0f) {
            val pull = at.value - start
            val reach = size.minDimension
            val swell = 1f + 4.dp.toPx() / size.height * press.value
            translationX = reach * tanh(0.05f * pull.x / reach)
            translationY = reach * tanh(0.05f * pull.y / reach)
            scaleX = swell + 0.05f * tanh(abs(pull.x) / size.width)
            scaleY = swell + 0.05f * tanh(abs(pull.y) / size.height)
        }
    }

    /** Goes after [glass]. Only watches the finger, so buttons and scrolling inside still work. */
    val touch: Modifier = Modifier
        .drawBehind {
            if (press.value > 0.01f) {
                drawRect(
                    Brush.radialGradient(
                        listOf(Color.White.copy(alpha = (0.22f * press.value).coerceIn(0f, 1f)), Color.Transparent),
                        center = at.value, radius = size.minDimension * 1.5f,
                    ),
                    blendMode = BlendMode.Plus,
                )
            }
        }
        .pointerInput(this) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                start = down.position
                scope.launch { at.snapTo(down.position) }
                scope.launch { press.animateTo(1f, spring(0.5f, 300f)) }
                try {
                    while (true) {
                        val finger = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id }
                        if (finger == null || !finger.pressed) break
                        scope.launch { at.snapTo(finger.position) }
                    }
                } finally {
                    scope.launch { press.animateTo(0f, spring(0.5f, 300f)) }
                    scope.launch { at.animateTo(start, spring(0.45f, 300f)) }
                }
            }
        }
}

@Composable
fun rememberLiquidPress(): LiquidPress {
    val scope = rememberCoroutineScope()
    return remember(scope) { LiquidPress(scope) }
}
