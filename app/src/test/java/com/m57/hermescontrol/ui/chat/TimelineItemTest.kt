package com.m57.hermescontrol.ui.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TimelineItemTest {
    @Test
    fun thinkingOnlyStreamsAsRunningThenSettlesDone() {
        val live =
            ChatMessage(
                id = "a1",
                role = MessageRole.ASSISTANT,
                content = "",
                reasoningText = "weighing options",
                timestamp = 100L,
                isStreaming = true,
            )
        val runningItems = buildTimelineItems(listOf(live), parentId = "a1")
        assertEquals(1, runningItems.size)
        assertEquals(TimelineItemType.THINKING, runningItems.single().type)
        assertEquals(TimelineItemStatus.RUNNING, runningItems.single().status)
        assertEquals("weighing options", runningItems.single().output)
        assertEquals("Thinking…", timelineSummaryBarText(runningItems))

        val settledItems = buildTimelineItems(listOf(live.copy(isStreaming = false)), parentId = "a1")
        assertEquals(TimelineItemStatus.DONE, settledItems.single().status)
        assertNull(latestRunningTimelineItem(settledItems))
        assertEquals("Thinking", timelineSummaryBarText(settledItems))
    }

    @Test
    fun sequentialToolsExposeInputAndOutputInArrivalOrder() {
        val messages =
            listOf(
                toolMessage(
                    id = "m1",
                    timestamp = 100L,
                    toolCallId = "call_1",
                    toolName = "read_file",
                    content = """{"args":{"path":"/tmp/a.txt"},"result":{"content":"alpha"}}""",
                    status = ToolStatus.COMPLETED,
                ),
                toolMessage(
                    id = "m2",
                    timestamp = 200L,
                    toolCallId = "call_2",
                    toolName = "terminal",
                    content = """{"args":{"command":"ls"},"result":{"stdout":"file.txt"}}""",
                    status = ToolStatus.COMPLETED,
                ),
            )

        val items = buildTimelineItems(messages, parentId = "turn-1")

        assertEquals(listOf("call_1", "call_2"), items.map { it.id })
        assertEquals(listOf("read_file", "terminal"), items.map { it.label })
        assertTrue(items.all { it.status == TimelineItemStatus.DONE })
        assertTrue(items.all { it.parentId == "turn-1" })
        assertTrue(items[0].input.contains("/tmp/a.txt"))
        assertTrue(items[0].output.contains("alpha"))
        assertTrue(items[1].input.contains("ls"))
        assertTrue(items[1].output.contains("file.txt"))
        assertEquals("terminal", timelineSummaryBarText(items))
    }

    @Test
    fun parallelToolsKeepOrderAndDuplicateCallIdUpdatesInPlace() {
        val startA =
            toolMessage(
                id = "m1",
                timestamp = 100L,
                toolCallId = "call_a",
                toolName = "terminal",
                content = """{"args":{"command":"make a"}}""",
                status = ToolStatus.RUNNING,
            )
        val startB =
            toolMessage(
                id = "m2",
                timestamp = 100L,
                toolCallId = "call_b",
                toolName = "terminal",
                content = """{"args":{"command":"make b"}}""",
                status = ToolStatus.RUNNING,
                progressPreview = "building b",
            )
        val completeA =
            toolMessage(
                id = "m1",
                timestamp = 300L,
                toolCallId = "call_a",
                toolName = "terminal",
                content = """{"result":{"stdout":"built a"}}""",
                status = ToolStatus.COMPLETED,
                progressPreview = "stale progress",
            )

        val runningItems = buildTimelineItems(listOf(startA, startB), parentId = "turn-1")
        assertEquals(listOf("call_a", "call_b"), runningItems.map { it.id })
        assertEquals("building b", runningItems[1].output)

        val mergedItems = buildTimelineItems(listOf(startA, startB, completeA), parentId = "turn-1")
        assertEquals(listOf("call_a", "call_b"), mergedItems.map { it.id })
        val completedA = mergedItems.first()
        assertEquals(TimelineItemStatus.DONE, completedA.status)
        assertTrue(completedA.input.contains("make a"))
        assertTrue(completedA.output.contains("built a"))
        assertEquals("terminal", timelineSummaryBarText(mergedItems))
    }

    @Test
    fun failedToolStaysVisibleAsError() {
        val items =
            buildTimelineItems(
                listOf(
                    toolMessage(
                        id = "m1",
                        timestamp = 100L,
                        toolCallId = "call_1",
                        toolName = "terminal",
                        content = "exit 1: boom",
                        status = ToolStatus.FAILED,
                        progressPreview = "stale progress",
                    ),
                ),
                parentId = "turn-1",
            )

        val item = items.single()
        assertEquals(TimelineItemStatus.ERROR, item.status)
        assertEquals("exit 1: boom", item.output)
    }

    @Test
    fun hiddenToolsAreExcludedAndHideOnlyFiltersTheView() {
        val items =
            buildTimelineItems(
                listOf(
                    toolMessage(
                        id = "m1",
                        timestamp = 100L,
                        toolCallId = "call_1",
                        toolName = "react_to_message",
                        content = "reaction",
                        status = ToolStatus.COMPLETED,
                    ),
                    toolMessage(
                        id = "m2",
                        timestamp = 200L,
                        toolCallId = "call_2",
                        toolName = "terminal",
                        content = """{"args":{"command":"ls"},"result":{"stdout":"ok"}}""",
                        status = ToolStatus.COMPLETED,
                    ),
                ),
                parentId = "turn-1",
            )
        assertEquals(listOf("call_2"), items.map { it.id })
        assertEquals(emptyList<TimelineItem>(), visibleTimelineItems(items, setOf("call_2")))
        assertEquals(items, visibleTimelineItems(items, emptySet()))
    }

    private fun toolMessage(
        id: String,
        timestamp: Long,
        toolCallId: String,
        toolName: String,
        content: String,
        status: ToolStatus,
        progressPreview: String? = null,
    ): ChatMessage =
        ChatMessage(
            id = id,
            role = MessageRole.TOOL,
            content = content,
            timestamp = timestamp,
            toolName = toolName,
            toolStatus = status,
            toolCallId = toolCallId,
            progressPreview = progressPreview,
        )
}
