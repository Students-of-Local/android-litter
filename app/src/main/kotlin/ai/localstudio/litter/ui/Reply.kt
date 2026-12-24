package ai.localstudio.litter.ui

import ai.localstudio.kit.Answer
import ai.localstudio.kit.Query
import ai.localstudio.litter.Store
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

data class Reply<T>(val value: T? = null, val problem: String? = null)

@Composable
fun <T> rememberReply(
    store: Store,
    host: String,
    query: Query,
    asks: Boolean = true,
    again: Any? = null,
    read: suspend (Answer) -> Reply<T>,
): Reply<T> {
    var reply by remember(host, query) { mutableStateOf(Reply<T>()) }
    LaunchedEffect(host, query, asks, again) {
        if (!asks) return@LaunchedEffect
        reply = store.ask(host, query).fold({ read(it) }, { reply.copy(problem = it.message) })
    }
    return reply
}
