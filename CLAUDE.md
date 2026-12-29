# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

Dinam (formerly Dayflow) is a free, offline Android app for routines, habits, water, medicine reminders and tasks. One developer, on Google Play as `com.dinam.app`.

## Stack

Kotlin, Jetpack Compose (Material 3), Navigation 3, Room, DataStore, WorkManager, Glance. AGP 9 (built-in Kotlin, no separate Android Kotlin plugin), JDK 17, compileSdk 37.1, targetSdk 36, minSdk 31. Dependency versions are written directly in `app/build.gradle.kts`; there is no version catalog.

## Commands

```bash
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk && adb shell am start -n com.dinam.app/.MainActivity
./gradlew testDebugUnitTest
./gradlew testDebugUnitTest --tests 'com.dinam.app.UtilTest'      # one class
./gradlew lintDebug
./gradlew assembleRelease -x publishReleaseApk                    # R8 build, leaves the root APKs alone
./gradlew bundleRelease                                           # Play bundle, needs keystore.properties
```

Device tests, on an emulator only (set `ANDROID_SERIAL` when several devices are connected):

```bash
./gradlew connectedDebugAndroidTest
# one class, without Gradle uninstalling the app and its data afterwards:
./gradlew assembleDebug assembleDebugAndroidTest
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w -e class com.dinam.app.A11yTest com.dinam.app.test/com.dinam.app.DinamTestRunner
```

CI (`.github/workflows/ci.yml`) runs the build, unit tests, lint and device tests (API 34) on every push and pull request.

## Architecture

Single `:app` module; `:baselineprofile` only generates the start-up profile.

- `rules/`: pure Kotlin decisions (what is planned today, streaks, day kinds, sleep and work hours), unit-tested on the JVM. `rules.todayPlan` is shared by the Today screen, widgets and reminders so that they agree.
- `data/`: `Repo` is the storage core. `HabitRepo`, `TaskRepo`, `RoutineRepo`, `MedicineRepo`, `WaterRepo`, `DayRepo` and `SettingsRepo` hold the operations.
- `notify/`: `Planner` works out a day's reminders and `Scheduler` decides when passes run.
- `ui/`: one `Vm` for all screens; navigation is a plain back-stack list the app owns (`ui/nav`). The `Df*` components and tokens are in `ui/design`.
- `ui/guide/`: the new-user guide after the Welcome: Quick tour, Get started card, tips. `rules/Guide.kt` decides what shows.
- `widget/`: Today and Routines use Glance; Water uses plain RemoteViews so its + button redraws at once.

**Write path:** UI actions run through `vm.act { }`, on an app-wide scope so a save survives the screen closing. Repositories write, then call `Repo.touch()`, which refreshes widgets and re-plans reminders in one debounced background job through the `SideEffects` interface. Receivers, workers and widget actions must call `Repo.settle()` before they return, or Android can stop the process with the refresh pending. The one exception is the Water widget's + button, which queues `runAfterTap` instead so that quick taps don't wait for each other.

**Reminders:** a 15-minute WorkManager pass is the safety net, plus a one-off pass at the next reminder and an optional exact alarm for medicine. Each reminder has a stable key (`kind:id:date:time`) recorded in `notified`, so it posts once.

## Data storage

- Room database `dinam.db`; schema JSONs in `app/schemas` are committed. For any schema change: bump `version`, add a `Migration`, commit the new JSON and add a `MigrationTest`. The steps are at the top of `data/Migrations.kt`. Also raise `DB_VERSION` in `BackupRepo`. There is no destructive fallback, on purpose.
- Settings are in DataStore (`dinam_settings`).
- Write habits, routines and tasks through `Repo.dao` (a `HistoryDao`), which keeps the old plan in `plan_versions` so past days don't change. For medicine, use `MedicineRepo`.
- Export is a zip of `manifest.json`, the database and `settings.json`. Old `dayflow-backup` files must still import.
- Android phone backup is on: `DinamBackupAgent` and `res/xml/data_extraction_rules.xml`.

## Versioning and release

- `versionName` and `versionCode` are only in `app/build.gradle.kts`; the About screen reads `BuildConfig`. Change them only when asked, and always raise `versionCode`.
- Play has 1.0.1 (code 9) in testing; 1.0.2 (code 10) was prepared next. The 1.1.x numbers and the `release/1.1.0` branch name come from development builds, not Play versions.
- `assembleRelease` normally ends with `publishReleaseApk`: it moves root APKs to `apk/` and copies the new one to the root as `Dinam-v<version>.apk`.
- Without `keystore.properties` (git-ignored), release APKs use the debug key and `bundleRelease` stops. A Play install and a debug-signed build can't update each other.
- The privacy policy is the `gh-pages` branch (`privacy/index.html`). If data use or permissions change, update it, the in-app text (`ab_privacy_text`) and the Play forms together.

## Gotchas

- Use the app clock (`nowMs()`, `nowLocal()`, `routineDay()`) instead of the system clock: tests fix the time through `AppClock`.
- The app day ends at midnight (`ROUTINE_DAY_ENDS_AT_HOUR = 0`). Days are stored as `yyyy-MM-dd` text, times as `HH:mm` or minutes since midnight.
- Routines are called "moments" in the database (`moments`, `moment_items`, `moment_runs`, `momentId`).
- Built-in rows are looked up by fixed ids and keys: habit `water`, routine `mkey` values `wake` and `sleep`.
- Device tests use an in-memory database and a separate settings file (`DinamTestRunner`), and queued WorkManager passes do nothing in them.
- Widget buttons can work in debug and fail in release: R8 needs the keep rules in `app/proguard-rules.pro`. Check them on a release build.
- The guide is only for people with `guide_from` set (set by the first finished Welcome, for 14 days). Erase everything turns it off for good, and an import never changes it. The tour scrolls to list item numbers (`TourScroll` in `TodayScreen.kt`): change them when Today's items move.
- Don't add the `INTERNET` permission: "offline" is a store and privacy promise.
- A new setting that affects reminders or widgets must be added to `Prefs.planned()` in `DinamApp.kt`, or changing it won't re-plan them.
- `docs/` is git-ignored: it holds local plans, the Play listing and the form answers.
