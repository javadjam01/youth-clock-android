# Youth Clock

An ultra-lightweight, privacy-first Android app and home-screen widget that counts down the time remaining in your youth — from the start age you choose to the end age you choose.

<p align="center">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" width="220" alt="Youth Clock total weeks mode" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.png" width="220" alt="Youth Clock years and days mode" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4.png" width="220" alt="Youth Clock live 4x1 home-screen widget" />
</p>

## Features

- **Custom youth range**: Set your date of birth, the age youth starts, and the age youth ends. Handles before-youth, in-youth, and after-youth states cleanly, including leap-day birthdays.
- **Battery-style percentage capsule**: Rounded battery gauge with split-color percentage text so digits remain sharp across the fill boundary in both light and dark modes.
- **Prominent ticking clock**: Bold `HH:MM:SS` countdown paired with calmer `years/days` (`7y 232d`).
- **Total weeks toggle**: Switch immediately between `years + days` (e.g., `7y 232d`) and `total weeks + days` (e.g., `398w 3d`) across both the app and widget.
- **End-of-day color cue**: Only the `HH:MM:SS` time portion (and a subtle battery border tint) shifts to soft warm amber in the last 2 hours (`22:00–23:30`) and soft coral in the last 30 minutes (`23:30–00:00`).
- **Resizable ticking home-screen widget**: Uses Android's native `Chronometer` ticking down to local midnight inside your launcher, scales proportionally when stretched wider, automatically switches to a stacked 2-row layout when stretched to 2+ rows tall, and enforces minimum bounds (`250dp × 56dp`) to prevent distortion.
- **System DayNight & Material You**: Adapts automatically to light/dark themes and dynamic colors on Android 12+ (with calm fallback colors on Android 8–11).

## Lightweight & Privacy-First

- **~36 KB release APK** (R8 + resource shrunk, **0** `.so` native libraries, **0** AndroidX / Compose / Glance / third-party runtime dependencies).
- **Zero network access**: No `INTERNET` permission, no ads, no analytics, no accounts, no cloud sync. Everything stays in ~100 bytes of local `SharedPreferences`.
- **Single normal permission**: `android.permission.RECEIVE_BOOT_COMPLETED` (reschedules the widget refresh alarm after reboot).
- **Minimal battery footprint**: No foreground service, no wake locks, and `updatePeriodMillis="0"`. When closed, the app process uses **0 MB RAM** while the widget ticks natively in the launcher. At most 3 inexact `AlarmManager.RTC` transitions fire per day (`22:00`, `23:30`, `00:00:01`), never waking a sleeping CPU, and the alarm is cancelled automatically when no widget is placed.
- **Minimum Android version**: Android 8.0 (API 26), compiled and targeted against Android 16 (API 36).

## Building from Source

Requirements: JDK 17+ and Android SDK Platform 36 (`ANDROID_HOME` or `local.properties` with `sdk.dir=...`).

```bash
./gradlew testDebugUnitTest assembleRelease
```

The unsigned R8-shrunk APK is written to `app/build/outputs/apk/release/app-release-unsigned.apk`.

## License

Licensed under the [GNU General Public License v3.0 or later](LICENSE) (`GPL-3.0-or-later`).
