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
    var savedReply by remember { mutableStateOf<OperationCard?>(null) }
    savedReply?.let { card ->
        LodyGlassFormSheet(
            title = stringResource(R.string.chat_operation_full_reply),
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
                if (event.cards.isNotEmpty() && event.creates) {
                    val headerTitle = stringResource(R.string.chat_operation_created, event.cards.size)
                    if (event.cards.size > 5) {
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
                        stringResource(when (outcome) { "failed" -> R.string.chat_operation_failed; "cancelled" -> R.string.chat_operation_cancelled; else -> R.string.chat_operation_partial }),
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
                groups.forEachIndexed { groupIndex, cards ->
                    val continuing = if (groupIndex < groups.lastIndex) setOf(1) else emptySet()
                    ConversationBranch(depth = 1, continuing = continuing) {
                        ConversationTabStrip(cards.size) { cardIndex ->
                            val card = cards[cardIndex]
                            val target = SessionRelations.target(card.sessionId, sessions)
                            val attention = when (card.status) {
                                "running" -> ChatAttention.Running
                                "failed" -> ChatAttention.Failed
                                else -> null
                            }
                            val settled = attention == null && card.status == "succeeded"
                            val canOpenReply = !event.creates && !card.reply.isNullOrBlank()
                            RelatedConversationRow(
                                session = target,
                                title = target?.title?.takeIf { it.isNotBlank() } ?: card.label ?: stringResource(R.string.chat_operation_conversation),
                                status = stringResource(when (card.status) { "created" -> if (event.sentMessages) R.string.chat_operation_sent_status else R.string.chat_operation_ready; "running" -> R.string.chat_operation_running; "succeeded" -> R.string.chat_operation_succeeded; "failed" -> R.string.chat_operation_failed; else -> R.string.chat_operation_cancelled }),
                                attention = attention,
                                settled = settled,
                                enabled = target != null,
                                trailingAction = if (canOpenReply) {
                                    {
                                        IconButton(
                                            onClick = { savedReply = card },
                                            modifier = Modifier.size(LodySize.touchTarget),
                                        ) {
                                            Icon(
                                                LodyIcons.ArrowUpRight,
                                                contentDescription = stringResource(R.string.chat_operation_full_reply),
                                                tint = colors.textPrimary,
                                                modifier = Modifier.size(LodyIconSize.md),
                                            )
                                        }
                                    }
                                } else null,
                                onClick = { SessionRelations.target(card.sessionId, sessions)?.let { navigate(it.id) } },
                            ) {
                                if (card.status == "cancelled") Text(stringResource(R.string.chat_operation_cancelled), style = LodyTheme.typography.footnote, color = colors.textSecondary)
                                card.detail?.takeIf { it.isNotBlank() }?.let { Text(it.replace(Regex("\\s+"), " ").trim().take(240), maxLines = 2, overflow = TextOverflow.Ellipsis, style = LodyTheme.typography.footnote, color = colors.textSecondary) }
                                card.reply?.let { Text(it.replace(Regex("\\s+"), " ").trim().take(240), maxLines = 2, overflow = TextOverflow.Ellipsis, style = LodyTheme.typography.footnote, color = colors.textSecondary) }
                                if (card.replyTruncated) Text(stringResource(R.string.chat_operation_reply_truncated), style = LodyTheme.typography.footnote, color = colors.textSecondary)
                                if (card.sessionId != null && target == null) Text(stringResource(R.string.chat_operation_unavailable), style = LodyTheme.typography.footnote, color = colors.textSecondary)
                            }
                        }
                    }
                }
            }
        }
    }
}
