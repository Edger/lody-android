package app.lody.android.chat

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import app.lody.android.R
import app.lody.android.designsystem.*
import app.lody.android.home.ChatAttention
import app.lody.android.runtime.*

@Composable
internal fun OperationCards(events: List<OperationEvent>, sessions: List<CatalogSession>, navigate: (String) -> Unit) {
    val colors = LodyTheme.colors
    val quoter = LocalMessageQuoter.current
    val fullReplyFallback = stringResource(R.string.chat_operation_full_reply)
    var savedReply by remember { mutableStateOf<SavedReplySheet?>(null) }
    savedReply?.let { sheet ->
        val card = sheet.card
        LodyGlassFormSheet(
            title = sheet.title,
            closeLabel = stringResource(R.string.message_close),
            onDismiss = { savedReply = null },
            closeAtEnd = true,
        ) {
            if (card.replyTruncated) Text(stringResource(R.string.chat_operation_reply_truncated), style = LodyTheme.typography.footnote, color = colors.textSecondary)
            if (quoter != null) {
                CompositionLocalProvider(
                    LocalMessageQuoter provides { text -> savedReply = null; quoter(text) },
                    LocalTranscriptSelection provides null,
                ) {
                    QuotableSelection { MarkdownBlock(card.reply.orEmpty()) }
                }
            } else {
                SelectionContainer { MarkdownBlock(card.reply.orEmpty()) }
            }
        }
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = TranscriptMargin), verticalArrangement = Arrangement.spacedBy(LodySpacing.sm)) {
        events.forEach { event ->
            var expanded by remember(event.id) { mutableStateOf(false) }
            Column(Modifier.fillMaxWidth()) {
                if (event.memberCount != null) {
                    Text(
                        stringResource(if (event.deliveryUnknown) R.string.chat_operation_batch_unknown else R.string.chat_operation_batch, event.memberCount),
                        modifier = Modifier.padding(vertical = LodySpacing.xs),
                        style = LodyTheme.typography.callout,
                        color = colors.textPrimary,
                    )
                }
                val headerState = resolveOperationHeaderState(event.creates, event.cards.size)
                if (headerState.visible) {
                    val headerTitle = stringResource(R.string.chat_operation_created, event.cards.size)
                    if (headerState.collapsible) {
                        Row(
                            Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(LodyRadius.sm))
                                .clickable(role = Role.Button) { expanded = !expanded }
                                .padding(vertical = LodySpacing.xs),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(LodySpacing.xs),
                        ) {
                            Icon(
                                LodyIcons.ChevronDown,
                                contentDescription = stringResource(if (expanded) R.string.chat_operation_less else R.string.chat_operation_more),
                                tint = colors.textSecondary,
                                modifier = Modifier.size(LodyIconSize.sm).graphicsLayer { rotationZ = if (expanded) 0f else -90f },
                            )
                            Text(headerTitle, style = LodyTheme.typography.callout, color = colors.textPrimary)
                        }
                    } else {
                        Text(
                            headerTitle,
                            modifier = Modifier.padding(vertical = LodySpacing.xs),
                            style = LodyTheme.typography.callout,
                            color = colors.textPrimary,
                        )
                    }
                }
                event.outcome?.let { outcome ->
                    Text(
                        stringResource(
                            when (outcome) {
                                "failed" -> R.string.chat_operation_outcome_failed
                                "cancelled" -> R.string.chat_operation_outcome_cancelled
                                else -> R.string.chat_operation_partial
                            },
                        ),
                        style = LodyTheme.typography.callout,
                        color = colors.textPrimary,
                    )
                }
                event.error?.let { Text(it, style = LodyTheme.typography.footnote, color = colors.textSecondary) }
                val visibleCards = if (expanded || !event.creates) event.cards else event.cards.take(5)
                val groups = visibleCards.groupBy { card ->
                    val session = sessions.firstOrNull { it.id == card.sessionId }
                    session?.parentSessionId ?: card.sessionId ?: card
                }.values.toList()
                val groupDepths = groups.map { operationGroupDepth(it, sessions) }
                groups.forEachIndexed { groupIndex, cards ->
                    val depth = groupDepths[groupIndex]
                    val continuing = if (depth > 0 && groupIndex < groups.lastIndex && groupDepths[groupIndex + 1] > 0) setOf(1) else emptySet()
                    ConversationBranch(depth = depth, continuing = continuing) {
                        ConversationTabStrip(cards.size) { cardIndex ->
                            val card = cards[cardIndex]
                            val target = SessionRelations.target(card.sessionId, sessions)
                            val attention = when (card.status) {
                                "running" -> ChatAttention.Running
                                "failed" -> ChatAttention.Failed
                                else -> null
                            }
                            val settled = attention == null && card.status == "succeeded"
                            val interaction = resolveOperationCardInteraction(
                                creates = event.creates,
                                reply = card.reply,
                                hasTarget = target != null,
                            )
                            val rowTitle = target?.title?.takeIf { it.isNotBlank() } ?: card.label ?: stringResource(R.string.chat_operation_conversation)
                            val replySheetTitle = resolveOperationReplySheetTitle(
                                targetTitle = target?.title,
                                cardLabel = card.label,
                                fallback = fullReplyFallback,
                            )
                            val hasSupportingContent = card.status == "cancelled" ||
                                !card.detail.isNullOrBlank() ||
                                card.reply != null ||
                                card.replyTruncated ||
                                (card.sessionId != null && target == null)
                            RelatedConversationRow(
                                session = target,
                                title = rowTitle,
                                status = stringResource(when (card.status) { "created" -> if (event.sentMessages) R.string.chat_operation_sent_status else R.string.chat_operation_ready; "running" -> R.string.chat_operation_running; "succeeded" -> R.string.chat_operation_succeeded; "failed" -> R.string.chat_operation_failed; else -> R.string.chat_operation_cancelled }),
                                attention = attention,
                                settled = settled,
                                enabled = interaction.bodyAction != OperationCardBodyAction.None,
                                trailingAction = if (interaction.showOpenButton) {
                                    {
                                        IconButton(
                                            onClick = { target?.let { navigate(it.id) } },
                                            enabled = interaction.openButtonEnabled,
                                            modifier = Modifier.size(LodySize.touchTarget),
                                        ) {
                                            Icon(
                                                LodyIcons.ArrowUpRight,
                                                contentDescription = stringResource(R.string.chat_operation_open),
                                                tint = if (interaction.openButtonEnabled) colors.textPrimary else colors.textTertiary,
                                                modifier = Modifier.size(LodyIconSize.md),
                                            )
                                        }
                                    }
                                } else null,
                                onClick = {
                                    when (interaction.bodyAction) {
                                        OperationCardBodyAction.OpenReply -> savedReply = SavedReplySheet(card, replySheetTitle)
                                        OperationCardBodyAction.OpenSession -> target?.let { navigate(it.id) }
                                        OperationCardBodyAction.None -> Unit
                                    }
                                },
                                content = if (hasSupportingContent) {
                                    {
                                        if (card.status == "cancelled") Text(stringResource(R.string.chat_operation_cancelled), style = LodyTheme.typography.captionRegular, color = colors.textSecondary)
                                        card.detail?.takeIf { it.isNotBlank() }?.let { Text(it.replace(Regex("\\s+"), " ").trim().take(240), maxLines = 1, overflow = TextOverflow.Ellipsis, style = LodyTheme.typography.captionRegular, color = colors.textSecondary) }
                                        card.reply?.let { Text(it.replace(Regex("\\s+"), " ").trim().take(240), maxLines = 1, overflow = TextOverflow.Ellipsis, style = LodyTheme.typography.captionRegular, color = colors.textSecondary) }
                                        if (card.replyTruncated) Text(stringResource(R.string.chat_operation_reply_truncated), style = LodyTheme.typography.captionRegular, color = colors.textSecondary)
                                        if (card.sessionId != null && target == null) Text(stringResource(R.string.chat_operation_unavailable), style = LodyTheme.typography.captionRegular, color = colors.textSecondary)
                                    }
                                } else null,
                            )
                        }
                    }
                }
            }
        }
    }
}

