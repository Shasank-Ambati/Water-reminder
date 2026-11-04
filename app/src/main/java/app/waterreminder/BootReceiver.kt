package app.waterreminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Alarms are wiped on reboot and app update, so re-book. This receiver is exported
 * (the system must reach it) but is only *enabled* while the user has reminders on,
 * and it ignores any action other than the two system broadcasts it expects.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> Scheduler.scheduleNext(context)
        }
    }
}
