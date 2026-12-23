package ai.localstudio.litter.ui

import ai.localstudio.kit.HostView
import ai.localstudio.kit.LinkState
import ai.localstudio.litter.Appearance
import ai.localstudio.litter.BuildConfig
import ai.localstudio.litter.R
import ai.localstudio.litter.Screen
import ai.localstudio.litter.Store
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext

@Composable
fun SettingsScreen(store: Store) {
    var forgetting by remember { mutableStateOf<HostView?>(null) }
    Column(Modifier.fillMaxSize()) {
        Bar("Settings", store.navigator::back)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = listPadding()) {
            item { SectionTitle("Computers") }
            items(store.hosts.orEmpty(), HostView::id) { host -> HostLine(host) { forgetting = host } }
            item { Line("Pair another", { store.navigator.push(Screen.Pair) }, icon = R.drawable.ic_add) }
            item { SectionTitle("Appearance") }
            item { AppearanceChoice(store) }
            item { SectionTitle("Notifications") }
            item { NotificationSwitch(store) }
            item { SectionTitle("About") }
            item { Line("Version", null, detail = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})") }
            item { Line("Licenses", { store.navigator.push(Screen.Licenses) }) { Symbol(R.drawable.ic_chevron_right) } }
        }
    }
    forgetting?.let { host ->
        Confirm(
            "Forget ${host.name}?",
            "Its threads and unsent messages are removed from this phone. The computer keeps its threads.",
            "Forget",
            { forgetting = null },
        ) { store.forget(host.id) }
    }
}

@Composable
private fun HostLine(host: HostView, onForget: () -> Unit) {
    val link = host.link
    val used = (link as? LinkState.Online)?.route
    val addresses = host.routes.joinToString("\n") { if (it == used) "$it (in use)" else it }
    val reason = (link as? LinkState.Offline)?.reason
    val icon = when (link) {
        is LinkState.Online -> R.drawable.ic_check_circle
        is LinkState.Offline -> R.drawable.ic_warning
        is LinkState.Refused -> R.drawable.ic_error
        LinkState.Connecting, LinkState.Resting -> R.drawable.ic_schedule
    }
    Line(host.name, null, detail = listOfNotNull(linkText(host), reason, addresses).joinToString("\n"), icon = icon) {
        SymbolButton(R.drawable.ic_delete, "Forget ${host.name}", onForget)
    }
}

@Composable
private fun AppearanceChoice(store: Store) =
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = Space.l)) {
        Appearance.entries.forEachIndexed { index, choice ->
            SegmentedButton(
                store.preferences.appearance == choice,
                { store.preferences.appearance = choice },
                SegmentedButtonDefaults.itemShape(index, Appearance.entries.size),
            ) { Text(choice.name) }
        }
    }

@Composable
private fun NotificationSwitch(store: Store) {
    val context = LocalContext.current
    val permission = rememberNotificationPermission()
    val on = store.preferences.notifications
    Column {
        Line("Notifications", null, detail = "Litter notifies you while it is open or was just closed.") {
            Switch(on, { wanted ->
                store.preferences.notifications = wanted
                if (wanted) permission.ask()
            })
        }
        if (on && !permission.granted) {
            Line("Android blocks notifications from Litter", {
                context.startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                )
            }, detail = "Allow them in the system settings.", icon = R.drawable.ic_warning)
        }
    }
}

private val Licenses = listOf(
    "Litter and Local Studio" to "GPL-3.0",
    "AndroidX, Jetpack Compose, CameraX, WorkManager" to "Apache-2.0",
    "Kotlin and kotlinx.coroutines" to "Apache-2.0",
    "Material Symbols" to "Apache-2.0",
    "ZXing" to "Apache-2.0",
    "JNA" to "Apache-2.0 or LGPL-2.1",
    "UniFFI" to "MPL-2.0",
    "Tokio, Tungstenite" to "MIT",
    "Rustls" to "Apache-2.0, ISC or MIT",
    "ring" to "Apache-2.0 and ISC",
    "Snow, Serde, RMP" to "Apache-2.0 or MIT",
    "webpki-roots" to "CDLA-Permissive-2.0",
)

@Composable
fun LicensesScreen(store: Store) = Column(Modifier.fillMaxSize()) {
    Bar("Licenses", store.navigator::back)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = listPadding()) {
        items(Licenses) { (name, license) -> Line(name, null, detail = license) }
    }
}
