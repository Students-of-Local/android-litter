package ai.localstudio.litter

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

private const val MINUTE = 60L
private const val HOUR = 60 * MINUTE
private const val DAY = 24 * HOUR

fun counted(count: Int, noun: String) = if (count == 1) "1 $noun" else "$count ${noun}s"

fun duration(millis: Long): String {
    val seconds = millis / 1000
    return when {
        seconds < 1 -> "${maxOf(millis, 1)}ms"
        seconds < MINUTE -> "${seconds}s"
        seconds < HOUR -> "${seconds / MINUTE}m ${seconds % MINUTE}s"
        else -> "${seconds / HOUR}h ${seconds % HOUR / MINUTE}m"
    }
}

fun elapsed(since: Long, now: Long) = duration(maxOf(now - since, 1000))

fun age(at: Long, now: Long): String {
    val seconds = (now - at) / 1000
    return when {
        seconds < MINUTE -> "now"
        seconds < HOUR -> "${seconds / MINUTE}m"
        seconds < DAY -> "${seconds / HOUR}h"
        else -> "${seconds / DAY}d"
    }
}

fun remaining(until: Long, now: Long): String {
    val seconds = (until - now) / 1000
    return when {
        seconds <= 0 -> "now"
        seconds < HOUR -> "in ${seconds / MINUTE + 1}m"
        seconds < DAY -> "in ${seconds / HOUR + 1}h"
        else -> "in ${seconds / DAY + 1}d"
    }
}

fun moment(at: Long): String =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).format(local(at))

fun tokens(count: Long): String = when {
    count < 1_000 -> "$count"
    count < 1_000_000 -> "${count / 1_000}k"
    else -> String.format(Locale.getDefault(), "%.1fM", count / 1_000_000.0)
}

private fun local(at: Long) = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault())
