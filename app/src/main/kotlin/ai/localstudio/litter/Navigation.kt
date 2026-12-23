package ai.localstudio.litter

import ai.localstudio.kit.Changes as Scope
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateListOf

sealed interface Screen {
    data object Inbox : Screen
    data object Pair : Screen
    data object NewThread : Screen
    data object Fleet : Screen
    data object Settings : Screen
    data object Licenses : Screen
    data class Thread(val host: String, val thread: String, val title: String) : Screen
    data class Changes(val host: String, val thread: String, val scope: Scope) : Screen
}

@Stable
class Navigator(private val onChange: () -> Unit) {
    val stack = mutableStateListOf<Screen>(Screen.Inbox)
    val thread: Screen.Thread? get() = stack.lastOrNull { it is Screen.Thread } as? Screen.Thread

    fun push(screen: Screen) {
        if (stack.last() == screen) return
        stack.add(screen)
        onChange()
    }

    fun back() {
        if (stack.size < 2) return
        stack.removeAt(stack.lastIndex)
        onChange()
    }

    fun root(screen: Screen) {
        stack.add(0, screen)
        stack.removeRange(1, stack.size)
        onChange()
    }

    fun leave(gone: (Screen) -> Boolean) {
        if (stack.none(gone)) return
        stack.removeAll(gone)
        if (stack.isEmpty()) stack.add(Screen.Inbox)
        onChange()
    }

    fun open(thread: Screen.Thread) {
        root(Screen.Inbox)
        push(thread)
    }
}
