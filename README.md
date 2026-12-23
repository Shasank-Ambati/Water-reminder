# Water Reminder

A tiny, native Android (Kotlin) app that nudges you to drink water and tracks your hydration locally for up to 10 years. Built for personal use, with privacy and security as the point.

## What it does
Organized into two clean tabs (**Hydration** and **Schedule**), with automatic Light and Dark mode and an Android 13+ monochrome themed icon:
- **Reminders & controls**: Turn reminders on/off, preview the exact next reminder time, skip the next reminder, pause until tomorrow, send a test notification, or get a one-tap prompt if exact-alarm permission is disabled.
- **Notification actions**: Log a glass directly from the notification (`Drank 250 ml`) or snooze for 15 minutes (`Snooze 15 min`).
- **Home screen widget & Quick Settings tile**: View today's progress and log a glass from your home screen, or toggle reminders from the Quick Settings shade.
- **Today's hydration & 10-year history**: Quick-log presets (`+100 ml`, `+250 ml`, `+500 ml`, undo), `ml / L` or `fl oz` toggle, adjustable daily goal & glass size, current & best streaks, 7-day bar chart, interactive **monthly calendar heatmap** (tap any day to edit), 10-year yearly breakdown, and **local CSV export/import** via Android's file picker.
- **Active hours & smart rules**: Supports overnight schedules (e.g. 22:00 to 02:00), weekday/weekend schedules (same, custom weekend hours, or paused on weekends), and optional **auto-pause once your daily goal is met**.
- **Spacing**: How far apart regular reminders are (15 minutes to 8 hours, in 15-minute steps).
- **Meals**: Lunch and dinner windows. No regular reminders fire during a meal, and you get a reminder the moment it ends ("Lunch is done. Have a glass of water.").
- **Extra reminders**: Any times you like (e.g. 1:30 PM). They repeat daily, regardless of active hours or meals.
- Reminders survive reboots and app updates.

## Security & privacy design
| Concern | How it's handled |
|---|---|
| Data stored | **Schedule settings and up to 10 years of daily hydration totals** in app-private storage (`SharedPreferences` + `filesDir`). Older records beyond 10 years are pruned automatically. The on/off state is the enabled flag of a system component. |
| Network | **No `INTERNET` permission**, so the app cannot send anything anywhere. No analytics, no ads. |
| Backups | `allowBackup=false` and data-extraction rules exclude everything from cloud backup and device transfer. Manual CSV export/import uses Android's Storage Access Framework with zero storage permissions. |
| Dependencies | **None at runtime** beyond the Android framework: nothing third-party to audit or patch (JUnit 4 is used for local unit tests only). |
| Attack surface | Only the launcher activity, system-bound widget/boot receivers, and Quick Settings tile service are exported. The alarm receiver is not exported and is triggered by an explicit, immutable `PendingIntent`. |
| Permissions | `POST_NOTIFICATIONS` (to remind you), `RECEIVE_BOOT_COMPLETED` (to re-arm after reboot) and exact alarms (`USE_EXACT_ALARM`, so reminders fire at the minute you chose). Nothing else. |
| Release build | R8 minification and resource shrinking; cleartext traffic disabled. |

Defaults on first run: 08:00 to 22:00, every 90 minutes, lunch 13:00 to 13:30, dinner 20:00 to 20:30, 2000 ml daily goal, 250 ml glass size.

## Building & testing
Requires JDK 17, Gradle 8.14+ and the Android SDK (platform 34).

    gradle testDebugUnitTest   # run unit tests
    gradle lintDebug           # run Android lint
    gradle assembleDebug       # quick install for testing
    gradle assembleRelease     # signed release, see below

Or let GitHub build it: push, then download the `water-reminder-apk` artifact from the Actions run.

### Signed release (recommended for daily use)
    keytool -genkeypair -v -keystore release.jks -alias water -keyalg RSA -keysize 4096 -validity 10000
    WR_KEYSTORE=$PWD/release.jks WR_KEYSTORE_PASSWORD=... WR_KEY_ALIAS=water WR_KEY_PASSWORD=... gradle assembleRelease

Keep the keystore private and out of git (it's in `.gitignore`). For CI signing, add repo secrets
`WR_KEYSTORE_BASE64` (`base64 -w0 release.jks`), `WR_KEYSTORE_PASSWORD`, `WR_KEY_ALIAS`, `WR_KEY_PASSWORD`.

## Notes
- Reminders use exact alarms. If you revoke the exact-alarm permission in system settings, the app
  falls back to battery-friendly alarms that can drift a few minutes.
- Force-stopping the app from system settings cancels its alarms; open the app and toggle reminders on again.
