package app.lody.android.chat

import android.accessibilityservice.AccessibilityServiceInfo
import android.graphics.Rect
import android.os.SystemClock
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.lody.android.designsystem.LodyTheme
import app.lody.android.diagnostics.CreateSessionProbeActivity
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** A passage selected across an answer's paragraphs is one quote, as iOS shares one selection group between adjacent Markdown rows. */
@RunWith(AndroidJUnit4::class)
class TranscriptTextSelectionTest {
    @Test fun aPassageSelectsAcrossAnAnswersParagraphs() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val automation = instrumentation.uiAutomation
        automation.serviceInfo = automation.serviceInfo.apply {
            flags = flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        }
        val quoted = mutableStateOf<String?>(null)

        fun roots(): List<AccessibilityNodeInfo> = automation.windows.mapNotNull { it.root }
        fun nodes(label: String): List<AccessibilityNodeInfo> {
            val result = mutableListOf<AccessibilityNodeInfo>()
            fun visit(node: AccessibilityNodeInfo) {
                if (node.text?.toString() == label || node.contentDescription?.toString() == label) result += node
                for (i in 0 until node.childCount) node.getChild(i)?.let(::visit)
            }
            roots().forEach(::visit)
            return result
        }
        fun awaitNodes(label: String): AccessibilityNodeInfo {
            val deadline = SystemClock.uptimeMillis() + 10_000
            while (SystemClock.uptimeMillis() < deadline) {
                nodes(label).firstOrNull()?.let { return it }
                SystemClock.sleep(100)
                instrumentation.waitForIdleSync()
            }
            throw AssertionError("Missing text node: $label")
        }

        ActivityScenario.launch(CreateSessionProbeActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    val selection = remember { TranscriptSelection() }
                    CompositionLocalProvider(
                        LocalMessageQuoter provides { quoted.value = it },
                        LocalTranscriptSelection provides selection,
                    ) {
                        LodyTheme {
                            Box(Modifier.fillMaxSize()) {
                                ChatTranscript(
                                    listOf(
                                        ChatEntry.Assistant.prose(
                                            "reply",
                                            MarkdownBlocks(listOf("Alpha first.", "Omega second."), streaming = false),
                                            TurnIdentity("Codex"),
                                        ),
                                    ),
                                    Modifier.fillMaxSize(),
                                    // Keep the passage clear of the status bar, which would take the touch.
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 300.dp, bottom = 300.dp),
                                )
                            }
                        }
                    }
                }
            }
            val first = awaitNodes("Alpha first.")
            val second = awaitNodes("Omega second.")
            val from = Rect().also { first.getBoundsInScreen(it) }
            val to = Rect().also { second.getBoundsInScreen(it) }

            // A long press starts the selection; the drag that follows extends it into the next paragraph.
            val downTime = SystemClock.uptimeMillis()
            fun send(action: Int, x: Float, y: Float) {
                val event = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action, x, y, 0)
                automation.injectInputEvent(event, true)
                event.recycle()
            }
            send(MotionEvent.ACTION_DOWN, from.left + 4f, from.centerY().toFloat())
            SystemClock.sleep(ViewConfiguration.getLongPressTimeout() + 300L)
            repeat(8) { step ->
                val x = from.left + 4f + (to.right - 8f - (from.left + 4f)) * (step + 1) / 8f
                val y = from.centerY().toFloat() + (to.centerY() - from.centerY()) * (step + 1) / 8f
                send(MotionEvent.ACTION_MOVE, x, y)
                SystemClock.sleep(40)
            }
            send(MotionEvent.ACTION_UP, to.right - 8f, to.centerY().toFloat())

            val menuDeadline = SystemClock.uptimeMillis() + 10_000
            var quote: AccessibilityNodeInfo? = null
            while (SystemClock.uptimeMillis() < menuDeadline && quote == null) {
                SystemClock.sleep(100)
                instrumentation.waitForIdleSync()
                quote = nodes("Quote").firstOrNull()
            }
            if (quote == null) {
                val labels = mutableListOf<String>()
                roots().forEach { root ->
                    fun visit(node: AccessibilityNodeInfo) {
                        node.text?.toString()?.let { labels += "text:$it" }
                        node.contentDescription?.toString()?.let { labels += "desc:$it" }
                        for (i in 0 until node.childCount) node.getChild(i)?.let(::visit)
                    }
                    visit(root)
                }
                val file = java.io.File(instrumentation.targetContext.getExternalFilesDir(null), "selection.png")
                automation.takeScreenshot().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, file.outputStream())
                throw AssertionError("The selection menu did not offer Quote; windows=${automation.windows.size} nodes=$labels screenshot=$file")
            }
            val quoteNode = quote
            var target: AccessibilityNodeInfo = quoteNode
            while (!target.isClickable && target.parent != null) target = target.parent
            assertTrue("Quote must be clickable", target.performAction(AccessibilityNodeInfo.ACTION_CLICK))
            val quoteDeadline = SystemClock.uptimeMillis() + 5_000
            while (SystemClock.uptimeMillis() < quoteDeadline && quoted.value == null) {
                SystemClock.sleep(100)
                instrumentation.waitForIdleSync()
            }

            val passage = quoted.value ?: throw AssertionError("Quote created no passage")
            assertTrue("Quote must start in the first paragraph: $passage", passage.contains("Alpha"))
            assertTrue("Quote must reach the second paragraph: $passage", passage.contains("Omega"))
        }
    }
}
