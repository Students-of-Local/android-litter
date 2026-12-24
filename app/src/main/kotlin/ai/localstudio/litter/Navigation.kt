package ai.localstudio.litter

import ai.localstudio.kit.Changes as Scope

data class ThreadKey(val host: String, val thread: String) {
    val path: String get() = "$host/$thread"
}

sealed interface Screen {
    data object Inbox : Screen
    data object Pair : Screen
    data object NewThread : Screen
    data object Fleet : Screen
    data object Settings : Screen
    data object Licenses : Screen

    sealed interface OfThread : Screen {
        val key: ThreadKey
    }

    data class Thread(override val key: ThreadKey, val title: String) : OfThread
    data class Changes(override val key: ThreadKey, val scope: Scope) : OfThread
}

val List<Screen>.thread: ThreadKey? get() = filterIsInstance<Screen.Thread>().lastOrNull()?.key

fun List<Screen>.with(screen: Screen): List<Screen> = if (last() == screen) this else this + screen

fun List<Screen>.back(): List<Screen> = if (size < 2) this else dropLast(1)

fun List<Screen>.without(gone: (ThreadKey) -> Boolean): List<Screen> =
    filterNot { it is Screen.OfThread && gone(it.key) }.ifEmpty { listOf(Screen.Inbox) }
