package app.lody.android.chat

import app.lody.android.runtime.ConversationMarkdownResult

/**
 * The conversation More menu's Copy links, as iOS `SessionController.sessionLink`: the HTTPS app
 * page (`https://lody.ai/<workspace-slug>/sessions/<id>`) or the `lody://` resource link. A missing
 * slug has no HTTPS link; the deeplink accepts only ids the iOS and Web session-link protocol
 * accept (ASCII letters, digits, `_` and `-`), so an unsafe id has no link instead of a broken one.
 */
object SessionLinks {
    const val SHARE_ORIGIN = "https://lody.ai"

    fun url(slug: String?, sessionId: String): String? {
        val trimmed = slug?.trim { it == '/' || it.isWhitespace() } ?: ""
        if (trimmed.isEmpty() || sessionId.isEmpty()) return null
        return "$SHARE_ORIGIN/${encodePath(trimmed)}/sessions/$sessionId"
    }

    fun deeplink(sessionId: String, workspaceId: String): String? {
        if (!safeId(sessionId) || !safeId(workspaceId)) return null
        return "lody://session/$sessionId?workspace=$workspaceId"
    }

    /** iOS `sessionLink`'s `safe`: non-empty ASCII letters and digits, plus `_` and `-`. */
    private fun safeId(value: String): Boolean =
        value.isNotEmpty() && value.all { it.code < 0x80 && (it.isLetterOrDigit() || it == '_' || it == '-') }

    /** `Uri.encode(value, "/")` without Android: alphanumerics and `_-!.~'()*` stay, `/` is kept. */
    private fun encodePath(value: String): String {
        val hex = "0123456789ABCDEF"
        return buildString {
            for (byte in value.toByteArray(Charsets.UTF_8)) {
                val code = byte.toInt() and 0xFF
                val ch = code.toChar()
                if (code < 128 && (ch.isLetterOrDigit() || ch in "-_.!~*'()/")) append(ch)
                else append('%').append(hex[code shr 4]).append(hex[code and 0xF])
            }
        }
    }
}

/** Localized copy used by [describeMarkdown]; tests pass fixed strings. */
interface MarkdownCopyStrings {
    val copied: String
    fun overBudget(thousands: Int): String
    fun trimmed(joinedParts: String): String
    val toolCalls: String
    val thinking: String
    val terminal: String
    fun toolResults(count: Int): String
}

/**
 * Web `describeCopiedConversation` / iOS `SessionController.describeMarkdown`: every omission the
 * runtime made is named in the confirmation, and an over-budget copy says so instead.
 */
fun describeMarkdown(result: ConversationMarkdownResult.Ready, strings: MarkdownCopyStrings, join: (List<String>) -> String): String {
    if (result.overBudget) return strings.overBudget(kotlin.math.round(result.estimatedTokens / 1000.0).toInt())
    val trimmed = buildList {
        if (result.toolCallsCollapsed) add(strings.toolCalls)
        if (result.thinkingTruncated) add(strings.thinking)
        if (result.terminalTrimmed) add(strings.terminal)
        if (result.toolResultsTruncated > 0) add(strings.toolResults(result.toolResultsTruncated))
    }
    return if (trimmed.isEmpty()) strings.copied else strings.trimmed(join(trimmed))
}
