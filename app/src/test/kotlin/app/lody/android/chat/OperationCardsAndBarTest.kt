package app.lody.android.chat

import androidx.compose.ui.unit.dp
import app.lody.android.runtime.CatalogSession
import app.lody.android.runtime.OperationCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    fun operationHeaderShowsOnlyForCreatedAndCollapsesAboveFive() {
        assertEquals(OperationHeaderState(visible = false, collapsible = false), resolveOperationHeaderState(creates = false, cardCount = 6))
        assertEquals(OperationHeaderState(visible = false, collapsible = false), resolveOperationHeaderState(creates = true, cardCount = 0))
        assertEquals(OperationHeaderState(visible = true, collapsible = false), resolveOperationHeaderState(creates = true, cardCount = 5))
        assertEquals(OperationHeaderState(visible = true, collapsible = true), resolveOperationHeaderState(creates = true, cardCount = 6))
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
