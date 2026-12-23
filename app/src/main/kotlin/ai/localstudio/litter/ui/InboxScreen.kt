package ai.localstudio.litter.ui

import ai.localstudio.kit.InboxGroup
import ai.localstudio.kit.InboxRow
import ai.localstudio.litter.R
import ai.localstudio.litter.Screen
import ai.localstudio.litter.Store
import ai.localstudio.litter.counted
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

private const val MINUTE = 60_000L
private const val REFRESH_SHOWN = 500L

private val InboxGroup.title: String
    get() = when (this) {
        InboxGroup.PINNED -> "Pinned"
        InboxGroup.WORKING -> "Working"
        InboxGroup.READY -> "Ready"
        InboxGroup.RECENT -> "Recent"
        InboxGroup.SNOOZED -> "Snoozed"
        InboxGroup.SETTLED -> "Settled"
    }

@Composable
fun InboxScreen(store: Store) {
    var searching by rememberSaveable { mutableStateOf(false) }
    val query = rememberTextFieldState()
    var asked by remember { mutableStateOf<Asked?>(null) }
    BackHandler(searching) { searching = false }
    AskNotifications(store)
    Scaffold(
        topBar = {
            if (searching) SearchField(query) { searching = false } else InboxBar(store) { searching = true }
        },
        floatingActionButton = {
            if (!searching) {
                FloatingActionButton({ store.navigator.push(Screen.NewThread) }) {
                    Symbol(R.drawable.ic_add, label = "New thread", size = 24.dp)
                }
            }
        },
    ) { inner ->
        Column(Modifier.fillMaxSize().padding(top = inner.calculateTopPadding())) {
            ConnectionLines(store)
            if (searching) SearchResults(store, query) else Inbox(store) { asked = it }
        }
    }
    asked?.let { current -> ThreadDialogs(store, current, { asked = it }) }
}

@Composable
private fun InboxBar(store: Store, onSearch: () -> Unit) = Bar("Threads", null) {
    SymbolButton(R.drawable.ic_search, "Search", onSearch)
    SymbolButton(R.drawable.ic_memory, "Models on your machines", { store.navigator.push(Screen.Fleet) })
    SymbolButton(R.drawable.ic_settings, "Settings", { store.navigator.push(Screen.Settings) })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Inbox(store: Store, onAsk: (Asked) -> Unit) {
    var open by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var refreshing by remember { mutableStateOf(false) }
    val now = rememberNow(MINUTE)
    val severalHosts = store.hosts.orEmpty().size > 1
    val sections = store.sections.orEmpty()
    LaunchedEffect(refreshing) {
        if (!refreshing) return@LaunchedEffect
        store.reconnect()
        delay(REFRESH_SHOWN)
        refreshing = false
    }
    PullToRefreshBox(refreshing, { refreshing = true }, Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = listPadding()) {
            if (store.sections?.isEmpty() == true) {
                item { Quiet("No threads yet. Start one with the button below.", Modifier.padding(Space.l)) }
            }
            sections.forEach { section ->
                val name = section.group.name
                val folds = section.group == InboxGroup.SNOOZED || section.group == InboxGroup.SETTLED
                val expanded = !folds || name in open
                item(name, "header") {
                    if (folds) {
                        FoldTitle(section.group.title, section.rows.size, expanded) {
                            open = if (expanded) open - name else open + name
                        }
                    } else {
                        SectionTitle(section.group.title, Modifier.padding(top = Space.s))
                    }
                }
                if (expanded) {
                    items(section.rows, { "${it.host}/${it.row.id}" }, { "row" }) { row ->
                        SwipeRow(store, row, onAsk, Modifier.animateItem()) {
                            ThreadRow(row, now, severalHosts, isOpen(store, row), { openThread(store, row) }) {
                                onAsk(Asked.Menu(row))
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun isOpen(store: Store, row: InboxRow) =
    store.navigator.thread?.let { it.host == row.host && it.thread == row.row.id } == true

private fun openThread(store: Store, row: InboxRow) =
    store.navigator.open(Screen.Thread(row.host, row.row.id, row.row.title))

@Composable
fun listPadding(): PaddingValues =
    PaddingValues(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 88.dp)

@Composable
private fun FoldTitle(title: String, count: Int, expanded: Boolean, onClick: () -> Unit) = Row(
    Modifier
        .fillMaxWidth()
        .clickable(role = Role.Button, onClick = onClick)
        .semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" }
        .heightIn(min = Size.touch)
        .padding(end = Space.l),
    Arrangement.SpaceBetween,
    Alignment.CenterVertically,
) {
    SectionTitle(title)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Quiet(counted(count, "thread"))
        Symbol(if (expanded) R.drawable.ic_expand_more else R.drawable.ic_chevron_right)
    }
}
