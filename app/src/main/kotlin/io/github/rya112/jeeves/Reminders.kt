package io.github.rya112.jeeves

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import io.github.rya112.jeeves.core.Finances
import io.github.rya112.jeeves.core.Reminder
import io.github.rya112.jeeves.core.ReminderTime
import io.github.rya112.jeeves.core.StoredFinances
import io.github.rya112.jeeves.core.reminderTimes
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

private const val CHANNEL = "reminders"
private const val EXTRA_AT = "at"

/**
 * How long a reminder waits for a new read of Google. A receiver has up to a minute, but a sleeping
 * phone only gives the network to an alarm for some seconds.
 */
private const val READ_LIMIT_MS = 15_000L

/** The reminder times still to come, with what is stored. */
fun upcomingReminders(
    store: Store,
    after: LocalDateTime = LocalDateTime.now(),
): List<ReminderTime> {
    val finances = (store.finances.load() as? StoredFinances.Loaded)?.finances ?: Finances()
    return reminderTimes(store.settings(), store.google(), finances, after, ZoneId.systemDefault())
}

/**
 * Sets the alarm of the next reminder, replacing the previous one. The text is only put together
 * when it goes off, and then the following one is set: no text waits outside the app's files.
 */
fun scheduleNextReminder(
    context: Context,
    store: Store,
) {
    val alarms = context.getSystemService(AlarmManager::class.java)
    val next = if (canNotify(context)) upcomingReminders(store).firstOrNull() else null
    if (next == null) {
        alarms.cancel(alarmIntent(context, null))
        return
    }
    val intent = alarmIntent(context, next.at)
    val instant =
        next.at
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
    // Android 12 and later: exact only if the person allowed it; otherwise it may be some minutes late.
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()) {
        alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, instant, intent)
    } else {
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, instant, intent)
    }
}

private fun alarmIntent(
    context: Context,
    at: LocalDateTime?,
): PendingIntent =
    PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, ReminderReceiver::class.java).putExtra(EXTRA_AT, at?.toString()),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

/** The alarm went off, or something undid it: restart, update, or a change of clock or time zone. */
class ReminderReceiver : BroadcastReceiver() {
    @SuppressLint("UnsafeProtectedBroadcastReceiver") // Any of the actions only sets the alarm again.
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val model = (context.applicationContext as JeevesApp).model
        val at = intent.getStringExtra(EXTRA_AT)?.let(LocalDateTime::parse)
        if (at == null || at.toLocalDate() != LocalDate.now() || !canNotify(context)) {
            model.scheduleReminder()
            return
        }
        // Reading also sets the next alarm, before going to the network.
        val pending = goAsync()
        model.readWithin(READ_LIMIT_MS) { fresh ->
            try {
                model.remindersAt(at, fresh).forEach { show(context, it) }
            } finally {
                pending.finish()
            }
        }
    }
}

/** Whether Android lets the app show notifications. */
fun canNotify(context: Context): Boolean = NotificationManagerCompat.from(context).areNotificationsEnabled()

@SuppressLint("MissingPermission") // Checked by canNotify.
private fun show(
    context: Context,
    reminder: Reminder,
) {
    val channel = NotificationChannel(CHANNEL, "Resumo e check-in", NotificationManager.IMPORTANCE_DEFAULT)
    channel.description = "Resumo da manhã e check-in da noite"
    channel.lockscreenVisibility = Notification.VISIBILITY_PRIVATE
    val notifications = NotificationManagerCompat.from(context)
    notifications.createNotificationChannel(channel)

    val open =
        PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)

    fun base() =
        NotificationCompat
            .Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_jeeves)
            .setColor(context.getColor(R.color.brand))
            .setContentIntent(open)
            .setAutoCancel(true)
    // With "hide sensitive content" on, the lock screen shows this one, without the day's events and tasks.
    val onLockScreen = base().setContentTitle(reminder.kind.label).build()
    val notification =
        base()
            .setContentTitle(reminder.title)
            .setContentText(reminder.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(reminder.lines.joinToString("\n")))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(onLockScreen)
            .build()
    notifications.notify(reminder.kind.ordinal, notification)
}
