package app.waterreminder

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** Why a reminder fires; only used to pick the notification wording. */
enum class Kind { REGULAR, AFTER_LUNCH, AFTER_DINNER, CUSTOM, SNOOZE }

enum class WeekendMode { SAME, CUSTOM, PAUSED }

/** A meal window, in minutes after midnight. No regular reminders during it; one right after. */
data class Meal(val enabled: Boolean, val start: Int, val end: Int) {
    fun isInside(minute: Int): Boolean {
        if (!enabled) return false
        return if (end >= start) minute in start until end
        else minute >= start || minute < end
    }
}

/** Everything the user can configure. Times are minutes after midnight, local time. */
data class Settings(
    val start: Int = 8 * 60,
    val end: Int = 22 * 60,
    val interval: Int = 90,
    val lunch: Meal = Meal(true, 13 * 60, 13 * 60 + 30),
    val dinner: Meal = Meal(true, 20 * 60, 20 * 60 + 30),
    val custom: List<Int> = emptyList(),
    val goalMl: Int = HydrationHistory.DEFAULT_GOAL_ML,
    val glassMl: Int = HydrationHistory.DEFAULT_GLASS_ML,
    val sipMl: Int = 100,
    val bottleMl: Int = 500,
    val unit: VolumeUnit = VolumeUnit.ML,
    val stopWhenGoalReached: Boolean = false,
    val weekendMode: WeekendMode = WeekendMode.SAME,
    val weekendStart: Int = 9 * 60,
    val weekendEnd: Int = 22 * 60,
    val pausedUntilMillis: Long = 0L,
    val snoozeUntilMillis: Long = 0L,
)

/** Pure scheduling logic: no Android classes, so it is easy to test. */
object Schedule {
    const val MINUTES_PER_DAY = 24 * 60
    const val MIN_INTERVAL = 15
    const val MAX_INTERVAL = 480
    const val INTERVAL_STEP = 15
    const val MAX_CUSTOM = 20
    const val SNOOZE_MINUTES = 15L

    data class Trigger(val minute: Int, val kind: Kind)

    /**
     * All reminders in one day, sorted. Supports overnight hours, weekend overrides,
     * and meal exclusions. On a clash the more specific kind wins.
     */
    fun dayTriggers(s: Settings, dayOfWeek: DayOfWeek = DayOfWeek.MONDAY): List<Trigger> {
        val isWeekend = dayOfWeek == DayOfWeek.SATURDAY || dayOfWeek == DayOfWeek.SUNDAY
        if (isWeekend && s.weekendMode == WeekendMode.PAUSED) {
            return emptyList()
        }

        val activeStart = if (isWeekend && s.weekendMode == WeekendMode.CUSTOM) s.weekendStart else s.start
        val activeEnd = if (isWeekend && s.weekendMode == WeekendMode.CUSTOM) s.weekendEnd else s.end

        val byMinute = sortedMapOf<Int, Kind>()

        if (s.interval > 0 && activeStart != activeEnd) {
            val span = if (activeEnd > activeStart) activeEnd - activeStart else (MINUTES_PER_DAY - activeStart + activeEnd)
            var offset = 0
            while (offset < span) {
                val m = (activeStart + offset) % MINUTES_PER_DAY
                val inMeal = s.lunch.isInside(m) || s.dinner.isInside(m)
                if (!inMeal) byMinute[m] = Kind.REGULAR
                offset += s.interval
            }
        }
        if (s.lunch.enabled) byMinute[s.lunch.end % MINUTES_PER_DAY] = Kind.AFTER_LUNCH
        if (s.dinner.enabled) byMinute[s.dinner.end % MINUTES_PER_DAY] = Kind.AFTER_DINNER
        s.custom.forEach { byMinute[it] = Kind.CUSTOM }

        return byMinute.filterKeys { it in 0 until MINUTES_PER_DAY }.map { Trigger(it.key, it.value) }
    }

    /**
     * The first reminder strictly after [after], respecting pause, snooze, weekend mode,
     * and [todayGoalMet] when [Settings.stopWhenGoalReached] is enabled.
     */
    fun next(
        after: ZonedDateTime,
        s: Settings,
        pausedUntil: ZonedDateTime? = millisToZoned(s.pausedUntilMillis, after.zone),
        snoozeUntil: ZonedDateTime? = millisToZoned(s.snoozeUntilMillis, after.zone),
        todayGoalMet: Boolean = false,
    ): Pair<ZonedDateTime, Kind>? {
        val goalPause = if (s.stopWhenGoalReached && todayGoalMet) {
            after.toLocalDate().plusDays(1).atStartOfDay(after.zone)
        } else null

        val effectivePause = listOfNotNull(pausedUntil, goalPause).maxOrNull()
        val effectiveAfter = if (effectivePause != null && effectivePause.isAfter(after)) effectivePause else after

        val scheduledNext = nextRegular(effectiveAfter, s)
        val validSnooze = snoozeUntil?.takeIf {
            it.isAfter(after) && (effectivePause == null || it.isAfter(effectivePause))
        }

        if (validSnooze != null) {
            if (scheduledNext == null || validSnooze.isBefore(scheduledNext.first)) {
                return validSnooze to Kind.SNOOZE
            }
        }
        return scheduledNext
    }

    private fun nextRegular(after: ZonedDateTime, s: Settings): Pair<ZonedDateTime, Kind>? {
        for (dayOffset in 0L..7L) {
            val date: LocalDate = after.toLocalDate().plusDays(dayOffset)
            val triggers = dayTriggers(s, date.dayOfWeek)
            for (t in triggers) {
                val at = date.atTime(LocalTime.of(t.minute / 60, t.minute % 60)).atZone(after.zone)
                if (at.isAfter(after)) return at to t.kind
            }
        }
        return null
    }

    private fun millisToZoned(millis: Long, zone: ZoneId): ZonedDateTime? =
        if (millis > 0L) Instant.ofEpochMilli(millis).atZone(zone) else null
}
