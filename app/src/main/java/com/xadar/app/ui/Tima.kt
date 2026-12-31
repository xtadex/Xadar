package com.xadar.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * The TimaUI look (https://github.com/ttttima/AI-skills): fixed greys plus one contrast colour,
 * which may only change in lightness, by up to ten points. No other colours.
 */
object Tima {
    const val WHITE_SMOKE = 0xFFF2F2F2.toInt()
    const val SILVER_2 = 0xFFCCCCCC.toInt()
    const val SILVER = 0xFFA5A5A5.toInt()
    const val ONYX = 0xFF131316.toInt()
    const val ACCENT = 0xFF2F5BFF.toInt()
    const val ACCENT_HI = 0xFF6283FF.toInt()

    // Roles, on the dark ramp.
    val stage = Color(ONYX)
    val tray = Color(0xFF1C1C21)
    val raise = Color(0xFF26262C)
    val line = Color(0xFF2F3037)
    val track = Color(0xFF393A41)
    val mark = Color(0xFF5B5C62)
    val ink = Color(WHITE_SMOKE)
    val text = Color(SILVER)
    val accent = Color(ACCENT)
    val accentText = Color(ACCENT_HI)
}

private val Scheme = darkColorScheme(
    primary = Tima.accent, onPrimary = Tima.ink,
    primaryContainer = Tima.raise, onPrimaryContainer = Tima.ink,
    secondaryContainer = Tima.track, onSecondaryContainer = Tima.ink,
    background = Tima.stage, onBackground = Tima.ink,
    surface = Tima.tray, onSurface = Tima.ink, onSurfaceVariant = Tima.text,
    surfaceVariant = Tima.raise, surfaceContainerHighest = Tima.raise,
    outline = Tima.mark, outlineVariant = Tima.line,
    error = Tima.accentText, onError = Tima.ink,
)

private val Rounded = Shapes(
    small = RoundedCornerShape(10.dp), medium = RoundedCornerShape(14.dp), large = RoundedCornerShape(22.dp),
)

@Composable
fun TimaTheme(content: @Composable () -> Unit) = MaterialTheme(colorScheme = Scheme, shapes = Rounded, content = content)
