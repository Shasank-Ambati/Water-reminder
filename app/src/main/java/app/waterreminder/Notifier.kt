package app.waterreminder

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent

object Notifier {
    private const val CHANNEL_ID = "water"
    private const val NOTIFICATION_ID = 1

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

        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_drop)
            .setContentTitle(context.getString(R.string.notif_title))
            .setContentText(context.getString(textFor(kind)))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setTimeoutAfter(60 * 60 * 1000L) // stale reminders clear themselves
            .build()
        // Fixed id: a new reminder replaces the previous one instead of stacking.
        nm.notify(NOTIFICATION_ID, notification)
    }

    private fun textFor(kind: Kind) = when (kind) {
        Kind.REGULAR -> R.string.notif_text
        Kind.AFTER_LUNCH -> R.string.notif_after_lunch
        Kind.AFTER_DINNER -> R.string.notif_after_dinner
        Kind.CUSTOM -> R.string.notif_custom
    }

    private fun manager(context: Context) =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
}
