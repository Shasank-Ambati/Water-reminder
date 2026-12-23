package app.waterreminder

import java.time.LocalDate

/**
 * Pure 10-year hydration history logic: no Android classes, so it is easy to unit test.
 * Records are stored as daily totals (ml consumed and the daily goal in effect that day).
 */
object HydrationHistory {
    const val RETENTION_YEARS = 10L
    const val DEFAULT_GOAL_ML = 2000
    const val MIN_GOAL_ML = 500
    const val MAX_GOAL_ML = 6000
    const val GOAL_STEP_ML = 250

    const val DEFAULT_GLASS_ML = 250
    const val MIN_GLASS_ML = 50
    const val MAX_GLASS_ML = 1000
    const val GLASS_STEP_ML = 50

    data class DayRecord(val date: LocalDate, val ml: Int, val goalMl: Int)

    data class YearSummary(
        val year: Int,
        val totalMl: Long,
        val daysLogged: Int,
        val daysGoalMet: Int,
        val avgMl: Int,
    )

    data class LifetimeStats(
        val totalMl: Long,
        val daysLogged: Int,
        val daysGoalMet: Int,
        val currentStreak: Int,
        val bestStreak: Int,
        val avgMl: Int,
    )

    fun parse(text: String): Map<LocalDate, DayRecord> {
        if (text.isBlank()) return emptyMap()
        val result = sortedMapOf<LocalDate, DayRecord>()
        text.lineSequence().forEach { raw ->
            val line = raw.trim()
            if (line.isEmpty()) return@forEach
            val parts = line.split(',')
            if (parts.size < 2) return@forEach
            val date = runCatching { LocalDate.parse(parts[0]) }.getOrNull() ?: return@forEach
            val ml = parts[1].toIntOrNull()?.coerceAtLeast(0) ?: return@forEach
            val goal = parts.getOrNull(2)?.toIntOrNull()?.coerceIn(MIN_GOAL_ML, MAX_GOAL_ML) ?: DEFAULT_GOAL_ML
            result[date] = DayRecord(date, ml, goal)
        }
        return result
    }

    fun serialize(records: Map<LocalDate, DayRecord>): String =
        records.values
            .sortedBy { it.date }
            .joinToString("\n") { "${it.date},${it.ml},${it.goalMl}" }

    fun prune(records: Map<LocalDate, DayRecord>, today: LocalDate): Map<LocalDate, DayRecord> {
        val cutoff = today.minusYears(RETENTION_YEARS)
        return records.filterKeys { !it.isBefore(cutoff) }
    }

    fun addIntake(
        records: Map<LocalDate, DayRecord>,
        today: LocalDate,
        deltaMl: Int,
        goalMl: Int,
    ): Map<LocalDate, DayRecord> {
        val current = records[today]?.ml ?: 0
        val nextMl = (current + deltaMl).coerceAtLeast(0)
        val updated = records.toMutableMap()
        if (nextMl == 0 && today !in records) {
            return prune(updated, today)
        }
        updated[today] = DayRecord(today, nextMl, goalMl.coerceIn(MIN_GOAL_ML, MAX_GOAL_ML))
        return prune(updated, today)
    }

    fun currentStreak(records: Map<LocalDate, DayRecord>, today: LocalDate): Int {
        val todayRec = records[today]
        var cursor = if (todayRec != null && todayRec.ml >= todayRec.goalMl) today else today.minusDays(1)
        var streak = 0
        while (true) {
            val rec = records[cursor] ?: break
            if (rec.ml < rec.goalMl) break
            streak++
            cursor = cursor.minusDays(1)
        }
        return streak
    }

    fun bestStreak(records: Map<LocalDate, DayRecord>): Int {
        var best = 0
        var run = 0
        var prevDate: LocalDate? = null
        records.values.sortedBy { it.date }.forEach { rec ->
            if (rec.ml >= rec.goalMl) {
                run = if (prevDate != null && rec.date == prevDate!!.plusDays(1)) run + 1 else 1
                if (run > best) best = run
                prevDate = rec.date
            } else {
                run = 0
                prevDate = null
            }
        }
        return best
    }

    fun recentDays(
        records: Map<LocalDate, DayRecord>,
        today: LocalDate,
        count: Int = 7,
        defaultGoalMl: Int = DEFAULT_GOAL_ML,
    ): List<DayRecord> {
        if (count <= 0) return emptyList()
        return (count - 1 downTo 0).map { offset ->
            val d = today.minusDays(offset.toLong())
            records[d] ?: DayRecord(d, 0, defaultGoalMl)
        }
    }

    fun yearlySummaries(records: Map<LocalDate, DayRecord>): List<YearSummary> =
        records.values
            .filter { it.ml > 0 }
            .groupBy { it.date.year }
            .entries
            .sortedByDescending { it.key }
            .map { (year, list) ->
                val total = list.sumOf { it.ml.toLong() }
                val days = list.size
                val met = list.count { it.ml >= it.goalMl }
                YearSummary(
                    year = year,
                    totalMl = total,
                    daysLogged = days,
                    daysGoalMet = met,
                    avgMl = if (days > 0) (total / days).toInt() else 0,
                )
            }

    fun lifetimeStats(records: Map<LocalDate, DayRecord>, today: LocalDate): LifetimeStats {
        val logged = records.values.filter { it.ml > 0 }
        val total = logged.sumOf { it.ml.toLong() }
        val days = logged.size
        val met = logged.count { it.ml >= it.goalMl }
        return LifetimeStats(
            totalMl = total,
            daysLogged = days,
            daysGoalMet = met,
            currentStreak = currentStreak(records, today),
            bestStreak = bestStreak(records),
            avgMl = if (days > 0) (total / days).toInt() else 0,
        )
    }

    fun monthDays(
        records: Map<LocalDate, DayRecord>,
        year: Int,
        month: Int,
        defaultGoalMl: Int = DEFAULT_GOAL_ML,
    ): List<DayRecord> {
        val first = LocalDate.of(year, month, 1)
        val length = first.lengthOfMonth()
        return (0 until length).map { offset ->
            val d = first.plusDays(offset.toLong())
            records[d] ?: DayRecord(d, 0, defaultGoalMl)
        }
    }

    fun setDayIntake(
        records: Map<LocalDate, DayRecord>,
        date: LocalDate,
        ml: Int,
        goalMl: Int,
        today: LocalDate,
    ): Map<LocalDate, DayRecord> {
        val clampedMl = ml.coerceAtLeast(0)
        val clampedGoal = goalMl.coerceIn(MIN_GOAL_ML, MAX_GOAL_ML)
        val updated = records.toMutableMap()
        if (clampedMl == 0) {
            updated.remove(date)
        } else {
            updated[date] = DayRecord(date, clampedMl, clampedGoal)
        }
        return prune(updated, today)
    }

    fun mergeImport(
        existing: Map<LocalDate, DayRecord>,
        imported: Map<LocalDate, DayRecord>,
        today: LocalDate,
    ): Map<LocalDate, DayRecord> {
        val merged = existing.toMutableMap()
        imported.forEach { (date, rec) ->
            val prev = merged[date]
            if (prev == null || rec.ml > prev.ml) {
                merged[date] = rec
            }
        }
        return prune(merged, today)
    }
}