internal data class SavedReplySheet(val card: OperationCard, val title: String)

internal fun resolveOperationReplySheetTitle(
    targetTitle: String?,
    cardLabel: String?,
    fallback: String,
): String = targetTitle?.trim()?.takeIf { it.isNotEmpty() }
    ?: cardLabel?.trim()?.takeIf { it.isNotEmpty() }
    ?: fallback

internal enum class OperationCardBodyAction { OpenReply, OpenSession, None }

internal data class OperationCardInteraction(
    val bodyAction: OperationCardBodyAction,
    val showOpenButton: Boolean,
    val openButtonEnabled: Boolean,
)

internal fun resolveOperationCardInteraction(
    creates: Boolean,
    reply: String?,
    hasTarget: Boolean,
): OperationCardInteraction {
    val hasReply = !creates && !reply.isNullOrBlank()
    val bodyAction = when {
        hasReply -> OperationCardBodyAction.OpenReply
        hasTarget -> OperationCardBodyAction.OpenSession
        else -> OperationCardBodyAction.None
    }
    return OperationCardInteraction(
        bodyAction = bodyAction,
        showOpenButton = hasReply,
        openButtonEnabled = hasTarget,
    )
}

internal data class OperationHeaderState(val visible: Boolean, val collapsible: Boolean)

internal fun resolveOperationHeaderState(creates: Boolean, cardCount: Int): OperationHeaderState =
    OperationHeaderState(visible = creates && cardCount > 0, collapsible = creates && cardCount > 5)

internal fun operationGroupDepth(
    cards: List<OperationCard>,
    sessions: List<CatalogSession>,
): Int {
    val byId = sessions.associateBy { it.id }
    val rootId = cards.firstOrNull()?.sessionId?.let { id ->
        byId[id]?.parentSessionId ?: id
    } ?: return 0
    val root = byId[rootId] ?: return 0
    val isOpenedRoot = root.parentSessionId == null && root.openedBySessionId != null
    return if (isOpenedRoot && cards.any { it.sessionId == root.id }) 1 else 0
}
