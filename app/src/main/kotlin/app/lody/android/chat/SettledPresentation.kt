package app.lody.android.chat

import android.content.res.Resources
import app.lody.android.R
import app.lody.android.home.RoleEditorDraft
import app.lody.android.runtime.AgentRole
import app.lody.android.runtime.CatalogSession
import app.lody.android.runtime.SystemNotice

internal const val SETTLED_COLLAPSE_LIMIT = 5

data class RoleBadge(val name: String, val emoji: String?) {
    val resolvedEmoji: String
        get() = emoji?.trim()?.takeUnless { it.isEmpty() } ?: RoleEditorDraft.DEFAULT_ROLE_EMOJI
}

data class SettledRowItem(
    val sessionId: String,
    val title: String,
    val deferred: Boolean,
    val actionable: Boolean,
    val cliType: String?,
    val agentType: String?,
    val roleBadge: RoleBadge?,
    val hasLiveAgent: Boolean,
)

internal object SettledPresentation {
    fun resolveRoleBadges(sessions: List<CatalogSession>, roles: List<AgentRole>?): Map<String, RoleBadge> {
        if (roles.isNullOrEmpty()) return emptyMap()
        val byId = roles.associateBy { it.id }
        val out = mutableMapOf<String, RoleBadge>()
        for (session in sessions) {
            val roleId = session.agentRoleId?.trim()?.takeUnless { it.isEmpty() } ?: continue
            val role = byId[roleId] ?: continue
            val name = role.name.trim()
            if (name.isEmpty()) continue
            out[session.id] = RoleBadge(name = name, emoji = role.emoji)
        }
        return out
    }

    fun fallbackSummary(notice: SystemNotice.Settled, resources: Resources): String {
        val source = notice.sourceSession
        if (source != null) {
            val title = nonEmpty(source.title) ?: resources.getString(R.string.chat_settled_untitled)
            return resources.getString(R.string.chat_settled_by_source, title)
        }
        val count = notice.targets.size
        return resources.getQuantityString(R.plurals.chat_settled_count, count, count)
    }

    fun bySourceParts(template: String): Pair<String, String> {
        val token = "%1\$s"
        val index = template.indexOf(token)
        if (index < 0) return template.trim() to ""
        val prefix = template.substring(0, index).trim()
        val suffix = template.substring(index + token.length).trim()
        return prefix to suffix
    }

