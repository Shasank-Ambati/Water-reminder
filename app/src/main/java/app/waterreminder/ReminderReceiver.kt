package app.waterreminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Fired by our own alarm or notification action (not exported).
 * Shows reminders, logs water from notification actions, or snoozes.
 */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_LOG_WATER -> {
                val s = SettingsStore(context).load()
                HydrationStore(context).addIntake(s.glassMl, s.goalMl)
                if (Scheduler.isEnabled(context)) Scheduler.scheduleNext(context)
                WaterWidgetProvider.refreshAll(context)
                Notifier.dismiss(context)
                return
            }
            ACTION_SNOOZE -> {
                Notifier.dismiss(context)
                Scheduler.snooze(context)
                return
            }
        }

        // Reminders switched off in the meantime: do nothing and don't reschedule.
        if (!Scheduler.isEnabled(context)) return
        val kind = Kind.entries.getOrElse(intent.getIntExtra(Scheduler.EXTRA_KIND, 0)) { Kind.REGULAR }
        if (kind == Kind.SNOOZE) {
            val store = SettingsStore(context)
            store.save(store.load().copy(snoozeUntilMillis = 0L))
        }
        Notifier.show(context, kind)
        Scheduler.scheduleNext(context)
    }

    companion object {
        const val ACTION_LOG_WATER = "app.waterreminder.ACTION_LOG_WATER"
        const val ACTION_SNOOZE = "app.waterreminder.ACTION_SNOOZE"
    }
}
