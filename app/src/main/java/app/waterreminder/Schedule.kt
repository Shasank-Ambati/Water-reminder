package app.waterreminder

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

/** Why a reminder fires; only used to pick the notification wording. */
enum class Kind { REGULAR, AFTER_LUNCH, AFTER_DINNER, CUSTOM }

/** A meal window, in minutes after midnight. No regular reminders during it; one right after. */
data class Meal(val enabled: Boolean, val start: Int, val end: Int)

/** Everything the user can configure. Times are minutes after midnight, local time. */
data class Settings(
    val start: Int = 8 * 60,
    val end: Int = 22 * 60,
    val interval: Int = 90,
    val lunch: Meal = Meal(true, 13 * 60, 13 * 60 + 30),
    val dinner: Meal = Meal(true, 20 * 60, 20 * 60 + 30),
    val custom: List<Int> = emptyList(),
)

/** Pure scheduling logic: no Android classes, so it is easy to test. */
object Schedule {
    const val MIN_INTERVAL = 15
    const val MAX_INTERVAL = 480
    const val INTERVAL_STEP = 15
    const val MAX_CUSTOM = 20

    data class Trigger(val minute: Int, val kind: Kind)

    /** All reminders in one day, sorted. On a clash the more specific kind wins. */
    fun dayTriggers(s: Settings): List<Trigger> {
        val byMinute = sortedMapOf<Int, Kind>()

        if (s.interval > 0) {
            var m = s.start
            while (m < s.end) {
                val inMeal = listOf(s.lunch, s.dinner).any { it.enabled && m >= it.start && m < it.end }
                if (!inMeal) byMinute[m] = Kind.REGULAR
                m += s.interval
            }
        }
        if (s.lunch.enabled) byMinute[s.lunch.end] = Kind.AFTER_LUNCH
        if (s.dinner.enabled) byMinute[s.dinner.end] = Kind.AFTER_DINNER
        s.custom.forEach { byMinute[it] = Kind.CUSTOM }

        return byMinute.filterKeys { it in 0 until 24 * 60 }.map { Trigger(it.key, it.value) }
    }

    /** The first reminder strictly after [after], looking up to two days ahead; null if none. */
    fun next(after: ZonedDateTime, s: Settings): Pair<ZonedDateTime, Kind>? {
        val triggers = dayTriggers(s)
        if (triggers.isEmpty()) return null
        for (dayOffset in 0L..2L) {
            val date: LocalDate = after.toLocalDate().plusDays(dayOffset)
            for (t in triggers) {
                val at = date.atTime(LocalTime.of(t.minute / 60, t.minute % 60)).atZone(after.zone)
                if (at.isAfter(after)) return at to t.kind
            }
        }
        return null
    }
}
