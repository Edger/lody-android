package app.lody.android.designsystem

import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.MenuDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties

/**
 * The app's dropdown menu, a drop-in for Material's `DropdownMenu` (same anchor: the caller's
 * parent). On API 33+ it is a glass panel in a popup over the page, sampling the screen's
 * [LocalLodyBackdrop]; the popup leaves room round the panel for the glass shadow, and a tap in
 * that room dismisses like a tap outside. [containerColor], [tonalElevation], [shadowElevation]
 * and [border] apply only to the Material menu used below API 33.
 */
@Composable
fun LodyDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    offset: DpOffset = DpOffset(0.dp, 0.dp),
    shape: Shape = RoundedCornerShape(LodyRadius.xl),
    containerColor: Color = LodyTheme.colors.bgOverlay,
    tonalElevation: Dp = 0.dp,
    shadowElevation: Dp = MenuDefaults.ShadowElevation,
    border: BorderStroke? = null,
    /** Scale the glass panel grows from; nested menus use a subtler scale than a top-level menu. */
    enterScale: Float = 0.8f,
    /** The panel's scale and fade durations; a nested panel opens slower than a top-level menu. */
    scaleMillis: Int = LodyMotion.baseMillis,
    alphaMillis: Int = LodyMotion.fastMillis,
    /** The panel content's scroll position; a nested panel reads it to stay level with its parent row. */
    scrollState: ScrollState? = null,
    /** A nested panel's top in screen pixels; when set it replaces [offset]'s vertical part. */
    panelTopPx: Int? = null,
    /** Room at the window's bottom a nested panel may use when its parent panel was inset. */
    bottomSlackPx: Int = 0,
    /** Reports the placed panel top in screen pixels, used to align a nested panel with its row. */
    onPanelTop: ((Int) -> Unit)? = null,
    /** Reports the top the position provider chose, before the window manager's inset shift. */
    onProviderTop: ((Int) -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!lodyGlassSupported) {
        DropdownMenu(expanded, onDismissRequest, modifier, offset, shape = shape, containerColor = containerColor,
            tonalElevation = tonalElevation, shadowElevation = shadowElevation, border = border, content = content)
        return
    }
    val visible = remember { MutableTransitionState(false) }
    visible.targetState = expanded
    if (!visible.currentState && !visible.targetState) return
    val density = LocalDensity.current
    val room = MenuRoom
    var origin by remember { mutableStateOf(TransformOrigin(0.5f, 0f)) }
    val position = remember(offset, density, panelTopPx, bottomSlackPx) {
        GlassMenuPosition(offset, room, density, panelTopPx, bottomSlackPx, onProviderTop) { origin = it }
    }
    Popup(popupPositionProvider = position, onDismissRequest = onDismissRequest, properties = PopupProperties(focusable = true)) {
        val transition = rememberTransition(visible, label = "lody-menu")
        val scale by transition.animateFloat({ tween(scaleMillis, easing = LodyMotion.standard) }, label = "scale") { if (it) 1f else enterScale }
        val alpha by transition.animateFloat({ tween(alphaMillis) }, label = "alpha") { if (it) 1f else 0f }
        val panelScroll = scrollState ?: rememberScrollState()
        val view = LocalView.current
        val roomPx = with(density) { room.roundToPx() }
        var reportedTop by remember { mutableStateOf(Int.MIN_VALUE) }
        Box(
            Modifier
                .onGloballyPositioned {
                    val callback = onPanelTop ?: return@onGloballyPositioned
                    val location = IntArray(2)
                    view.getLocationOnScreen(location)
                    val top = location[1] + roomPx
                    if (top != reportedTop) {
                        reportedTop = top
                        callback(top)
                    }
                }
                .pointerInput(onDismissRequest) { detectTapGestures { onDismissRequest() } }
                .padding(room)
        ) {
            // The caller's size first, as on Material's menu: an inner limit would centre a narrower panel in it.
            Column(
                Modifier
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        this.alpha = alpha
                        transformOrigin = origin
                    }
                    .then(modifier)
                    .widthIn(min = MenuMinWidth)
                    .lodyFloatingSurface(shape)
                    .pointerInput(Unit) { detectTapGestures { } }
                    .verticalScroll(panelScroll)
                    .padding(vertical = LodySpacing.sm)
                    .width(IntrinsicSize.Max),
            ) {
                content()
            }
        }
    }
}

