package app.lody.android.chat

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.lody.android.runtime.AgentRole
import app.lody.android.runtime.CatalogSession
import app.lody.android.runtime.OperationEvent
import app.lody.android.runtime.SystemNotice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34], qualifiers = "en")
class SettledPresentationTest {
    private fun session(
        id: String,
        title: String = id,
        archived: Boolean = false,
        parentSessionId: String? = null,
        childSessionPlacement: String? = null,
        cliType: String? = "builtin",
        agentType: String? = "codex",
        agentRoleId: String? = null,
    ) = CatalogSession(
        id = id,
        machineId = "m1",
        projectId = "p1",
        title = title,
        status = "completed",
        archived = archived,
        pinned = false,
        createdAt = "2026-01-01T00:00:00Z",
        parentSessionId = parentSessionId,
        childSessionPlacement = childSessionPlacement,
        cliType = cliType,
        agentType = agentType,
        agentRoleId = agentRoleId,
    )

    private fun settledOp(entryId: String, itemId: String, targets: List<SystemNotice.SettledTarget>, source: SystemNotice.SettledSource? = null) =
        ChatEntry.Operations(
            id = entryId,
            events = emptyList(),
            notices = listOf(SystemNotice.Settled(itemId, targets, source, null)),
        )

    @Test
    fun mergesConsecutivePureEntriesDeduplicatesTargetsAndUsesStableKeys() {
        val entries = listOf(
            settledOp(
                "e1",
                "n1",
                listOf(
                    SystemNotice.SettledTarget("c1", "Payload 1", null, false),
                    SystemNotice.SettledTarget("c2", null, null, false),
                ),
            ),
            settledOp(
                "e2",
                "n2",
                listOf(
                    SystemNotice.SettledTarget("c1", "Updated", null, true),
                    SystemNotice.SettledTarget("c3", "Payload 3", null, false),
                ),
            ),
        )
        val related = listOf(
            session("c1", title = "Live 1", agentRoleId = "r1"),
            session("c2", title = "  ", agentType = "claude"),
        )
        val roles = listOf(AgentRole("r1", "Planner", "", 1, emptyList()))

        val out = SettledPresentation.entries(entries, "parent", related, roles, "Untitled conversation")
        assertEquals(1, out.size)
        val card = out.single() as ChatEntry.SettledCard
        assertEquals("e1:n1", card.id)
        assertEquals(listOf("c1", "c2", "c3"), card.targets.map { it.sessionId })
        assertEquals("Live 1", card.targets[0].title)
        assertTrue(card.targets[0].deferred)
        assertEquals("\uD83E\uDEBC", card.targets[0].roleBadge?.resolvedEmoji)
        assertEquals("Untitled conversation", card.targets[1].title)
        assertEquals("Payload 3", card.targets[2].title)
        assertFalse(card.targets[2].actionable)
    }

    @Test
    fun splitsNonPureOperationsEntryWithoutMergingAcrossEntries() {
        val mixed = ChatEntry.Operations(
            id = "e1",
            events = listOf(OperationEvent("op1", creates = false)),
            notices = listOf(
                SystemNotice.Warning("w1", null, "warn"),
                SystemNotice.Settled("s1", listOf(SystemNotice.SettledTarget("c1", "C1", null, false)), null, null),
            ),
        )
        val pureNext = settledOp("e2", "s2", listOf(SystemNotice.SettledTarget("c2", "C2", null, false)))

        val out = SettledPresentation.entries(listOf(mixed, pureNext), "parent", emptyList(), null, "Untitled")
        assertEquals(3, out.size)
        val trimmedOps = out[0] as ChatEntry.Operations
        assertEquals(1, trimmedOps.notices.size)
        assertTrue(trimmedOps.notices.single() is SystemNotice.Warning)
        assertEquals("e1:s1", (out[1] as ChatEntry.SettledCard).id)
        assertEquals("e2:s2", (out[2] as ChatEntry.SettledCard).id)
    }

