package ai.localstudio.litter.ui

import ai.localstudio.kit.Action
import ai.localstudio.kit.Git
import ai.localstudio.litter.R
import ai.localstudio.litter.Screen
import ai.localstudio.litter.Store
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler

private enum class GitDialog { Commit, OpenPull }

@Composable
fun GitActions(store: Store, screen: Screen.Changes, git: Git) {
    var dialog by remember { mutableStateOf<GitDialog?>(null) }
    val links = LocalUriHandler.current
    val thread = screen.key.thread
    val pull = git.pull
    val working = store.working
    fun act(title: String, action: Action) = store.git(screen.key.host, title, action)
    val idle = working == null
    val canPush = git.hasRemote && (git.ahead > 0u || git.upstream == null)
    val canOpenPull = git.hasRemote && pull == null && git.branch != null && git.branch != (git.defaultBranch ?: "main")
    Column {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        if (working != null) LinearProgressIndicator(Modifier.fillMaxWidth())
        Quiet(working ?: standing(git), Modifier.padding(start = Space.l, end = Space.l, top = Space.s))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Space.l, vertical = Space.xs),
            Arrangement.spacedBy(Space.s),
        ) {
            FilledTonalButton({ dialog = GitDialog.Commit }, enabled = idle && git.changedFiles > 0u) { Text("Commit") }
            FilledTonalButton({ act("Pushing…", Action.Push(thread)) }, enabled = idle && canPush) { Text("Push") }
            FilledTonalButton(
                { act("Pulling…", Action.Pull(thread)) },
                enabled = idle && git.upstream != null && git.behind > 0u,
            ) { Text("Pull") }
            if (pull != null) {
                FilledTonalButton({ links.openUri(pull.url) }) {
                    Text("Pull request #${pull.number}")
                    Symbol(R.drawable.ic_open_in_new, Modifier.padding(start = Space.xs), size = Size.mark)
                }
            } else {
                FilledTonalButton({ dialog = GitDialog.OpenPull }, enabled = idle && canOpenPull) { Text("Open pull request") }
            }
        }
    }
    when (dialog) {
        GitDialog.Commit -> CommitSheet({ dialog = null }) { act("Committing…", Action.Commit(thread, it)) }
        GitDialog.OpenPull -> PullSheet({ dialog = null }) { title, body, draft ->
            act("Opening the pull request…", Action.OpenPull(thread, title, body, draft))
        }
        null -> Unit
    }
}

private fun standing(git: Git): String {
    val changed = git.changedFiles.toInt()
    return listOfNotNull(
        if (changed == 0) "Nothing to commit" else "$changed changed",
        "${git.ahead} to push".takeIf { git.ahead > 0u },
        "${git.behind} to pull".takeIf { git.behind > 0u },
        "no remote".takeIf { !git.hasRemote },
    ).joinToString(" · ")
}

@Composable
private fun CommitSheet(onDismiss: () -> Unit, onCommit: (String?) -> Unit) = Sheet(onDismiss, "Commit", tall = true) {
    val message = rememberTextFieldState()
    Column(Modifier.imePadding().padding(Space.l), Arrangement.spacedBy(Space.m)) {
        OutlinedTextField(
            message,
            Modifier.fillMaxWidth(),
            label = { Text("Message") },
            supportingText = { Text("Leave it empty and the computer writes the message.") },
            lineLimits = TextFieldLineLimits.MultiLine(2, 6),
        )
        Button({
            onDismiss()
            onCommit(message.text.toString().trim().ifEmpty { null })
        }, Modifier.fillMaxWidth()) { Text("Commit") }
    }
}

@Composable
private fun PullSheet(onDismiss: () -> Unit, onOpen: (String, String, Boolean) -> Unit) =
    Sheet(onDismiss, "Open pull request", tall = true) {
        val title = rememberTextFieldState()
        val body = rememberTextFieldState()
        var draft by remember { mutableStateOf(false) }
        Column(
            Modifier.imePadding().verticalScroll(rememberScrollState()).padding(Space.l),
            Arrangement.spacedBy(Space.m),
        ) {
            OutlinedTextField(title, Modifier.fillMaxWidth(), label = { Text("Title") }, lineLimits = TextFieldLineLimits.SingleLine)
            OutlinedTextField(body, Modifier.fillMaxWidth(), label = { Text("Description") }, lineLimits = TextFieldLineLimits.MultiLine(4, 10))
            Quiet("Leave a field empty and the computer writes it.")
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text("Draft")
                Switch(draft, { draft = it })
            }
            Button({
                onDismiss()
                onOpen(title.text.toString().trim(), body.text.toString().trim(), draft)
            }, Modifier.fillMaxWidth()) { Text("Open pull request") }
        }
    }
