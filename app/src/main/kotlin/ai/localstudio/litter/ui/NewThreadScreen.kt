package ai.localstudio.litter.ui

import ai.localstudio.kit.HostView
import ai.localstudio.kit.LinkState
import ai.localstudio.kit.Model
import ai.localstudio.kit.Project
import ai.localstudio.kit.Start
import ai.localstudio.kit.Workspace
import ai.localstudio.litter.Catalog
import ai.localstudio.litter.Choice
import ai.localstudio.litter.Drafts
import ai.localstudio.litter.R
import ai.localstudio.litter.Store
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

private const val LEAST_BUSY = "Least busy"

private enum class Picking { Host, Project, Model, Thinking }

@Composable
fun NewThreadScreen(store: Store) {
    var choice by remember { mutableStateOf(store.preferences.choice) }
    var picking by remember { mutableStateOf<Picking?>(null) }
    val branch = rememberTextFieldState("local-studio/${System.currentTimeMillis()}")
    val draft = remember { store.drafts.of(Drafts.NEW) }
    val hosts = store.hosts.orEmpty()
    val online = hosts.filter { it.link is LinkState.Online }
    val anywhere = choice.anywhere && hosts.size > 1
    val host = online.firstOrNull().takeIf { anywhere } ?: hosts.find { it.id == choice.host } ?: hosts.firstOrNull() ?: return
    val catalog = if (anywhere) merged(online.mapNotNull { store.catalogs[it.id] }) else store.catalogs[host.id]
    val project = catalog?.projects?.find { it.id == choice.project }
    val model = catalog?.models?.find { it.provider == choice.provider && it.id == choice.model }
    val levels = model?.thinkingLevels.orEmpty()
    val thinking = choice.thinking?.takeIf { it in levels }
    val worktree = choice.worktree && project?.isGit == true
    val starting = store.starting != null

    fun choose(next: Choice) {
        choice = next
        store.preferences.choice = next
    }

    Column(
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)),
    ) {
        Bar("New thread", store.navigator::back)
        ConnectionLines(store, host.id)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            if (hosts.size > 1) Line("Computer", { picking = Picking.Host }, detail = if (anywhere) LEAST_BUSY else host.name, icon = R.drawable.ic_dns)
            Line("Project", { picking = Picking.Project }, detail = project?.name ?: "No project", icon = R.drawable.ic_folder)
            Line("Model", { picking = Picking.Model }, detail = model?.name ?: "The computer's default", icon = R.drawable.ic_memory)
            if (levels.isNotEmpty()) {
                Line(
                    "Thinking level",
                    { picking = Picking.Thinking },
                    detail = thinking?.let(::levelName) ?: "The computer's default",
                    icon = R.drawable.ic_psychology,
                )
            }
            if (project?.isGit == true) WorkspaceChoice(worktree, branch) { choose(choice.copy(worktree = it)) }
        }
        if (starting) {
            Row(
                Modifier.padding(horizontal = Space.l),
                Arrangement.spacedBy(Space.m),
                Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                Quiet(if (host in online) "Starting the thread…" else "The thread starts when ${host.name} is reachable.")
            }
        }
        Composer(
            store,
            draft,
            host.id,
            project?.id,
            busy = false,
            Modifier.widthIn(max = Size.reading).align(Alignment.CenterHorizontally),
            enabled = !starting && (!worktree || branch.text.isNotBlank()) && !(anywhere && online.isEmpty()),
        ) { prompt, _ ->
            val workspace = if (worktree) Workspace.NewWorktree(branch.text.toString().trim(), null) else Workspace.Local
            val start = Start(project?.id, prompt, model?.provider, model?.id, thinking, workspace)
            if (anywhere) store.startAnywhere(project?.name, start) else store.start(host.id, start)
        }
    }
    when (picking) {
        Picking.Host -> ChoiceSheet(
            "Computer",
            listOf<HostView?>(null) + hosts,
            { it?.name ?: LEAST_BUSY },
            host.takeUnless { anywhere },
            { picking = null },
        ) { choose(choice.copy(host = it?.id ?: choice.host, anywhere = it == null)) }
        Picking.Project -> ProjectSheet(catalog?.projects.orEmpty(), project, { picking = null }) {
            choose(choice.copy(host = host.id, project = it?.id))
        }
        Picking.Model -> ModelSheet(catalog?.models.orEmpty(), { it == model }, { picking = null }) { chosen: Model ->
            choose(choice.copy(host = host.id, provider = chosen.provider, model = chosen.id))
        }
        Picking.Thinking -> ChoiceSheet("Thinking level", levels, ::levelName, thinking, { picking = null }) {
            choose(choice.copy(thinking = it))
        }
        null -> Unit
    }
}

private fun merged(catalogs: List<Catalog>) = Catalog(
    catalogs.flatMap(Catalog::projects).distinctBy(Project::name),
    catalogs.flatMap(Catalog::models).distinctBy { it.provider to it.id },
)

@Composable
private fun ProjectSheet(projects: List<Project>, selected: Project?, onDismiss: () -> Unit, onChoose: (Project?) -> Unit) =
    ChoiceSheet("Project", listOf<Project?>(null) + projects, { it?.name ?: "No project" }, selected, onDismiss, onChoose)

@Composable
private fun WorkspaceChoice(worktree: Boolean, branch: TextFieldState, onChange: (Boolean) -> Unit) =
    Column(Modifier.padding(horizontal = Space.l, vertical = Space.s), Arrangement.spacedBy(Space.s)) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            SegmentedButton(!worktree, { onChange(false) }, SegmentedButtonDefaults.itemShape(0, 2)) { Text("Local") }
            SegmentedButton(worktree, { onChange(true) }, SegmentedButtonDefaults.itemShape(1, 2)) { Text("New worktree") }
        }
        if (worktree) {
            OutlinedTextField(
                branch,
                Modifier.fillMaxWidth(),
                label = { Text("Branch") },
                lineLimits = TextFieldLineLimits.SingleLine,
            )
        }
    }
