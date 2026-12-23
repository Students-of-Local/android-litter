package ai.localstudio.litter.ui

import ai.localstudio.kit.HostState
import ai.localstudio.kit.HostView
import ai.localstudio.kit.LinkState
import ai.localstudio.kit.Reach
import ai.localstudio.kit.Refusal
import ai.localstudio.litter.R
import ai.localstudio.litter.Screen
import ai.localstudio.litter.Store
import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.delay

private const val QUIET_FOR = 1500L

private data class Trouble(@param:DrawableRes val icon: Int, val text: String, val reason: String?, val pairs: Boolean = false)

fun linkText(host: HostView): String = when (val link = host.link) {
    is LinkState.Online -> if (link.reach == Reach.DIRECT) "Connected, Direct" else "Connected, Tunnel"
    LinkState.Connecting -> "Connecting…"
    LinkState.Resting -> "Resting"
    is LinkState.Offline -> "Unreachable"
    is LinkState.Refused -> when (link.reason) {
        Refusal.UNKNOWN_DEVICE, Refusal.WRONG_CODE -> "This phone was removed. Pair it again."
        Refusal.OLD_APP -> "Update Litter to connect."
        Refusal.OLD_HOST -> "Update Local Studio on it to connect."
    }
}

private fun trouble(host: HostView): Trouble? = when (val link = host.link) {
    LinkState.Resting -> null
    LinkState.Connecting -> Trouble(R.drawable.ic_schedule, "Connecting to ${host.name}…", null)
    is LinkState.Offline -> Trouble(R.drawable.ic_warning, "${host.name} is unreachable", link.reason)
    is LinkState.Refused -> when (link.reason) {
        Refusal.UNKNOWN_DEVICE, Refusal.WRONG_CODE ->
            Trouble(R.drawable.ic_error, "Pair ${host.name} again", null, pairs = true)
        Refusal.OLD_APP -> Trouble(
            R.drawable.ic_error,
            "Update Litter to use ${host.name}",
            "${host.name} runs a newer Local Studio than this app understands.",
        )
        Refusal.OLD_HOST -> Trouble(
            R.drawable.ic_error,
            "Update Local Studio on ${host.name}",
            "This app needs a newer Local Studio than ${host.name} runs.",
        )
    }
    is LinkState.Online -> when (val engine = host.engine) {
        HostState.Ready -> null
        HostState.Connecting -> Trouble(R.drawable.ic_schedule, "Local Studio on ${host.name} is starting…", null)
        is HostState.Lost -> Trouble(R.drawable.ic_warning, "Local Studio on ${host.name} is not ready", engine.reason)
    }
}

@Composable
fun ConnectionLines(store: Store, only: String? = null) {
    var reason by remember { mutableStateOf<Trouble?>(null) }
    store.hosts.orEmpty().filter { only == null || it.id == only }.forEach { host ->
        key(host.id) {
            val found = trouble(host)
            val waited by produceState(false, found?.text) {
                value = false
                delay(QUIET_FOR)
                value = true
            }
            if (found != null && waited) {
                TroubleLine(found) { if (found.pairs) store.navigator.push(Screen.Pair) else reason = found }
            }
        }
    }
    reason?.let { trouble ->
        AlertDialog(
            onDismissRequest = { reason = null },
            confirmButton = {
                TextButton({
                    reason = null
                    store.reconnect()
                }) { Text("Try Again") }
            },
            dismissButton = { TextButton({ reason = null }) { Text("Close") } },
            title = { Text(trouble.text) },
            text = { Text(trouble.reason.orEmpty()) },
        )
    }
}

@Composable
private fun TroubleLine(trouble: Trouble, onClick: () -> Unit) = Row(
    Modifier
        .fillMaxWidth()
        .then(if (trouble.reason != null || trouble.pairs) Modifier.clickable(onClick = onClick) else Modifier)
        .semantics { liveRegion = LiveRegionMode.Polite }
        .heightIn(min = if (trouble.reason != null || trouble.pairs) Size.touch else Space.xl)
        .padding(horizontal = Space.l, vertical = Space.xs),
    Arrangement.spacedBy(Space.s),
    Alignment.CenterVertically,
) {
    Symbol(trouble.icon, tint = MaterialTheme.colorScheme.onSurfaceVariant, size = Size.mark)
    Quiet(trouble.text, Modifier.weight(1f))
    if (trouble.reason != null || trouble.pairs) {
        Symbol(R.drawable.ic_chevron_right, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
