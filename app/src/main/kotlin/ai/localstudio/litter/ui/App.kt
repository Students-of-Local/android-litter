package ai.localstudio.litter.ui

import ai.localstudio.kit.Level
import ai.localstudio.litter.Launch
import ai.localstudio.litter.Navigator
import ai.localstudio.litter.Screen
import ai.localstudio.litter.Store
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.launch

@Composable
fun App(store: Store) = Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
    if (store.hosts == null) return@Surface
    val snackbars = remember { SnackbarHostState() }
    val message = store.messages.firstOrNull()
    LaunchedEffect(message) {
        if (message == null) return@LaunchedEffect
        val duration = if (message.level == Level.INFO) SnackbarDuration.Short else SnackbarDuration.Long
        snackbars.showSnackbar(message.text, withDismissAction = true, duration = duration)
        store.messages.remove(message)
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth >= Size.wide && store.navigator.stack.first() == Screen.Inbox) {
            Row {
                Box(Modifier.width(Size.list).fillMaxHeight()) { InboxScreen(store) }
                VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                ScreenStack(store, wide = true, Modifier.weight(1f))
            }
        } else {
            ScreenStack(store, wide = false, Modifier.fillMaxSize())
        }
        SnackbarHost(snackbars, Modifier.align(Alignment.BottomCenter).imePadding().navigationBarsPadding())
    }
}

@Composable
private fun ScreenStack(store: Store, wide: Boolean, modifier: Modifier) {
    val navigator = store.navigator
    val top = navigator.stack.last()
    val scope = rememberCoroutineScope()
    val saved = rememberSaveableStateHolder()
    val seek = remember { SeekableTransitionState(top) }
    LaunchedEffect(top) { seek.animateTo(top) }
    PredictiveBackHandler(navigator.stack.size > 1) { progress ->
        val leaving = navigator.stack.last()
        val previous = navigator.stack[navigator.stack.lastIndex - 1]
        try {
            progress.collect { seek.seekTo(it.progress, previous) }
            navigator.back()
            saved.removeState(leaving.toString())
        } catch (cancelled: CancellationException) {
            scope.launch { seek.animateTo(leaving) }
            throw cancelled
        }
    }
    rememberTransition(seek, "screens").AnimatedContent(modifier, { motion(navigator) }) { screen ->
        saved.SaveableStateProvider(screen.toString()) {
            when (screen) {
                Screen.Inbox -> if (wide) Nothing() else InboxScreen(store)
                Screen.Pair -> PairScreen(store)
                Screen.NewThread -> NewThreadScreen(store)
                Screen.Fleet -> FleetScreen(store)
                Screen.Settings -> SettingsScreen(store)
                Screen.Licenses -> LicensesScreen(store)
                is Screen.Thread -> ThreadScreen(store, screen)
                is Screen.Changes -> ChangesScreen(store, screen)
            }
        }
    }
}

private fun AnimatedContentTransitionScope<Screen>.motion(navigator: Navigator): ContentTransform {
    if (initialState is Screen.Thread && targetState is Screen.Thread) {
        return EnterTransition.None togetherWith ExitTransition.None
    }
    val from = navigator.stack.indexOf(initialState)
    val forward = from >= 0 && navigator.stack.indexOf(targetState) > from
    val sign = if (forward) 1 else -1
    return (slideInHorizontally { sign * it / 6 } + fadeIn()) togetherWith
        (slideOutHorizontally { -sign * it / 6 } + fadeOut())
}

@Composable
private fun Nothing() = Box(Modifier.fillMaxSize(), Alignment.Center) { Quiet("Choose a thread.") }

@Composable
fun BrokenScreen(launch: Launch.Broken, onReset: () -> Unit) =
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.safeDrawingPadding().padding(Space.xl)) {
            Text("Litter could not open its storage", style = MaterialTheme.typography.titleLarge)
            Problem(launch.message, Modifier.padding(vertical = Space.l))
            Text("Reset removes this phone's key and its copies of your threads. Pair your computers again after that.")
            Button(onReset, Modifier.padding(top = Space.l)) { Text("Reset Litter") }
        }
    }
