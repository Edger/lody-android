package app.lody.android.chat

import android.graphics.Bitmap
import android.os.Bundle
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.lody.android.designsystem.LodyTheme
import app.lody.android.diagnostics.CreateSessionProbeActivity
import app.lody.android.runtime.PermissionOption
import app.lody.android.runtime.PromptDiffLine
import app.lody.android.runtime.ProposalInspection
import app.lody.android.runtime.QuestionMeta
import app.lody.android.runtime.RuntimeEvent
import app.lody.android.runtime.RuntimeProtocol
import app.lody.android.runtime.RuntimeScope
import app.lody.android.runtime.ScheduleRule
import app.lody.android.runtime.SessionMessage
import app.lody.android.runtime.StepBlock
import app.lody.android.runtime.StepDetail
import app.lody.android.runtime.ToolPermission
import app.lody.android.runtime.TurnItem
import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Real Compose instrumentation coverage for the Android permission / ask-user-question sheet,
 * the Codex idle `proposed_plan` decision footer and assistant-carried `system_notice` proposals.
 */
@RunWith(AndroidJUnit4::class)
class PermissionAndPlanProposalDeviceTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val ui get() = instrumentation.uiAutomation
    private val scope = RuntimeScope("test-account", "test-workspace")

    private data class RespondCall(
        val entryId: String,
        val itemId: String,
        val requestId: String,
        val optionId: String,
        val answers: Map<String, Any>?,
    )

    @Before fun enableInteractiveWindows() {
        // Leave UiAutomation service info untouched; mutating it enables the client node cache and
        // makes accessibility snapshots stale across Compose state changes.
        // The jellyfish loading indicator is an endless frame animation that keeps the main thread
        // busy forever; freezing animations lets ActivityScenario close without hanging.
        ui.executeShellCommand("settings put global animator_duration_scale 0").use {
            android.os.ParcelFileDescriptor.AutoCloseInputStream(it).readBytes()
        }
    }

    @After fun restoreAnimationScale() {
        ui.executeShellCommand("settings delete global animator_duration_scale").use {
            android.os.ParcelFileDescriptor.AutoCloseInputStream(it).readBytes()
        }
    }

    private fun forceComposeAccessibility(view: android.view.View) {
        if (view.javaClass.name == "androidx.compose.ui.platform.AndroidComposeView") {
            runCatching {
                val method = view.javaClass.getMethod("forceAccessibilityForTesting", Boolean::class.javaPrimitiveType)
                method.invoke(view, true)
            }
        }
        if (view is android.view.ViewGroup) {
            for (index in 0 until view.childCount) forceComposeAccessibility(view.getChildAt(index))
        }
    }

    private fun collect(root: AccessibilityNodeInfo?): List<AccessibilityNodeInfo> {
        val found = mutableListOf<AccessibilityNodeInfo>()
        fun visit(node: AccessibilityNodeInfo) {
            found += node
            for (index in 0 until node.childCount) node.getChild(index)?.let(::visit)
        }
        root?.let(::visit)
        return found
    }

    private fun allNodes(): List<AccessibilityNodeInfo> = collect(ui.rootInActiveWindow)

    private fun nodeLabels(node: AccessibilityNodeInfo): List<String> =
        listOfNotNull(node.text?.toString(), node.contentDescription?.toString())

    private fun visibleLabels(): String = allNodes()
        .flatMap(::nodeLabels)
        .filter { it.isNotBlank() }
        .distinct()
        .joinToString(" | ") { if (it.length > 80) it.take(80) + "…" else it }

    private fun waitForLabel(label: String, substring: Boolean = false, timeoutMs: Long = 10_000): AccessibilityNodeInfo {
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        while (SystemClock.uptimeMillis() < deadline) {
            allNodes().firstOrNull { node ->
                nodeLabels(node).any { if (substring) it.contains(label) else it == label }
            }?.let { return it }
            SystemClock.sleep(50)
        }
        throw AssertionError("Missing label '$label'. Visible: ${visibleLabels()}")
    }

    private fun waitForNode(description: String, timeoutMs: Long = 10_000, predicate: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        while (SystemClock.uptimeMillis() < deadline) {
            if (predicate()) return
            SystemClock.sleep(50)
        }
        throw AssertionError("Timed out waiting for $description. Visible: ${visibleLabels()}")
    }

    private fun hasLabel(label: String, substring: Boolean = false): Boolean = allNodes().any { node ->
        nodeLabels(node).any { if (substring) it.contains(label) else it == label }
    }

    private fun selected(label: String, substring: Boolean = false): Boolean = allNodes().filter { node ->
        nodeLabels(node).any { if (substring) it.contains(label) else it == label }
    }.map(::clickableAncestor).any { node ->
        node.isChecked || node.isSelected || node.stateDescription?.toString() == "Selected"
    }

    private fun assertSheetCloseAtEnd(title: String) {
        val closeRect = android.graphics.Rect().also { clickable("Close").getBoundsInScreen(it) }
        val titleRect = android.graphics.Rect().also { waitForLabel(title).getBoundsInScreen(it) }
        val screenWidth = instrumentation.targetContext.resources.displayMetrics.widthPixels
        assertTrue(
            "Sheet close must sit on the right: close=$closeRect screenWidth=$screenWidth",
            closeRect.centerX() > screenWidth * 3 / 4,
        )
        assertTrue(
            "Centred sheet title must not overlap the right close: title=$titleRect close=$closeRect",
            titleRect.right <= closeRect.left,
        )
        assertTrue(
            "Sheet title stays centred: title=$titleRect screenWidth=$screenWidth",
            kotlin.math.abs(titleRect.centerX() - screenWidth / 2) <= 3,
        )
    }

    private fun clickableAncestor(node: AccessibilityNodeInfo): AccessibilityNodeInfo {
        var current: AccessibilityNodeInfo? = node
        while (current != null && !current.isClickable) current = current.parent
        return current ?: node
    }

    private fun clickable(label: String, index: Int = 0, substring: Boolean = false): AccessibilityNodeInfo {
        waitForLabel(label, substring)
        val matches = allNodes().filter { node ->
            nodeLabels(node).any { if (substring) it.contains(label) else it == label }
        }.map(::clickableAncestor)
        return matches.getOrNull(index) ?: throw AssertionError("No clickable '$label' at $index. Visible: ${visibleLabels()}")
    }

    private fun tapBounds(rect: android.graphics.Rect) {
        val x = rect.centerX()
        val y = rect.centerY()
        ui.executeShellCommand("input tap $x $y").use {
            android.os.ParcelFileDescriptor.AutoCloseInputStream(it).readBytes()
        }
        instrumentation.waitForIdleSync()
        SystemClock.sleep(250)
    }

    private fun click(label: String, index: Int = 0, substring: Boolean = false) {
        val target = clickable(label, index, substring)
        val rect = android.graphics.Rect().also { target.getBoundsInScreen(it) }
        // Compose merged semantics rows (radio/checkbox options, plan header) do not always honor
        // the accessibility ACTION_CLICK; tap their on-screen bounds as a user would.
        if (rect.width() > 0 && rect.height() > 0) {
            tapBounds(rect)
        } else {
            assertTrue("Click failed for '$label'", target.performAction(AccessibilityNodeInfo.ACTION_CLICK))
            instrumentation.waitForIdleSync()
            SystemClock.sleep(200)
        }
    }

    private fun setField(placeholder: String, value: String) {
        waitForLabel(placeholder)
        val deadline = SystemClock.uptimeMillis() + 8_000
        while (SystemClock.uptimeMillis() < deadline) {
            val fields = allNodes().filter { candidate ->
                candidate.isEditable || candidate.actionList.any { it.id == AccessibilityNodeInfo.ACTION_SET_TEXT }
            }
            val target = fields.firstOrNull { candidate ->
                nodeLabels(candidate).any { it.contains(placeholder) }
            } ?: fields.firstOrNull()
            if (target != null) {
                val canSetText = target.actionList.any { it.id == AccessibilityNodeInfo.ACTION_SET_TEXT }
                if (canSetText) {
                    val args = Bundle().apply {
                        putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value)
                    }
                    target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
                } else {
                    // Fallback for a field whose semantics expose focus but not SetText.
                    val rect = android.graphics.Rect().also { target.getBoundsInScreen(it) }
                    if (rect.width() > 0 && rect.height() > 0) tapBounds(rect)
                    else target.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    SystemClock.sleep(250)
                    ui.executeShellCommand("input text ${value.replace(" ", "%s")}").use {
                        android.os.ParcelFileDescriptor.AutoCloseInputStream(it).readBytes()
                    }
                }
                instrumentation.waitForIdleSync()
                SystemClock.sleep(200)
                // The field's contentDescription keeps the placeholder text, so verify the value
                // itself (masked secret input reports non-blank glyphs instead of the raw value).
                if (fieldApplied(placeholder, value)) return
            }
            SystemClock.sleep(150)
        }
        throw AssertionError("Could not set '$placeholder' to '$value'. Visible: ${visibleLabels()}")
    }

    private fun fieldApplied(placeholder: String, value: String): Boolean = allNodes().any { node ->
        val text = node.text?.toString().orEmpty()
        nodeLabels(node).any { it.contains(value) } ||
            (node.isEditable && text.isNotBlank() && text != placeholder)
    }

    private fun capture(name: String) {
        val bitmap = ui.takeScreenshot() ?: return
        val directory = instrumentation.targetContext.getExternalFilesDir("permission-plan-proposal") ?: return
        directory.mkdirs()
        File(directory, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun swipe(x1: Int, y1: Int, x2: Int, y2: Int, durationMs: Int = 400) {
        ui.executeShellCommand("input swipe $x1 $y1 $x2 $y2 $durationMs").use {
            android.os.ParcelFileDescriptor.AutoCloseInputStream(it).readBytes()
        }
        instrumentation.waitForIdleSync()
        SystemClock.sleep(400)
    }

    private fun assistantEntry(
        message: SessionMessage,
        finished: Boolean = !message.streaming,
        worked: String = "",
        who: String = "Codex",
    ): ChatEntry.Assistant {
        val prose = message.items.mapNotNull { item ->
            val text = when (item) {
                is TurnItem.Text -> item.text
                is TurnItem.Thought -> item.text
                is TurnItem.ProposedPlan -> item.markdown
                is TurnItem.Tool -> item.plan
                else -> null
            } ?: return@mapNotNull null
            item.id to MarkdownBlocks(listOf(text), streaming = false)
        }.toMap()
        return ChatEntry.Assistant(
            id = message.id,
            layout = TurnLayout.build(message.id, message.items, finished = finished),
            prose = prose,
            who = TurnIdentity(who),
            worked = worked,
            working = message.streaming,
        )
    }

    // ---------------------------------------------------------------- 2. Codex proposed_plan decision

    private fun codexPlanMarkdown(): String = buildString {
        append("## Implementation plan\n\n")
        append("1. Add the decision extractor.\n")
        append("2. Parse the plan metadata.\n")
        append("3. Render the decision footer.\n")
        append("4. Keep the plan expanded.\n")
        append("5. Handle execute and discuss.\n")
        append("6. Show pending and failure states.\n")
        append("7. Fall back safely when delivery is unknown.\n")
        append("8. Finish with the marker: final-plan-step\n")
    }

    private fun codexPlanEntry(markdown: String = codexPlanMarkdown()): ChatEntry.Assistant {
        val plan = TurnItem.ProposedPlan(
            id = "p-1",
            markdown = markdown,
            streaming = false,
            status = "completed",
            isLatest = true,
            turnId = "turn-1",
        )
        val items = listOf(TurnItem.Text("ans", "Here is the plan I propose."), plan)
        return ChatEntry.Assistant(
            id = "a-plan",
            layout = TurnLayout.build("a-plan", items, finished = true),
            prose = mapOf(
                "ans" to MarkdownBlocks(listOf("Here is the plan I propose."), streaming = false),
                "p-1" to MarkdownBlocks(listOf(markdown), streaming = false),
            ),
            who = TurnIdentity("Codex"),
            working = false,
            agentType = "codex",
        )
    }

    @Test fun codexPlanDecisionFooterDrivesExecuteDiscussPendingFailedAndUnknown() {
        val state = mutableStateOf<CodexPlanDecisionUiState?>(
            CodexPlanDecisionUiState(
                entryId = "a-plan",
                itemId = "p-1",
                turnId = "turn-1",
                pending = false,
                enabled = true,
                phase = "",
                discussEnabled = true,
            ),
        )
        var executes = 0
        var discusses = 0
        ActivityScenario.launch(CreateSessionProbeActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    LodyTheme {
                        ChatTranscript(
                            listOf(codexPlanEntry()),
                            Modifier.fillMaxSize(),
                            codexPlanDecision = CodexPlanDecisionActions(
                                state = state.value,
                                onExecute = { executes++ },
                                onDiscuss = { discusses++ },
                            ),
                        )
                    }
                }
            }
            waitForLabel("Proposed Plan")
            waitForLabel("Execute")
            waitForLabel("Execute plan")
            waitForLabel("Continue discussing")
            scenario.onActivity { activity -> forceComposeAccessibility(activity.window.decorView) }
            // The decision footer keeps even a long plan fully open (defaultOpen).
            waitForNode("long plan expanded") {
                allNodes().any { it.stateDescription?.toString() == "Expanded" }
            }
            assertTrue("Long plan content is present", hasLabel("final-plan-step", substring = true))
            assertEquals("Execute plan", waitForLabel("Execute plan").contentDescription?.toString())
            val executeButton = clickable("Execute plan")
            assertTrue("Execute is enabled", executeButton.isEnabled)
            val discussButton = clickable("Continue discussing")
            assertTrue("Discuss is enabled", discussButton.isEnabled)
            val executeRect = android.graphics.Rect().also { executeButton.getBoundsInScreen(it) }
            val discussRect = android.graphics.Rect().also { discussButton.getBoundsInScreen(it) }
            val density = instrumentation.targetContext.resources.displayMetrics.density
            assertTrue(
                "Buttons are content-sized, not equal-weight: execute=$executeRect discuss=$discussRect",
                discussRect.width() > executeRect.width() + (16 * density).toInt(),
            )
            val discussText = waitForLabel("Continue discussing")
            val discussTextRect = android.graphics.Rect().also { discussText.getBoundsInScreen(it) }
            assertTrue(
                "Full discussion label fits inside its pill: text=$discussTextRect pill=$discussRect",
                discussTextRect.left >= discussRect.left && discussTextRect.right <= discussRect.right,
            )
            capture("10-codex-plan-decision")
            click("Execute plan")
            waitForNode("onExecute callback") { executes == 1 }

            scenario.onActivity {
                state.value = state.value!!.copy(pending = true, enabled = false, phase = "pending", discussEnabled = false)
            }
            SystemClock.sleep(800)
            capture("11-codex-plan-sending")
            // While sending, both decision buttons are disabled and the execute slot shows loading.
            waitForNode("two disabled decision buttons") {
                allNodes().count { it.isClickable && !it.isEnabled } >= 2
            }
            waitForNode("loading slot replaces the execute label") { hasLabel("Sending…") && !hasLabel("Execute") }
            val executeDuringPending = clickable("Sending…")
            assertFalse("Execute is disabled while sending", executeDuringPending.isEnabled)
            assertEquals("Execute plan", waitForLabel("Execute plan").contentDescription?.toString())
            assertFalse(
                "Disabled execute button must not fire again",
                executeDuringPending.performAction(AccessibilityNodeInfo.ACTION_CLICK),
            )
            val discussDuringPending = clickable("Continue discussing")
            assertFalse("Discuss is disabled while sending", discussDuringPending.isEnabled)
            assertFalse(
                "Disabled discuss button must not fire again",
                discussDuringPending.performAction(AccessibilityNodeInfo.ACTION_CLICK),
            )
            SystemClock.sleep(250)
            assertEquals("Disabled execute button must not fire again", 1, executes)
            assertEquals("Disabled discuss button must not fire again", 0, discusses)

            scenario.onActivity {
                state.value = state.value!!.copy(pending = false, enabled = true, phase = "failed", discussEnabled = true)
            }
            waitForLabel("The plan was not sent. Try again.")
            waitForLabel("Execute")
            waitForNode("Execute re-enabled after failure") { clickable("Execute plan").isEnabled }
            capture("12-codex-plan-failed")
            click("Continue discussing")
            waitForNode("onDiscuss callback") { discusses == 1 }

            scenario.onActivity {
                state.value = state.value!!.copy(pending = false, enabled = false, phase = "unknown", discussEnabled = true)
            }
            waitForLabel("Delivery is unconfirmed. Check the conversation before sending again.")
            assertFalse("Unknown outcome disables Execute", clickable("Execute plan").isEnabled)
            assertTrue("Unknown outcome keeps Continue discussing available", clickable("Continue discussing").isEnabled)
            capture("13-codex-plan-unknown")
            click("Continue discussing")
            waitForNode("onDiscuss callback from unknown") { discusses == 2 }

            scenario.onActivity { state.value = null }
            waitForNode("footer removed once state clears") { !hasLabel("Execute plan") && !hasLabel("Continue discussing") }
        }
    }

    @Test fun codexPlanDecisionOnlyOfferedForLatestCompletedIdlePlanAndHistoryPlanClamps() {
        val completed = TurnItem.ProposedPlan(
            id = "p-1",
            markdown = "## Plan\n\n1. Do the work",
            status = "completed",
            isLatest = true,
            turnId = "turn-1",
        )
        fun assistant(id: String, vararg items: TurnItem) =
            SessionMessage(id = id, role = "assistant", text = "", streaming = false, items = items.toList())
        assertNull(
            "Delta plan offers no decision",
            CodexPlanDecisionExtractor.latestCompleted(listOf(assistant("a-1", completed.copy(status = "delta", streaming = true)))),
        )
        assertNull(
            "Non-latest completed plan offers no decision",
            CodexPlanDecisionExtractor.latestCompleted(listOf(assistant("a-1", completed.copy(isLatest = false)))),
        )
        assertNull(
            "User turn after the plan consumes it",
            CodexPlanDecisionExtractor.latestCompleted(
                listOf(
                    assistant("a-1", completed),
                    SessionMessage(id = "u-1", role = "user", text = "Go on", streaming = false),
                ),
            ),
        )
        assertNull(
            "Turn with a switch_mode approval is not a Codex idle decision",
            CodexPlanDecisionExtractor.latestCompleted(
                listOf(
                    assistant(
                        "a-1",
                        completed,
                        TurnItem.Tool(
                            id = "sw",
                            kind = "switch_mode",
                            title = "Approve",
                            status = "pending",
                            permission = ToolPermission("req-sw", true, emptyList()),
                        ),
                    ),
                ),
            ),
        )
        val target = CodexPlanDecisionExtractor.latestCompleted(listOf(assistant("a-1", completed)))
        assertEquals(CodexPlanTarget("a-1", "p-1", "turn-1"), target)
        assertNull("Non-idle (disabled) offers no decision", CodexPlanDecisionState().uiState(target, enabled = false))
        assertNull("No target offers no decision", CodexPlanDecisionState().uiState(null, enabled = true))

        ActivityScenario.launch(CreateSessionProbeActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    LodyTheme {
                        ChatTranscript(
                            listOf(codexPlanEntry()),
                            Modifier.fillMaxSize(),
                            codexPlanDecision = CodexPlanDecisionActions(
                                state = CodexPlanDecisionState().uiState(target = null, enabled = true),
                                onExecute = {},
                                onDiscuss = {},
                            ),
                        )
                    }
                }
            }
            waitForLabel("Proposed Plan")
            // Without a decision footer a long history plan clamps at 240dp and starts collapsed.
            waitForNode("history plan collapsed") {
                allNodes().any { it.stateDescription?.toString() == "Collapsed" }
            }
            assertFalse("No Execute button without an offered decision", hasLabel("Execute plan"))
            assertFalse("No Discuss button without an offered decision", hasLabel("Continue discussing"))
            capture("14-plan-clamped-no-decision")
            // The header still toggles the history plan open.
            click("Proposed Plan")
            waitForNode("history plan expanded on tap") {
                allNodes().any { it.stateDescription?.toString() == "Expanded" }
            }
            assertTrue("Opened plan exposes its tail", hasLabel("final-plan-step", substring = true))
        }
    }

}
