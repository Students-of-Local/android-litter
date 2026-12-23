package ai.localstudio.litter.ui

import ai.localstudio.litter.Store
import android.Manifest
import android.app.NotificationManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

@Stable
class NotificationPermission(granted: Boolean) {
    var granted by mutableStateOf(granted)
    var ask: () -> Unit = {}
}

@Composable
fun rememberNotificationPermission(): NotificationPermission {
    val manager = LocalContext.current.getSystemService(NotificationManager::class.java)
    val permission = remember { NotificationPermission(manager.areNotificationsEnabled()) }
    val launcher = rememberLauncherForActivityResult(RequestPermission()) {
        permission.granted = manager.areNotificationsEnabled()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { permission.granted = manager.areNotificationsEnabled() }
    permission.ask = {
        if (!permission.granted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    return permission
}

@Composable
fun AskNotifications(store: Store) {
    val permission = rememberNotificationPermission()
    LaunchedEffect(Unit) {
        val preferences = store.preferences
        if (store.hosts.isNullOrEmpty() || preferences.askedToNotify || !preferences.notifications) return@LaunchedEffect
        preferences.askedToNotify = true
        permission.ask()
    }
}