private val MenuRoom = 28.dp
private val MenuMinWidth = 112.dp
/** Between the anchor and the panel, above or below it. */
private val MenuGap = 8.dp
private val MenuMargin = 8.dp

/** A menu row's glyph, sized for a native `UIMenu` image rather than a toolbar icon. */
private val MenuIconSize = 20.dp

/** A menu row's height; a native `UIMenu` row is shorter than Material's 48dp list item. */
internal val LodyMenuItemHeight = 44.dp

/**
 * A menu row's icon as iOS draws it in a `UIMenu`: a 20dp glyph in the row's label colour, where
 * Material's default would be a larger glyph in the muted `onSurfaceVariant` grey.
 */
@Composable
fun LodyMenuIcon(
    image: ImageVector,
    contentDescription: String? = null,
    tint: Color = LodyTheme.colors.textPrimary,
) {
    Icon(image, contentDescription, Modifier.size(MenuIconSize), tint = tint)
}

/** The measured width of the conversation More menu, sized as iOS `UIMenu` sizes it by its widest row. */
internal val MenuWideWidth = 240.dp

/** A nested panel is this much wider than its parent and right-aligned, so it overhangs the start edge as iOS does. */
internal val MenuSubmenuOverhang = 8.dp

/** How far the parent menu dims while one of its submenus is presented, as a native `UIMenu` does. */
internal const val MenuParentDimAlpha = 0.45f

/** A nested panel grows in from a slightly smaller scale, softer than the top-level menu's 0.8. */
internal const val MenuSubmenuEnterScale = 0.92f

/**
 * Below the anchor at its start edge, [MenuGap] clear of it, moved to its end edge or above it when
 * the panel would leave the window; the popup's [room] round the panel is not counted.
 */
private class GlassMenuPosition(
    private val offset: DpOffset,
    private val room: Dp,
    private val density: Density,
    private val panelTopPx: Int?,
    private val bottomSlackPx: Int,
    private val onProviderTop: ((Int) -> Unit)?,
    private val onOrigin: (TransformOrigin) -> Unit,
) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        with(density) {
            val pad = room.roundToPx()
            val margin = MenuMargin.roundToPx()
            val dx = offset.x.roundToPx()
            val dy = offset.y.roundToPx() + MenuGap.roundToPx()
            val width = popupContentSize.width - pad * 2
            val height = popupContentSize.height - pad * 2
            val ltr = layoutDirection == LayoutDirection.Ltr
            val start = if (ltr) anchorBounds.left + dx else anchorBounds.right - width - dx
            val end = if (ltr) anchorBounds.right - width - dx else anchorBounds.left + dx
            val x = listOf(start, end).firstOrNull { it >= margin && it + width <= windowSize.width - margin }
                ?: start.coerceIn(margin, (windowSize.width - margin - width).coerceAtLeast(margin))
            val below = anchorBounds.bottom + dy
            val above = anchorBounds.top - dy - height
            val down = panelTopPx != null || below + height <= windowSize.height - margin || above < margin
            // A panel taller than the room below the anchor stays below it but moves up to the window's edge.
            // A nested panel sits at its parent row; [bottomSlackPx] returns room an inset parent window used.
            val y = if (panelTopPx != null) {
                panelTopPx.coerceIn(margin, (windowSize.height - margin - height + bottomSlackPx).coerceAtLeast(margin))
            } else if (down) {
                below.coerceAtMost((windowSize.height - margin - height).coerceAtLeast(margin))
            } else {
                above
            }
            onProviderTop?.invoke(y)
            val pivotX = ((anchorBounds.center.x - x).toFloat() / width.coerceAtLeast(1)).coerceIn(0f, 1f)
            onOrigin(TransformOrigin(pivotX, if (down) 0f else 1f))
            return IntOffset(x - pad, y - pad)
        }
    }
}
