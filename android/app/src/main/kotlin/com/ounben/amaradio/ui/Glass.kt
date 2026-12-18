package com.ounben.amaradio.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp

private val Violet = Color(0xFF7B4DFF)
private val Cyan = Color(0xFF4CE0FF)
private val Blue = Color(0xFF5B8CFF)
private val Pink = Color(0xFFFF6FC2)

/** Gradient of selected chips and the play button. */
val AccentBrush = Brush.linearGradient(listOf(Color(0xFF6D5BFF), Color(0xFF22A9F3)))

val GlassDarkColorScheme = AmaradioDarkColorScheme.copy(
    primary = Color(0xFF8B7FD6),
    onPrimary = Color(0xFF07060D),
    tertiary = Color(0xFF8B7FD6),
    background = Color.Transparent,
    // Text stays off-white so it does not dazzle at night.
    onBackground = Color(0xFFD2D0DE),
    onSurface = Color(0xFFD2D0DE),
    onSurfaceVariant = Color(0xFF9A97AE),
    surface = Color(0xF207060D),
    surfaceVariant = Color(0xF20E0C18),
    secondary = Color(0x0FFFFFFF),
    secondaryContainer = Color(0x1FFFFFFF),
    surfaceContainerLow = Color(0xF2090810),
    surfaceContainer = Color(0xF20C0B14),
    surfaceContainerHigh = Color(0xF5100E1A),
    surfaceContainerHighest = Color(0xF5151321),
    outline = Color(0x26FFFFFF)
)

val GlassLightColorScheme = AmaradioLightColorScheme.copy(
    background = Color.Transparent,
    surface = Color(0xE6FFFFFF),
    surfaceVariant = Color(0xF2F1EDFC),
    secondary = Color(0x6BFFFFFF),
    surfaceContainerLow = Color(0xF2F8F6FF),
    surfaceContainer = Color(0xF2F4F1FD),
    surfaceContainerHigh = Color(0xF5EEEAFA),
    surfaceContainerHighest = Color(0xF5E6E1F6),
    outline = Color(0x33261A5C)
)

/** Coloured gradient with soft light spots: what shines through the glass. */
fun Modifier.glassBackdrop(dark: Boolean): Modifier = drawBehind {
    drawRect(if (dark) Color(0xFF000000) else Color(0xFFEDEFFF))
    fun spot(color: Color, x: Float, y: Float, radius: Float) {
        val center = Offset(size.width * x, size.height * y)
        val r = (size.width * radius).coerceAtLeast(1f)
        // Solid core with a soft rim, so the colour blobs stay visible through the glass.
        val brush = Brush.radialGradient(
            0f to color, 0.45f to color.copy(alpha = color.alpha * 0.8f), 1f to color.copy(alpha = 0f),
            center = center, radius = r
        )
        drawCircle(brush, r, center)
    }
    // Dark mode is used in the car at night: only a faint shimmer of colour.
    val strength = if (dark) 0.13f else 0.8f
    spot(Violet.copy(alpha = strength), 0.02f, 0.08f, 0.75f)
    spot(Cyan.copy(alpha = strength), 0.98f, 0.33f, 0.70f)
    spot(Pink.copy(alpha = strength), 0.0f, 0.66f, 0.80f)
    spot(Blue.copy(alpha = strength), 0.95f, 0.93f, 0.75f)
}

/** A pane of frosted glass: translucent fill with a light edge. */
@Composable
fun Modifier.glass(shape: Shape, highlighted: Boolean = false): Modifier {
    val dark = MaterialTheme.colorScheme.onBackground.luminance() > 0.5f
    val fill = when {
        highlighted -> listOf(Violet.copy(alpha = if (dark) 0.22f else 0.42f), Cyan.copy(alpha = if (dark) 0.12f else 0.28f))
        dark -> listOf(Color.White.copy(alpha = 0.055f), Color.White.copy(alpha = 0.025f))
        else -> listOf(Color.White.copy(alpha = 0.62f), Color.White.copy(alpha = 0.34f))
    }
    val edge = when {
        highlighted -> listOf(Violet.copy(alpha = if (dark) 0.6f else 1f), Cyan.copy(alpha = if (dark) 0.4f else 1f))
        dark -> listOf(Color.White.copy(alpha = 0.14f), Color.White.copy(alpha = 0.04f))
        else -> listOf(Color.White, Color.White.copy(alpha = 0.55f))
    }
    return clip(shape)
        .background(Brush.linearGradient(fill))
        .border(1.dp, Brush.linearGradient(edge), shape)
}
