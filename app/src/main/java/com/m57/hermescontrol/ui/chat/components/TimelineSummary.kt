package com.m57.hermescontrol.ui.chat.components

import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.m57.hermescontrol.R
import com.m57.hermescontrol.applock.ModalBottomSheet
import com.m57.hermescontrol.theme.LocalHermesStatusColors
import com.m57.hermescontrol.ui.chat.TimelineItem
import com.m57.hermescontrol.ui.chat.TimelineItemStatus
import com.m57.hermescontrol.ui.chat.latestRunningTimelineItem
import com.m57.hermescontrol.ui.chat.timelineSummaryBarText
import com.m57.hermescontrol.ui.chat.visibleTimelineItems
import com.m57.hermescontrol.ui.common.HermesIconButton

/**
 * Collapsed summary bar for one agent turn: clock icon, the activity that
 * is currently running (or the last settled label), and a chevron. Tapping
 * it opens the "Ringkasan" sheet. While any item is running the text uses
 * the simmer effect; settled turns render the static label.
 */
@Composable
fun TimelineSummaryBar(
    items: List<TimelineItem>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    val isRunning = latestRunningTimelineItem(items) != null
    Surface(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .clickable(
                    role = Role.Button,
                    onClickLabel = stringResource(R.string.chat_timeline_summary_open),
                    onClick = onClick,
                ).testTag("timeline_summary_bar"),
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.Schedule,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            TimelineSimmerText(
                text = timelineSummaryBarText(items),
                style = MaterialTheme.typography.labelMedium,
                running = isRunning,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = Icons.Filled.ChevronRight,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/**
 * "Ringkasan" bottom sheet for one agent turn.
 *
 * Drag up expands the sheet, drag down (or scrim tap) dismisses it through
 * the native sheet state, and the X button invokes the same dismiss.
 * [items] is recomputed by the caller from live chat state, so running
 * items stream their input/output into expanded rows in realtime.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimelineSummarySheet(
    items: List<TimelineItem>,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val parentKey = items.firstOrNull()?.parentId.orEmpty()
    var hiddenIds by remember(parentKey) { mutableStateOf<Set<String>>(emptySet()) }
    var expandedIds by remember(parentKey) { mutableStateOf<Set<String>>(emptySet()) }
    val visibleItems = visibleTimelineItems(items, hiddenIds)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = modifier,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
        ) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.chat_timeline_summary_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                HermesIconButton(
                    imageVector = Icons.Filled.Close,
                    label = stringResource(R.string.common_close),
                    onClick = onDismiss,
                    modifier = Modifier.testTag("timeline_summary_close"),
                )
            }
            LazyColumn(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 520.dp)
                        .testTag("timeline_summary_sheet"),
            ) {
                itemsIndexed(
                    items = visibleItems,
                    key = { _, item -> item.id },
                ) { index, item ->
                    TimelineItemRow(
                        item = item,
                        showConnector = index < visibleItems.lastIndex,
                        expanded = item.id in expandedIds,
                        onToggle = {
                            expandedIds =
                                if (item.id in expandedIds) {
                                    expandedIds - item.id
                                } else {
                                    expandedIds + item.id
                                }
                        },
                        onHide = {
                            hiddenIds = hiddenIds + item.id
                            expandedIds = expandedIds - item.id
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun TimelineItemRow(
    item: TimelineItem,
    showConnector: Boolean,
    expanded: Boolean,
    onToggle: () -> Unit,
    onHide: () -> Unit,
) {
    val statusColors = LocalHermesStatusColors.current
    val dotColor =
        when (item.status) {
            TimelineItemStatus.RUNNING -> MaterialTheme.colorScheme.primary
            TimelineItemStatus.DONE -> MaterialTheme.colorScheme.onSurfaceVariant
            TimelineItemStatus.ERROR -> statusColors.error
        }
    val expandDescription =
        stringResource(
            if (expanded) {
                R.string.chat_timeline_summary_collapse
            } else {
                R.string.chat_timeline_summary_expand
            },
        )

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Max)
                .padding(horizontal = 20.dp),
    ) {
        Column(
            modifier =
                Modifier
                    .width(24.dp)
                    .fillMaxHeight(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier =
                    Modifier
                        .padding(top = 14.dp)
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                        .testTag("timeline_dot_${item.id}"),
            )
            if (showConnector) {
                Box(
                    modifier =
                        Modifier
                            .width(2.dp)
                            .weight(1f)
                            .background(MaterialTheme.colorScheme.outlineVariant)
                            .testTag("timeline_connector_${item.id}"),
                )
            }
        }
        Column(
            modifier =
                Modifier
                    .weight(1f)
                    .padding(bottom = 6.dp),
        ) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .semantics { stateDescription = expandDescription }
                        .clickable(
                            role = Role.Button,
                            onClickLabel = expandDescription,
                            onClick = onToggle,
                        ).testTag("timeline_item_${item.id}"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TimelineSimmerText(
                    text = item.label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    running = item.status == TimelineItemStatus.RUNNING,
                    modifier = Modifier.weight(1f),
                )
                HermesIconButton(
                    imageVector = Icons.Filled.VisibilityOff,
                    label = stringResource(R.string.chat_timeline_summary_hide_item),
                    onClick = onHide,
                    modifier = Modifier.testTag("timeline_item_hide_${item.id}"),
                )
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.padding(bottom = 8.dp)) {
                    if (item.input.isNotBlank()) {
                        Text(
                            text = stringResource(R.string.chat_timeline_summary_input),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = item.input,
                            style =
                                MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 240.dp)
                                    .verticalScroll(rememberScrollState())
                                    .testTag("timeline_item_input_${item.id}"),
                        )
                    }
                    if (item.output.isNotBlank()) {
                        Text(
                            text = stringResource(R.string.chat_timeline_summary_output),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = if (item.input.isNotBlank()) 6.dp else 0.dp),
                        )
                        Text(
                            text = item.output,
                            style =
                                MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 240.dp)
                                    .verticalScroll(rememberScrollState())
                                    .testTag("timeline_item_output_${item.id}"),
                        )
                    }
                    if (item.input.isBlank() && item.output.isBlank()) {
                        Text(
                            text = stringResource(R.string.chat_timeline_summary_no_details),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Single-line label with a simmer (pulsing alpha) while [running].
 *
 * The infinite transition is only composed for running items: settled
 * labels render a plain static [Text], so completed turns never keep an
 * animation loop alive (and UI tests can still reach an idle state).
 */
@Composable
private fun TimelineSimmerText(
    text: String,
    style: TextStyle,
    running: Boolean,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
) {
    if (running && rememberTimelineAnimationsEnabled()) {
        val transition = rememberInfiniteTransition(label = "timeline_simmer")
        val alpha by transition.animateFloat(
            initialValue = 0.55f,
            targetValue = 1f,
            animationSpec =
                infiniteRepeatable(
                    animation = tween(durationMillis = 700, easing = LinearEasing),
                    repeatMode = RepeatMode.Reverse,
                ),
            label = "timeline_simmer_alpha",
        )
        Text(
            text = text,
            style = style,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = modifier.graphicsLayer { this.alpha = alpha },
        )
    } else {
        Text(
            text = text,
            style = style,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = modifier,
        )
    }
}

/** Whether the platform animator duration scale allows animations. */
@Composable
private fun rememberTimelineAnimationsEnabled(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        try {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) != 0f
        } catch (_: Exception) {
            true
        }
    }
}
