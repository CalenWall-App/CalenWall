# CalenWall

**CalenWall** is an Android (Kotlin + Jetpack Compose) app that turns your weekly schedule into a clean, customizable phone wallpaper synced with your calendars.

---

## How It Works

1. **Calendar Sync Engine (`sync/`)**
   CalenWall collects events for the current week (Monday–Sunday) from any combination of enabled sources:
   - **Offline Mode & Local In-App Calendar** (`PreferencesRepository` + `CalendarsScreen`): Toggle **Offline Mode** to skip all network/cloud calls and run 100% offline. Add, edit, or remove events directly inside the app (or load the sample timetable).
   - **Phone & Google Local Calendars** (`DeviceCalendarSource`): Reads calendars already synced to your Android device via `CalendarContract` (also works offline).
   - **Google Calendar Direct OAuth** (`GoogleCalendarApiSource`): Signs in with Google and fetches events from Google Calendar REST API v3.
   - **iCal (`.ics` / `webcal://`) Feeds** (`IcalUrlSource` + `IcsParser`): Downloads and parses RFC 5545 `.ics` feeds, including `DAILY`, `WEEKLY` (`BYDAY`), `MONTHLY`, and `YEARLY` `RRULE` recurrences.
   - **CalDAV Servers** (`CalDavSource`): Queries CalDAV calendars (Nextcloud, iCloud, Fastmail, Radicale) using `REPORT` (`calendar-query`) with Basic Auth.
   - **KGMA University Schedule** (`KgmaSource`): Fetches streams/faculties, courses, and groups from `kgma.kg/en/student/schedule` with dropdown selection and auto-refresh support.

2. **Wallpaper Renderer (`renderer/ScheduleWallpaperRenderer.kt`)**
   - Queries the device's physical screen dimensions (`WindowManager.maximumWindowMetrics` on Android 11+ / `Display.getRealMetrics` on older versions) so the status bar and navigation bar areas are included.
   - Draws either a solid background color or a user-selected custom wallpaper image (with an adjustable dark dim overlay).
   - Renders the schedule grid (`MON–FRI`, `MON–SAT`, or `MON–SUN`), hour lines, and rounded event boxes (with automatic side-by-side column splitting for overlapping events and distinct styling for break/lunch blocks).
   - Applies a configurable **Schedule Scale (Anti-Crop Margin)** around the center of the canvas so launcher zoom/parallax effects do not crop your schedule.

3. **Wallpaper Application & Background Updates (`renderer/WallpaperApplier.kt`, `sync/WallpaperSyncWorker.kt`)**
   - Applies the rendered bitmap to **Home Screen**, **Lock Screen**, or **Home & Lock** via `WallpaperManager` (only when you confirm, never automatically on first launch).
   - Exports a PNG copy to `Pictures/CalenWall/` on request.
   - Optional **Auto-Update Wallpaper** (`WorkManager`) periodically refreshes your schedule in the background (and respects **Offline Mode** by not requiring network access when enabled).

---

## App Screens

- **Preview**: Live preview matching your device's aspect ratio, target screen selector (`Home & Lock` / `Home Screen` / `Lock Screen`), **Sync Calendars & Set Wallpaper**, **Apply Only**, **Save PNG**, and sync status.
- **Customize**: Background (solid color or custom photo + dim overlay), event & break box colors, box opacity, corner radius, text color, font scale, location/time toggles, editable title/subtitle/footer, days shown, safe top/bottom padding, and anti-crop schedule scale.
- **Calendars**: **Offline Mode** toggle, **Local In-App Calendar** event manager, **Phone & Google Calendars**, **Google Sign-In**, **iCal URLs**, **CalDAV** accounts, and background auto-sync interval (`15m`, `1h`, `6h`, `24h`).

---

## Building from Source

1. Open the project in **Android Studio** (JDK 17, Android SDK 34).
2. Ensure `local.properties` points to your Android SDK (`sdk.dir=...`).
3. Build & run unit tests:
   ```bash
   ./gradlew testDebugUnitTest assembleDebug
   ```
   The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.
