package app.waterreminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.time.ZonedDateTime

/** Fired by our own alarm only (not exported). Shows the reminder and books the next one. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // Reminders switched off in the meantime: do nothing and don't reschedule.
        if (!Scheduler.isEnabled(context)) return
        if (Scheduler.isWithinActiveHours(ZonedDateTime.now())) {
            Notifier.show(context)
        }
        Scheduler.scheduleNext(context)
    }
}
