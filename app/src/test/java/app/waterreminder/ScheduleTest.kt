package app.waterreminder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class ScheduleTest {

    private val zone = ZoneId.of("America/Los_Angeles")

    @Test
    fun regularHoursSkipMealsAndFireAfterMeal() {
        val s = Settings(
            start = 8 * 60,
            end = 15 * 60,
            interval = 60,
            lunch = Meal(true, 12 * 60, 13 * 60),
            dinner = Meal(false, 20 * 60, 20 * 60 + 30),
        )
        val triggers = Schedule.dayTriggers(s)
        val minutes = triggers.map { it.minute }

        // 12:00 is inside [12:00, 13:00), so no REGULAR at 12:00.
        // 13:00 is AFTER_LUNCH.
        assertEquals(listOf(8 * 60, 9 * 60, 10 * 60, 11 * 60, 13 * 60, 14 * 60), minutes)
        assertEquals(Kind.AFTER_LUNCH, triggers.first { it.minute == 13 * 60 }.kind)
    }

    @Test
    fun midnightCrossingActiveHoursWork() {
        val s = Settings(
            start = 22 * 60,
            end = 2 * 60,
            interval = 60,
            lunch = Meal(false, 13 * 60, 13 * 60 + 30),
            dinner = Meal(false, 20 * 60, 20 * 60 + 30),
        )
        val triggers = Schedule.dayTriggers(s).map { it.minute }
        // 00:00, 01:00, 22:00, 23:00 sorted by minute of day
        assertEquals(listOf(0, 60, 22 * 60, 23 * 60), triggers)
    }

    @Test
    fun customOverridesRegularAndAfterMeal() {
        val s = Settings(
            start = 8 * 60,
            end = 12 * 60,
            interval = 60,
            lunch = Meal(false, 13 * 60, 13 * 60 + 30),
            dinner = Meal(false, 20 * 60, 20 * 60 + 30),
            custom = listOf(9 * 60),
        )
        val nineAm = Schedule.dayTriggers(s).first { it.minute == 9 * 60 }
        assertEquals(Kind.CUSTOM, nineAm.kind)
    }

    @Test
    fun snoozeTakesPriorityBeforeNextScheduled() {
        val s = Settings(start = 8 * 60, end = 22 * 60, interval = 120)
        val now = ZonedDateTime.of(2026, 12, 23, 10, 5, 0, 0, zone)
        val snooze = now.plusMinutes(15)

        val next = Schedule.next(now, s, pausedUntil = null, snoozeUntil = snooze)
        assertNotNull(next)
        assertEquals(snooze, next!!.first)
        assertEquals(Kind.SNOOZE, next.second)
    }

    @Test
    fun pauseSkipsTriggersUntilResumed() {
        val s = Settings(
            start = 8 * 60,
            end = 18 * 60,
            interval = 60,
            lunch = Meal(false, 13 * 60, 13 * 60 + 30),
            dinner = Meal(false, 20 * 60, 20 * 60 + 30),
        )
        val now = ZonedDateTime.of(2026, 12, 23, 9, 30, 0, 0, zone)
        val pausedUntil = ZonedDateTime.of(2026, 12, 23, 12, 15, 0, 0, zone)

        val next = Schedule.next(now, s, pausedUntil = pausedUntil, snoozeUntil = null)
        assertNotNull(next)
        assertEquals(ZonedDateTime.of(2026, 12, 23, 13, 0, 0, 0, zone), next!!.first)
    }

    @Test
    fun dstSpringForwardStillFindsNextReminder() {
        // 2026-03-08 is US DST spring forward (2:00 AM -> 3:00 AM)
        val s = Settings(
            start = 1 * 60,
            end = 5 * 60,
            interval = 60,
            lunch = Meal(false, 13 * 60, 13 * 60 + 30),
            dinner = Meal(false, 20 * 60, 20 * 60 + 30),
        )
        val now = ZonedDateTime.of(2026, 3, 8, 1, 30, 0, 0, zone)
        val next = Schedule.next(now, s)
        assertNotNull(next)
        assertTrue(next!!.first.isAfter(now))
    }

    @Test
    fun emptyScheduleReturnsNull() {
        val s = Settings(
            start = 8 * 60,
            end = 8 * 60,
            interval = 60,
            lunch = Meal(false, 13 * 60, 13 * 60 + 30),
            dinner = Meal(false, 20 * 60, 20 * 60 + 30),
            custom = emptyList(),
        )
        val now = ZonedDateTime.of(2026, 12, 23, 9, 0, 0, 0, zone)
        assertNull(Schedule.next(now, s))
    }

    @Test
    fun weekendPausedSkipsSaturdayAndSundayAndResumesMonday() {
        val s = Settings(
            start = 8 * 60,
            end = 20 * 60,
            interval = 120,
            lunch = Meal(false, 13 * 60, 13 * 60 + 30),
            dinner = Meal(false, 20 * 60, 20 * 60 + 30),
            weekendMode = WeekendMode.PAUSED,
        )
        // 2026-12-25 is Friday; after 20:00 should skip Sat Dec 26 & Sun Dec 27 -> Mon Dec 28 08:00
        val fridayNight = ZonedDateTime.of(2026, 12, 25, 21, 0, 0, 0, zone)
        val next = Schedule.next(fridayNight, s)
        assertNotNull(next)
        assertEquals(ZonedDateTime.of(2026, 12, 28, 8, 0, 0, 0, zone), next!!.first)
    }

    @Test
    fun weekendCustomHoursApplyOnSaturday() {
        val s = Settings(
            start = 8 * 60,
            end = 18 * 60,
            interval = 60,
            lunch = Meal(false, 13 * 60, 13 * 60 + 30),
            dinner = Meal(false, 20 * 60, 20 * 60 + 30),
            weekendMode = WeekendMode.CUSTOM,
            weekendStart = 10 * 60,
            weekendEnd = 13 * 60,
        )
        val saturdayTriggers = Schedule.dayTriggers(s, java.time.DayOfWeek.SATURDAY).map { it.minute }
        assertEquals(listOf(10 * 60, 11 * 60, 12 * 60), saturdayTriggers)
    }

    @Test
    fun stopWhenGoalReachedSkipsRestOfToday() {
        val s = Settings(
            start = 8 * 60,
            end = 20 * 60,
            interval = 60,
            lunch = Meal(false, 13 * 60, 13 * 60 + 30),
            dinner = Meal(false, 20 * 60, 20 * 60 + 30),
            stopWhenGoalReached = true,
        )
        val wednesdayMorning = ZonedDateTime.of(2026, 12, 23, 10, 30, 0, 0, zone)
        val next = Schedule.next(wednesdayMorning, s, todayGoalMet = true)
        assertNotNull(next)
        assertEquals(ZonedDateTime.of(2026, 12, 24, 8, 0, 0, 0, zone), next!!.first)
    }
}
