package app.waterreminder

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon

object Notifier {
    private const val CHANNEL_ID = "water"
    private const val NOTIFICATION_ID = 1
    private const val REQ_OPEN = 10
    private const val REQ_LOG = 11
    private const val REQ_SNOOZE = 12

    fun ensureChannel(context: Context) {
        val channel = NotificationChannel(
            CHANNEL_ID, context.getString(R.string.channel_name), NotificationManager.IMPORTANCE_DEFAULT,
        )
        manager(context).createNotificationChannel(channel)
    }

    fun show(context: Context, kind: Kind) {
        val nm = manager(context)
        if (!nm.areNotificationsEnabled()) return
        ensureChannel(context)

        val settings = SettingsStore(context).load()
        val open = PendingIntent.getActivity(
            context, REQ_OPEN, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val logIntent = Intent(context, ReminderReceiver::class.java).setAction(ReminderReceiver.ACTION_LOG_WATER)
        val logPi = PendingIntent.getBroadcast(
            context, REQ_LOG, logIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val logAction = Notification.Action.Builder(
            Icon.createWithResource(context, R.drawable.ic_drop),
            context.getString(R.string.notif_action_log_fmt, HydrationUnits.formatVolume(settings.glassMl, settings.unit)),
            logPi,
        ).build()

        val snoozeIntent = Intent(context, ReminderReceiver::class.java).setAction(ReminderReceiver.ACTION_SNOOZE)
        val snoozePi = PendingIntent.getBroadcast(
            context, REQ_SNOOZE, snoozeIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val snoozeAction = Notification.Action.Builder(
            Icon.createWithResource(context, R.drawable.ic_drop),
            context.getString(R.string.notif_action_snooze),
            snoozePi,
        ).build()

        val builder = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_drop)
            .setContentTitle(context.getString(R.string.notif_title))
            .setContentText(context.getString(textFor(kind)))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setTimeoutAfter(60 * 60 * 1000L) // stale reminders clear themselves
            .addAction(logAction)

        if (Scheduler.isEnabled(context)) {
            builder.addAction(snoozeAction)
        }

        // Fixed id: a new reminder replaces the previous one instead of stacking.
        nm.notify(NOTIFICATION_ID, builder.build())
    }

    fun dismiss(context: Context) {
        manager(context).cancel(NOTIFICATION_ID)
    }

    private fun textFor(kind: Kind) = when (kind) {
        Kind.REGULAR -> R.string.notif_text
        Kind.AFTER_LUNCH -> R.string.notif_after_lunch
        Kind.AFTER_DINNER -> R.string.notif_after_dinner
        Kind.CUSTOM -> R.string.notif_custom
        Kind.SNOOZE -> R.string.notif_snooze
    }

    private fun manager(context: Context) =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
}
