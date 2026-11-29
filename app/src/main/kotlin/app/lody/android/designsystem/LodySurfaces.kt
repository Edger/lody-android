package app.lody.android.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp

/**
 * Hairline outline for floating capsules and popovers: softened in light mode so `#D2D2D2` on
 * white matches iOS glass edges, while dark mode keeps full `borderSubtle` contrast.
 */
@Composable
fun lodyFloatingOutlineColor(): Color {
    val colors = LodyTheme.colors
    return if (colors.bgOverlay.luminance() > 0.5f) colors.borderSubtle.copy(alpha = 0.5f) else colors.borderSubtle
}

/**
 * Floating surface with drop shadow, overlay fill (optionally translucent via [surfaceAlpha]), and
 * optional hairline outline — the Android stand-in for iOS Liquid Glass surfaces. Apply before
 * padding so the surface wraps the content.
 */
@Composable
fun Modifier.lodyFloatingSurface(
    shape: Shape = CircleShape,
    elevation: LodyElevation = LodyElevations.sm,
    outline: Boolean = true,
    surfaceAlpha: Float = 1f,
): Modifier {
    val colors = LodyTheme.colors
    val surface = dropShadow(shape, elevation.shadow())
        .clip(shape)
        .background(colors.bgOverlay.copy(alpha = surfaceAlpha), shape)
    return if (outline) surface.border(0.5.dp, lodyFloatingOutlineColor(), shape) else surface
}

/**
 * The floating bar-item surface: overlay fill, hairline outline and the small shadow, the Android
 * stand-in for iOS `LodyGlass` capsules. Apply before padding so the surface wraps the content.
 */
@Composable
fun Modifier.lodyFloatingCapsule(
    elevation: LodyElevation = LodyElevations.sm,
    outline: Boolean = true,
    surfaceAlpha: Float = 1f,
): Modifier = lodyFloatingSurface(CircleShape, elevation, outline, surfaceAlpha)
