package app.lody.android.chat

import android.app.Application
import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.lody.android.R
import app.lody.android.designsystem.LodyTheme
import app.lody.android.home.InspectorPaneHost
import app.lody.android.home.LocalLodyInspector
import app.lody.android.home.LodyInspectorController
import app.lody.android.runtime.TurnItem
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34], qualifiers = "en-rUS")
class TasksSheetBackTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val sampleTask = TurnItem.Task(
        id = "task-1",
        actor = "local_bash",
        description = "Check app startup health",
        state = "completed",
        group = "tasks",
    )

    private val secondTask = TurnItem.Task(
        id = "task-2",
        actor = "remote_build",
        description = "Run integration check",
        state = "completed",
        group = "tasks",
    )

    @Test fun systemBackFromTaskDetailReturnsToTaskListBeforeDismissingSheet() {
        var dismissed = false
        compose.setContent {
            LodyTheme {
                TasksSheet(
                    entryId = "entry-1",
                    tasks = listOf(sampleTask),
                    details = StepDetails(null),
                    onDismiss = { dismissed = true },
                )
            }
        }

        // Task list is displayed; tap the task row to enter TaskRun detail view.
        compose.onNodeWithText("local_bash", substring = true).assertIsDisplayed().performClick()
        compose.waitForIdle()

        val noStepsText = compose.activity.getString(R.string.chat_task_no_steps)
        val backDesc = compose.activity.getString(R.string.chat_tasks_back)
        compose.onNodeWithText(noStepsText).assertIsDisplayed()
        compose.onNodeWithContentDescription(backDesc).assertIsDisplayed()

        val dialog = ShadowDialog.getLatestDialog() as androidx.activity.ComponentDialog

        // Trigger system back from detail view: should return to task list, NOT dismiss sheet.
        compose.runOnUiThread {
            dialog.onBackPressedDispatcher.onBackPressed()
        }
        compose.waitForIdle()

        assertFalse("Sheet should not dismiss when backing out of task detail", dismissed)
        compose.onNodeWithText(noStepsText).assertDoesNotExist()
        compose.onNodeWithContentDescription(backDesc).assertDoesNotExist()
        compose.onNodeWithText("local_bash", substring = true).assertIsDisplayed()

        // Trigger system back at top-level task list: should dismiss sheet.
        compose.runOnUiThread {
            dialog.onBackPressedDispatcher.onBackPressed()
        }
        compose.waitForIdle()

        assertTrue("Sheet should dismiss when backing out of top-level task list", dismissed)
    }

    @Test fun predictiveBackFromTaskDetailReturnsToTaskListBeforeDismissingSheet() {
        var dismissed = false
        compose.setContent {
            LodyTheme {
                TasksSheet(
                    entryId = "entry-1",
                    tasks = listOf(sampleTask),
                    details = StepDetails(null),
                    onDismiss = { dismissed = true },
                )
            }
        }

        val noStepsText = compose.activity.getString(R.string.chat_task_no_steps)
        val backDesc = compose.activity.getString(R.string.chat_tasks_back)

        // Enter detail, then trigger predictive back gesture -> returns to list.
        compose.onNodeWithText("local_bash", substring = true).assertIsDisplayed().performClick()
        compose.waitForIdle()
        compose.onNodeWithText(noStepsText).assertIsDisplayed()

        val dialog = ShadowDialog.getLatestDialog() as androidx.activity.ComponentDialog

        compose.runOnUiThread {
            dialog.onBackPressedDispatcher.dispatchOnBackStarted(
                BackEventCompat(0f, 0f, 0f, BackEventCompat.EDGE_LEFT),
            )
            dialog.onBackPressedDispatcher.dispatchOnBackProgressed(
                BackEventCompat(24f, 0f, 0.4f, BackEventCompat.EDGE_LEFT),
            )
            dialog.onBackPressedDispatcher.onBackPressed()
        }
        compose.waitForIdle()

        assertFalse("Sheet should not dismiss on predictive back from task detail", dismissed)
        compose.onNodeWithText(noStepsText).assertDoesNotExist()
        compose.onNodeWithContentDescription(backDesc).assertDoesNotExist()
        compose.onNodeWithText("local_bash", substring = true).assertIsDisplayed()

        // Enter detail a second time and trigger predictive back again -> still returns to list.
        compose.onNodeWithText("local_bash", substring = true).assertIsDisplayed().performClick()
        compose.waitForIdle()
        compose.onNodeWithText(noStepsText).assertIsDisplayed()

        compose.runOnUiThread {
            dialog.onBackPressedDispatcher.dispatchOnBackStarted(
                BackEventCompat(0f, 0f, 0f, BackEventCompat.EDGE_LEFT),
            )
            dialog.onBackPressedDispatcher.dispatchOnBackProgressed(
                BackEventCompat(24f, 0f, 0.4f, BackEventCompat.EDGE_LEFT),
            )
            dialog.onBackPressedDispatcher.onBackPressed()
        }
        compose.waitForIdle()

        assertFalse("Sheet should not dismiss on repeated predictive back from task detail", dismissed)
        compose.onNodeWithText(noStepsText).assertDoesNotExist()
        compose.onNodeWithContentDescription(backDesc).assertDoesNotExist()

        // Predictive back at top-level task list -> dismisses sheet.
        compose.runOnUiThread {
            dialog.onBackPressedDispatcher.dispatchOnBackStarted(
                BackEventCompat(0f, 0f, 0f, BackEventCompat.EDGE_LEFT),
            )
            dialog.onBackPressedDispatcher.dispatchOnBackProgressed(
                BackEventCompat(24f, 0f, 0.4f, BackEventCompat.EDGE_LEFT),
            )
            dialog.onBackPressedDispatcher.onBackPressed()
        }
        compose.waitForIdle()

        assertTrue("Sheet should dismiss on predictive back at top-level task list", dismissed)
    }

    @Test fun inUiBackArrowFromTaskDetailReturnsToTaskList() {
        var dismissed = false
        compose.setContent {
            LodyTheme {
                TasksSheet(
                    entryId = "entry-1",
                    tasks = listOf(sampleTask),
                    details = StepDetails(null),
                    onDismiss = { dismissed = true },
                )
            }
        }

        val noStepsText = compose.activity.getString(R.string.chat_task_no_steps)
        val backDesc = compose.activity.getString(R.string.chat_tasks_back)

        compose.onNodeWithText("local_bash", substring = true).assertIsDisplayed().performClick()
        compose.waitForIdle()
        compose.onNodeWithText(noStepsText).assertIsDisplayed()
        compose.onNodeWithContentDescription(backDesc).assertIsDisplayed().performClick()
        compose.waitForIdle()

        assertFalse("In-UI back arrow should not dismiss sheet", dismissed)
        compose.onNodeWithText(noStepsText).assertDoesNotExist()
        compose.onNodeWithContentDescription(backDesc).assertDoesNotExist()
        compose.onNodeWithText("local_bash", substring = true).assertIsDisplayed()
    }

    @Test fun removingShownTaskClearsDetailAndRestoresBackDismiss() {
        var dismissed = false
        var tasks by mutableStateOf(listOf(sampleTask, secondTask))
        compose.setContent {
            LodyTheme {
                TasksSheet(
                    entryId = "entry-1",
                    tasks = tasks,
                    details = StepDetails(null),
                    onDismiss = { dismissed = true },
                )
            }
        }

        val noStepsText = compose.activity.getString(R.string.chat_task_no_steps)
        val backDesc = compose.activity.getString(R.string.chat_tasks_back)

        // Open detail for sampleTask.
        compose.onNodeWithText("local_bash", substring = true).assertIsDisplayed().performClick()
        compose.waitForIdle()
        compose.onNodeWithText(noStepsText).assertIsDisplayed()
        compose.onNodeWithContentDescription(backDesc).assertIsDisplayed()

        // Live snapshot removes sampleTask while detail is open -> exits detail cleanly.
        tasks = listOf(secondTask)
        compose.waitForIdle()

        assertFalse("Removing active task should not dismiss sheet", dismissed)
        compose.onNodeWithText(noStepsText).assertDoesNotExist()
        compose.onNodeWithContentDescription(backDesc).assertDoesNotExist()
        compose.onNodeWithText("remote_build", substring = true).assertIsDisplayed()

        // Restoring sampleTask later must not auto-reopen its detail view.
        tasks = listOf(sampleTask, secondTask)
        compose.waitForIdle()

        compose.onNodeWithText(noStepsText).assertDoesNotExist()
        compose.onNodeWithContentDescription(backDesc).assertDoesNotExist()
        compose.onNodeWithText("local_bash", substring = true).assertIsDisplayed()

        val dialog = ShadowDialog.getLatestDialog() as androidx.activity.ComponentDialog
        compose.runOnUiThread {
            dialog.onBackPressedDispatcher.onBackPressed()
        }
        compose.waitForIdle()

        assertTrue("Back at list after stale detail cleared should dismiss sheet", dismissed)
    }

    @Test fun inspectorHostSystemBackFromTaskDetailReturnsToTaskListBeforeDismissingPanel() {
        var dismissed = false
        compose.setContent {
            val inspector = remember { LodyInspectorController() }
            LodyTheme {
                CompositionLocalProvider(LocalLodyInspector provides inspector) {
                    TasksSheet(
                        entryId = "entry-1",
                        tasks = listOf(sampleTask),
                        details = StepDetails(null),
                        onDismiss = { dismissed = true },
                    )
                    inspector.activePanel?.let { entry ->
                        InspectorPaneHost(entry)
                    }
                }
            }
        }

        compose.onNodeWithText("local_bash", substring = true).assertIsDisplayed().performClick()
        compose.waitForIdle()

        val noStepsText = compose.activity.getString(R.string.chat_task_no_steps)
        val backDesc = compose.activity.getString(R.string.chat_tasks_back)
        compose.onNodeWithText(noStepsText).assertIsDisplayed()

        compose.runOnUiThread {
            compose.activity.onBackPressedDispatcher.onBackPressed()
        }
        compose.waitForIdle()

        assertFalse("Inspector should not dismiss when backing out of task detail", dismissed)
        compose.onNodeWithText(noStepsText).assertDoesNotExist()
        compose.onNodeWithContentDescription(backDesc).assertDoesNotExist()
        compose.onNodeWithText("local_bash", substring = true).assertIsDisplayed()

        compose.runOnUiThread {
            compose.activity.onBackPressedDispatcher.onBackPressed()
        }
        compose.waitForIdle()

        assertTrue("Inspector should dismiss when backing out of top-level task list", dismissed)
    }
}
