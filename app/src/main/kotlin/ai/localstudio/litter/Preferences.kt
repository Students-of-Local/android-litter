package ai.localstudio.litter

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit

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
    private val saved: SharedPreferences = context.getSharedPreferences("litter", Context.MODE_PRIVATE)
    private var appearanceState by mutableStateOf(
        Appearance.entries.firstOrNull { it.name == saved.getString("appearance", null) } ?: Appearance.System,
    )
    private var notificationsState by mutableStateOf(saved.getBoolean("notifications", true))

    var appearance: Appearance
        get() = appearanceState
        set(value) {
            appearanceState = value
            saved.edit { putString("appearance", value.name) }
        }

    var notifications: Boolean
        get() = notificationsState
        set(value) {
            notificationsState = value
            saved.edit { putBoolean("notifications", value) }
        }

    var askedToNotify: Boolean
        get() = saved.getBoolean("askedToNotify", false)
        set(value) = saved.edit { putBoolean("askedToNotify", value) }

    var choice: Choice
        get() = Choice(
            saved.getString("host", null),
            saved.getString("project", null),
            saved.getString("provider", null),
            saved.getString("model", null),
            saved.getString("thinking", null),
            saved.getBoolean("worktree", false),
            saved.getBoolean("anywhere", false),
        )
        set(value) = saved.edit {
            putString("host", value.host)
            putString("project", value.project)
            putString("provider", value.provider)
            putString("model", value.model)
            putString("thinking", value.thinking)
            putBoolean("worktree", value.worktree)
            putBoolean("anywhere", value.anywhere)
        }
}
