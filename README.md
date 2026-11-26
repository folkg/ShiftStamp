# ShiftStamp

An offline-first Android shift calendar app written in Kotlin + Jetpack Compose. ShiftStamp reads and writes shifts directly into Android's system `CalendarProvider`, so shifts work offline and automatically sync through whichever calendar account you pick (Google Calendar, Outlook with calendar sync enabled, DAVx5/CalDAV, or local-only).

## Architecture

- `:core:domain` — Pure Kotlin JVM domain models (`explicitApi()`), schedule math, use cases (including cross-device `CalendarIdentity` restoration), and storage contracts (`ShiftStore`, `CalendarSource`, `ExternalEventSource`, `ShiftTypeRepository`, `SettingsRepository`).
- `:data:local` — Room database (`shift_calendar.db` for shift type templates + JSON backup) and DataStore preferences (`shift_calendar_settings.preferences_pb`), scoped for Android Auto Backup without duplicating calendar events.
- `:data:calendar-provider` — Isolated Android `CalendarContract` adapter encoding compact `[shiftcal:v1 ...]` tags inside `Events.DESCRIPTION` so foreign events stay untouched and shift types auto-reconstruct across installs.
- `:app` — Material 3 Compose UI featuring thumb-zone Stamp Mode, long-press Multi-Select, Day Detail Sheet, Copy Previous Month, Shift Types manager, and Settings.

## Local Build & Verification

```bash
./gradlew verifyAll
./gradlew assembleRelease bundleRelease
```

Signing credentials are read from either `~/.shift-calendar-release/signing.properties` or the `SHIFT_KEYSTORE_*` environment variables.

## Automated Releases (GitHub Actions + Obtainium)

1. Add these 4 repository secrets under **Settings → Secrets and variables → Actions**:
   - `SHIFT_KEYSTORE_BASE64` (`base64 -i ~/.shift-calendar-release/shift-release.jks | tr -d '\n'`)
   - `SHIFT_KEYSTORE_PASSWORD`
   - `SHIFT_KEY_ALIAS`
   - `SHIFT_KEY_PASSWORD`
2. Push a version tag such as `v1.0.0` (or trigger the **Release** workflow manually).
3. GitHub Actions runs `./gradlew verifyAll assembleRelease bundleRelease` and publishes `ShiftStamp-<tag>.apk`, `ShiftStamp-<tag>.aab`, and `sha256sums.txt` to GitHub Releases. Users can track your repository URL in **Obtainium** for automatic APK updates.