    fun entries(
        entries: List<ChatEntry>,
        currentSessionId: String,
        relatedSessions: List<CatalogSession>,
        roles: List<AgentRole>?,
        untitledLabel: String,
    ): List<ChatEntry> {
        val hasSettled = entries.any { entry ->
            entry is ChatEntry.Operations && entry.notices.any { it is SystemNotice.Settled }
        }
        if (!hasSettled) return entries

        val sessionsById = relatedSessions.associateBy { it.id }
        val roleBadges = resolveRoleBadges(relatedSessions, roles)
        val result = ArrayList<ChatEntry>(entries.size)

        data class PendingCard(
            val id: String,
            val targets: MutableList<SettledRowItem>,
            var lastEntryId: String,
            var pureEntry: Boolean,
        )

        var pending: PendingCard? = null

        fun flushPending() {
            val card = pending ?: return
            pending = null
            result += ChatEntry.SettledCard(
                id = card.id,
                targets = deduplicateTargets(card.targets, untitledLabel),
            )
        }

        fun handleSettledNotice(entryId: String, notice: SystemNotice.Settled, pureEntry: Boolean) {
            val isCurrentOnly = if (currentSessionId.isNotEmpty()) {
                notice.targets.all { it.sessionId == currentSessionId }
            } else {
                notice.sourceSession != null && notice.targets.size == 1
            }

            if (isCurrentOnly) {
                flushPending()
                val source = notice.sourceSession
                if (source != null) {
                    val sourceSession = sessionsById[source.sessionId]
                    val liveTitle = sourceSession?.takeIf { !it.archived }?.title?.let(::nonEmpty)
                    val payloadTitle = nonEmpty(source.title)
                    val title = liveTitle ?: payloadTitle ?: untitledLabel
                    val actionable = source.sessionId != currentSessionId &&
                        SessionRelations.target(source.sessionId, relatedSessions) != null
                    result += ChatEntry.SettledNotice(
                        id = "$entryId:${notice.itemId}",
                        sourceSessionId = source.sessionId,
                        sourceTitle = title,
                        sourceActionable = actionable,
                    )
                } else {
                    result += ChatEntry.SettledNotice(
                        id = "$entryId:${notice.itemId}",
                        sourceSessionId = null,
                        sourceTitle = null,
                        sourceActionable = false,
                    )
                }
                return
            }

            val resolvedTargets = notice.targets.map { target ->
                val session = sessionsById[target.sessionId]
                val liveTitle = session?.takeIf { !it.archived }?.title?.let(::nonEmpty)
                val payloadTitle = nonEmpty(target.title)
                val title = liveTitle ?: payloadTitle ?: untitledLabel
                val actionable = target.sessionId != currentSessionId &&
                    SessionRelations.target(target.sessionId, relatedSessions) != null
                val cliType = nonEmpty(session?.cliType)
                val agentType = nonEmpty(session?.agentType)
                val roleBadge = roleBadges[target.sessionId]
                SettledRowItem(
                    sessionId = target.sessionId,
                    title = title,
                    deferred = target.deferred,
                    actionable = actionable,
                    cliType = cliType,
                    agentType = agentType,
                    roleBadge = roleBadge,
                    hasLiveAgent = cliType != null || agentType != null,
                )
            }

            val current = pending
            if (current != null && (current.lastEntryId == entryId || (current.pureEntry && pureEntry))) {
                current.targets.addAll(resolvedTargets)
                current.lastEntryId = entryId
                current.pureEntry = current.pureEntry && pureEntry
            } else {
                flushPending()
                pending = PendingCard(
                    id = "$entryId:${notice.itemId}",
                    targets = resolvedTargets.toMutableList(),
                    lastEntryId = entryId,
                    pureEntry = pureEntry,
                )
            }
        }

        for (entry in entries) {
            if (entry !is ChatEntry.Operations) {
                flushPending()
                result += entry
                continue
            }
            val settledNotices = entry.notices.filterIsInstance<SystemNotice.Settled>()
            if (settledNotices.isEmpty()) {
                flushPending()
                result += entry
                continue
            }
            val nonSettledNotices = entry.notices.filter { it !is SystemNotice.Settled }
            val pureEntry = entry.events.isEmpty() && entry.proposals.isEmpty() && nonSettledNotices.isEmpty()
            if (!pureEntry) {
                flushPending()
                result += entry.copy(notices = nonSettledNotices)
            }
            for (notice in settledNotices) {
                handleSettledNotice(entry.id, notice, pureEntry)
            }
        }

        flushPending()
        return result
    }

    private fun deduplicateTargets(targets: List<SettledRowItem>, untitledLabel: String): List<SettledRowItem> {
        val indexById = HashMap<String, Int>(targets.size)
        val out = ArrayList<SettledRowItem>(targets.size)
        for (item in targets) {
            val existingIndex = indexById[item.sessionId]
            if (existingIndex == null) {
                indexById[item.sessionId] = out.size
                out += item
            } else {
                val prev = out[existingIndex]
                val mergedTitle = if (item.title != untitledLabel) item.title else prev.title
                out[existingIndex] = prev.copy(
                    title = mergedTitle,
                    deferred = prev.deferred || item.deferred,
                    actionable = item.actionable || prev.actionable,
                    cliType = item.cliType ?: prev.cliType,
                    agentType = item.agentType ?: prev.agentType,
                    roleBadge = item.roleBadge ?: prev.roleBadge,
                    hasLiveAgent = item.hasLiveAgent || prev.hasLiveAgent,
                )
            }
        }
        return out
    }

    private fun nonEmpty(value: String?): String? =
        value?.trim()?.takeIf { it.isNotEmpty() }
}
