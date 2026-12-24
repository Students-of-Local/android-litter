package ai.localstudio.litter.ui

import ai.localstudio.kit.Answer
import ai.localstudio.kit.Hit
import ai.localstudio.kit.InboxRow
import ai.localstudio.kit.Query
import ai.localstudio.litter.R
import ai.localstudio.litter.Screen
import ai.localstudio.litter.Store
import ai.localstudio.litter.ThreadKey
import ai.localstudio.litter.key
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val TYPING_PAUSE = 250L

@Composable
fun SearchField(query: TextFieldState, onClose: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    TextField(
        query,
        Modifier.statusBarsPadding().fillMaxWidth().focusRequester(focus),
        placeholder = { Text("Search threads") },
        leadingIcon = { SymbolButton(R.drawable.ic_arrow_back, "Close search", onClose) },
        trailingIcon = {
            if (query.text.isNotEmpty()) SymbolButton(R.drawable.ic_close, "Clear", { query.clearText() })
        },
        lineLimits = TextFieldLineLimits.SingleLine,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
        ),
    )
}

@Composable
fun SearchResults(store: Store, query: TextFieldState) {
    val text = query.text.toString().trim()
    val hits = remember { mutableStateMapOf<String, List<Hit>>() }
    var problem by remember { mutableStateOf<String?>(null) }
    val now = rememberNow(60_000)
    val severalHosts = store.hosts.orEmpty().size > 1
    LaunchedEffect(text) {
        problem = null
        if (text.isEmpty()) return@LaunchedEffect hits.clear()
        delay(TYPING_PAUSE)
        coroutineScope {
            store.hosts.orEmpty().forEach { host ->
                launch {
                    store.ask(host.id, Query.Search(text)).fold(
                        { hits[host.id] = (it as? Answer.Search)?.hits.orEmpty() },
                        { problem = it.message },
                    )
                }
            }
        }
    }
    if (text.isEmpty()) return
    val titled = store.sections.orEmpty().flatMap { it.rows }.filter { it.row.title.contains(text, ignoreCase = true) }
    val known = titled.map(InboxRow::key).toSet()
    LazyColumn(Modifier.fillMaxSize().imePadding(), contentPadding = listPadding()) {
        problem?.let { item { Problem(it, Modifier.padding(Space.l)) } }
        items(store.hosts.orEmpty().filter { !store.isOnline(it.id) }, { "offline/${it.id}" }) { host ->
            Quiet("${host.name} is not connected, so only its saved titles are searched.", Modifier.padding(Space.l))
        }
        items(titled, { it.key.path }) { row ->
            val open = { store.open(Screen.Thread(row.key, row.row.title)) }
            ThreadRow(row, now, severalHosts, false, open, open)
        }
        hits.forEach { (host, found) ->
            items(found.filter { ThreadKey(host, it.thread) !in known }, { "hit/$host/${it.thread}" }) { hit ->
                val project = store.catalogs[host]?.projects?.find { it.id == hit.project }?.name
                Line(
                    hit.title,
                    { store.openHit(host, hit, text) },
                    detail = listOfNotNull(project, hit.snippet.takeIf(String::isNotBlank)).joinToString(" · "),
                )
            }
        }
        if (titled.isEmpty() && hits.isNotEmpty() && hits.values.all(List<Hit>::isEmpty)) {
            item { Text("No threads match.", Modifier.padding(Space.l), MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}
