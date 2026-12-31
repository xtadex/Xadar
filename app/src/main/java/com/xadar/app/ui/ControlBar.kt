package com.xadar.app.ui

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box as LayoutBox
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xadar.app.Feed
import com.xadar.app.R
import kotlin.math.roundToInt

/** Android can only blur from version 12 on; older phones get a more solid pill instead. */
private val CanBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

private val Words = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Tima.ink, fontFeatureSettings = "tnum")

/** Keeps what this draws in [layer], for [blurred] to show again. Must fill the whole screen. */
fun Modifier.blurSource(layer: GraphicsLayer): Modifier = if (!CanBlur) this else drawWithContent {
    layer.record { this@drawWithContent.drawContent() }
    drawLayer(layer)
}

/** Fills the background with a live, blurred copy of the [source] behind it. */
@Composable
private fun Modifier.blurred(source: GraphicsLayer): Modifier {
    if (!CanBlur) return background(Tima.tray.copy(alpha = 0.9f))
    val soft = rememberGraphicsLayer()
    var at by remember { mutableStateOf(Offset.Zero) }
    return onGloballyPositioned { at = it.positionInRoot() }
        .drawBehind {
            val radius = 24.dp.toPx()
            soft.renderEffect = BlurEffect(radius, radius, TileMode.Clamp)
            soft.record { translate(-at.x, -at.y) { drawLayer(source) } }
            drawLayer(soft)
            // Keeps the text readable over a bright sky.
            drawRect(Tima.stage, alpha = 0.55f)
        }
}

/** The pill at the bottom: planes, ships, stars and settings, or the compass correction while aligning. */
@Composable
fun ControlBar(
    source: GraphicsLayer,
    aligning: Boolean,
    offset: Double,
    planes: Feed,
    planeCount: Int,
    ships: Feed,
    shipCount: Int,
    stars: Boolean,
    onPlanes: () -> Unit,
    onShips: () -> Unit,
    onStars: () -> Unit,
    onSettings: () -> Unit,
    onResetAlign: () -> Unit,
    onDoneAlign: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LayoutBox(
        modifier.clip(CircleShape).blurred(source).border(1.dp, Tima.ink.copy(alpha = 0.12f), CircleShape),
    ) {
        AnimatedContent(
            aligning,
            transitionSpec = {
                fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) togetherWith fadeOut(spring(stiffness = Spring.StiffnessMedium)) using
                    SizeTransform(clip = false) { _, _ -> spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow) }
            },
            contentAlignment = Alignment.Center,
            label = "bar",
        ) { align ->
            Row(
                // Scrolls only where very large text does not fit.
                Modifier.horizontalScroll(rememberScrollState()).padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (align) {
                    Text("Compass ${if (offset > 0) "+" else ""}${offset.roundToInt()}°", Modifier.padding(horizontal = 14.dp), style = Words)
                    Action("Reset", Tima.ink, onResetAlign)
                    Action("Done", Tima.accentText, onDoneAlign)
                } else {
                    Toggle("Planes", if (planes.loaded) planeCount else null, planes.on, onPlanes) { Dot(it, Color(OverlayPainter.BLUE)) }
                    Toggle("Ships", if (ships.loaded) shipCount else null, ships.on, onShips) { Dot(it, Color(OverlayPainter.RED)) }
                    Toggle("Stars", null, stars, onStars) { on ->
                        val tint by animateColorAsState(if (on) Tima.ink else Tima.text, label = "star")
                        Icon(painterResource(R.drawable.ic_stars), null, Modifier.size(16.dp), tint = tint)
                    }
                    LayoutBox(
                        Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onSettings), Alignment.Center,
                    ) { Icon(painterResource(R.drawable.ic_settings), "Settings", Modifier.size(22.dp), tint = Tima.ink) }
                }
            }
        }
    }
}

@Composable
private fun Toggle(name: String, count: Int?, on: Boolean, onToggle: () -> Unit, mark: @Composable (Boolean) -> Unit) {
    val ink by animateColorAsState(if (on) Tima.ink else Tima.text, label = "ink")
    Row(
        Modifier.clip(CircleShape).toggleable(on, role = Role.Switch) { onToggle() }
            .animateContentSize(spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow))
            .height(48.dp).padding(horizontal = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        mark(on)
        Text(if (on && count != null) "$name $count" else name, style = Words, color = ink, maxLines = 1)
    }
}

/** Filled while on, an empty ring while off, so it does not rely on colour alone. */
@Composable
private fun Dot(on: Boolean, color: Color) {
    val fill by animateColorAsState(if (on) color else Color.Transparent, label = "dot")
    val edge by animateColorAsState(if (on) color else Tima.text, label = "edge")
    LayoutBox(Modifier.size(10.dp).background(fill, CircleShape).border(1.5.dp, edge, CircleShape))
}

@Composable
private fun Action(name: String, color: Color, onClick: () -> Unit) {
    LayoutBox(
        Modifier.clip(CircleShape).clickable(role = Role.Button, onClick = onClick).height(48.dp).padding(horizontal = 14.dp),
        Alignment.Center,
    ) { Text(name, style = Words, color = color) }
}
