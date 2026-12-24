package ai.localstudio.litter.ui

import ai.localstudio.kit.Action
import ai.localstudio.kit.InboxRow
import ai.localstudio.kit.Row as Summary
import ai.localstudio.kit.Shelf
import ai.localstudio.kit.Status
import ai.localstudio.litter.R
import ai.localstudio.litter.Store
import ai.localstudio.litter.age
import ai.localstudio.litter.counted
import ai.localstudio.litter.key
import ai.localstudio.litter.remaining
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.anchoredDraggable
import androidx.compose.foundation.gestures.animateTo
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@Composable
fun ThreadRow(
    row: InboxRow,
    now: Long,
    showHost: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val thread = row.row
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (selected) colors.surfaceContainerHighest else colors.background)
            .combinedClickable(onLongClickLabel = "Thread actions", onLongClick = onLongClick, onClick = onClick)
            .heightIn(min = Size.touch)
            .padding(horizontal = Space.l, vertical = Space.s),
        Arrangement.spacedBy(Space.m),
    ) {
        Box(Modifier.size(Size.mark)) { StatusMark(thread) }
        Column(Modifier.weight(1f)) {
            Text(
                thread.title.ifBlank { "Untitled thread" },
                fontWeight = if (thread.unread) FontWeight.Bold else FontWeight.Normal,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalAlignment = Alignment.CenterVertically) {
                val places = listOfNotNull(row.projectName, thread.branch, row.hostName.takeIf { showHost })
                Quiet(places.joinToString(" · "), Modifier.weight(1f, fill = false), maxLines = 1)
                DiffStat(thread.additions, thread.deletions)
                if (thread.agents > 0u) Quiet(counted(thread.agents.toInt(), "agent"), maxLines = 1)
            }
        }
        RowTime(thread, now)
    }
}

@Composable
private fun RowTime(row: Summary, now: Long) {
    val since = row.since
    val until = row.snoozedUntil
    when {
        row.status == Status.WORKING && since != null -> Elapsed(since)
        row.shelf == Shelf.SNOOZED && until != null -> Quiet(remaining(until, now), maxLines = 1)
        else -> Quiet(age(row.updatedAt, now), maxLines = 1)
    }
}

@Composable
private fun StatusMark(row: Summary) {
    val colors = MaterialTheme.colorScheme
    when {
        row.shelf == Shelf.SNOOZED -> Mark(R.drawable.ic_snooze, "Snoozed", colors.onSurfaceVariant)
        row.status == Status.WORKING -> Mark(R.drawable.ic_radio_button_checked, "Working", colors.primary)
        row.status == Status.MONITORING -> Mark(R.drawable.ic_visibility, "Monitoring", colors.primary)
        row.status == Status.FAILED -> Mark(R.drawable.ic_error, "Failed", tones.danger)
        row.status == Status.DONE -> Mark(R.drawable.ic_check_circle, "Done", tones.success)
        row.status == Status.WOKE -> Mark(R.drawable.ic_alarm, "Woke up", tones.warning)
        row.unread -> Mark(R.drawable.ic_mark_email_unread, "Unread", colors.primary)
        row.shelf == Shelf.PINNED -> Mark(R.drawable.ic_keep, "Pinned", colors.onSurfaceVariant)
    }
}

@Composable
private fun Mark(@DrawableRes icon: Int, label: String, tint: Color) =
    Symbol(icon, label = label, tint = tint, size = Size.mark)

private enum class Side { Start, Closed, End }

@Composable
fun SwipeRow(
    store: Store,
    row: InboxRow,
    onAsk: (Asked) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val button = with(LocalDensity.current) { Size.swipe.toPx() }
    val state = remember {
        AnchoredDraggableState(
            Side.Closed,
            DraggableAnchors {
                Side.Start at button * 2
                Side.Closed at 0f
                Side.End at -button * 3
            },
        )
    }
    val scope = rememberCoroutineScope()
    val open by remember { derivedStateOf { state.requireOffset() != 0f } }
    fun close(then: () -> Unit) {
        scope.launch { state.animateTo(Side.Closed) }
        then()
    }
    val id = row.row.id
    val pinned = row.row.shelf == Shelf.PINNED
    val settled = row.row.shelf == Shelf.SETTLED
    Box(modifier) {
        if (open) {
            Row(Modifier.matchParentSize(), Arrangement.SpaceBetween) {
                Row {
                    SwipeAction(if (pinned) R.drawable.ic_keep_off else R.drawable.ic_keep, if (pinned) "Unpin" else "Pin") {
                        close { store.act(row.host, Action.Pin(id, !pinned)) }
                    }
                    SwipeAction(R.drawable.ic_snooze, "Snooze") { close { onAsk(Asked.Snooze(row)) } }
                }
                Row {
                    SwipeAction(if (settled) R.drawable.ic_undo else R.drawable.ic_done_all, if (settled) "Unsettle" else "Settle") {
                        close { store.act(row.host, Action.Settle(id, !settled)) }
                    }
                    SwipeAction(R.drawable.ic_archive, "Archive") { close { store.archive(row.key) } }
                    SwipeAction(R.drawable.ic_delete, "Delete", danger = true) { close { onAsk(Asked.Delete(row)) } }
                }
            }
        }
        Box(
            Modifier
                .offset { IntOffset(state.requireOffset().roundToInt(), 0) }
                .anchoredDraggable(state, Orientation.Horizontal),
        ) { content() }
    }
}

@Composable
private fun SwipeAction(@DrawableRes icon: Int, label: String, danger: Boolean = false, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val tint = if (danger) colors.onErrorContainer else colors.onSurface
    Column(
        Modifier
            .width(Size.swipe)
            .fillMaxHeight()
            .background(if (danger) colors.errorContainer else colors.surfaceContainerHigh)
            .clickable(role = Role.Button, onClick = onClick),
        Arrangement.Center,
        Alignment.CenterHorizontally,
    ) {
        Symbol(icon, tint = tint)
        Text(label, color = tint, style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}
