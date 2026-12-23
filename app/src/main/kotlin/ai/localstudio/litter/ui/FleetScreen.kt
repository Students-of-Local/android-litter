package ai.localstudio.litter.ui

import ai.localstudio.kit.Answer
import ai.localstudio.kit.Engine
import ai.localstudio.kit.HostView
import ai.localstudio.kit.Machine
import ai.localstudio.kit.Query
import ai.localstudio.litter.R
import ai.localstudio.litter.Store
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

@Composable
fun FleetScreen(store: Store) {
    val answers = remember { mutableStateMapOf<String, Result<List<Machine>>>() }
    var round by remember { mutableIntStateOf(0) }
    val hosts = store.hosts.orEmpty()
    LaunchedEffect(round) {
        answers.clear()
        coroutineScope {
            hosts.forEach { host ->
                launch {
                    answers[host.id] = store.ask(host.id, Query.Fleet).map { (it as? Answer.Fleet)?.machines.orEmpty() }
                }
            }
        }
    }
    Column(Modifier.fillMaxSize()) {
        Bar("Models on your machines", store.navigator::back) {
            SymbolButton(R.drawable.ic_refresh, "Refresh", { round++ })
        }
        ConnectionLines(store)
        if (hosts.any { it.id !in answers }) LinearProgressIndicator(Modifier.fillMaxWidth())
        LazyColumn(Modifier.fillMaxSize(), contentPadding = listPadding()) {
            hosts.forEach { host -> answers[host.id]?.let { item(host.id) { HostFleet(host, it, hosts.size > 1) } } }
        }
    }
}

@Composable
private fun HostFleet(host: HostView, answer: Result<List<Machine>>, named: Boolean) = Column {
    if (named) SectionTitle("Seen from ${host.name}")
    answer.exceptionOrNull()?.let { Problem(it.message.orEmpty(), Modifier.padding(Space.l)) }
    val machines = answer.getOrNull() ?: return@Column
    if (machines.isEmpty()) Quiet("${host.name} runs no local models.", Modifier.padding(Space.l))
    machines.forEach { MachineView(it) }
}

@Composable
private fun MachineView(machine: Machine) = Column(Modifier.padding(bottom = Space.m)) {
    val state = if (machine.reachable) null else "Unreachable"
    Line(
        machine.name + if (machine.`this`) " (this computer)" else "",
        null,
        detail = listOfNotNull(machine.hardware, state).joinToString(" · "),
        icon = if (machine.reachable) R.drawable.ic_dns else R.drawable.ic_warning,
    )
    if (machine.reachable && machine.engines.isEmpty()) Quiet("No engines", Modifier.padding(start = Space.xl * 2 + Space.xs))
    machine.engines.forEach { EngineView(it) }
}

@Composable
private fun EngineView(engine: Engine) = Column(Modifier.padding(start = Space.xl * 2 + Space.xs, end = Space.l, bottom = Space.s)) {
    Quiet("${engine.name} · ${if (engine.live) "Running" else "Not running"}", style = MaterialTheme.typography.titleSmall)
    engine.models.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
    engine.detail?.takeIf(String::isNotBlank)?.let { Quiet(it) }
}
