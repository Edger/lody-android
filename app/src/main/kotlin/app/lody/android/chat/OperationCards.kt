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
    val untitledConversation = stringResource(R.string.chat_settled_untitled)
    val sessionsById = remember(sessions) { sessions.associateBy { it.id } }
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
    Column(Modifier.fillMaxWidth().padding(horizontal = TranscriptMargin)) {
        events.forEach { event ->
            var expanded by remember(event.id) { mutableStateOf(false) }
            Column(Modifier.fillMaxWidth()) {
                if (event.memberCount != null) {
                    Box(
                        Modifier.fillMaxWidth().heightIn(min = LodySize.listRow),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Text(
                            stringResource(if (event.deliveryUnknown) R.string.chat_operation_batch_unknown else R.string.chat_operation_batch, event.memberCount),
                            style = LodyTheme.typography.callout,
                            color = colors.textPrimary,
                        )
                    }
                }
                val headerState = resolveOperationHeaderState(event.creates, event.cards)
                if (headerState.visible) {
                    val headerTitle = stringResource(R.string.chat_operation_created, event.cards.size)
                    if (headerState.collapsible) {
                        Row(
                            Modifier.fillMaxWidth()
                                .heightIn(min = LodySize.listRow)
                                .clip(RoundedCornerShape(LodyRadius.sm))
                                .clickable(role = Role.Button) { expanded = !expanded },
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
                        Box(
                            Modifier.fillMaxWidth().heightIn(min = LodySize.listRow),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Text(
                                headerTitle,
                                style = LodyTheme.typography.callout,
                                color = colors.textPrimary,
                            )
                        }
                    }
                }
                event.outcome?.let { outcome ->
                    Column(
                        Modifier.fillMaxWidth().heightIn(min = LodySize.listRow),
                        verticalArrangement = Arrangement.Center,
                    ) {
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
                        event.error?.let { error ->
                            Text(
                                error,
                                style = LodyTheme.typography.captionRegular,
                                color = colors.textSecondary,
                            )
                        }
                    }
                } ?: event.error?.let { error ->
                    Box(
                        Modifier.fillMaxWidth().heightIn(min = LodySize.listRow),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Text(error, style = LodyTheme.typography.captionRegular, color = colors.textSecondary)
                    }
                }
                val visibleCards = if (expanded || !event.creates) event.cards else event.cards.take(5)
                val groups = visibleCards.groupBy { card ->
                    val session = card.sessionId?.let(sessionsById::get)
                    Pair(card.sourceEntryId, session?.parentSessionId ?: card.sessionId ?: card)
                }.values.toList()
                val groupDepths = groups.map { operationGroupDepth(it, sessions) }
                groups.forEachIndexed { groupIndex, cards ->
                    val depth = groupDepths[groupIndex]
                    val continuing = operationGroupContinuing(groupIndex, groups, groupDepths)
                    ConversationBranch(depth = depth, continuing = continuing) {
                        ConversationTabStrip(cards.size) { cardIndex ->
                            val card = cards[cardIndex]
                            val resolved = resolveOperationCardTarget(
                                sessionId = card.sessionId,
                                sessionsById = sessionsById,
                                allSessions = sessions,
                            )
                            val target = resolved.navigationTarget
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
                            val rowTitle = resolveOperationRowTitle(
                                targetTitle = target?.title,
                                cardLabel = card.label,
                                fallback = untitledConversation,
                            )
                            val replySheetTitle = resolveOperationReplySheetTitle(
                                targetTitle = target?.title,
                                cardLabel = card.label,
                                fallback = fullReplyFallback,
                            )
                            val statusText = stringResource(
                                when (card.status) {
                                    "created" -> if (event.sentMessages) R.string.chat_operation_sent_status else R.string.chat_operation_ready
                                    "running" -> R.string.chat_operation_running
                                    "succeeded" -> R.string.chat_operation_succeeded
                                    "failed" -> R.string.chat_operation_failed
                                    else -> R.string.chat_operation_cancelled
                                },
                            )
                            val hasSupportingContent = !card.detail.isNullOrBlank() ||
                                card.reply != null ||
                                card.replyTruncated
                            RelatedConversationRow(
                                session = resolved.displaySession,
                                title = rowTitle,
                                status = statusText,
                                attention = attention,
                                settled = settled,
                                trailingStatus = statusText,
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
                                        card.detail?.takeIf { it.isNotBlank() }?.let { Text(it.replace(Regex("\\s+"), " ").trim().take(240), maxLines = 1, overflow = TextOverflow.Ellipsis, style = LodyTheme.typography.captionRegular, color = colors.textSecondary) }
                                        card.reply?.let { Text(it.replace(Regex("\\s+"), " ").trim().take(240), maxLines = 1, overflow = TextOverflow.Ellipsis, style = LodyTheme.typography.captionRegular, color = colors.textSecondary) }
                                        if (card.replyTruncated) Text(stringResource(R.string.chat_operation_reply_truncated), style = LodyTheme.typography.captionRegular, color = colors.textSecondary)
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

private fun resolveOperationTitle(
    targetTitle: String?,
    cardLabel: String?,
    fallback: String,
): String = targetTitle?.trim()?.takeIf { it.isNotEmpty() }
    ?: cardLabel?.trim()?.takeIf { it.isNotEmpty() }
    ?: fallback

internal fun resolveOperationRowTitle(
    targetTitle: String?,
    cardLabel: String?,
    fallback: String,
): String = resolveOperationTitle(targetTitle, cardLabel, fallback)

internal fun resolveOperationReplySheetTitle(
    targetTitle: String?,
    cardLabel: String?,
    fallback: String,
): String = resolveOperationTitle(targetTitle, cardLabel, fallback)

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

internal data class OperationCardTargetResolution(
    val displaySession: CatalogSession?,
    val navigationTarget: CatalogSession?,
)

internal fun resolveOperationCardTarget(
    sessionId: String?,
    sessionsById: Map<String, CatalogSession>,
    allSessions: List<CatalogSession>,
): OperationCardTargetResolution = OperationCardTargetResolution(
    displaySession = sessionId?.let(sessionsById::get),
    navigationTarget = SessionRelations.target(sessionId, allSessions),
)

internal fun resolveOperationHeaderState(
    creates: Boolean,
    cards: List<OperationCard>,
): OperationHeaderState = OperationHeaderState(
    visible = creates && cards.isNotEmpty(),
    collapsible = creates && cards.size > 5,
)

/** Merges consecutive pure `creates` operation entries and adjacent pure `creates` events within an entry. */
internal fun mergeCreatedOperationEntries(entries: List<ChatEntry>): List<ChatEntry> {
    if (entries.isEmpty()) return entries
    val out = ArrayList<ChatEntry>(entries.size)
    for (entry in entries) {
        if (entry !is ChatEntry.Operations) {
            out += entry
            continue
        }
        val taggedEvents = tagSourceEntryId(entry.id, entry.events)
        val mergedEvents = mergeAdjacentCreatesEvents(taggedEvents)
        val normalized = if (mergedEvents === entry.events) entry else entry.copy(events = mergedEvents)
        val prev = out.lastOrNull() as? ChatEntry.Operations
        if (prev != null && prev.isPureCreatesEntry() && normalized.isPureCreatesEntry()) {
            val first = prev.events.first()
            val combined = first.copy(cards = first.cards + normalized.events.flatMap { it.cards })
            out[out.lastIndex] = prev.copy(events = listOf(combined))
        } else {
            out += normalized
        }
    }
    return out
}

private fun tagSourceEntryId(entryId: String, events: List<OperationEvent>): List<OperationEvent> {
    var changed = false
    val out = events.map { event ->
        if (event.cards.none { it.sourceEntryId == null }) {
            event
        } else {
            changed = true
            event.copy(
                cards = event.cards.map { card ->
                    if (card.sourceEntryId != null) card else card.copy(sourceEntryId = entryId)
                },
            )
        }
    }
    return if (changed) out else events
}

internal fun operationGroupContinuing(
    groupIndex: Int,
    groups: List<List<OperationCard>>,
    groupDepths: List<Int>,
): Set<Int> {
    val depth = groupDepths.getOrElse(groupIndex) { 0 }
    val nextDepth = groupDepths.getOrElse(groupIndex + 1) { 0 }
    if (depth <= 0 || nextDepth <= 0) return emptySet()
    val currentSource = groups[groupIndex].firstOrNull()?.sourceEntryId
    val nextSource = groups[groupIndex + 1].firstOrNull()?.sourceEntryId
    return if (currentSource == nextSource) setOf(1) else emptySet()
}

private fun mergeAdjacentCreatesEvents(events: List<OperationEvent>): List<OperationEvent> {
    if (events.size <= 1) return events
    val out = ArrayList<OperationEvent>(events.size)
    var merged = false
    for (event in events) {
        val prev = out.lastOrNull()
        if (prev != null && prev.isPureCreates() && event.isPureCreates()) {
            out[out.lastIndex] = prev.copy(cards = prev.cards + event.cards)
            merged = true
        } else {
            out += event
        }
    }
    return if (merged) out else events
}

private fun OperationEvent.isPureCreates(): Boolean =
    creates && cards.isNotEmpty() && memberCount == null && outcome == null && error == null && !sentMessages

private fun ChatEntry.Operations.isPureCreatesEntry(): Boolean =
    proposals.isEmpty() && notices.isEmpty() && events.isNotEmpty() && events.all { it.isPureCreates() }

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
