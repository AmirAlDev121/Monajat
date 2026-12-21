# Monajat (مناجات)

Android app that automatically plays a chosen recitation (monajat) before each adhan.
Kotlin + Jetpack Compose, RTL Persian UI, Vazirmatn font, light and dark themes.
Everything stays on the phone: no analytics, no accounts, no paid services.

* Three sections: Fajr, Dhuhr/Asr, Maghrib/Isha, each with its own enable switch, timing, play mode and file list.
* Start time = adhan - (audio duration + gap), gap 0-10 min in 30 s steps. Or a fixed clock time per section.
* Sequential mode: file index comes from the Jalali day of the year, so it is deterministic. Random mode: one seeded pick per day.
* Multiple cities, each with its own URL template (`{year}` or a base ending with `/`). The whole Jalali year is parsed and cached per city and year, so the app works offline.
* Alarms: `AlarmManager.setExactAndAllowWhileIdle` -> foreground media service. Re-armed on boot, app update, clock or timezone change.
* Offline fallback: manual entry of today's three times, or import a JSON file.
* Volume: own 0-100 % slider (Settings and Today). Playback uses the **alarm stream**, so silent/vibrate mode and a low *media* volume
  do not matter. While playing, the phone's alarm volume is raised to maximum and the slider is applied as player gain; the user's
  alarm volume is restored afterwards (also on the next launch if the app was killed mid-playback).
  Limit: Do Not Disturb set to "Total silence" (or with alarms blocked) silences every app; nothing can bypass that without special system access.
* Fetch diagnostics: when a download or parse fails, Settings shows the exact URL, HTTP status, content type and the first 200 characters of the response.

`docs/monajat-mockup.html` is the approved UI mockup.

The parser is tested against `app/src/test/resources/zabol_1405_real.html`, the real table section of https://irangaah.ir/azan/zabol/1405
(one `<tbody id="yearBody">`, a `<tr class="azan-month-row">` per month, rows `<td>۱ فروردین</td>` + five times).

## Push to GitHub and build the APK

```bash
cd monajat
git init
git add .
git commit -m "Initial Monajat project"
git branch -M main
git remote add origin https://github.com/<you>/monajat.git
git push -u origin main
```

Every push, pull request and manual run (Actions -> "Build Android APK" -> Run workflow) builds a debug APK.
No keystore is needed: debug builds are signed with the automatic debug key.

### Download the APK
1. GitHub -> **Actions** -> open the latest run.
2. Scroll to **Artifacts** -> download **app-debug-apk** (a zip containing `app-debug.apk`).
3. A second artifact, **unit-test-report**, holds the test results.

### Install on the phone
1. Copy `app-debug.apk` to the phone.
2. Open it. When asked, allow "Install unknown apps" for the app you opened it with (Files, Chrome, ...).
3. Install and open **مناجات**.

### Optional: signed release APK
Add these repository secrets and the workflow also builds `app-release-apk`; without them that step is skipped.

| Secret | Value |
|---|---|
| `ANDROID_KEYSTORE_BASE64` | `base64 -w0 my-release.jks` |
| `ANDROID_KEYSTORE_PASSWORD` | keystore password |
| `ANDROID_KEY_ALIAS` | key alias |
| `ANDROID_KEY_PASSWORD` | key password |

## Permissions

| Permission | Why | What to do |
|---|---|---|
| Notifications (Android 13+) | The playback foreground service shows a notification with a Stop button | Tap "اجازه" in Settings -> Permissions |
| Exact alarms (Android 12/12L ask the user; 13+ granted automatically) | Start playback at the exact second | Tap "اجازه" if shown; without it alarms can be a few minutes late |
| Battery optimisation | Some vendors (Xiaomi, Huawei, Samsung, Oppo) kill background apps | Tap "تنظیم" and set Monajat to "Unrestricted"/"Not optimised" |
| Internet | Fetch the adhan table once per city and year | Only used for that |

Audio files are chosen with the system file picker; the app keeps read access to exactly those files.

## Adhan data

City addresses may be written in any of these forms; the app stores the clean `{year}` form and never duplicates the year:

| You type | Used for 1405 | Used for 1406 | Stored as |
|---|---|---|---|
| `https://irangaah.ir/azan/zabol/{year}` | `.../zabol/1405` | `.../zabol/1406` | same |
| `https://irangaah.ir/azan/zabol/` or `.../zabol` | `.../zabol/1405` | `.../zabol/1406` | `.../zabol/{year}` |
| `https://irangaah.ir/azan/zabol/1405` | `.../zabol/1405` | `.../zabol/1406` | `.../zabol/{year}` |

A trailing Jalali year (1300-1499) is replaced, other numbers stay part of the path. Older saved cities are migrated on first launch.

The Today and Settings screens share one status: times come from a manual entry for today, or from the cached year, or are
shown as "ناموجود" (no placeholder times are ever displayed).

Default city: Zabol, `https://irangaah.ir/azan/zabol/{year}`.
The parser does not depend on tag names: it flattens the page to text and looks for rows of five `HH:MM` values
(Fajr, sunrise, Dhuhr, sunset, Maghrib), taking the day and month from the cell (`۱ فروردین`) or the last month header.
At least 28 parsed days are required before a page is accepted and cached.

JSON import/cache format (times are minutes after midnight, `sunrise`/`sunset` optional):

```json
{ "year": 1405,
  "days": [ {"m":1,"d":1,"fajr":248,"sunrise":327,"dhuhr":691,"sunset":1056,"maghrib":1073} ] }
```

## Versions

Gradle 8.9 (wrapper), Android Gradle Plugin 8.7.3, Kotlin 2.0.21 (with the Compose compiler plugin), Compose BOM 2024.10.01,
compileSdk/targetSdk 35, minSdk 26, JDK 17. All are on Google Maven / Maven Central and run on `ubuntu-latest`.

## Tests

`./gradlew testDebugUnitTest` - Jalali conversion, parser samples, URL handling, planner (start time, sequential, random), JSON round trips.
