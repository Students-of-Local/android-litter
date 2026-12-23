package ai.localstudio.litter

import ai.localstudio.litter.ui.App
import ai.localstudio.litter.ui.BrokenScreen
import ai.localstudio.litter.ui.LitterTheme
import ai.localstudio.litter.ui.isDark
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect

class MainActivity : ComponentActivity() {
    private val litter get() = application as Litter
    private val store get() = (litter.launch() as? Launch.Ready)?.store

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        when (val launch = litter.launch()) {
            is Launch.Ready -> setContent {
                val appearance = launch.store.preferences.appearance
                val dark = isDark(appearance)
                LaunchedEffect(dark) {
                    val bars = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                    enableEdgeToEdge(bars, bars)
                }
                LitterTheme(appearance) { App(launch.store) }
            }
            is Launch.Broken -> setContent {
                LitterTheme(Appearance.System) {
                    BrokenScreen(launch) {
                        litter.reset()
                        recreate()
                    }
                }
            }
        }
        val old = savedInstanceState != null || intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (!old) follow(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        follow(intent)
    }

    override fun onStart() {
        super.onStart()
        store?.setFront(true)
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) store?.setFront(false)
    }

    private fun follow(intent: Intent) {
        val store = store ?: return
        intent.dataString?.let(store::offer)
        Notifications.thread(intent)?.let(store.navigator::open)
    }
}
