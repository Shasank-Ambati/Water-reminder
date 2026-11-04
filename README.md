# Water Reminder

A tiny, native Android (Kotlin) app that nudges you to drink water. Built for personal use,
with privacy and security as the point.

## What it does
Everything is set on the one screen:
- **Active hours**: when regular reminders start and stop.
- **Spacing**: how far apart regular reminders are (15 minutes to 8 hours, in 15-minute steps).
- **Meals**: lunch and dinner windows. No regular reminders fire during a meal, and you get a
  reminder the moment it ends ("Lunch is done. Have a glass of water.").
- **Extra reminders**: any times you like (e.g. 1:30 PM). They repeat daily, regardless of active hours or meals.
- Reminders survive reboots and app updates.

## Security & privacy design
| Concern | How it's handled |
|---|---|
| Data stored | **Only your schedule settings** (a handful of numbers: hours, spacing, meal times, extra times) in app-private storage. No history, no record of what you drink or when, no logs, no account. The on/off state is the enabled flag of a system component. |
| Network | **No `INTERNET` permission**, so the app cannot send anything anywhere. No analytics, no ads. |
| Backups | `allowBackup=false` and data-extraction rules exclude everything from cloud backup and device transfer. |
| Dependencies | **None** beyond the Android framework: nothing third-party to audit or patch. |
| Attack surface | Only the launcher activity is exported. The alarm receiver is not exported and is triggered by an explicit, immutable `PendingIntent`. The boot receiver is only enabled while reminders are on and ignores any action but the two system broadcasts. |
| Permissions | `POST_NOTIFICATIONS` (to remind you), `RECEIVE_BOOT_COMPLETED` (to re-arm after reboot) and exact alarms (`USE_EXACT_ALARM`, so reminders fire at the minute you chose). Nothing else. |
| Release build | R8 minification and resource shrinking; cleartext traffic disabled. |

Defaults on first run: 08:00 to 22:00, every 90 minutes, lunch 13:00 to 13:30, dinner 20:00 to 20:30.

## Building
Requires JDK 17, Gradle 8.14+ and the Android SDK (platform 34).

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
