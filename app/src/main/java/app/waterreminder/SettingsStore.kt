package app.waterreminder

import android.content.Context

/**
 * Persists the user's schedule, hydration goal, unit preference, and pause/snooze timestamps
 * in app-private storage. Excluded from all backups and never leaves the device.
 */
class SettingsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("schedule", Context.MODE_PRIVATE)

    fun load(): Settings {
        val d = Settings()
        val unitName = prefs.getString("unit", d.unit.name)
        val unit = VolumeUnit.entries.firstOrNull { it.name == unitName } ?: d.unit
        val weekendName = prefs.getString("weekend_mode", d.weekendMode.name)
        val weekendMode = WeekendMode.entries.firstOrNull { it.name == weekendName } ?: d.weekendMode

        return Settings(
            start = prefs.getInt("start", d.start).coerceIn(0, Schedule.MINUTES_PER_DAY - 1),
            end = prefs.getInt("end", d.end).coerceIn(0, Schedule.MINUTES_PER_DAY - 1),
            interval = prefs.getInt("interval", d.interval)
                .coerceIn(Schedule.MIN_INTERVAL, Schedule.MAX_INTERVAL),
            lunch = meal("lunch", d.lunch),
            dinner = meal("dinner", d.dinner),
            custom = (prefs.getString("custom", "") ?: "")
                .split(',').mapNotNull { it.toIntOrNull() }.filter { it in 0 until Schedule.MINUTES_PER_DAY }
                .distinct().sorted().take(Schedule.MAX_CUSTOM),
            goalMl = prefs.getInt("goal_ml", d.goalMl)
                .coerceIn(HydrationHistory.MIN_GOAL_ML, HydrationHistory.MAX_GOAL_ML),
            glassMl = prefs.getInt("glass_ml", d.glassMl)
                .coerceIn(HydrationHistory.MIN_GLASS_ML, HydrationHistory.MAX_GLASS_ML),
            sipMl = prefs.getInt("sip_ml", d.sipMl)
                .coerceIn(HydrationHistory.MIN_GLASS_ML, HydrationHistory.MAX_GLASS_ML),
            bottleMl = prefs.getInt("bottle_ml", d.bottleMl)
                .coerceIn(HydrationHistory.MIN_GLASS_ML, HydrationHistory.MAX_GLASS_ML * 2),
            unit = unit,
            stopWhenGoalReached = prefs.getBoolean("stop_when_goal", d.stopWhenGoalReached),
            weekendMode = weekendMode,
            weekendStart = prefs.getInt("weekend_start", d.weekendStart).coerceIn(0, Schedule.MINUTES_PER_DAY - 1),
            weekendEnd = prefs.getInt("weekend_end", d.weekendEnd).coerceIn(0, Schedule.MINUTES_PER_DAY - 1),
            pausedUntilMillis = prefs.getLong("paused_until", 0L).coerceAtLeast(0L),
            snoozeUntilMillis = prefs.getLong("snooze_until", 0L).coerceAtLeast(0L),
        )
    }

    fun save(s: Settings) {
        prefs.edit()
            .putInt("start", s.start).putInt("end", s.end).putInt("interval", s.interval)
            .putBoolean("lunch_on", s.lunch.enabled).putInt("lunch_start", s.lunch.start).putInt("lunch_end", s.lunch.end)
            .putBoolean("dinner_on", s.dinner.enabled).putInt("dinner_start", s.dinner.start).putInt("dinner_end", s.dinner.end)
            .putString("custom", s.custom.joinToString(","))
            .putInt("goal_ml", s.goalMl)
            .putInt("glass_ml", s.glassMl)
            .putInt("sip_ml", s.sipMl)
            .putInt("bottle_ml", s.bottleMl)
            .putString("unit", s.unit.name)
            .putBoolean("stop_when_goal", s.stopWhenGoalReached)
            .putString("weekend_mode", s.weekendMode.name)
            .putInt("weekend_start", s.weekendStart)
            .putInt("weekend_end", s.weekendEnd)
            .putLong("paused_until", s.pausedUntilMillis)
            .putLong("snooze_until", s.snoozeUntilMillis)
            .apply()
    }

    private fun meal(key: String, d: Meal) = Meal(
        prefs.getBoolean("${key}_on", d.enabled),
        prefs.getInt("${key}_start", d.start).coerceIn(0, Schedule.MINUTES_PER_DAY - 1),
        prefs.getInt("${key}_end", d.end).coerceIn(0, Schedule.MINUTES_PER_DAY - 1),
    )
}
