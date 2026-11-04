package app.waterreminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Fired by our own alarm only (not exported). Shows the reminder and books the next one. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // Reminders switched off in the meantime: do nothing and don't reschedule.
        if (!Scheduler.isEnabled(context)) return
        val kind = Kind.entries.getOrElse(intent.getIntExtra(Scheduler.EXTRA_KIND, 0)) { Kind.REGULAR }
        Notifier.show(context, kind)
        Scheduler.scheduleNext(context)
    }
}
