package app.lody.android.chat

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import app.lody.android.R
import app.lody.android.designsystem.*
import app.lody.android.home.AgentLogo
import app.lody.android.home.AgentMark

@Composable
internal fun ChatSettledCard(
    entry: ChatEntry.SettledCard,
    expanded: Boolean,
    onToggle: () -> Unit,
    navigateSession: (String) -> Unit,
) {
    val colors = LodyTheme.colors
    val type = LodyTheme.typography
    val collapsible = entry.targets.size > SETTLED_COLLAPSE_LIMIT
    val visibleTargets = if (collapsible && !expanded) entry.targets.take(SETTLED_COLLAPSE_LIMIT) else entry.targets
    val rowsScroll = rememberScrollState()
    LaunchedEffect(expanded) {
        if (!expanded) rowsScroll.scrollTo(0)
    }

    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = TranscriptMargin, vertical = LodyLayout.settledCardVerticalMargin),
        shape = RoundedCornerShape(LodyRadius.settledCard),
        color = colors.bgRaised,
        border = BorderStroke(LodyStroke.hairline, colors.borderSubtle),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = LodySpacing.md, vertical = LodySpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(LodySpacing.xs + LodySpacing.xxs),
            ) {
                Icon(
                    LodyIcons.StateDone,
                    contentDescription = null,
                    tint = colors.stateDone,
                    modifier = Modifier.size(LodyIconSize.settled),
                )
                Text(
                    pluralStringResource(R.plurals.chat_settled_count, entry.targets.size, entry.targets.size),
                    style = type.footnote,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            val rowsModifier = if (collapsible && expanded) {
                Modifier.fillMaxWidth().heightIn(max = LodySize.settledCardMaxHeight).verticalScroll(rowsScroll)
            } else {
                Modifier.fillMaxWidth()
            }
            Column(rowsModifier) {
                visibleTargets.forEachIndexed { index, item ->
                    if (index > 0) {
                        HorizontalDivider(
                            Modifier.padding(horizontal = LodySpacing.md),
                            thickness = LodyStroke.hairline,
                            color = colors.borderSubtle,
                        )
                    }
                    SettledTargetRow(item, navigateSession)
                }
            }

            if (collapsible) {
                HorizontalDivider(
                    Modifier.padding(horizontal = LodySpacing.md),
                    thickness = LodyStroke.hairline,
                    color = colors.borderSubtle,
                )
                Row(
                    Modifier.fillMaxWidth()
                        .clickable(role = Role.Button, onClick = onToggle)
                        .padding(vertical = LodySpacing.md),
                    horizontalArrangement = Arrangement.spacedBy(LodySpacing.xs + LodySpacing.xxs, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        LodyIcons.ChevronDown,
                        contentDescription = null,
                        tint = colors.iconSecondary,
                        modifier = Modifier.size(LodyIconSize.xs).graphicsLayer { rotationZ = if (expanded) 180f else 0f },
                    )
                    Text(
                        stringResource(if (expanded) R.string.chat_settled_collapse else R.string.chat_settled_expand),
                        style = type.label,
                        color = colors.textSecondary,
                    )
                }
            } else {
                Spacer(Modifier.height(LodySpacing.xs))
            }
        }
    }
}

