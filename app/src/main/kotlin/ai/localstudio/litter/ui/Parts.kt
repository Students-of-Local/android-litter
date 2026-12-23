package ai.localstudio.litter.ui

import ai.localstudio.litter.R
import ai.localstudio.litter.elapsed
import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

@Composable
fun Symbol(
    @DrawableRes icon: Int,
    modifier: Modifier = Modifier,
    label: String? = null,
    tint: Color = LocalContentColor.current,
    size: Dp = 20.dp,
) = Icon(painterResource(icon), label, modifier.size(size), tint)

@Composable
fun SymbolButton(
    @DrawableRes icon: Int,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) = IconButton(onClick, modifier, enabled) { Symbol(icon, label = label, size = 22.dp) }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Bar(title: String, onBack: (() -> Unit)?, subtitle: String = "", actions: @Composable () -> Unit = {}) = TopAppBar(
    title = {
        Column {
            Text(
                title,
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotEmpty()) Quiet(subtitle, maxLines = 1)
        }
    },
    navigationIcon = { if (onBack != null) SymbolButton(R.drawable.ic_arrow_back, "Back", onBack) },
    actions = { actions() },
    colors = TopAppBarDefaults.topAppBarColors(
        containerColor = MaterialTheme.colorScheme.background,
        scrolledContainerColor = MaterialTheme.colorScheme.background,
    ),
)

@Composable
fun Quiet(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodySmall,
    maxLines: Int = Int.MAX_VALUE,
) = Text(
    text,
    modifier,
    MaterialTheme.colorScheme.onSurfaceVariant,
    style = style,
    maxLines = maxLines,
    overflow = TextOverflow.Ellipsis,
)

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) = Quiet(
    text,
    modifier.padding(horizontal = Space.l, vertical = Space.s).semantics { heading() },
    MaterialTheme.typography.titleSmall,
)

@Composable
fun Problem(text: String, modifier: Modifier = Modifier) = Row(modifier, Arrangement.spacedBy(Space.s)) {
    Symbol(R.drawable.ic_error, label = "Error", tint = tones.danger, size = Size.mark)
    Text(text, color = tones.danger, style = MaterialTheme.typography.bodyMedium)
}

@Composable
fun DiffStat(additions: UInt, deletions: UInt, modifier: Modifier = Modifier) {
    if (additions + deletions == 0u) return
    Row(modifier, Arrangement.spacedBy(Space.xs)) {
        Text("+$additions", color = tones.added, style = MaterialTheme.typography.labelMedium)
        Text("−$deletions", color = tones.removed, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
fun rememberNow(everyMillis: Long): Long {
    val now by produceState(System.currentTimeMillis(), everyMillis) {
        while (true) {
            value = System.currentTimeMillis()
            delay(everyMillis - value % everyMillis)
        }
    }
    return now
}

@Composable
fun Elapsed(since: Long, modifier: Modifier = Modifier) =
    Quiet(elapsed(since, rememberNow(1000)), modifier, maxLines = 1)

@Composable
fun Line(
    title: String,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    detail: String = "",
    @DrawableRes icon: Int? = null,
    selected: Boolean = false,
    enabled: Boolean = true,
    danger: Boolean = false,
    trailing: @Composable () -> Unit = {},
) = Row(
    modifier
        .fillMaxWidth()
        .then(if (onClick == null) Modifier else Modifier.clickable(enabled, role = Role.Button, onClick = onClick))
        .heightIn(min = Size.touch)
        .padding(horizontal = Space.l, vertical = Space.s),
    Arrangement.spacedBy(Space.m),
    Alignment.CenterVertically,
) {
    val color = when {
        !enabled -> MaterialTheme.colorScheme.outline
        danger -> tones.danger
        else -> MaterialTheme.colorScheme.onSurface
    }
    if (icon != null) Symbol(icon, tint = if (danger) color else MaterialTheme.colorScheme.onSurfaceVariant)
    Column(Modifier.weight(1f)) {
        Text(title, color = color, style = MaterialTheme.typography.bodyMedium)
        if (detail.isNotEmpty()) Quiet(detail)
    }
    if (selected) Symbol(R.drawable.ic_check, label = "Selected", tint = MaterialTheme.colorScheme.primary)
    trailing()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(onDismiss: () -> Unit, title: String = "", tall: Boolean = false, content: @Composable ColumnScope.() -> Unit) =
    ModalBottomSheet(
        onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = tall),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        if (title.isNotEmpty()) {
            Text(
                title,
                Modifier.padding(horizontal = Space.l).padding(bottom = Space.s).semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        content()
    }

@Composable
fun Confirm(title: String, text: String, action: String, onDismiss: () -> Unit, onConfirm: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    confirmButton = {
        TextButton({
            onDismiss()
            onConfirm()
        }) { Text(action, color = tones.danger) }
    },
    dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    title = { Text(title) },
    text = { Text(text) },
)
