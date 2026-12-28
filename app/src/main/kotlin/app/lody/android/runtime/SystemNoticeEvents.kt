package app.lody.android.runtime

import org.json.JSONObject

/**
 * Web's system rows other than operations and proposals (`SystemNoticeView`,
 * `WorktreeScriptNoticeView`), as the shared runtime summarizes them. Unknown notice names,
 * `task_proposal` and malformed items are not rows, as on web.
 */
sealed interface SystemNotice {
    val itemId: String

    /** `chat_failed`: the turn could not run; [message] is the raw diagnostic. */
    data class Failure(override val itemId: String, val reason: String?, val code: String?, val message: String?) : SystemNotice
    /** `agent_warning`: [source] names the Lody path that raised it (stop failures, interrupted work). */
    data class Warning(override val itemId: String, val source: String?, val message: String) : SystemNotice
    /** `session_fork_origin`: the conversation this one was forked from. */
    data class ForkOrigin(override val itemId: String, val sourceSessionId: String, val sourceTitle: String) : SystemNotice
    /** `resume_from_external_chat_history`, optionally cut to fit. */
    data class ResumedHistory(override val itemId: String, val truncated: Boolean) : SystemNotice
    /** `worktree_script`: [phase] `setup` / `cleanup`, [status] `in_progress` / `completed` / `failed`. */
    data class WorktreeScript(override val itemId: String, val phase: String, val status: String, val steps: List<ScriptStep>) : SystemNotice
    /** `session_settled`: targets marked settled, with optional originating session/turn. */
    data class Settled(
        override val itemId: String,
        val targets: List<SettledTarget>,
        val sourceSession: SettledSource?,
        val sourceTurnId: String?,
    ) : SystemNotice

    data class ScriptStep(val command: String, val status: String, val output: String)
    data class SettledTarget(val sessionId: String, val title: String?, val settledAt: Long?, val deferred: Boolean)
    data class SettledSource(val sessionId: String, val title: String?)
}

object SystemNoticeEvents {
    private val Statuses = setOf("in_progress", "completed", "failed")

    fun parse(item: JSONObject): SystemNotice? {
        val itemId = item.optString("itemId").ifEmpty { return null }
        if (item.optString("type") == "worktree_script") {
            val phase = item.optString("phase").takeIf { it == "setup" || it == "cleanup" } ?: return null
            val status = item.optString("status").takeIf { it in Statuses } ?: return null
            val steps = item.optJSONArray("steps")?.let { array ->
                (0 until array.length()).mapNotNull { array.optJSONObject(it) }.mapNotNull { step ->
                    val command = step.opt("command") as? String ?: return@mapNotNull null
                    val state = step.optString("status").takeIf { it in Statuses } ?: return@mapNotNull null
                    SystemNotice.ScriptStep(command, state, step.optString("output"))
                }
            }.orEmpty()
            return SystemNotice.WorktreeScript(itemId, phase, status, steps)
        }
        if (item.optString("type") != "system_notice" || item.has("proposal")) return null
        val meta = item.optJSONObject("meta") ?: JSONObject()
        fun text(key: String) = (meta.opt(key) as? String)?.takeIf { it.isNotBlank() }
        return when (item.optString("name")) {
            "chat_failed" -> SystemNotice.Failure(itemId, text("reason"), text("code"), text("message"))
            "agent_warning" -> text("message")?.let { SystemNotice.Warning(itemId, text("source"), it.trim()) }
            "session_fork_origin" -> {
                val id = text("sourceSessionId") ?: return null
                SystemNotice.ForkOrigin(itemId, id, text("sourceTitle") ?: return null)
            }
            "resume_from_external_chat_history" -> SystemNotice.ResumedHistory(itemId, meta.optBoolean("truncated"))
            "session_settled" -> parseSettled(itemId, meta)
            else -> null
        }
    }

    private fun parseSettled(itemId: String, meta: JSONObject): SystemNotice.Settled? {
        val rawTargets = meta.optJSONArray("targets") ?: return null
        val targets = (0 until rawTargets.length()).mapNotNull { index ->
            val raw = rawTargets.optJSONObject(index) ?: return@mapNotNull null
            val sessionId = (raw.opt("sessionId") as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val title = (raw.opt("title") as? String)?.trim()?.takeIf { it.isNotEmpty() }
            val settledAt = (raw.opt("settledAt") as? Number)?.toDouble()?.takeIf { it.isFinite() }?.toLong()
            val deferred = raw.opt("deferred") == true
            SystemNotice.SettledTarget(sessionId, title, settledAt, deferred)
        }
        if (targets.isEmpty()) return null
        val sourceSession = meta.optJSONObject("sourceSession")?.let { rawSource ->
            val sourceId = (rawSource.opt("sessionId") as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return@let null
            val title = (rawSource.opt("title") as? String)?.trim()?.takeIf { it.isNotEmpty() }
            SystemNotice.SettledSource(sourceId, title)
        }
        val sourceTurnId = (meta.opt("sourceTurnId") as? String)?.trim()?.takeIf { it.isNotEmpty() }
        return SystemNotice.Settled(itemId, targets, sourceSession, sourceTurnId)
    }
}
