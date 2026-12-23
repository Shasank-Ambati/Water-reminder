package app.waterreminder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class HydrationHistoryTest {

    @Test
    fun parseAndSerializeRoundTrip() {
        val d1 = LocalDate.of(2026, 12, 22)
        val d2 = LocalDate.of(2026, 12, 23)
        val original = mapOf(
            d1 to HydrationHistory.DayRecord(d1, 2000, 2000),
            d2 to HydrationHistory.DayRecord(d2, 1250, 2500),
        )
        val serialized = HydrationHistory.serialize(original)
        val parsed = HydrationHistory.parse(serialized)
        assertEquals(original, parsed)
    }

    @Test
    fun pruneRetainsTenYearsAndDropsOlder() {
        val today = LocalDate.of(2026, 12, 23)
        val exactlyTenYearsAgo = today.minusYears(10)
        val tenYearsAndOneDayAgo = exactlyTenYearsAgo.minusDays(1)

        val records = mapOf(
            tenYearsAndOneDayAgo to HydrationHistory.DayRecord(tenYearsAndOneDayAgo, 1500, 2000),
            exactlyTenYearsAgo to HydrationHistory.DayRecord(exactlyTenYearsAgo, 2000, 2000),
            today to HydrationHistory.DayRecord(today, 500, 2000),
        )

        val pruned = HydrationHistory.prune(records, today)
        assertFalse(pruned.containsKey(tenYearsAndOneDayAgo))
        assertTrue(pruned.containsKey(exactlyTenYearsAgo))
        assertTrue(pruned.containsKey(today))
    }

    @Test
    fun streaksAndYearlySummariesAreAccurate() {
        val today = LocalDate.of(2026, 12, 23)
        var records = emptyMap<LocalDate, HydrationHistory.DayRecord>()

        // 2024: 2-day streak
        records = records + (LocalDate.of(2024, 5, 1) to HydrationHistory.DayRecord(LocalDate.of(2024, 5, 1), 2000, 2000))
        records = records + (LocalDate.of(2024, 5, 2) to HydrationHistory.DayRecord(LocalDate.of(2024, 5, 2), 2250, 2000))

        // 2026: yesterday and day before met goal, today in progress (not yet met)
        records = records + (today.minusDays(2) to HydrationHistory.DayRecord(today.minusDays(2), 2000, 2000))
        records = records + (today.minusDays(1) to HydrationHistory.DayRecord(today.minusDays(1), 2000, 2000))
        records = records + (today to HydrationHistory.DayRecord(today, 500, 2000))

        assertEquals(2, HydrationHistory.currentStreak(records, today))
        assertEquals(2, HydrationHistory.bestStreak(records))

        // Complete today's goal -> streak becomes 3
        val updated = HydrationHistory.addIntake(records, today, 1500, 2000)
        assertEquals(3, HydrationHistory.currentStreak(updated, today))
        assertEquals(3, HydrationHistory.bestStreak(updated))

        val yearly = HydrationHistory.yearlySummaries(updated)
        assertEquals(2, yearly.size)
        assertEquals(2026, yearly[0].year)
        assertEquals(3, yearly[0].daysGoalMet)
        assertEquals(2024, yearly[1].year)
        assertEquals(4250L, yearly[1].totalMl)
    }

    @Test
    fun monthDaysIncludesAllDaysIncludingLeapYear() {
        val feb2024 = HydrationHistory.monthDays(emptyMap(), 2024, 2, 2000)
        val feb2026 = HydrationHistory.monthDays(emptyMap(), 2026, 2, 2000)
        assertEquals(29, feb2024.size)
        assertEquals(28, feb2026.size)
    }

    @Test
    fun setDayIntakeEditsAndRemovesZero() {
        val today = LocalDate.of(2026, 12, 23)
        val yesterday = today.minusDays(1)
        var records = HydrationHistory.setDayIntake(emptyMap(), yesterday, 1500, 2000, today)
        assertEquals(1500, records[yesterday]?.ml)

        records = HydrationHistory.setDayIntake(records, yesterday, 0, 2000, today)
        assertFalse(records.containsKey(yesterday))
    }

    @Test
    fun mergeImportKeepsHigherIntakeAndPrunesOld() {
        val today = LocalDate.of(2026, 12, 23)
        val d1 = today.minusDays(1)
        val tooOld = today.minusYears(11)
        val existing = mapOf(d1 to HydrationHistory.DayRecord(d1, 1000, 2000))
        val imported = mapOf(
            d1 to HydrationHistory.DayRecord(d1, 1750, 2000),
            tooOld to HydrationHistory.DayRecord(tooOld, 2000, 2000),
        )
        val merged = HydrationHistory.mergeImport(existing, imported, today)
        assertEquals(1750, merged[d1]?.ml)
        assertFalse(merged.containsKey(tooOld))
    }
}
