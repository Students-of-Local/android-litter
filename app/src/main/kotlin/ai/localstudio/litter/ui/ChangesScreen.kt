package ai.localstudio.litter.ui

import ai.localstudio.kit.Answer
import ai.localstudio.kit.Changes
import ai.localstudio.kit.Query
import ai.localstudio.litter.Screen
import ai.localstudio.litter.Store
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.rememberTextMeasurer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val Changes.title: String
    get() = when (this) {
        Changes.WORKING_TREE -> "Working tree"
        Changes.BRANCH -> "Branch"
        Changes.LATEST_TURN -> "Last turn"
    }

@Composable
fun ChangesScreen(store: Store, screen: Screen.Changes) {
    var scope by rememberSaveable { mutableStateOf(screen.scope) }
    val git by remember(screen) {
        derivedStateOf { store.shown?.takeIf { it.host == screen.host && it.thread == screen.thread }?.git }
    }
    var files by remember(scope) { mutableStateOf<List<FileDiff>?>(null) }
    var problem by remember(scope) { mutableStateOf<String?>(null) }
    var loading by remember(scope) { mutableStateOf(true) }
    val open = remember(scope) { mutableStateListOf<String>() }
    LaunchedEffect(scope, git) {
        loading = true
        store.ask(screen.host, Query.Diff(screen.thread, scope))
            .onSuccess {
                val found = (it as? Answer.Diff)?.files.orEmpty()
                files = withContext(Dispatchers.Default) { found.map(::FileDiff) }
                problem = null
            }
            .onFailure { problem = it.message }
        loading = false
    }
    val measurer = rememberTextMeasurer()
    val letter = remember(measurer) { measurer.measure("0", Mono).size.width }
    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
        Bar("Changes", store.navigator::back, git?.branch.orEmpty())
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = Space.l, vertical = Space.xs)) {
            Changes.entries.forEachIndexed { index, choice ->
                SegmentedButton(
                    scope == choice,
                    { scope = choice },
                    SegmentedButtonDefaults.itemShape(index, Changes.entries.size),
                ) { Text(choice.title, maxLines = 1, style = MaterialTheme.typography.labelLarge) }
            }
        }
        if (loading && files == null) {
            if (store.isOnline(screen.host)) LinearProgressIndicator(Modifier.fillMaxWidth())
            else Quiet("The changes load once connected.", Modifier.padding(Space.l))
        }
        problem?.let { Problem(it, Modifier.padding(Space.l)) }
        val shown = files
        if (shown?.isEmpty() == true) Quiet("No changes.", Modifier.padding(Space.l))
        LazyColumn(Modifier.weight(1f)) {
            shown.orEmpty().forEach { diff ->
                val path = diff.file.path
                diffFile(diff, path in open, letter) { if (!open.remove(path)) open.add(path) }
            }
        }
        git?.let { GitActions(store, screen, it) }
    }
}
