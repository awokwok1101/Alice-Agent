package com.m57.hermescontrol.ui.chat

import com.m57.hermescontrol.ui.chat.fullbleed.isHiddenTool
import com.m57.hermescontrol.ui.chat.fullbleed.isSyntheticSystemRow
import com.m57.hermescontrol.ui.chat.fullbleed.isTimelineMarker
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

/** What kind of activity a [TimelineItem] describes in the summary sheet. */
enum class TimelineItemType {
    THINKING,
    TOOL,
    OTHER,
}

/** Lifecycle of a [TimelineItem]: live items stream, settled items render static. */
enum class TimelineItemStatus {
    RUNNING,
    DONE,
    ERROR,
}

/**
 * One row of the "Ringkasan" (summary) timeline for an agent turn.
 *
 * Derived from the canonical [ChatMessage] rows by [buildTimelineItems] —
 * this type is a projection for display, never a second source of truth.
 * [id] is the gateway `toolCallId` for tools (same id on REST and WS,
 * issue #842) and `thinking-<messageId>` for reasoning, so realtime
 * updates replace the existing row instead of appending duplicates.
 */
data class TimelineItem(
    val id: String,
    val type: TimelineItemType,
    val label: String,
    val status: TimelineItemStatus,
    val input: String = "",
    val output: String = "",
    val timestamp: Long,
    val parentId: String? = null,
)

internal const val TIMELINE_THINKING_LABEL: String = "Thinking"
internal const val TIMELINE_TOOL_FALLBACK_LABEL: String = "Tool"
internal const val TIMELINE_SYSTEM_LABEL: String = "System event"

/**
 * Cheap visibility check with the same conditions as [buildTimelineItems]
 * but no payload parsing — used for lazy-list key computation, where
 * building the full items for every turn would be wasted work.
 */
fun hasTimelineItems(messages: List<ChatMessage>): Boolean =
    messages.any { message ->
        !message.isHiddenTool() &&
            (
                message.reasoningText.isNotBlank() ||
                    message.role == MessageRole.TOOL ||
                    message.role == MessageRole.SYSTEM ||
                    message.isTimelineMarker() ||
                    message.isSyntheticSystemRow()
            )
    }

/**
 * Projects one agent turn's messages into ordered summary items.
 *
 * Order is stable by [ChatMessage.timestamp]; parallel tool calls that
 * share a timestamp keep arrival order. Duplicate deliveries of the same
 * tool call id update the existing item in place: the later status wins,
 * and blank later input/output never erase earlier text. Hidden tools
 * (`react_to_message`) never become items.
 */
fun buildTimelineItems(
    messages: List<ChatMessage>,
    parentId: String,
): List<TimelineItem> {
    val byId = LinkedHashMap<String, TimelineItem>()

    fun upsert(item: TimelineItem) {
        val existing = byId[item.id]
        byId[item.id] =
            if (existing == null) {
                item
            } else {
                existing.copy(
                    label = item.label.ifBlank { existing.label },
                    status = item.status,
                    input = item.input.ifBlank { existing.input },
                    output = item.output.ifBlank { existing.output },
                    timestamp = minOf(existing.timestamp, item.timestamp),
                )
            }
    }

    for (message in messages) {
        if (message.isHiddenTool()) continue
        if (message.reasoningText.isNotBlank()) {
            upsert(
                TimelineItem(
                    id = "thinking-${message.id}",
                    type = TimelineItemType.THINKING,
                    label = TIMELINE_THINKING_LABEL,
                    status = if (message.isStreaming) TimelineItemStatus.RUNNING else TimelineItemStatus.DONE,
                    output = message.reasoningText,
                    timestamp = message.timestamp,
                    parentId = parentId,
                ),
            )
        }
        when {
            message.role == MessageRole.TOOL -> {
                upsert(message.toToolTimelineItem(parentId))
            }

            message.role == MessageRole.SYSTEM ||
                message.isTimelineMarker() ||
                message.isSyntheticSystemRow() -> {
                upsert(
                    TimelineItem(
                        id = message.id,
                        type = TimelineItemType.OTHER,
                        label = message.displayKind ?: TIMELINE_SYSTEM_LABEL,
                        status = TimelineItemStatus.DONE,
                        output = message.content,
                        timestamp = message.timestamp,
                        parentId = parentId,
                    ),
                )
            }
        }
    }
    return byId.values.sortedBy { it.timestamp }
}

private fun ChatMessage.toToolTimelineItem(parentId: String): TimelineItem {
    val status =
        when (toolStatus) {
            ToolStatus.RUNNING -> TimelineItemStatus.RUNNING
            ToolStatus.COMPLETED -> TimelineItemStatus.DONE
            ToolStatus.FAILED -> TimelineItemStatus.ERROR
            null -> if (isStreaming) TimelineItemStatus.RUNNING else TimelineItemStatus.DONE
        }
    val payload =
        content
            .trim()
            .takeIf { it.startsWith("{") }
            ?.let { text ->
                try {
                    Json.parseToJsonElement(text) as? JsonObject
                } catch (_: Exception) {
                    null
                }
            }
    // tool.start carries the call payload, tool.complete replaces content
    // with a payload that carries both `args` and `result` sub-objects.
    val input =
        payload
            ?.get("args")
            ?.toString()
            .orEmpty()
            .ifBlank { if (status == TimelineItemStatus.RUNNING) content else "" }
    val output =
        when {
            // progressPreview is only live while running; stale values are
            // deliberately ignored for settled items.
            status == TimelineItemStatus.RUNNING && !progressPreview.isNullOrBlank() -> {
                progressPreview
            }

            else -> {
                payload
                    ?.get("result")
                    ?.toString()
                    .orEmpty()
                    .ifBlank { if (status == TimelineItemStatus.RUNNING) "" else content }
            }
        }
    return TimelineItem(
        id = toolCallId.ifBlank { id },
        type = TimelineItemType.TOOL,
        label = toolName ?: TIMELINE_TOOL_FALLBACK_LABEL,
        status = status,
        input = input,
        output = output,
        timestamp = timestamp,
        parentId = parentId,
    )
}

/** Items still shown after per-item hide: hiding never mutates the source messages. */
fun visibleTimelineItems(
    items: List<TimelineItem>,
    hiddenIds: Set<String>,
): List<TimelineItem> = items.filterNot { it.id in hiddenIds }

/** Newest still-running item, or null when the turn has settled. */
fun latestRunningTimelineItem(items: List<TimelineItem>): TimelineItem? =
    items.lastOrNull { it.status == TimelineItemStatus.RUNNING }

/**
 * Text for the collapsed trigger bar: the newest running activity while
 * the turn is live, otherwise the last item's label.
 */
fun timelineSummaryBarText(items: List<TimelineItem>): String {
    val running = latestRunningTimelineItem(items)
    if (running != null) {
        return if (running.type == TimelineItemType.THINKING) {
            TIMELINE_THINKING_LABEL + "…"
        } else {
            running.label
        }
    }
    return items.lastOrNull()?.label.orEmpty()
}
