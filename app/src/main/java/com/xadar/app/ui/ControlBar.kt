package com.xadar.app.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box as LayoutBox
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop
import com.xadar.app.Feed
import com.xadar.app.R
import kotlin.math.roundToInt

private val Words = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Tima.ink, fontFeatureSettings = "tnum")
private val Caption = TextStyle(fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold, color = Tima.ink, fontFeatureSettings = "tnum")

/**
 * The floating bar: a liquid glass capsule with planes, ships and stars, and a glass button for the
 * settings next to it. While aligning it shows the compass correction instead.
 */
@Composable
fun ControlBar(
    backdrop: Backdrop,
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
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        val press = rememberLiquidPress()
        LayoutBox(
            Modifier.weight(1f, fill = false).glass(backdrop, CircleShape, layer = press.layer).then(press.touch),
        ) {
            AnimatedContent(
                aligning,
                transitionSpec = {
                    fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) togetherWith fadeOut(spring(stiffness = Spring.StiffnessMedium)) using
                        SizeTransform(clip = false) { _, _ -> spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow) }
                },
                contentAlignment = Alignment.Center,
                label = "bar",
            ) { align ->
                Row(
                    // Scrolls only where very large text does not fit.
                    Modifier.horizontalScroll(rememberScrollState()).padding(8.dp).heightIn(min = 54.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (align) {
                        Text("Compass ${if (offset > 0) "+" else ""}${offset.roundToInt()}°", Modifier.padding(horizontal = 16.dp), style = Words)
                        Action("Reset", Tima.text, onResetAlign)
                        Action("Done", Tima.ink, onDoneAlign)
                    } else {
                        Toggle("Planes", R.drawable.ic_plane, Color(OverlayPainter.BLUE), if (planes.loaded) planeCount else null, planes.on, onPlanes)
                        Toggle("Ships", R.drawable.ic_ship, Color(OverlayPainter.RED), if (ships.loaded) shipCount else null, ships.on, onShips)
                        Toggle("Stars", R.drawable.ic_stars, Tima.ink, null, stars, onStars)
                    }
                }
            }
        }
        AnimatedVisibility(
            !aligning,
            enter = fadeIn() + expandHorizontally(clip = false),
            exit = fadeOut() + shrinkHorizontally(clip = false),
        ) {
            val own = rememberLiquidPress()
            LayoutBox(
                Modifier.padding(start = 12.dp).size(70.dp).glass(backdrop, CircleShape, layer = own.layer).then(own.touch)
                    .clickable(interactionSource = null, indication = null, role = Role.Button, onClick = onSettings),
                Alignment.Center,
            ) { Icon(painterResource(R.drawable.ic_settings), "Settings", Modifier.size(24.dp), tint = Tima.ink) }
        }
    }
}

/** On: a drop of light behind a coloured icon. Off: neither, so it does not rely on colour alone. */
@Composable
private fun Toggle(name: String, @DrawableRes icon: Int, color: Color, count: Int?, on: Boolean, onToggle: () -> Unit) {
    val drop by animateFloatAsState(if (on) 1f else 0f, spring(dampingRatio = 0.7f, stiffness = 260f), label = "drop")
    val tint by animateColorAsState(if (on) color else Tima.ink.copy(alpha = 0.75f), tween(300), label = "tint")
    val ink by animateColorAsState(if (on) Tima.ink else Tima.ink.copy(alpha = 0.75f), tween(300), label = "ink")
    Column(
        Modifier.clip(CircleShape)
            .drawBehind {
                if (drop > 0.01f) scale(0.6f + 0.4f * drop) {
                    val round = CornerRadius(size.height / 2)
                    val light = drop.coerceIn(0f, 1f)
                    drawRoundRect(Color.White, cornerRadius = round, alpha = 0.16f * light)
                    drawRoundRect(Color.White, cornerRadius = round, alpha = 0.22f * light, style = Stroke(1.dp.toPx()))
                }
            }
            .toggleable(on, interactionSource = null, indication = null, role = Role.Switch) { onToggle() }
            .widthIn(min = 75.dp).heightIn(min = 54.dp).padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        Icon(painterResource(icon), null, Modifier.size(22.dp), tint = tint)
        AnimatedContent(
            if (on && count != null) "$name $count" else name,
            transitionSpec = { fadeIn(tween(260, 60)) togetherWith fadeOut(tween(200)) using SizeTransform(clip = false) },
            contentAlignment = Alignment.Center, label = "count",
        ) { Text(it, style = Caption, color = ink, maxLines = 1) }
    }
}

@Composable
private fun Action(name: String, color: Color, onClick: () -> Unit) {
    LayoutBox(
        Modifier.clip(CircleShape).clickable(role = Role.Button, onClick = onClick).heightIn(min = 54.dp).padding(horizontal = 16.dp),
        Alignment.Center,
    ) { Text(name, style = Words, color = color) }
}
