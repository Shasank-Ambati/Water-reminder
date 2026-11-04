package app.waterreminder

import android.content.Context

/**
 * Persists only the user's schedule preferences, as plain numbers, in app-private storage.
 * It never records anything about what was drunk or when. Excluded from all backups.
 */
class SettingsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("schedule", Context.MODE_PRIVATE)

    fun load(): Settings {
        val d = Settings()
        return Settings(
            start = prefs.getInt("start", d.start),
            end = prefs.getInt("end", d.end),
            interval = prefs.getInt("interval", d.interval)
                .coerceIn(Schedule.MIN_INTERVAL, Schedule.MAX_INTERVAL),
            lunch = meal("lunch", d.lunch),
            dinner = meal("dinner", d.dinner),
            custom = (prefs.getString("custom", "") ?: "")
                .split(',').mapNotNull { it.toIntOrNull() }.filter { it in 0 until 24 * 60 }
                .distinct().sorted().take(Schedule.MAX_CUSTOM),
        )
    }

    fun save(s: Settings) {
        prefs.edit()
            .putInt("start", s.start).putInt("end", s.end).putInt("interval", s.interval)
            .putBoolean("lunch_on", s.lunch.enabled).putInt("lunch_start", s.lunch.start).putInt("lunch_end", s.lunch.end)
            .putBoolean("dinner_on", s.dinner.enabled).putInt("dinner_start", s.dinner.start).putInt("dinner_end", s.dinner.end)
            .putString("custom", s.custom.joinToString(","))
            .apply()
    }

    private fun meal(key: String, d: Meal) = Meal(
        prefs.getBoolean("${key}_on", d.enabled),
        prefs.getInt("${key}_start", d.start),
        prefs.getInt("${key}_end", d.end),
    )
}
