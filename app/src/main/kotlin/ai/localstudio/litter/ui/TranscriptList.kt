package ai.localstudio.litter.ui

import ai.localstudio.kit.Outbound
import ai.localstudio.litter.R
import ai.localstudio.litter.Store
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import kotlinx.coroutines.launch

private const val OLDER_WITHIN = 8
private const val GLIDE_WITHIN = 6

@Composable
fun TranscriptList(
    store: Store,
    outbound: List<Outbound>,
    live: Boolean,
    onOpen: (Opened) -> Unit,
    modifier: Modifier = Modifier,
) {
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val entries = store.entries
    val first = store.page.first
    val goal = store.page.goal
    val row = Modifier.widthIn(max = Size.reading).fillMaxWidth()
    val atEnd by remember { derivedStateOf { list.reading.atEnd } }
    val nearTop by remember {
        derivedStateOf {
            val last = list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            last >= list.layoutInfo.totalItemsCount - OLDER_WITHIN
        }
    }
    LaunchedEffect(nearTop, live, first) {
        if (nearTop && live && first > 0) store.loadOlder()
    }
    LaunchedEffect(goal) {
        if (goal == null) return@LaunchedEffect
        val at = entries.indexOfFirst { entry -> entry.cells.any { it.id == goal } }
        if (at >= 0) {
            val index = outbound.size + entries.lastIndex - at
            list.scrollToItem(index)
            val size = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }?.size
            if (size != null) list.scrollToItem(index, size - list.layoutInfo.viewportEndOffset)
        }
        store.reached()
    }
    Box(modifier) {
        LazyColumn(
            Modifier.fillMaxSize(),
            list,
            PaddingValues(Space.l),
            reverseLayout = true,
            verticalArrangement = Arrangement.spacedBy(Space.m, Alignment.Bottom),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            items(outbound.asReversed(), { "outbound/${it.id}" }, { "outbound" }) { message ->
                Box(row, Alignment.CenterEnd) {
                    OutboundRow(message, { store.retry(message.id) }, { store.discard(message.id) })
                }
            }
            items(
                entries.size,
                { entries[entries.lastIndex - it].key },
                { entries[entries.lastIndex - it].type },
            ) { at ->
                val entry = entries[entries.lastIndex - at]
                val place = remember(entry.key) { RowPlace(list, entry.key) }
                CompositionLocalProvider(LocalRowPlace provides place) {
                    EntryRow(entry, onOpen, remember(place) { row.onSizeChanged { place.take(it.height) } })
                }
            }
            if (first > 0) {
                item("older", "older") { Quiet("Older messages load as you scroll.") }
            }
        }
        val count = entries.size + outbound.size
        SideEffect { if (count > 0 && list.reading.atEnd) list.show(Reading()) }
        if (!atEnd) {
            SmallFloatingActionButton(
                {
                    scope.launch {
                        if (list.firstVisibleItemIndex > GLIDE_WITHIN) list.scrollToItem(GLIDE_WITHIN)
                        list.animateScrollToItem(0)
                    }
                },
                Modifier.align(Alignment.BottomEnd).padding(Space.m),
            ) { Symbol(R.drawable.ic_arrow_downward, label = "Jump to latest") }
        }
    }
}
