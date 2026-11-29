package app.lody.android.chat

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import app.lody.android.designsystem.LodyOpacity
import app.lody.android.designsystem.LodySize
import app.lody.android.designsystem.LodyTheme
import kotlin.math.PI
import kotlin.math.cos

/**
 * Page colour over a floating header, fading out below it so content reads beneath. Shared by the
 * conversation header and the changed-files sheets so the two treatments cannot drift.
 */
@Composable
internal fun Modifier.pageHeaderFade(): Modifier {
    val base = LodyTheme.colors.bgBase
    val fade = LodySize.headerFade
    return drawBehind {
        val fadePx = fade.toPx()
        drawRect(
            Brush.verticalGradient(
                0f to base,
                size.height / (size.height + fadePx) to base.copy(alpha = 0.92f),
                1f to base.copy(alpha = 0f),
                endY = size.height + fadePx,
            ),
            size = Size(size.width, size.height + fadePx),
        )
    }
}

/**
 * Raised-cosine vertical gradient stops for [pageBottomFade], matching iOS `LodyEdgeFade`.
 * Fades from transparent at the top of `overlapPx + heightPx` to [maxAlpha] over [fadeHeightPx],
 * then holds [maxAlpha] down to the bottom edge.
 */
internal fun bottomFadeStops(
    heightPx: Float,
    overlapPx: Float,
    fadeHeightPx: Float,
    base: Color,
    maxAlpha: Float = LodyOpacity.bottomFade,
    steps: Int = 16,
): Array<Pair<Float, Color>> {
    if (heightPx <= 0f) return emptyArray()
    val totalHeight = heightPx + overlapPx.coerceAtLeast(0f)
    val clampedFade = fadeHeightPx.coerceIn(0f, totalHeight)
    val fadeFraction = if (totalHeight > 0f) clampedFade / totalHeight else 1f
    val clampedSteps = steps.coerceAtLeast(1)
    val stops = ArrayList<Pair<Float, Color>>(clampedSteps + 2)
    for (i in 0..clampedSteps) {
        val progress = i.toFloat() / clampedSteps
        val eased = ((1.0 - cos(PI * progress)) / 2.0).toFloat()
        stops += (progress * fadeFraction) to base.copy(alpha = eased * maxAlpha)
    }
    if (fadeFraction < 1f) {
        stops += 1f to base.copy(alpha = maxAlpha)
    }
    return stops.toTypedArray()
}

/**
 * Page colour behind floating bottom chrome, fading in from transparent above it so scrolled
 * transcript content reads faintly beneath without competing with the controls. Mirrors iOS `LodyEdgeFade`.
 */
@Composable
internal fun Modifier.pageBottomFade(): Modifier {
    val base = LodyTheme.colors.bgBase
    val overlap = LodySize.bottomFadeOverlap
    val fadeHeight = LodySize.bottomFadeHeight
    return drawWithCache {
        val overlapPx = overlap.toPx()
        val stops = bottomFadeStops(size.height, overlapPx, fadeHeight.toPx(), base)
        val brush = if (stops.isEmpty()) null else Brush.verticalGradient(
            colorStops = stops,
            startY = -overlapPx,
            endY = size.height,
        )
        val topLeft = Offset(0f, -overlapPx)
        val rectSize = Size(size.width, size.height + overlapPx)
        onDrawBehind {
            if (brush != null) drawRect(brush = brush, topLeft = topLeft, size = rectSize)
        }
    }
}
