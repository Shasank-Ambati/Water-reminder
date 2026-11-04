package app.waterreminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import java.time.ZonedDateTime

/**
 * Schedules reminders without persisting anything in the app.
 *
 * On/off state is read back from the system itself: the BootReceiver component's
 * enabled flag (kept by PackageManager, not by us). Nothing is written to app storage.
 */
object Scheduler {

    private const val REQUEST_CODE = 1

    /** Pure function so it is easy to reason about: when is the next reminder after [now]? */
    fun nextTrigger(now: ZonedDateTime): ZonedDateTime {
        val candidate = now.plusMinutes(Config.INTERVAL_MINUTES).withSecond(0).withNano(0)
        return when {
            candidate.hour < Config.START_HOUR ->
                candidate.withHour(Config.START_HOUR).withMinute(0)
            candidate.hour >= Config.END_HOUR ->
                candidate.plusDays(1).withHour(Config.START_HOUR).withMinute(0)
            else -> candidate
        }
    }

    fun isWithinActiveHours(now: ZonedDateTime): Boolean =
        now.hour >= Config.START_HOUR && now.hour < Config.END_HOUR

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
        alarmManager(context).cancel(pendingIntent(context))
    }

    fun scheduleNext(context: Context) {
        val at = nextTrigger(ZonedDateTime.now()).toInstant().toEpochMilli()
        // Inexact (battery-friendly, needs no special permission), but fires in Doze too.
        alarmManager(context).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pendingIntent(context))
    }

    private fun pendingIntent(context: Context): PendingIntent {
        // Explicit intent + immutable: no other app can fire or alter it.
        val intent = Intent(context, ReminderReceiver::class.java)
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
