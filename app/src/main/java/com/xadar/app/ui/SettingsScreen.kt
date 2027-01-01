package com.xadar.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box as LayoutBox
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kyant.backdrop.Backdrop
import com.xadar.app.R
import com.xadar.app.settings.Settings
import com.xadar.app.settings.SettingsStore
import com.xadar.app.settings.Units
import com.xadar.app.update.UpdateSettings
import java.util.Locale
import kotlin.math.roundToInt

/** Panels on the glass: they let a little of the picture through and catch light on the rim. */
private val Panel = Tima.tray.copy(alpha = 0.6f)
private val Rim = Tima.ink.copy(alpha = 0.1f)

private val Head = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Tima.ink)
private val Label = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Tima.ink)
private val Small = TextStyle(fontSize = 12.sp, color = Tima.text, lineHeight = 16.sp)
private val Number = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Tima.ink, fontFeatureSettings = "tnum")

@Composable
fun SettingsScreen(store: SettingsStore, backdrop: Backdrop, onAlign: () -> Unit, onAbout: () -> Unit, onClose: () -> Unit) = TimaTheme {
    BackHandler(onBack = onClose)
    val s by store.state.collectAsStateWithLifecycle()
    Surface(
        Modifier.fillMaxSize().glass(backdrop, RectangleShape, shade = 0.72f, blur = 28.dp, edge = false, solid = 1f),
        color = Color.Transparent, contentColor = Tima.ink,
    ) {
        LayoutBox(Modifier.fillMaxSize().safeDrawingPadding(), Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 560.dp).fillMaxHeight()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    RoundButton(R.drawable.ic_back, "Back", onClose)
                    Text(
                        "Settings", Modifier.weight(1f).semantics { heading() },
                        style = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.SemiBold, color = Tima.ink, letterSpacing = (-0.3).sp),
                    )
                    Text(
                        "Reset",
                        Modifier.clip(CircleShape).background(Panel).border(1.dp, Rim, CircleShape).clickable(role = Role.Button) { store.update { Settings() } }
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        style = Label,
                    )
                }
                val scroll = rememberScrollState()
                Column(
                    Modifier.softEdges(scroll).verticalScroll(scroll).padding(start = 12.dp, end = 12.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Card("Planes and ships") {
                        SliderRow("Plane range", range(s.planeRangeKm, s.units), s.planeRangeKm.toFloat(), Settings.PLANE_RANGE.floats()) { v ->
                            store.update { it.copy(planeRangeKm = v.roundToInt()) }
                        }
                        SliderRow("Ship range", range(s.shipRangeKm, s.units), s.shipRangeKm.toFloat(), Settings.SHIP_RANGE.floats()) { v ->
                            store.update { it.copy(shipRangeKm = v.roundToInt()) }
                        }
                        SliderRow("Most markers of each kind", "${s.maxEach}", s.maxEach.toFloat(), Settings.MAX_EACH.floats()) { v ->
                            store.update { it.copy(maxEach = v.roundToInt()) }
                        }
                        ToggleRow("Include hard to see", "Mark planes and ships too small for the naked eye", s.tiny) { on ->
                            store.update { it.copy(tiny = on) }
                        }
                        ToggleRow("Arrows", "Show which way to turn for what is out of view", s.arrows) { on ->
                            store.update { it.copy(arrows = on) }
                        }
                    }
                    Card("Stars and constellations") {
                        ToggleRow("Show stars", "Draw the night sky over the camera picture", s.sky) { on -> store.update { it.copy(sky = on) } }
                        SliderRow(
                            "Faintest star", magnitude(s.faintestStar), s.faintestStar, Settings.FAINTEST,
                            "Higher shows more stars. A city sky shows about 3, a dark one 6.",
                        ) { v -> store.update { it.copy(faintestStar = (v * 10).roundToInt() / 10f) } }
                        ToggleRow("Constellation lines", null, s.constellationLines) { on -> store.update { it.copy(constellationLines = on) } }
                        ToggleRow("Constellation names", null, s.constellationNames) { on -> store.update { it.copy(constellationNames = on) } }
                        ToggleRow("Star names", "Only the brightest", s.starNames) { on -> store.update { it.copy(starNames = on) } }
                    }
                    Card("Compass") {
                        ActionRow("Align compass", "Markers off to one side? Drag them into place", onAlign)
                    }
                    Card("Units") {
                        Segments(listOf("Kilometres", "Miles and feet"), s.units.ordinal) { i -> store.update { it.copy(units = Units.entries[i]) } }
                    }
                    Card("Updates") { UpdateSettings() }
                    Card("Xadar") { ActionRow("About", "How it works and where the data comes from", onAbout) }
                    Text(
                        "Stars: HYG database by David Nash (CC BY-SA 4.0). Constellation lines: Stellarium (CC BY-SA). Both were cut down for this app.",
                        Modifier.padding(horizontal = 16.dp, vertical = 4.dp), style = Small,
                    )
                }
            }
        }
    }
}

