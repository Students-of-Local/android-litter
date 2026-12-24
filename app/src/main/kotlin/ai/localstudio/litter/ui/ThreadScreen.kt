package ai.localstudio.litter.ui

import ai.localstudio.kit.Action
import ai.localstudio.kit.Changes
import ai.localstudio.kit.ItemKind
import ai.localstudio.kit.Shown
import ai.localstudio.kit.Thread
import ai.localstudio.litter.Entry
import ai.localstudio.litter.R
import ai.localstudio.litter.Screen
import ai.localstudio.litter.Store
import ai.localstudio.litter.counted
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import kotlinx.coroutines.delay

private const val SAVED_COPY_AFTER = 1500L

@Composable
fun ThreadScreen(store: Store, screen: Screen.Thread) {
    val (host, thread) = screen.key
    val shown by remember(screen) { derivedStateOf { store.shown(screen.key) } }
    val row by remember(screen) { derivedStateOf { store.row(screen.key) } }
    var opened by remember { mutableStateOf<Opened?>(null) }
    var dialog by remember { mutableStateOf<ThreadDialog?>(null) }
    val info = shown?.info
    val title = info?.title?.ifBlank { null } ?: row?.row?.title?.ifBlank { null } ?: screen.title.ifBlank { "Untitled thread" }
    val project = info?.project ?: row?.row?.project
    val projectName = store.catalogs[host]?.projects?.find { it.id == project }?.name ?: row?.projectName
    val branch = shown?.git?.branch ?: info?.branch ?: row?.row?.branch

    fun showChanges(scope: Changes) = store.push(Screen.Changes(screen.key, scope))
    fun open(what: Opened) {
        if (what == Opened.Changes) showChanges(Changes.LATEST_TURN) else opened = what
    }

    Column(
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)),
    ) {
        Bar(title, store::back, listOfNotNull(projectName, branch).joinToString(" · ")) {
            ThreadActions(shown, row, { dialog = it }, { store.act(host, it) }, thread) {
                showChanges(Changes.WORKING_TREE)
            }
        }
        ConnectionLines(store, host)
        SavedCopyLine(shown)
        Box(Modifier.weight(1f)) {
            TranscriptList(store, shown?.outbound.orEmpty(), shown?.live == true, ::open, Modifier.fillMaxSize())
            if (store.entries.isEmpty() && shown?.live != true) {
                CircularProgressIndicator(Modifier.align(Alignment.Center))
            }
        }
        Column(Modifier.widthIn(max = Size.reading).align(Alignment.CenterHorizontally)) {
            if (info != null) RunLine(info, store)
            QueuedMessages(shown?.queued.orEmpty(), { store.act(host, Action.SendQueuedNow(thread, it)) }) {
                store.act(host, Action.RemoveQueued(thread, it))
            }
            Composer(
                store = store,
                draft = remember(screen) { store.drafts.of(screen.key.path) },
                host = host,
                project = project,
                busy = info?.busy == true,
                onStop = { store.act(host, Action.Stop(thread)) },
            ) { prompt, delivery -> store.send(screen.key, prompt, delivery) }
        }
    }
    dialog?.let { ThreadDialogs(store, screen.key, it, title, shown) { dialog = null } }
    when (val what = opened) {
        is Opened.Tool -> ToolSheet(store, screen.key, what.cell, ::open) { opened = null }
        is Opened.Files -> FilesSheet(store, screen.key, what.cell) { opened = null }
        is Opened.Image -> ImageDialog(store, screen.key, what.source) { opened = null }
        Opened.Changes, null -> Unit
    }
}

@Composable
private fun SavedCopyLine(shown: Shown?) {
    val stale = shown != null && !shown.live
    val waited by produceState(false, stale) {
        value = false
        if (!stale) return@produceState
        delay(SAVED_COPY_AFTER)
        value = true
    }
    if (waited) Quiet("This is the copy saved on this phone.", Modifier.padding(horizontal = Space.l, vertical = Space.xs))
}

@Composable
private fun RunLine(info: Thread, store: Store) {
    val step by remember(store) { derivedStateOf { currentStep(store.entries) } }
    val started = info.runStartedAt
    val text = when {
        info.compacting -> "Compacting context…"
        info.retryAttempt > 0u -> "Retrying (attempt ${info.retryAttempt})…"
        info.busy -> step
        else -> return
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Space.l, vertical = Space.xs),
        Arrangement.spacedBy(Space.s),
        Alignment.CenterVertically,
    ) {
        Symbol(R.drawable.ic_radio_button_checked, tint = MaterialTheme.colorScheme.primary, size = Size.mark)
        Quiet(text, Modifier.weight(1f), maxLines = 1)
        if (started != null) Elapsed(started)
    }
}

private fun currentStep(entries: List<Entry>): String {
    val tool = entries.lastOrNull()?.cells.orEmpty().mapNotNull { it.item.kind as? ItemKind.Tool }.lastOrNull { it.state.running }
    return tool?.let { it.summary.ifBlank { it.name } } ?: "Working"
}

fun agentsTitle(shown: Shown): String {
    val running = shown.agents.count { it.running }
    return if (running > 0) "${counted(shown.agents.size, "subagent")}, $running running" else counted(shown.agents.size, "subagent")
}
