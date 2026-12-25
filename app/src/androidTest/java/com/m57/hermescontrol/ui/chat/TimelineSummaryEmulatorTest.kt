package com.m57.hermescontrol.ui.chat

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.MediumTest
import androidx.test.platform.app.InstrumentationRegistry
import com.m57.hermescontrol.ui.chat.components.TimelineSummaryBar
import com.m57.hermescontrol.ui.chat.components.TimelineSummarySheet
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream

/**
 * Emulator exercise of the Ringkasan timeline UI (bar, sheet, rows) for the
 * thinking / sequential / parallel / error scenarios, with real taps,
 * expand/collapse, hide, and dismiss gestures. Screenshots are written to
 * the app external files dir for `adb exec-out` retrieval.
 */
@RunWith(AndroidJUnit4::class)
@MediumTest
class TimelineSummaryEmulatorTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun thinkingScenario_barShowsRunningTextAndSheetStreamsOutput() {
        setHarness(thinkingItems())

        composeTestRule.onNodeWithTag("timeline_summary_bar").assertIsDisplayed()
        composeTestRule.onNodeWithText("Thinking…").assertIsDisplayed()

        composeTestRule.onNodeWithTag("timeline_summary_bar").performClick()
        composeTestRule.onNodeWithText("Ringkasan").assertIsDisplayed()
        composeTestRule.onNodeWithText("Thinking").assertIsDisplayed()
        composeTestRule.onNodeWithTag("timeline_connector_thinking-1").assertDoesNotExist()

