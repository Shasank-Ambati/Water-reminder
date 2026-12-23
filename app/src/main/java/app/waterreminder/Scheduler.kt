package app.waterreminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import java.time.LocalDate
import java.time.ZoneId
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

    fun canScheduleExactAlarms(context: Context): Boolean =
        Build.VERSION.SDK_INT < 31 || alarmManager(context).canScheduleExactAlarms()

    fun enable(context: Context) {
        setBootReceiverEnabled(context, true)
        scheduleNext(context)
    }

    fun disable(context: Context) {
        setBootReceiverEnabled(context, false)
        val store = SettingsStore(context)
        val s = store.load()
        if (s.pausedUntilMillis != 0L || s.snoozeUntilMillis != 0L) {
            store.save(s.copy(pausedUntilMillis = 0L, snoozeUntilMillis = 0L))
        }
        alarmManager(context).cancel(pendingIntent(context, Kind.REGULAR))
    }

    fun snooze(context: Context) {
        if (!isEnabled(context)) return
        val store = SettingsStore(context)
        val snoozeAt = System.currentTimeMillis() + Schedule.SNOOZE_MINUTES * 60_000L
        store.save(store.load().copy(snoozeUntilMillis = snoozeAt))
        scheduleNext(context)
    }

    fun skipNext(context: Context) {
        if (!isEnabled(context)) return
        val store = SettingsStore(context)
        val s = store.load()
        val goalMet = isTodayGoalMet(context, s)
        val next = Schedule.next(ZonedDateTime.now().plusSeconds(5), s, todayGoalMet = goalMet) ?: return
        val skipUntil = next.first.toInstant().toEpochMilli()
        store.save(s.copy(pausedUntilMillis = skipUntil, snoozeUntilMillis = 0L))
        scheduleNext(context)
    }

    fun pauseUntilTomorrow(context: Context) {
        if (!isEnabled(context)) return
        val store = SettingsStore(context)
        val tomorrowStart = LocalDate.now().plusDays(1)
            .atStartOfDay(ZoneId.systemDefault())
            .toInstant().toEpochMilli()
        store.save(store.load().copy(pausedUntilMillis = tomorrowStart, snoozeUntilMillis = 0L))
        scheduleNext(context)
    }

    fun resume(context: Context) {
        val store = SettingsStore(context)
        store.save(store.load().copy(pausedUntilMillis = 0L, snoozeUntilMillis = 0L))
        if (isEnabled(context)) scheduleNext(context)
    }

    fun nextScheduled(context: Context): Pair<ZonedDateTime, Kind>? {
        if (!isEnabled(context)) return null
        val s = SettingsStore(context).load()
        return Schedule.next(ZonedDateTime.now(), s, todayGoalMet = isTodayGoalMet(context, s))
    }

    /** Books the single next reminder (replacing any earlier one), or none if nothing is configured. */
    fun scheduleNext(context: Context) {
        val am = alarmManager(context)
        val store = SettingsStore(context)
        var s = store.load()
        val nowMillis = System.currentTimeMillis()

        // Clean up expired pause/snooze timestamps.
        val cleanedPause = if (s.pausedUntilMillis > 0L && s.pausedUntilMillis <= nowMillis) 0L else s.pausedUntilMillis
        val cleanedSnooze = if (s.snoozeUntilMillis > 0L && s.snoozeUntilMillis <= nowMillis) 0L else s.snoozeUntilMillis
        if (cleanedPause != s.pausedUntilMillis || cleanedSnooze != s.snoozeUntilMillis) {
            s = s.copy(pausedUntilMillis = cleanedPause, snoozeUntilMillis = cleanedSnooze)
            store.save(s)
        }

        val goalMet = isTodayGoalMet(context, s)
        // +30s so an alarm that fires a moment early cannot pick the same reminder again.
        val next = Schedule.next(ZonedDateTime.now().plusSeconds(30), s, todayGoalMet = goalMet)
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

    private fun isTodayGoalMet(context: Context, s: Settings): Boolean {
        if (!s.stopWhenGoalReached) return false
        val today = LocalDate.now()
        val todayMl = HydrationStore(context).load(today)[today]?.ml ?: 0
        return todayMl >= s.goalMl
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