@Composable
private fun SettledTargetRow(item: SettledRowItem, navigateSession: (String) -> Unit) {
    val colors = LodyTheme.colors
    val type = LodyTheme.typography
    val customLabel = stringResource(R.string.settings_agent_kind_custom)
    val deferredText = if (item.deferred) stringResource(R.string.chat_settled_deferred) else null
    val hasTrailingBadge = item.roleBadge != null || item.hasLiveAgent

    BoxWithConstraints(
        Modifier.fillMaxWidth()
            .then(if (item.actionable) Modifier.clickable(role = Role.Button) { navigateSession(item.sessionId) } else Modifier)
            .padding(horizontal = LodySpacing.md, vertical = LodySpacing.sm),
    ) {
        val badgeMaxWidth = minOf(
            LodyLayout.settledBadgeMaxWidth,
            maxWidth * LodyLayout.settledBadgeMaxWidthFraction,
        )
        val inlineDeferred = deferredText != null && maxWidth >= LodyLayout.settledTitleMinWidth + badgeMaxWidth + LodySpacing.lg * 2
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(LodySpacing.sm),
        ) {
            Column(Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(LodySpacing.xs),
                ) {
                    Text(
                        item.title,
                        style = type.subhead,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (deferredText != null && inlineDeferred) {
                        Text(
                            deferredText,
                            style = type.footnote,
                            color = colors.textTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (deferredText != null && !inlineDeferred) {
                    Text(
                        deferredText,
                        style = type.footnote,
                        color = colors.textTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (hasTrailingBadge) {
                Row(
                    Modifier.widthIn(max = badgeMaxWidth),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(LodySpacing.xs),
                ) {
                    if (item.roleBadge != null) {
                        Text(item.roleBadge.resolvedEmoji, style = type.footnote, maxLines = 1)
                        Text(
                            item.roleBadge.name,
                            style = type.footnote,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    } else {
                        AgentMark(item.cliType, item.agentType, colors.iconSecondary, Modifier.size(LodyIconSize.sm))
                        Text(
                            AgentLogo.displayName(item.cliType, item.agentType, customLabel = customLabel),
                            style = type.footnote,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ChatSettledNotice(entry: ChatEntry.SettledNotice, navigateSession: (String) -> Unit) {
    val colors = LodyTheme.colors
    val type = LodyTheme.typography
    BoxWithConstraints(
        Modifier.fillMaxWidth()
            .heightIn(min = LodySize.listRow)
            .padding(horizontal = TranscriptMargin, vertical = LodySpacing.sm),
        contentAlignment = Alignment.Center,
    ) {
        val centerMaxWidth = (maxWidth - LodySpacing.xxl * 2).coerceAtLeast(LodySpacing.none)
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SettledDashLine(Modifier.weight(1f), colors.borderSubtle)
            Row(
                Modifier.widthIn(max = centerMaxWidth).padding(horizontal = LodySpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(LodySpacing.xs),
            ) {
                Icon(
                    LodyIcons.StateDone,
                    contentDescription = null,
                    tint = colors.stateDone,
                    modifier = Modifier.size(LodyIconSize.settled),
                )
                val sourceId = entry.sourceSessionId
                if (sourceId == null) {
                    Text(
                        stringResource(R.string.chat_settled_self),
                        style = type.footnote,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    val (prefix, suffix) = SettledPresentation.bySourceParts(stringResource(R.string.chat_settled_by_source))
                    if (prefix.isNotEmpty()) {
                        Text(prefix, style = type.footnote, color = colors.textSecondary, maxLines = 1)
                    }
                    Text(
                        entry.sourceTitle.orEmpty(),
                        style = type.label,
                        color = if (entry.sourceActionable) colors.textPrimary else colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .then(if (entry.sourceActionable) Modifier.clickable(role = Role.Button) { navigateSession(sourceId) } else Modifier),
                    )
                    if (suffix.isNotEmpty()) {
                        Text(suffix, style = type.footnote, color = colors.textSecondary, maxLines = 1)
                    }
                }
            }
            SettledDashLine(Modifier.weight(1f), colors.borderSubtle)
        }
    }
}

@Composable
private fun SettledDashLine(modifier: Modifier, color: androidx.compose.ui.graphics.Color) {
    Canvas(modifier.height(LodyStroke.default)) {
        val dashPx = LodySize.settledDash.toPx()
        drawLine(
            color = color,
            start = Offset(0f, size.height / 2f),
            end = Offset(size.width, size.height / 2f),
            strokeWidth = size.height,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(dashPx, dashPx)),
        )
    }
}
