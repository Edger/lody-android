package app.lody.android.chat

import androidx.compose.ui.unit.dp
import app.lody.android.home.ChatAttention
import app.lody.android.runtime.CatalogSession
import app.lody.android.runtime.OperationCard
import app.lody.android.runtime.OperationEvent
import app.lody.android.runtime.ProposalCard
import app.lody.android.runtime.SystemNotice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class OperationCardsAndBarTest {
    @Test
    fun tabStripCellWidthAndGapMatchSingleAndMultiTabLayouts() {
        assertEquals(360.dp, tabStripCellWidth(maxWidth = 360.dp, count = 1))
        assertEquals(300.dp, tabStripCellWidth(maxWidth = 360.dp, count = 2))
        assertEquals(220.dp, tabStripCellWidth(maxWidth = 240.dp, count = 2))
        assertEquals(180.dp, tabStripCellWidth(maxWidth = 180.dp, count = 2))

        assertEquals(16.dp, tabStripItemGap(rowPadding = 0.dp))
        assertEquals(0.dp, tabStripItemGap(rowPadding = 8.dp))
    }

    @Test
    fun treeBranchTurnYCentersOnFirstRowAgentMark() {
        // Default 1.0x font scale: callout lineHeight (20.dp) < controlXs (24.dp),
        // so turnY = 2.dp + 8.dp + 24.dp / 2 = 22.dp.
        assertEquals(22.dp, treeBranchTurnY(titleLineHeight = 20.dp))
        // Scaled font: 30.dp > 24.dp, so turnY = 2.dp + 8.dp + 30.dp / 2 = 25.dp.
        assertEquals(25.dp, treeBranchTurnY(titleLineHeight = 30.dp))
    }

    @Test
    fun operationReplySheetTitlePrefersTargetTitleThenLabelThenFallback() {
        assertEquals(
            "Child session",
            resolveOperationReplySheetTitle(
                targetTitle = "  Child session  ",
                cardLabel = "Fallback label",
                fallback = "Full reply",
            ),
        )
        assertEquals(
            "Fallback label",
            resolveOperationReplySheetTitle(
                targetTitle = "   ",
                cardLabel = "Fallback label",
                fallback = "Full reply",
            ),
        )
        assertEquals(
            "Full reply",
            resolveOperationReplySheetTitle(
                targetTitle = null,
                cardLabel = "",
                fallback = "Full reply",
            ),
        )
    }

    @Test
    fun formatDiffCountUsesGroupingSeparators() {
        assertEquals("17,571", formatDiffCount(17571, Locale.US))
        assertEquals("80", formatDiffCount(80, Locale.US))
    }

    @Test
    fun assistantTurnEndSpacingOmitsTrailingGapWhenFooterPresent() {
        assertEquals(app.lody.android.designsystem.LodySpacing.md, assistantTurnEndSpacing(working = true))
        assertEquals(app.lody.android.designsystem.LodySpacing.none, assistantTurnEndSpacing(working = false))
    }

    @Test
    fun operationCardInteractionRoutesBodyToReplyAndArrowToTargetSession() {
        val replyWithTarget = resolveOperationCardInteraction(creates = false, reply = "Done", hasTarget = true)
        assertEquals(OperationCardBodyAction.OpenReply, replyWithTarget.bodyAction)
        assertTrue(replyWithTarget.showOpenButton)
        assertTrue(replyWithTarget.openButtonEnabled)

        val replyWithoutTarget = resolveOperationCardInteraction(creates = false, reply = "Done", hasTarget = false)
        assertEquals(OperationCardBodyAction.OpenReply, replyWithoutTarget.bodyAction)
        assertTrue(replyWithoutTarget.showOpenButton)
        assertFalse(replyWithoutTarget.openButtonEnabled)

        val noReplyWithTarget = resolveOperationCardInteraction(creates = false, reply = null, hasTarget = true)
        assertEquals(OperationCardBodyAction.OpenSession, noReplyWithTarget.bodyAction)
        assertFalse(noReplyWithTarget.showOpenButton)

        val noReplyWithoutTarget = resolveOperationCardInteraction(creates = false, reply = "   ", hasTarget = false)
        assertEquals(OperationCardBodyAction.None, noReplyWithoutTarget.bodyAction)
        assertFalse(noReplyWithoutTarget.showOpenButton)

        val createdWithReply = resolveOperationCardInteraction(creates = true, reply = "Ignored", hasTarget = true)
        assertEquals(OperationCardBodyAction.OpenSession, createdWithReply.bodyAction)
        assertFalse(createdWithReply.showOpenButton)
    }

    @Test
    fun operationRowTitleFallsBackFromTargetToTrimmedLabelToUntitled() {
        assertEquals(
            "Target title",
            resolveOperationRowTitle(
                targetTitle = "  Target title  ",
                cardLabel = "Card label",
                fallback = "Untitled conversation",
            ),
        )
        assertEquals(
            "Card label",
            resolveOperationRowTitle(
                targetTitle = "   ",
                cardLabel = "  Card label  ",
                fallback = "Untitled conversation",
            ),
        )
        assertEquals(
            "Untitled conversation",
            resolveOperationRowTitle(
                targetTitle = null,
                cardLabel = "   ",
                fallback = "Untitled conversation",
            ),
        )
    }

    @Test
    fun trailingStatusShowsOnlyWhenNotAttentionOrSettledAndNonBlank() {
        assertTrue(shouldShowTrailingStatus(attention = null, settled = false, trailingStatus = "Cancelled"))
        assertTrue(shouldShowTrailingStatus(attention = null, settled = false, trailingStatus = "Created"))
        assertFalse(shouldShowTrailingStatus(attention = ChatAttention.Running, settled = false, trailingStatus = "Running"))
        assertFalse(shouldShowTrailingStatus(attention = ChatAttention.Failed, settled = false, trailingStatus = "Failed"))
        assertFalse(shouldShowTrailingStatus(attention = null, settled = true, trailingStatus = "Completed"))
        assertFalse(shouldShowTrailingStatus(attention = null, settled = false, trailingStatus = null))
        assertFalse(shouldShowTrailingStatus(attention = null, settled = false, trailingStatus = "   "))
    }

    @Test
    fun archivedChildSessionKeepsDisplaySessionForAgentMarkWhileHidingNavigationTarget() {
        val archivedChild = CatalogSession(
            id = "child-archived",
            title = "Archived child",
            machineId = "m1",
            projectId = "p1",
            status = "completed",
            archived = true,
            pinned = false,
            createdAt = "2026-01-01T00:00:00Z",
            agentType = "antigravity",
            openedBySessionId = "parent",
        )
        val activeChild = archivedChild.copy(id = "child-active", title = "Active child", archived = false)
        val sessions = listOf(archivedChild, activeChild)
        val sessionsById = sessions.associateBy { it.id }

        val archivedResolved = resolveOperationCardTarget("child-archived", sessionsById, sessions)
        assertEquals(archivedChild, archivedResolved.displaySession)
        assertNull(archivedResolved.navigationTarget)
        assertEquals(
            "Untitled conversation",
            resolveOperationRowTitle(
                targetTitle = archivedResolved.navigationTarget?.title,
                cardLabel = null,
                fallback = "Untitled conversation",
            ),
        )

        val activeResolved = resolveOperationCardTarget("child-active", sessionsById, sessions)
        assertEquals(activeChild, activeResolved.displaySession)
        assertEquals(activeChild, activeResolved.navigationTarget)
        assertEquals(
            "Active child",
            resolveOperationRowTitle(
                targetTitle = activeResolved.navigationTarget?.title,
                cardLabel = null,
                fallback = "Untitled conversation",
            ),
        )
    }

    @Test
    fun operationHeaderShowsAllCancelledOrFailedAndCollapsesAboveFive() {
        fun cards(vararg statuses: String) = statuses.mapIndexed { idx, status ->
            OperationCard(sessionId = "s$idx", label = "S$idx", status = status, detail = null)
        }

        assertEquals(
            OperationHeaderState(visible = false, collapsible = false),
            resolveOperationHeaderState(creates = false, cards = cards("created", "running", "succeeded", "created", "created", "created")),
        )
        assertEquals(
            OperationHeaderState(visible = false, collapsible = false),
            resolveOperationHeaderState(creates = true, cards = emptyList()),
        )
        assertEquals(
            OperationHeaderState(visible = true, collapsible = false),
            resolveOperationHeaderState(creates = true, cards = cards("cancelled")),
        )
        assertEquals(
            OperationHeaderState(visible = true, collapsible = false),
            resolveOperationHeaderState(creates = true, cards = cards("cancelled", "failed", "cancelled")),
        )
        assertEquals(
            OperationHeaderState(visible = true, collapsible = false),
            resolveOperationHeaderState(creates = true, cards = cards("cancelled", "running")),
        )
        assertEquals(
            OperationHeaderState(visible = true, collapsible = false),
            resolveOperationHeaderState(creates = true, cards = cards("created", "created", "created", "created", "created")),
        )
        assertEquals(
            OperationHeaderState(visible = true, collapsible = true),
            resolveOperationHeaderState(creates = true, cards = cards("cancelled", "cancelled", "cancelled", "cancelled", "cancelled", "cancelled")),
        )
        assertEquals(
            OperationHeaderState(visible = true, collapsible = true),
            resolveOperationHeaderState(creates = true, cards = cards("succeeded", "succeeded", "succeeded", "succeeded", "succeeded", "succeeded")),
        )
    }

    @Test
    fun operationGroupContinuingConnectsOnlySameSourceEntryId() {
        val e1CardA = OperationCard("s1", "S1", "cancelled", null, sourceEntryId = "entry-1")
        val e1CardB = OperationCard("s2", "S2", "succeeded", null, sourceEntryId = "entry-1")
        val e2Card = OperationCard("s3", "S3", "cancelled", null, sourceEntryId = "entry-2")

        val crossEntryGroups = listOf(listOf(e1CardA), listOf(e2Card))
        assertEquals(emptySet<Int>(), operationGroupContinuing(0, crossEntryGroups, listOf(1, 1)))
        assertEquals(emptySet<Int>(), operationGroupContinuing(1, crossEntryGroups, listOf(1, 1)))

        val sameEntryGroups = listOf(listOf(e1CardA), listOf(e1CardB))
        assertEquals(setOf(1), operationGroupContinuing(0, sameEntryGroups, listOf(1, 1)))
        assertEquals(emptySet<Int>(), operationGroupContinuing(0, sameEntryGroups, listOf(1, 0)))
        assertEquals(emptySet<Int>(), operationGroupContinuing(0, sameEntryGroups, listOf(0, 1)))
    }

    @Test
    fun mergeCreatedOperationEntriesMergesAdjacentPureCreatesAndStopsAtBoundaries() {
        fun card(id: String, status: String = "created") =
            OperationCard(sessionId = id, label = id, status = status, detail = null)

        fun createsEvent(id: String, vararg cardIds: String) =
            OperationEvent(id = id, creates = true, cards = cardIds.map { card(it) })

        val e1 = ChatEntry.Operations("entry-1", listOf(createsEvent("ev-1", "s1")))
        val e2 = ChatEntry.Operations("entry-2", listOf(createsEvent("ev-2", "s2"), createsEvent("ev-3", "s3")))
        val e3 = ChatEntry.Operations("entry-3", listOf(createsEvent("ev-4", "s4")))

        val merged = mergeCreatedOperationEntries(listOf(e1, e2, e3))
        assertEquals(1, merged.size)
        val only = merged.single() as ChatEntry.Operations
        assertEquals("entry-1", only.id)
        assertEquals(1, only.events.size)
        assertEquals("ev-1", only.events.single().id)
        assertEquals(listOf("s1", "s2", "s3", "s4"), only.events.single().cards.map { it.sessionId })
        assertEquals(
            listOf("entry-1", "entry-2", "entry-2", "entry-3"),
            only.events.single().cards.map { it.sourceEntryId },
        )

        val batchEvent = OperationEvent("ev-batch", creates = false, memberCount = 1)
        val outcomeEvent = OperationEvent("ev-outcome", creates = false, outcome = "cancelled")
        val replyEvent = OperationEvent("ev-reply", creates = false, cards = listOf(card("s9", "succeeded")), sentMessages = true)
        val userEntry = ChatEntry.User("u1", "hi", TurnIdentity("Me"), Delivery.Sent)
        val proposal = ProposalCard(entryId = "p1", itemId = "i1", kind = "agent_role")
        val notice = SystemNotice.Warning(itemId = "w1", source = null, message = "warn")

        val separated = mergeCreatedOperationEntries(
            listOf(
                ChatEntry.Operations("op-a", listOf(createsEvent("ev-a", "s1"))),
                ChatEntry.Operations("op-batch", listOf(batchEvent)),
                ChatEntry.Operations("op-b", listOf(createsEvent("ev-b", "s2"))),
                ChatEntry.Operations("op-outcome", listOf(outcomeEvent)),
                ChatEntry.Operations("op-c", listOf(createsEvent("ev-c", "s3"))),
                ChatEntry.Operations("op-reply", listOf(replyEvent)),
                ChatEntry.Operations("op-d", listOf(createsEvent("ev-d", "s4"))),
                userEntry,
                ChatEntry.Operations("op-e", listOf(createsEvent("ev-e", "s5")), proposals = listOf(proposal)),
                ChatEntry.Operations("op-f", listOf(createsEvent("ev-f", "s6"))),
                ChatEntry.Operations("op-g", listOf(createsEvent("ev-g", "s7")), notices = listOf(notice)),
                ChatEntry.Operations("op-h", listOf(createsEvent("ev-h", "s8"))),
            ),
        )
        assertEquals(
            listOf("op-a", "op-batch", "op-b", "op-outcome", "op-c", "op-reply", "op-d", "u1", "op-e", "op-f", "op-g", "op-h"),
            separated.map { it.id },
        )

        // Intra-entry adjacent pure creates merge even when followed by an outcome in the same entry,
        // while keeping the entry non-pure for cross-entry merging.
        val intraEntry = ChatEntry.Operations(
            "op-intra",
            listOf(createsEvent("ev-i1", "s1"), createsEvent("ev-i2", "s2"), outcomeEvent, createsEvent("ev-i3", "s3")),
        )
        val afterIntra = ChatEntry.Operations("op-after", listOf(createsEvent("ev-after", "s4")))
        val intraResult = mergeCreatedOperationEntries(listOf(intraEntry, afterIntra))
        assertEquals(2, intraResult.size)
        val firstIntra = intraResult[0] as ChatEntry.Operations
        assertEquals(listOf("ev-i1", "ev-outcome", "ev-i3"), firstIntra.events.map { it.id })
        assertEquals(listOf("s1", "s2"), firstIntra.events[0].cards.map { it.sessionId })
        assertEquals(listOf("op-intra", "op-intra"), firstIntra.events[0].cards.map { it.sourceEntryId })
    }

    @Test
    fun operationGroupDepthRequiresOpenedRootSession() {
        fun session(
            id: String,
            parentSessionId: String? = null,
            openedBySessionId: String? = null,
        ) = CatalogSession(
            id = id,
            title = id,
            machineId = "m1",
            projectId = "p1",
            status = "completed",
            archived = false,
            pinned = false,
            createdAt = "2026-01-01T00:00:00Z",
            parentSessionId = parentSessionId,
            openedBySessionId = openedBySessionId,
        )

        val openedRoot = session(id = "child", openedBySessionId = "parent")
        val standalone = session(id = "solo", openedBySessionId = null)
        val tab = session(id = "tab", parentSessionId = "solo", openedBySessionId = "parent")

        assertEquals(
            1,
            operationGroupDepth(
                cards = listOf(OperationCard("child", "Child", "succeeded", null)),
                sessions = listOf(openedRoot),
            ),
        )
        assertEquals(
            0,
            operationGroupDepth(
                cards = listOf(OperationCard("solo", "Solo", "succeeded", null)),
                sessions = listOf(standalone),
            ),
        )
        assertEquals(
            0,
            operationGroupDepth(
                cards = listOf(OperationCard("tab", "Tab", "succeeded", null)),
                sessions = listOf(standalone, tab),
            ),
        )
    }

    @Test
    fun actionBarStagesNarrowLabelWithDiffVisibleBeforeHidingDiff() {
        val stages = actionBarStages()
        assertEquals(
            listOf(
                ActionBarStage(diffDot = false, labelMax = 160.dp),
                ActionBarStage(diffDot = false, labelMax = 140.dp),
                ActionBarStage(diffDot = false, labelMax = 120.dp),
                ActionBarStage(diffDot = false, labelMax = 96.dp),
                ActionBarStage(diffDot = true, labelMax = 160.dp),
                ActionBarStage(diffDot = true, labelMax = 120.dp),
                ActionBarStage(diffDot = true, labelMax = 96.dp),
                ActionBarStage(diffDot = true, labelMax = 72.dp),
                ActionBarStage(diffDot = true, labelMax = 56.dp),
                ActionBarStage(diffDot = true, labelMax = 40.dp),
            ),
            stages,
        )
    }
}
