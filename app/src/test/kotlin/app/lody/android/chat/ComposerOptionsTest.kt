package app.lody.android.chat

import app.lody.android.runtime.CreationAgent
import app.lody.android.runtime.CreationCapability
import app.lody.android.runtime.CreationChoice
import app.lody.android.runtime.CreationOptions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The conversation composer's creation options must survive a computer whose stream or presence
 * has not caught up: an unknown-presence answer or one that lost this conversation's capability
 * keeps what the device cache or an earlier read found, so the run-config sheet never locks Agent
 * and hides Model just because a fresh answer was incomplete (create-session rules: restore
 * before refresh, retain on read failure).
 */
class ComposerOptionsTest {
    private fun agent(id: String, name: String = id, machine: String = "m1", cli: String = "builtin", type: String = "claude") =
        CreationAgent(id, name, machine, cli, type)
    private fun capability(config: String, machine: String = "m1", cli: String = "builtin", type: String = "claude") =
        CreationCapability(
            machine, cli, type, listOf(CreationChoice("model", "Model")),
            listOf(CreationChoice("default", "Default")), mapOf("model" to listOf("low", "high")),
            agentConfigId = config,
        )
    private val cached = CreationOptions(
        listOf(agent("a1", "Claude Code"), agent("a2", "Codex")),
        listOf(capability("a1")),
    )
    private val live = CreationOptions(
        listOf(agent("a1", "Claude Code"), agent("a2", "Codex"), agent("a3", "Cursor")),
        listOf(capability("a1")),
    )
    private val unknown = CreationOptions(emptyList(), emptyList(), availability = "unknown")
    private val partial = CreationOptions(listOf(agent("a2", "Codex")), emptyList())

    private fun next(previous: CreationOptions?, value: CreationOptions) =
        nextComposerOptions(previous, value, "m1", "builtin", "claude", "a1")

    @Test fun unknownPresenceNeverReplacesWhatAnEarlierReadFound() {
        assertEquals(cached, next(cached, unknown))
        assertNull(next(null, unknown))
    }

    @Test fun anAnswerThatLostTheConversationsCapabilityKeepsTheEarlierChoices() {
        assertEquals(cached, next(cached, partial))
    }

    @Test fun aLiveAnswerThatListsTheCapabilityReplacesTheEarlierChoices() {
        assertEquals(live, next(cached, live))
    }

    @Test fun withoutEarlierChoicesAnyLiveAnswerIsApplied() {
        assertEquals(partial, next(null, partial))
        assertEquals(live, next(null, live))
    }

    @Test fun earlierChoicesWithoutThisCapabilityDoNotBlockAFreshAnswer() {
        val noCapability = CreationOptions(listOf(agent("a2", "Codex")), emptyList())
        assertEquals(live, next(noCapability, live))
        assertEquals(partial, next(noCapability, partial))
    }

    @Test fun anotherMachinesCapabilityDoesNotCountAsThisConversations() {
        val otherMachine = CreationOptions(listOf(agent("b1", machine = "m2")), listOf(capability("b1", machine = "m2")))
        assertEquals(live, next(otherMachine, live))
        assertEquals(partial, next(otherMachine, partial))
    }
}
