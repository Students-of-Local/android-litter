package ai.localstudio.litter.ui

import ai.localstudio.kit.Model
import ai.localstudio.litter.R
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier

private const val SEARCH_FROM = 10

fun levelName(level: String) = level.replaceFirstChar(Char::uppercase)

@Composable
fun <T> ChoiceSheet(
    title: String,
    choices: List<T>,
    name: (T) -> String,
    selected: T?,
    onDismiss: () -> Unit,
    onChoose: (T) -> Unit,
) = Sheet(onDismiss, title) {
    LazyColumn {
        items(choices) { choice ->
            Line(name(choice), {
                onDismiss()
                onChoose(choice)
            }, selected = choice == selected)
        }
    }
}

@Composable
fun ModelSheet(models: List<Model>, isSelected: (Model) -> Boolean, onDismiss: () -> Unit, onChoose: (Model) -> Unit) =
    Sheet(onDismiss, "Model", tall = true) {
        val query = rememberTextFieldState()
        val text = query.text.toString().trim()
        val ordered = remember(models, text) {
            models
                .filter { it.name.contains(text, true) || it.id.contains(text, true) || it.provider.contains(text, true) }
                .sortedByDescending(Model::favorite)
        }
        if (models.size >= SEARCH_FROM) {
            OutlinedTextField(
                query,
                Modifier.fillMaxWidth().padding(horizontal = Space.l),
                placeholder = { Text("Search models") },
                lineLimits = TextFieldLineLimits.SingleLine,
            )
        }
        if (models.isEmpty()) Quiet("The computer has not sent its models yet.", Modifier.padding(Space.l))
        LazyColumn(Modifier.imePadding()) {
            items(ordered, { "${it.provider}/${it.id}" }) { model ->
                Line(model.name, {
                    onDismiss()
                    onChoose(model)
                }, detail = model.provider, selected = isSelected(model)) {
                    if (model.favorite) {
                        Symbol(R.drawable.ic_star, label = "Favorite", tint = MaterialTheme.colorScheme.onSurfaceVariant, size = Size.mark)
                    }
                }
            }
        }
    }