/** Lets the content melt away at the top and bottom where there is more to scroll to. */
private fun Modifier.softEdges(scroll: ScrollState) = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val deep = 28.dp.toPx()
        val above = minOf(scroll.value.toFloat(), deep)
        val below = minOf((scroll.maxValue - scroll.value).toFloat(), deep)
        if (above > 0f) drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black), 0f, above), blendMode = BlendMode.DstIn)
        if (below > 0f) {
            drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent), size.height - below, size.height), blendMode = BlendMode.DstIn)
        }
    }

private fun range(km: Int, units: Units) =
    if (units == Units.METRIC) "$km km" else String.format(Locale.getDefault(), "%.1f mi", km / 1.609344)

private fun magnitude(m: Float) = String.format(Locale.getDefault(), "mag %.1f", m)

private fun IntRange.floats() = first.toFloat()..last.toFloat()

@Composable
private fun Card(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Panel).border(1.dp, Rim, RoundedCornerShape(26.dp)).padding(16.dp)) {
        Text(title, Modifier.semantics { heading() }, style = Head)
        Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { content() }
    }
}

@Composable
internal fun ToggleRow(title: String, note: String?, on: Boolean, onChange: (Boolean) -> Unit) {
    val slide by animateFloatAsState(if (on) 1f else 0f, spring(dampingRatio = 0.75f, stiffness = 380f), label = "knob")
    val track by animateColorAsState(if (on) Tima.accent else Tima.track, tween(260), label = "track")
    Row(
        Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = onChange).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = Label)
            if (note != null) Text(note, style = Small)
        }
        LayoutBox(Modifier.size(48.dp, 28.dp).background(track, CircleShape)) {
            LayoutBox(Modifier.offset(x = 3.dp + 20.dp * slide, y = 3.dp).size(22.dp).background(Tima.ink, CircleShape))
        }
    }
}

@Composable
internal fun ActionRow(title: String, note: String, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 48.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(title, style = Label)
        Text(note, style = Small)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SliderRow(
    title: String,
    value: String,
    at: Float,
    range: ClosedFloatingPointRange<Float>,
    note: String? = null,
    onChange: (Float) -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = Label)
            Text(value, style = Number)
        }
        if (note != null) Text(note, style = Small)
        val state = remember { SliderState(at, 0, range) }
        // Between whole steps while a finger is on it, on the stored value otherwise.
        SideEffect { if (!state.isDragging) state.value = at }
        Slider(
            state = state,
            onValueChange = { state.value = it; onChange(it) },
            modifier = Modifier.height(40.dp).semantics { contentDescription = "$title, $value" },
            thumb = { LayoutBox(Modifier.size(22.dp).background(Tima.ink, CircleShape)) },
            track = {
                val part = ((state.value - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)
                LayoutBox(Modifier.fillMaxWidth().height(6.dp).background(Tima.track, CircleShape)) {
                    LayoutBox(Modifier.fillMaxWidth(part).fillMaxHeight().background(Tima.accent, CircleShape))
                }
            },
        )
    }
}

@Composable
private fun Segments(names: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val at by animateFloatAsState(selected.toFloat(), spring(dampingRatio = 0.7f, stiffness = 500f), label = "segment")
    BoxWithConstraints(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Tima.stage).padding(4.dp)) {
        val each = maxWidth / names.size
        LayoutBox(Modifier.offset(x = each * at).size(each, 44.dp).background(Tima.track, RoundedCornerShape(10.dp)))
        Row(Modifier.selectableGroup()) {
            names.forEachIndexed { i, name ->
                LayoutBox(
                    Modifier.width(each).height(44.dp).clip(RoundedCornerShape(10.dp))
                        .selectable(i == selected, role = Role.RadioButton) { onSelect(i) },
                    Alignment.Center,
                ) { Text(name, style = Label, textAlign = TextAlign.Center) }
            }
        }
    }
}

@Composable
private fun RoundButton(icon: Int, name: String, onClick: () -> Unit) {
    LayoutBox(
        Modifier.size(48.dp).clip(CircleShape).background(Panel).border(1.dp, Rim, CircleShape).clickable(role = Role.Button, onClick = onClick),
        Alignment.Center,
    ) { Icon(painterResource(icon), name, Modifier.size(22.dp), tint = Tima.ink) }
}