    @Test
    fun routesCurrentOnlyTargetToNoticeAndRespectsActionabilityRules() {
        val entries = listOf(
            settledOp(
                "e1",
                "n1",
                listOf(SystemNotice.SettledTarget("current", "Self", null, false)),
                source = SystemNotice.SettledSource("parent", "Fallback Parent"),
            ),
            settledOp(
                "e2",
                "n2",
                listOf(SystemNotice.SettledTarget("current", "Self", null, false)),
                source = null,
            ),
            settledOp(
                "e3",
                "n3",
                listOf(
                    SystemNotice.SettledTarget("archived", "Archived Payload", null, false),
                    SystemNotice.SettledTarget("side", "Side", null, false),
                    SystemNotice.SettledTarget("tab-archived-parent", "Tab", null, false),
                ),
            ),
        )
        val related = listOf(
            session("parent", title = "Live Parent"),
            session("archived", title = "Should Not Show Live", archived = true, agentRoleId = "r1"),
            session("side", title = "Side", childSessionPlacement = "side-panel"),
            session("tab-archived-parent", title = "Orphan Tab", parentSessionId = "archived"),
        )
        val roles = listOf(AgentRole("r1", "Reviewer", "🔍", 1, emptyList()))

        val out = SettledPresentation.entries(entries, "current", related, roles, "Untitled")
        assertEquals(3, out.size)

        val bySource = out[0] as ChatEntry.SettledNotice
        assertEquals("parent", bySource.sourceSessionId)
        assertEquals("Live Parent", bySource.sourceTitle)
        assertTrue(bySource.sourceActionable)

        val self = out[1] as ChatEntry.SettledNotice
        assertNull(self.sourceSessionId)
        assertFalse(self.sourceActionable)

        val card = out[2] as ChatEntry.SettledCard
        assertEquals("Archived Payload", card.targets[0].title)
        assertFalse(card.targets[0].actionable)
        assertEquals("Reviewer", card.targets[0].roleBadge?.name)
        assertFalse(card.targets[1].actionable)
        assertFalse(card.targets[2].actionable)
    }

    @Test
    fun resolvesRoleBadgesWithFallbackAndBySourcePartsForKorean() {
        val sessions = listOf(
            session("s1", agentRoleId = "r-missing"),
            session("s2", agentRoleId = "r-blank-name"),
            session("s3", agentRoleId = "r-ok"),
        )
        val roles = listOf(
            AgentRole("r-blank-name", "   ", "⭐", 1, emptyList()),
            AgentRole("r-ok", "Coder", "  ", 1, emptyList()),
        )
        assertTrue(SettledPresentation.resolveRoleBadges(sessions, null).isEmpty())
        val badges = SettledPresentation.resolveRoleBadges(sessions, roles)
        assertEquals(mapOf("s3" to RoleBadge("Coder", "  ")), badges)
        assertEquals("\uD83E\uDEBC", badges.getValue("s3").resolvedEmoji)

        assertEquals("" to "에서 완료됨으로 표시함", SettledPresentation.bySourceParts("%1\$s에서 완료됨으로 표시함"))
        assertEquals("已由" to "标记为已完成", SettledPresentation.bySourceParts("已由 %1\$s 标记为已完成"))
    }

    @Test
    fun fallbackSummaryMatchesSourceAndCountFormats() {
        val resources = ApplicationProvider.getApplicationContext<Context>().resources
        val withSource = SystemNotice.Settled(
            "n1",
            listOf(SystemNotice.SettledTarget("c1", null, null, false)),
            SystemNotice.SettledSource("p1", "   "),
            null,
        )
        assertEquals("Settled by Untitled conversation", SettledPresentation.fallbackSummary(withSource, resources))

        val withoutSource = SystemNotice.Settled(
            "n2",
            listOf(
                SystemNotice.SettledTarget("c1", null, null, false),
                SystemNotice.SettledTarget("c2", null, null, false),
            ),
            null,
            null,
        )
        assertEquals("Settled 2 sessions", SettledPresentation.fallbackSummary(withoutSource, resources))
    }
}
