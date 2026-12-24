package ai.localstudio.litter

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

enum class Appearance { System, Light, Dark }

data class Choice(
    val host: String?,
    val project: String?,
    val provider: String?,
    val model: String?,
    val thinking: String?,
    val worktree: Boolean,
    val anywhere: Boolean,
)

@Stable
class Preferences(context: Context) {
    private val saved = context.getSharedPreferences("litter", Context.MODE_PRIVATE)

    var appearance: Appearance by kept(
        { Appearance.entries.firstOrNull { it.name == getString("appearance", null) } ?: Appearance.System },
        { putString("appearance", it.name) },
    )

    var notifications: Boolean by kept({ getBoolean("notifications", true) }, { putBoolean("notifications", it) })

    var askedToNotify: Boolean by kept({ getBoolean("askedToNotify", false) }, { putBoolean("askedToNotify", it) })

    var choice: Choice by kept(
        {
            Choice(
                getString("host", null),
                getString("project", null),
                getString("provider", null),
                getString("model", null),
                getString("thinking", null),
                getBoolean("worktree", false),
                getBoolean("anywhere", false),
            )
        },
        {
            putString("host", it.host)
            putString("project", it.project)
            putString("provider", it.provider)
            putString("model", it.model)
            putString("thinking", it.thinking)
            putBoolean("worktree", it.worktree)
            putBoolean("anywhere", it.anywhere)
        },
    )

    private fun <T> kept(
        read: SharedPreferences.() -> T,
        write: SharedPreferences.Editor.(T) -> Unit,
    ): ReadWriteProperty<Preferences, T> = object : ReadWriteProperty<Preferences, T> {
        private var shown by mutableStateOf(saved.read())

        override fun getValue(thisRef: Preferences, property: KProperty<*>): T = shown

        override fun setValue(thisRef: Preferences, property: KProperty<*>, value: T) {
            shown = value
            saved.edit { write(value) }
        }
    }
}
