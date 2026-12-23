package ai.localstudio.litter.ui

import ai.localstudio.kit.Action
import ai.localstudio.kit.Agent
import ai.localstudio.kit.InboxRow
import ai.localstudio.kit.Shelf
import ai.localstudio.kit.Shown
import ai.localstudio.litter.R
import ai.localstudio.litter.Screen
import ai.localstudio.litter.Store
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

enum class ThreadDialog { Model, Thinking, Undo, Rename, Archive, Delete, Agents }

@Composable
fun ThreadActions(
    shown: Shown?,
    row: InboxRow?,
    onDialog: (ThreadDialog) -> Unit,
    onAct: (Action) -> Unit,
    thread: String,
    onChanges: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val info = shown?.info
    val pinned = row?.row?.shelf == Shelf.PINNED
    val settled = row?.row?.shelf == Shelf.SETTLED
    val used = info?.contextTokens
    val window = info?.contextWindow?.takeIf { it > 0uL }
    val context = if (used != null && window != null) "${used * 100uL / window}% of the context used" else ""
    val changed = shown?.git?.changedFiles ?: 0u

    @Composable
    fun Entry(title: String, @DrawableRes icon: Int, detail: String = "", danger: Boolean = false, onClick: () -> Unit) =
        DropdownMenuItem(
            {
                Column {
                    Text(title, color = if (danger) tones.danger else Color.Unspecified)
                    if (detail.isNotEmpty()) Quiet(detail, maxLines = 1)
                }
            },
            {
                open = false
                onClick()
            },
            leadingIcon = { Symbol(icon, tint = if (danger) tones.danger else LocalContentColor.current) },
        )

    SymbolButton(R.drawable.ic_difference, "Changes", onChanges)
    Box {
        SymbolButton(R.drawable.ic_more_vert, "Thread menu", { open = true })
        DropdownMenu(open, { open = false }) {
            if (info != null) {
                Entry("Model", R.drawable.ic_memory, info.modelName ?: info.model.orEmpty()) { onDialog(ThreadDialog.Model) }
                if (info.thinkingLevels.isNotEmpty()) {
                    Entry("Thinking level", R.drawable.ic_psychology, levelName(info.thinkingLevel)) {
                        onDialog(ThreadDialog.Thinking)
                    }
                }
            }
            if (shown != null && shown.agents.isNotEmpty()) {
                Entry("Subagents", R.drawable.ic_smart_toy, agentsTitle(shown)) { onDialog(ThreadDialog.Agents) }
            }
            Entry("Changes", R.drawable.ic_difference, if (changed > 0u) "$changed in the working tree" else "", onClick = onChanges)
            Entry("Compact", R.drawable.ic_compress, context) { onAct(Action.Compact(thread)) }
            Entry("Undo last turn", R.drawable.ic_undo) { onDialog(ThreadDialog.Undo) }
            HorizontalDivider()
            Entry("Rename", R.drawable.ic_edit) { onDialog(ThreadDialog.Rename) }
            Entry("Fork", R.drawable.ic_call_split) { onAct(Action.Fork(thread)) }
            Entry(if (pinned) "Unpin" else "Pin", R.drawable.ic_keep) { onAct(Action.Pin(thread, !pinned)) }
            Entry(if (settled) "Unsettle" else "Settle", R.drawable.ic_done_all) { onAct(Action.Settle(thread, !settled)) }
            Entry("Archive", R.drawable.ic_archive) { onDialog(ThreadDialog.Archive) }
            Entry("Delete", R.drawable.ic_delete, danger = true) { onDialog(ThreadDialog.Delete) }
        }
    }
}

@Composable
fun ThreadDialogs(
    store: Store,
    screen: Screen.Thread,
    dialog: ThreadDialog,
    title: String,
    shown: Shown?,
    onDismiss: () -> Unit,
) {
    val (host, thread) = screen
    val info = shown?.info
    when (dialog) {
        ThreadDialog.Model -> ModelSheet(
            store.catalogs[host]?.models.orEmpty(),
            { it.provider == info?.provider && it.id == info.model },
            onDismiss,
        ) { store.act(host, Action.SetModel(thread, it.provider, it.id)) }
        ThreadDialog.Thinking -> ChoiceSheet(
            "Thinking level",
            info?.thinkingLevels.orEmpty(),
            ::levelName,
            info?.thinkingLevel,
            onDismiss,
        ) { store.act(host, Action.SetThinking(thread, it)) }
        ThreadDialog.Undo -> Confirm(
            "Undo the last turn?",
            "The project's files go back to how they were when your last message was sent.",
            "Undo",
            onDismiss,
        ) { store.act(host, Action.Undo(thread)) }
        ThreadDialog.Rename -> RenameDialog(title, onDismiss) { store.act(host, Action.Rename(thread, it)) }
        ThreadDialog.Archive -> Confirm(
            "Archive this thread?",
            "It leaves the inbox. You can bring it back in Local Studio on the computer.",
            "Archive",
            onDismiss,
        ) { store.archive(host, thread) }
        ThreadDialog.Delete -> DeleteDialog(title, onDismiss) { store.delete(host, thread) }
        ThreadDialog.Agents -> AgentsSheet(shown?.agents.orEmpty(), onDismiss) {
            store.act(host, Action.CancelAgent(thread, it))
        }
    }
}

@Composable
private fun AgentsSheet(agents: List<Agent>, onDismiss: () -> Unit, onStop: (String) -> Unit) =
    Sheet(onDismiss, "Subagents", tall = true) {
        LazyColumn {
            items(agents, Agent::id) { agent ->
                val started = agent.startedAt
                Line(
                    agent.title.ifBlank { "Subagent" },
                    null,
                    detail = listOfNotNull(agent.status, agent.currentTool).joinToString(" · "),
                    icon = if (agent.running) R.drawable.ic_radio_button_checked else R.drawable.ic_check,
                ) {
                    if (agent.running && started != null) Elapsed(started)
                    if (agent.running) SymbolButton(R.drawable.ic_stop, "Stop ${agent.title}", { onStop(agent.id) })
                }
                agent.answer?.takeIf(String::isNotBlank)?.let { answer ->
                    Fold("Answer", R.drawable.ic_description, Modifier.padding(horizontal = Space.l)) { MarkdownText(answer) }
                }
            }
        }
    }
