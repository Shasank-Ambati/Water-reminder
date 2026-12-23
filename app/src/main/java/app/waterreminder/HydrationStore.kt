package app.waterreminder

import android.content.Context
import java.io.File
import java.time.LocalDate

/**
 * Thread-safe, on-device storage for up to 10 years of daily hydration totals.
 * Stored in app-private filesDir, excluded from backups, and never sent over the network.
 */
class HydrationStore(context: Context) {
    private val file = File(context.applicationContext.filesDir, FILE_NAME)

    @Synchronized
    fun load(today: LocalDate = LocalDate.now()): Map<LocalDate, HydrationHistory.DayRecord> {
        if (!file.exists()) return emptyMap()
        val parsed = runCatching { HydrationHistory.parse(file.readText()) }.getOrDefault(emptyMap())
        return HydrationHistory.prune(parsed, today)
    }

    @Synchronized
    fun addIntake(
        deltaMl: Int,
        goalMl: Int,
        today: LocalDate = LocalDate.now(),
    ): Map<LocalDate, HydrationHistory.DayRecord> {
        val next = HydrationHistory.addIntake(load(today), today, deltaMl, goalMl)
        save(next)
        return next
    }

    @Synchronized
    fun setDayIntake(
        date: LocalDate,
        ml: Int,
        goalMl: Int,
        today: LocalDate = LocalDate.now(),
    ): Map<LocalDate, HydrationHistory.DayRecord> {
        val next = HydrationHistory.setDayIntake(load(today), date, ml, goalMl, today)
        save(next)
        return next
    }

    @Synchronized
    fun updateTodayGoal(goalMl: Int, today: LocalDate = LocalDate.now()) {
        val records = load(today).toMutableMap()
        val existing = records[today]
        if (existing != null) {
            records[today] = existing.copy(goalMl = goalMl.coerceIn(HydrationHistory.MIN_GOAL_ML, HydrationHistory.MAX_GOAL_ML))
            save(records)
        }
    }

    @Synchronized
    fun exportCsv(today: LocalDate = LocalDate.now()): String {
        val header = "date,ml,goal_ml"
        val body = HydrationHistory.serialize(load(today))
        return if (body.isEmpty()) "$header\n" else "$header\n$body\n"
    }

    @Synchronized
    fun importCsv(csvText: String, today: LocalDate = LocalDate.now()): Int {
        val imported = HydrationHistory.parse(csvText)
        if (imported.isEmpty()) return 0
        val merged = HydrationHistory.mergeImport(load(today), imported, today)
        save(merged)
        return imported.size
    }

    @Synchronized
    fun clearAll() {
        if (file.exists()) file.delete()
    }

    private fun save(records: Map<LocalDate, HydrationHistory.DayRecord>) {
        val tmp = File(file.parentFile, "$FILE_NAME.tmp")
        tmp.writeText(HydrationHistory.serialize(records))
        if (!tmp.renameTo(file)) {
            file.writeText(HydrationHistory.serialize(records))
            tmp.delete()
        }
    }

    private companion object {
        const val FILE_NAME = "hydration_history_10y.csv"
    }
}
