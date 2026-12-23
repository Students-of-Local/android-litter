package ai.localstudio.litter.ui

import ai.localstudio.kit.Delivery
import ai.localstudio.kit.Prompt
import ai.localstudio.kit.Queued
import ai.localstudio.litter.Draft
import ai.localstudio.litter.R
import ai.localstudio.litter.Store
import android.view.KeyEvent.FLAG_SOFT_KEYBOARD
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val LINES = 8
private const val SAVE_AFTER = 800L

private val KeyEvent.sends: Boolean
    get() = key == Key.Enter && !isShiftPressed && nativeKeyEvent.flags and FLAG_SOFT_KEYBOARD == 0

@Composable
fun Composer(
    store: Store,
    draft: Draft,
    host: String,
    project: String?,
    busy: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onStop: () -> Unit = {},
    onSend: (Prompt, Delivery) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var sending by remember(draft) { mutableStateOf(false) }
    val ready = enabled && !sending && !draft.isEmpty
    val colors = MaterialTheme.colorScheme

    fun send(delivery: Delivery) {
        if (!ready) return
        sending = true
        scope.launch {
            val prompt = withContext(Dispatchers.IO) { draft.prompt() }
            onSend(prompt, delivery)
            draft.sent(prompt)
            sending = false
        }
    }

    LaunchedEffect(draft) {
        snapshotFlow { draft.text.text.toString() to draft.photos.size }.collectLatest {
            delay(SAVE_AFTER)
            draft.save()
        }
    }
    DisposableEffect(draft) { onDispose(draft::save) }

    Column(modifier.fillMaxWidth().padding(horizontal = Space.m, vertical = Space.s)) {
        SlashCommands(store, host, project, draft.text)
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(colors.surfaceContainer)) {
            Attached(draft)
            Row(verticalAlignment = Alignment.Bottom) {
                AttachButton(store, draft)
                BasicTextField(
                    draft.text,
                    Modifier
                        .weight(1f)
                        .heightIn(min = Size.touch)
                        .padding(vertical = Space.m)
                        .semantics { contentDescription = "Message" }
                        .onPreviewKeyEvent { event ->
                            if (event.sends && event.type == KeyEventType.KeyDown) send(Delivery.DEFAULT)
                            event.sends
                        },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
                    cursorBrush = SolidColor(colors.primary),
                    keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences),
                    lineLimits = TextFieldLineLimits.MultiLine(1, LINES),
                    decorator = { field ->
                        if (draft.text.text.isEmpty()) {
                            Text("Message", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
                        }
                        field()
                    },
                )
                if (busy) SymbolButton(R.drawable.ic_stop, "Stop", onStop)
                SendButton(busy, ready, ::send)
            }
        }
    }
}

@Composable
private fun SendButton(busy: Boolean, ready: Boolean, onSend: (Delivery) -> Unit) {
    var choosing by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier
            .size(Size.touch)
            .clip(CircleShape)
            .combinedClickable(
                enabled = ready,
                role = Role.Button,
                onLongClickLabel = if (busy) "Choose queue or steer" else null,
                onLongClick = if (busy) ({ choosing = true }) else null,
            ) { onSend(Delivery.DEFAULT) },
        Alignment.Center,
    ) {
        Box(
            Modifier.size(34.dp).clip(CircleShape).background(if (ready) colors.primary else colors.surfaceContainerHighest),
            Alignment.Center,
        ) {
            Symbol(
                R.drawable.ic_arrow_upward,
                label = "Send",
                tint = if (ready) colors.onPrimary else colors.onSurfaceVariant,
            )
        }
        DropdownMenu(choosing, { choosing = false }) {
            DeliveryChoice("Queue after this turn", "Send it when this run ends", R.drawable.ic_playlist_add) {
                choosing = false
                onSend(Delivery.QUEUE)
            }
            DeliveryChoice("Steer this turn", "Tell the agent now, during this run", R.drawable.ic_alt_route) {
                choosing = false
                onSend(Delivery.STEER)
            }
        }
    }
}

@Composable
private fun DeliveryChoice(title: String, detail: String, icon: Int, onClick: () -> Unit) = DropdownMenuItem(
    {
        Column {
            Text(title)
            Quiet(detail)
        }
    },
    onClick,
    leadingIcon = { Symbol(icon) },
)

@Composable
fun QueuedMessages(queued: List<Queued>, onSendNow: (String) -> Unit, onRemove: (String) -> Unit) =
    queued.forEach { message ->
        Row(
            Modifier.fillMaxWidth().padding(start = Space.l, end = Space.s),
            Arrangement.spacedBy(Space.s),
            Alignment.CenterVertically,
        ) {
            Symbol(
                if (message.steering) R.drawable.ic_alt_route else R.drawable.ic_playlist_add,
                label = if (message.steering) "Steers this turn" else "Queued",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                size = Size.mark,
            )
            Quiet(message.text, Modifier.weight(1f), maxLines = 2)
            if (message.sending) {
                Quiet("Sending…")
            } else {
                TextButton({ onSendNow(message.id) }) { Text("Send now") }
                SymbolButton(R.drawable.ic_close, "Remove", { onRemove(message.id) })
            }
        }
    }
