package app.lody.android.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.lody.android.designsystem.*
import app.lody.android.home.AgentMark
import app.lody.android.home.AttentionGlyph
import app.lody.android.home.ChatAttention
import app.lody.android.runtime.CatalogSession

/** One exact conversation target, with supporting content and independent reply actions. */
@Composable
internal fun RelatedConversationRow(
    session: CatalogSession?, title: String, status: String?, attention: ChatAttention?,
    enabled: Boolean, isCurrent: Boolean = false,
    settled: Boolean = false,
    trailingStatus: String? = null,
    horizontalPadding: Dp = 0.dp,
    trailingAction: (@Composable () -> Unit)? = null,
    onClick: () -> Unit, content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val colors = LodyTheme.colors
    val rowShape = if (horizontalPadding > 0.dp) RoundedCornerShape(LodyRadius.full) else RoundedCornerShape(LodyRadius.sm)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(
            Modifier.weight(1f)
                .padding(vertical = LodySpacing.xxs)
                .clip(rowShape)
                .background(if (isCurrent) colors.fillSelected else Color.Transparent, rowShape)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .semantics { selected = isCurrent; if (status != null) stateDescription = status }
                .padding(horizontal = horizontalPadding, vertical = LodySpacing.sm),
        ) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = LodySize.controlXs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(LodySpacing.sm),
            ) {
                AgentMark(session?.cliType, session?.agentType, colors.textSecondary, Modifier.size(LodyIconSize.sm))
                Text(title, Modifier.weight(1f), style = LodyTheme.typography.callout, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (attention != null) {
                    Box(Modifier.size(LodyIconSize.sm), contentAlignment = Alignment.Center) {
                        AttentionGlyph(attention)
                    }
                } else if (settled) {
                    Icon(LodyIcons.StateDone, contentDescription = null, tint = colors.iconTertiary, modifier = Modifier.size(LodyIconSize.sm))
                } else if (shouldShowTrailingStatus(attention, settled, trailingStatus)) {
                    Text(
                        trailingStatus!!,
                        Modifier.layout { measurable, constraints ->
                            val maxW = if (constraints.hasBoundedWidth) (constraints.maxWidth * 0.27f).toInt().coerceAtLeast(1) else constraints.maxWidth
                            val placeable = measurable.measure(constraints.copy(maxWidth = minOf(constraints.maxWidth, maxW)))
                            layout(placeable.width, placeable.height) {
                                placeable.placeRelative(0, 0)
                            }
                        },
                        style = LodyTheme.typography.captionRegular,
                        color = colors.textTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (content != null) {
                Spacer(Modifier.height(LodySpacing.xs))
                Column(
                    Modifier.padding(start = LodyIconSize.sm + LodySpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(LodySpacing.xs),
                    content = content,
                )
            }
        }
        if (trailingAction != null) {
            trailingAction()
        }
    }
}

@Composable
internal fun ConversationBranch(depth: Int, continuing: Set<Int>, content: @Composable () -> Unit) {
    val colors = LodyTheme.colors
    val level = LodySpacing.xxl
    val indent = level * depth.coerceAtMost(8)
    val titleLineHeight = with(LocalDensity.current) { LodyTheme.typography.callout.lineHeight.toDp() }
    val turnY = treeBranchTurnY(titleLineHeight = titleLineHeight)
    Column(Modifier.fillMaxWidth().drawBehind {
        val step = level.toPx()
        val turn = turnY.toPx()
        val stroke = Stroke((LodySpacing.xxs / 2).toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        for (i in 1..depth.coerceAtMost(8)) {
            val x = (i - 1) * step + LodyLayout.treeRailOffset.toPx()
            val path = Path()
            // Only the last sibling turns; the others pass one unbroken trunk.
            if (i == depth.coerceAtMost(8) && i !in continuing) {
                val fork = maxOf(0f, turn - LodySpacing.md.toPx())
                path.moveTo(x, 0f)
                path.lineTo(x, fork)
                path.cubicTo(x, turn - LodyRadius.sm.toPx(), x + LodySpacing.xs.toPx(), turn, i * step - LodySpacing.xs.toPx(), turn)
            }
            if (i in continuing) { path.moveTo(x, 0f); path.lineTo(x, size.height) }
            drawPath(path, colors.borderDefault, style = stroke)
        }
    }.padding(start = indent)) {
        content()
    }
}

/** Tabs share a horizontal viewport. Compose scroll semantics remain available without a scrollbar. */
@Composable
internal fun ConversationTabStrip(count: Int, rowPadding: Dp = 0.dp, content: @Composable (Int) -> Unit) {
    val scroll = rememberScrollState()
    val expandModifier = if (rowPadding > 0.dp) {
        Modifier.fillMaxWidth().layout { measurable, constraints ->
            val padPx = rowPadding.roundToPx()
            val widenedMax = if (constraints.hasBoundedWidth) constraints.maxWidth + 2 * padPx else constraints.maxWidth
            val widenedMin = if (constraints.hasBoundedWidth) (constraints.minWidth + 2 * padPx).coerceAtMost(widenedMax) else constraints.minWidth
            val placeable = measurable.measure(constraints.copy(minWidth = widenedMin, maxWidth = widenedMax))
            layout(constraints.maxWidth, placeable.height) {
                placeable.placeRelative(-padPx, 0)
            }
        }
    } else {
        Modifier.fillMaxWidth()
    }
    BoxWithConstraints(expandModifier) {
        val cellWidth = tabStripCellWidth(maxWidth, count)
        val itemGap = tabStripItemGap(rowPadding)
        Row(
            Modifier.fillMaxWidth().horizontalFadingEdges(scroll, fadeWidth = LodySpacing.md).horizontalScroll(scroll),
            horizontalArrangement = Arrangement.spacedBy(itemGap),
        ) {
            repeat(count) { index -> Box(Modifier.width(cellWidth)) { content(index) } }
        }
    }
}

internal fun tabStripCellWidth(maxWidth: Dp, count: Int): Dp =
    if (count == 1) maxWidth else minOf(maxWidth, maxWidth.times(0.88f).coerceIn(220.dp, 300.dp))

internal fun tabStripItemGap(rowPadding: Dp): Dp =
    (LodySpacing.lg - rowPadding * 2).coerceAtLeast(0.dp)

internal fun shouldShowTrailingStatus(
    attention: ChatAttention?,
    settled: Boolean,
    trailingStatus: String?,
): Boolean = attention == null && !settled && !trailingStatus.isNullOrBlank()

internal fun treeBranchTurnY(
    firstRowMinHeight: Dp = LodySize.controlXs,
    titleLineHeight: Dp,
): Dp = LodySpacing.xxs + LodySpacing.sm + maxOf(firstRowMinHeight, titleLineHeight) / 2
