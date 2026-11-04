package app.waterreminder

/**
 * The whole "configuration" of the app. It lives in code on purpose, so the app
 * has nothing to store. Edit these values and rebuild to change the schedule.
 */
object Config {
    /** Minutes between reminders. */
    const val INTERVAL_MINUTES = 90L

    /** Reminders only fire from this hour (inclusive)... */
    const val START_HOUR = 8

    /** ...until this hour (exclusive), in the phone's local time. */
    const val END_HOUR = 22
}
