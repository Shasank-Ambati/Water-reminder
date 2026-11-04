# Water Reminder

A tiny, native Android (Kotlin) app that nudges you to drink water. Built for personal use,
with privacy and security as the point.

## What it does
- One screen, one button: turn reminders on or off.
- While on, posts a notification every 90 minutes between 08:00 and 22:00 (local time).
- Survives reboots and app updates.

## Security & privacy design
| Concern | How it's handled |
|---|---|
| Data stored | **None.** No database, SharedPreferences, files, logs or history. The schedule is constants in `Config.kt`; the on/off state is the enabled flag of a system component. |
| Network | **No `INTERNET` permission**, so the app cannot send anything anywhere. No analytics, no ads. |
| Backups | `allowBackup=false` and data-extraction rules exclude everything from cloud backup and device transfer. |
| Dependencies | **None** beyond the Android framework: nothing third-party to audit or patch. |
| Attack surface | Only the launcher activity is exported. The alarm receiver is not exported and is triggered by an explicit, immutable `PendingIntent`. The boot receiver is only enabled while reminders are on and ignores any action but the two system broadcasts. |
| Permissions | `POST_NOTIFICATIONS` (to remind you) and `RECEIVE_BOOT_COMPLETED` (to re-arm after reboot). Nothing else. |
| Release build | R8 minification and resource shrinking; cleartext traffic disabled. |

## Changing the schedule
Edit `app/src/main/java/app/waterreminder/Config.kt` (`INTERVAL_MINUTES`, `START_HOUR`, `END_HOUR`) and rebuild.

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
- Reminders use inexact alarms (`setAndAllowWhileIdle`), so they can drift a few minutes for battery
  savings, and need no exact-alarm permission.
- Force-stopping the app from system settings cancels its alarms; open the app and toggle reminders on again.
