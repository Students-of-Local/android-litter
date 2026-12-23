package ai.localstudio.litter

import ai.localstudio.kit.AlertKind
import ai.localstudio.kit.Change
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent

class Notifications(private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    init {
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Threads", NotificationManager.IMPORTANCE_DEFAULT),
        )
    }

    fun show(alert: Change.Alert) {
        val tag = Drafts.key(alert.host, alert.thread)
        val intent = Intent(context, MainActivity::class.java)
            .setAction(Intent.ACTION_VIEW)
            .putExtra(HOST, alert.host)
            .putExtra(THREAD, alert.thread)
            .putExtra(TITLE, alert.title)
        val tap = PendingIntent.getActivity(
            context,
            tag.hashCode(),
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val symbol = when (alert.kind) {
            AlertKind.DONE -> R.drawable.ic_check_circle
            AlertKind.FAILED -> R.drawable.ic_error
            AlertKind.COMPUTER_IN_USE -> R.drawable.ic_desktop_windows
        }
        val notification = Notification.Builder(context, CHANNEL)
            .setSmallIcon(symbol)
            .setContentTitle(alert.title)
            .setContentText(alert.body)
            .setStyle(Notification.BigTextStyle().bigText(alert.body))
            .setContentIntent(tap)
            .setAutoCancel(true)
            .build()
        manager.notify(tag, 0, notification)
    }

    fun clear(thread: Screen.Thread?) {
        if (thread != null) manager.cancel(Drafts.key(thread.host, thread.thread), 0)
    }

    companion object {
        private const val CHANNEL = "threads"
        private const val HOST = "host"
        private const val THREAD = "thread"
        private const val TITLE = "title"

        fun thread(intent: Intent): Screen.Thread? {
            val host = intent.getStringExtra(HOST) ?: return null
            val thread = intent.getStringExtra(THREAD) ?: return null
            return Screen.Thread(host, thread, intent.getStringExtra(TITLE).orEmpty())
        }
    }
}