        composeTestRule.onNodeWithTag("timeline_item_thinking-1").performClick()
        composeTestRule.onNodeWithText("weighing options, streaming…").assertIsDisplayed()
    }

    @Test
    fun sequentialScenario_expandCollapseAndConnectorTermination() {
        setHarness(sequentialItems())

        composeTestRule.onNodeWithTag("timeline_summary_bar").performClick()
        composeTestRule.onNodeWithTag("timeline_item_call_1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("timeline_connector_call_1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("timeline_connector_call_2").assertDoesNotExist()

        composeTestRule.onNodeWithTag("timeline_item_call_1").performClick()
        composeTestRule.onNodeWithTag("timeline_item_input_call_1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("timeline_item_output_call_1").assertIsDisplayed()
        composeTestRule.onNodeWithText("alpha file content").assertIsDisplayed()

        composeTestRule.onNodeWithTag("timeline_item_call_1").performClick()
        composeTestRule.onNodeWithTag("timeline_item_output_call_1").assertDoesNotExist()
    }

    @Test
    fun parallelScenario_hideRemovesItemAndRailTerminatesAtNewLast() {
        setHarness(parallelItems())

        composeTestRule.onNodeWithTag("timeline_summary_bar").performClick()
        composeTestRule.onNodeWithTag("timeline_item_call_a").assertIsDisplayed()
        composeTestRule.onNodeWithTag("timeline_item_call_b").assertIsDisplayed()

        composeTestRule.onNodeWithTag("timeline_item_hide_call_a").performClick()

        composeTestRule.onNodeWithTag("timeline_item_call_a").assertDoesNotExist()
        composeTestRule.onNodeWithTag("timeline_connector_call_b").assertDoesNotExist()
    }

    @Test
    fun errorScenario_errorStaysReadableAndXDismissesSheet() {
        setHarness(errorItems())

        composeTestRule.onNodeWithTag("timeline_summary_bar").performClick()
        composeTestRule.onNodeWithTag("timeline_item_call_e").performClick()
        composeTestRule.onNodeWithText("exit 1: boom").assertIsDisplayed()

        composeTestRule.onNodeWithTag("timeline_summary_close").performClick()
        composeTestRule.onNodeWithText("Ringkasan").assertDoesNotExist()
    }

    @Test
    fun dragDownDismissesSheet() {
        setHarness(sequentialItems())

        composeTestRule.onNodeWithTag("timeline_summary_bar").performClick()
        composeTestRule.onNodeWithText("Ringkasan").assertIsDisplayed()

        composeTestRule.onNodeWithTag("timeline_summary_sheet").performTouchInput {
            swipe(
                start = center,
                end = Offset(centerX, centerY + 600f),
                durationMillis = 200,
            )
        }

        composeTestRule.onNodeWithText("Ringkasan").assertDoesNotExist()
    }

    @Test
    fun captureBarScreenshot() {
        capture("timeline_bar.png", thinkingItems(), startOpen = false, expandFirst = null)
    }

    @Test
    fun captureThinkingScreenshot() {
        capture("timeline_thinking.png", thinkingItems(), startOpen = true, expandFirst = "thinking-1")
    }

    @Test
    fun captureSequentialScreenshot() {
        capture("timeline_sequential.png", sequentialItems(), startOpen = true, expandFirst = "call_1")
    }

    @Test
    fun captureParallelScreenshot() {
        capture("timeline_parallel.png", parallelItems(), startOpen = true, expandFirst = null)
    }

    @Test
    fun captureErrorScreenshot() {
        capture("timeline_error.png", errorItems(), startOpen = true, expandFirst = "call_e")
    }

    private fun setHarness(
        items: List<TimelineItem>,
        startOpen: Boolean = false,
    ) {
        composeTestRule.setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                TimelineHarness(items = items, startOpen = startOpen)
            }
        }
    }

    private fun capture(
        fileName: String,
        items: List<TimelineItem>,
        startOpen: Boolean,
        expandFirst: String?,
    ) {
        setHarness(items, startOpen = startOpen)
        if (expandFirst != null) {
            composeTestRule.onNodeWithTag("timeline_item_$expandFirst").performClick()
        }
        val bitmap =
            if (startOpen) {
                composeTestRule.onNodeWithTag("timeline_summary_sheet").captureToImage().asAndroidBitmap()
            } else {
                composeTestRule.onRoot().captureToImage().asAndroidBitmap()
            }
        val dir =
            InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null)
                ?: error("external files dir unavailable")
        val outFile = File(dir, fileName)
        FileOutputStream(outFile).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bitmap.recycle()
        assertTrue("screenshot not written: ${outFile.absolutePath}", outFile.length() > 1000)
    }

    @Composable
    private fun TimelineHarness(
        items: List<TimelineItem>,
        startOpen: Boolean,
    ) {
        var sheetOpen by remember { mutableStateOf(startOpen) }
        Column {
            TimelineSummaryBar(
                items = items,
                onClick = { sheetOpen = true },
            )
            if (sheetOpen) {
                TimelineSummarySheet(
                    items = items,
                    onDismiss = { sheetOpen = false },
                )
            }
        }
    }

    private fun thinkingItems(): List<TimelineItem> =
        listOf(
            TimelineItem(
                id = "thinking-1",
                type = TimelineItemType.THINKING,
                label = "Thinking",
                status = TimelineItemStatus.RUNNING,
                output = "weighing options, streaming…",
                timestamp = 100L,
                parentId = "turn-1",
            ),
        )

    private fun sequentialItems(): List<TimelineItem> =
        listOf(
            TimelineItem(
                id = "call_1",
                type = TimelineItemType.TOOL,
                label = "read_file",
                status = TimelineItemStatus.DONE,
                input = """{"path":"/tmp/a.txt"}""",
                output = "alpha file content",
                timestamp = 100L,
                parentId = "turn-1",
            ),
            TimelineItem(
                id = "call_2",
                type = TimelineItemType.TOOL,
                label = "terminal",
                status = TimelineItemStatus.DONE,
                input = """{"command":"ls"}""",
                output = "file.txt",
                timestamp = 200L,
                parentId = "turn-1",
            ),
        )

    private fun parallelItems(): List<TimelineItem> =
        listOf(
            TimelineItem(
                id = "call_a",
                type = TimelineItemType.TOOL,
                label = "terminal",
                status = TimelineItemStatus.RUNNING,
                input = """{"command":"make a"}""",
                output = "building a…",
                timestamp = 100L,
                parentId = "turn-1",
            ),
            TimelineItem(
                id = "call_b",
                type = TimelineItemType.TOOL,
                label = "web_search",
                status = TimelineItemStatus.RUNNING,
                input = """{"query":"hermes"}""",
                output = "searching…",
                timestamp = 100L,
                parentId = "turn-1",
            ),
        )

    private fun errorItems(): List<TimelineItem> =
        listOf(
            TimelineItem(
                id = "call_e",
                type = TimelineItemType.TOOL,
                label = "terminal",
                status = TimelineItemStatus.ERROR,
                input = """{"command":"false"}""",
                output = "exit 1: boom",
                timestamp = 100L,
                parentId = "turn-1",
            ),
        )
}
