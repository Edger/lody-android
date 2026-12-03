package app.lody.android.chat

import app.lody.android.runtime.ConversationMarkdownResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SessionMoreTextTest {
    @Test
    fun `a workspace slug builds the HTTPS session page`() {
        assertEquals("https://lody.ai/team-name/sessions/abc", SessionLinks.url("team-name", "abc"))
    }

    @Test
    fun `the slug trims surrounding slashes and whitespace but keeps inner slashes`() {
        assertEquals("https://lody.ai/team/name/sessions/abc", SessionLinks.url(" /team/name/ ", "abc"))
    }

    @Test
    fun `a missing slug has no HTTPS link`() {
        assertNull(SessionLinks.url(null, "abc"))
        assertNull(SessionLinks.url("  ", "abc"))
        assertNull(SessionLinks.url("team", ""))
    }

    @Test
    fun `the deeplink accepts only the ids iOS and Web accept`() {
        assertEquals("lody://session/s1?workspace=w1", SessionLinks.deeplink("s1", "w1"))
        assertEquals("lody://session/s_1-a?workspace=w_1-a", SessionLinks.deeplink("s_1-a", "w_1-a"))
        assertNull(SessionLinks.deeplink("s/1", "w1"))
        assertNull(SessionLinks.deeplink("a.b", "w1"))
        assertNull(SessionLinks.deeplink("s 1", "w1"))
        assertNull(SessionLinks.deeplink("会话", "w1"))
        assertNull(SessionLinks.deeplink("s1", "w 1"))
        assertNull(SessionLinks.deeplink("", "w1"))
        assertNull(SessionLinks.deeplink("s1", ""))
    }

    @Test
    fun `an untrimmed copy says so`() {
        val result = ConversationMarkdownResult.Ready(
            markdown = "# Chat",
            toolCallsCollapsed = true,
            thinkingTruncated = true,
            terminalTrimmed = true,
            toolResultsTruncated = 3,
        )
        assertEquals("trimmed: tool calls, thinking, terminal, 3 tool results", describe(result))
    }

    @Test
    fun `a clean copy uses the plain confirmation`() {
        assertEquals("copied", describe(ConversationMarkdownResult.Ready(markdown = "hi")))
    }

    @Test
    fun `an over-budget copy reports rounded thousands instead`() {
        val result = ConversationMarkdownResult.Ready(markdown = "hi", estimatedTokens = 1500, overBudget = true)
        assertEquals("too large: 2", describe(result))
    }

    private fun describe(result: ConversationMarkdownResult.Ready): String = describeMarkdown(result, TestStrings) { it.joinToString(", ") }

    private object TestStrings : MarkdownCopyStrings {
        override val copied = "copied"
        override fun overBudget(thousands: Int) = "too large: $thousands"
        override fun trimmed(joinedParts: String) = "trimmed: $joinedParts"
        override val toolCalls = "tool calls"
        override val thinking = "thinking"
        override val terminal = "terminal"
        override fun toolResults(count: Int) = "$count tool results"
    }
}
