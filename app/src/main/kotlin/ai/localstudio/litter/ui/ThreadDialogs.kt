package ai.localstudio.litter.ui

import ai.localstudio.kit.Action
import ai.localstudio.kit.InboxRow
import ai.localstudio.kit.Shelf
import ai.localstudio.litter.R
import ai.localstudio.litter.Store
import ai.localstudio.litter.key
import ai.localstudio.litter.moment
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters

sealed interface Asked {
    val row: InboxRow

    data class Menu(override val row: InboxRow) : Asked
    data class Rename(override val row: InboxRow) : Asked
    data class Snooze(override val row: InboxRow) : Asked
    data class Delete(override val row: InboxRow) : Asked
}

@Composable
fun ThreadDialogs(store: Store, asked: Asked, onAsk: (Asked?) -> Unit) {
    val row = asked.row
    val id = row.row.id
    when (asked) {
        is Asked.Menu -> ThreadMenu(store, row, onAsk)
        is Asked.Rename -> RenameDialog(row.row.title, { onAsk(null) }) { store.act(row.host, Action.Rename(id, it)) }
        is Asked.Snooze -> SnoozeSheet({ onAsk(null) }) { store.act(row.host, Action.Snooze(id, it)) }
        is Asked.Delete -> DeleteDialog(row.row.title, { onAsk(null) }) { store.delete(row.key) }
    }
}

@Composable
private fun ThreadMenu(store: Store, row: InboxRow, onAsk: (Asked?) -> Unit) = Sheet({ onAsk(null) }, row.row.title, tall = true) {
    val id = row.row.id
    val shelf = row.row.shelf
    fun act(action: Action) {
        onAsk(null)
        store.act(row.host, action)
    }
    Column(Modifier.verticalScroll(rememberScrollState())) {
        val settled = shelf == Shelf.SETTLED
        val pinned = shelf == Shelf.PINNED
        Line(if (settled) "Unsettle" else "Settle", { act(Action.Settle(id, !settled)) }, icon = R.drawable.ic_done_all)
        Line(if (pinned) "Unpin" else "Pin", { act(Action.Pin(id, !pinned)) }, icon = R.drawable.ic_keep)
        if (shelf == Shelf.SNOOZED) {
            Line("Wake now", { act(Action.Snooze(id, null)) }, icon = R.drawable.ic_alarm)
        } else {
            Line("Snooze", { onAsk(Asked.Snooze(row)) }, icon = R.drawable.ic_snooze)
        }
        Line("Rename", { onAsk(Asked.Rename(row)) }, icon = R.drawable.ic_edit)
        val unread = row.row.unread
        Line(
            if (unread) "Mark as read" else "Mark as unread",
            { act(Action.Unread(id, !unread)) },
            icon = R.drawable.ic_mark_email_unread,
        )
        Line("Fork", { act(Action.Fork(id)) }, icon = R.drawable.ic_call_split)
        Line("Archive", {
            onAsk(null)
            store.archive(row.key)
        }, icon = R.drawable.ic_archive)
        Line("Delete", { onAsk(Asked.Delete(row)) }, icon = R.drawable.ic_delete, danger = true)
    }
}

@Composable
fun DeleteDialog(title: String, onDismiss: () -> Unit, onDelete: () -> Unit) =
    Confirm("Delete this thread?", "“$title” is deleted on the computer too. This cannot be undone.", "Delete", onDismiss, onDelete)

@Composable
fun RenameDialog(title: String, onDismiss: () -> Unit, onRename: (String) -> Unit) {
    val name = rememberTextFieldState(title)
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    fun save() {
        onDismiss()
        onRename(name.text.toString().trim())
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(::save, enabled = name.text.isNotBlank()) { Text("Rename") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
        title = { Text("Rename thread") },
        text = {
            OutlinedTextField(
                name,
                Modifier.fillMaxWidth().focusRequester(focus),
                label = { Text("Title") },
                lineLimits = TextFieldLineLimits.SingleLine,
                onKeyboardAction = { if (name.text.isNotBlank()) save() },
            )
        },
    )
}

private fun wakeTimes(now: ZonedDateTime): List<Pair<String, ZonedDateTime>> = buildList {
    val evening = now.with(LocalTime.of(18, 0))
    val morning = LocalTime.of(9, 0)
    val monday = now.with(TemporalAdjusters.next(DayOfWeek.MONDAY)).with(morning)
    val tomorrow = now.plusDays(1).with(morning)
    add("In 1 hour" to now.plusHours(1))
    add("In 3 hours" to now.plusHours(3))
    if (evening.isAfter(now.plusHours(1))) add("This evening" to evening)
    add("Tomorrow" to tomorrow)
    if (monday != tomorrow) add("Next week" to monday)
}

@Composable
private fun SnoozeSheet(onDismiss: () -> Unit, onSnooze: (Long) -> Unit) = Sheet(onDismiss, "Snooze until") {
    remember { wakeTimes(ZonedDateTime.now()) }.forEach { (label, until) ->
        val at = until.toInstant().toEpochMilli()
        Line(label, {
            onDismiss()
            onSnooze(at)
        }, detail = moment(at), icon = R.drawable.ic_schedule)
    }
}
