package app.waterreminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import java.time.ZonedDateTime

/**
 * Books the next reminder with AlarmManager. The on/off state is read back from the system
 * itself: the BootReceiver component's enabled flag (kept by PackageManager, not by us).
 */
object Scheduler {

    private const val REQUEST_CODE = 1
    const val EXTRA_KIND = "kind"

    fun isEnabled(context: Context): Boolean {
        val state = context.packageManager.getComponentEnabledSetting(bootComponent(context))
        return state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
    }

    fun enable(context: Context) {
        setBootReceiverEnabled(context, true)
        scheduleNext(context)
    }

    fun disable(context: Context) {
        setBootReceiverEnabled(context, false)
        alarmManager(context).cancel(pendingIntent(context, Kind.REGULAR))
    }

    /** Books the single next reminder (replacing any earlier one), or none if nothing is configured. */
    fun scheduleNext(context: Context) {
        val am = alarmManager(context)
        // +30s so an alarm that fires a moment early cannot pick the same reminder again.
        val next = Schedule.next(ZonedDateTime.now().plusSeconds(30), SettingsStore(context).load())
        if (next == null) {
            am.cancel(pendingIntent(context, Kind.REGULAR))
            return
        }
        val (at, kind) = next
        val millis = at.toInstant().toEpochMilli()
        val pi = pendingIntent(context, kind)
        // Exact, so "1:30 PM" means 1:30 PM. Falls back to inexact if the user revoked the permission.
        if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pi)
        } else {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pi)
        }
    }

    private fun pendingIntent(context: Context, kind: Kind): PendingIntent {
        // Explicit intent + immutable: no other app can fire or alter it. The extra only picks wording.
        val intent = Intent(context, ReminderReceiver::class.java).putExtra(EXTRA_KIND, kind.ordinal)
        return PendingIntent.getBroadcast(
            context, REQUEST_CODE, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun setBootReceiverEnabled(context: Context, enabled: Boolean) {
        val state = if (enabled) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        context.packageManager.setComponentEnabledSetting(
            bootComponent(context), state, PackageManager.DONT_KILL_APP,
        )
    }

    private fun bootComponent(context: Context) = ComponentName(context, BootReceiver::class.java)

    private fun alarmManager(context: Context) =
        context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
}
