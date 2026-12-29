<p align="center">
  <img src=".github/images/logo.png" alt="Dinam logo" width="120">
</p>

<h1 align="center">Dinam: Daily Routine &amp; Habits</h1>

<p align="center">
  Your day, one routine at a time.<br>
  A private, offline Android app for routines, habits, water, medicine reminders and tasks.
</p>

<p align="center">
  <a href="https://github.com/Jaganath-MSJ/Dinam/actions/workflows/ci.yml"><img src="https://github.com/Jaganath-MSJ/Dinam/actions/workflows/ci.yml/badge.svg?branch=main" alt="CI status"></a>
  <img src="https://img.shields.io/badge/Android-12%2B-3DDC84" alt="Android 12 or later">
  <img src="https://img.shields.io/badge/license-All%20rights%20reserved-lightgrey" alt="All rights reserved">
</p>

*Dinam* means "day" or "daily" in Tamil, Malayalam, Telugu and Kannada.

> **Status:** in closed testing on Google Play. The public store page isn't open yet.

## Screenshots

| Today | Routine | Water, medicine, habits |
|:---:|:---:|:---:|
| <img src=".github/images/today.png" alt="Today screen with the day arc, the next routine and water" width="240"> | <img src=".github/images/routine.png" alt="A running Before office routine with its checklist" width="240"> | <img src=".github/images/water-medicine-habits.png" alt="Water, a medicine dose and habits on Today" width="240"> |
| **Habit history** | **Plan** | **Progress** |
| <img src=".github/images/habit.png" alt="Streak and history of a Morning walk habit" width="240"> | <img src=".github/images/plan.png" alt="Tasks for the week" width="240"> | <img src=".github/images/progress.png" alt="Weekly progress and water charts" width="240"> |

## Features

- **Today:** your day from wake-up to bedtime, what's up next and how much is done.
- **Routines:** checklists for moments that repeat, such as "Before office". Steps can have times, and a running routine stays on the lock screen.
- **Habits:** tick or count them, choose the days, set a reminder and follow your streak.
- **Water:** a daily goal, your own glass size, and reminders that stop when you reach the goal.
- **Medicine:** dose reminders with Taken and Snooze, and optional exact alarms.
- **Tasks:** dates, times, repeats and checklists.
- **Morning briefing and evening wrap-up:** see what's planned, then tick or move what's left.
- **Progress:** by day, week or month, with sleep and work hours worked out from your routines. You can still fix yesterday.
- **Kinds of day (optional):** choose which routines and habits are on for an office day, a holiday and so on.
- **Widgets and shortcuts:** Today, Water and Routines widgets, plus app-icon shortcuts.
- **Backup:** export to and import from a file. Android's own phone backup can be turned on or off.
- **Look:** light, dark, or the same as your phone.

## Privacy

Dinam has no account, no ads and no analytics, and it doesn't ask for the internet permission. Your data stays on your phone unless you export it or use Android's phone backup. See [PRIVACY.md](PRIVACY.md).

Dinam is not a medical device and does not diagnose, treat, cure, or prevent any medical condition. Ask a doctor or other healthcare professional for medical advice, diagnosis or treatment.

## Built with

| Area | Used |
|---|---|
| Language | Kotlin, coroutines |
| UI | Jetpack Compose, Material 3, Navigation 3 |
| Data | Room, DataStore |
| Reminders | WorkManager, AlarmManager |
| Widgets | Glance, RemoteViews |
| Quality | JUnit, Compose UI tests, Android Lint, GitHub Actions, baseline profile |

Minimum Android version: 12 (API 31). Target: Android 16 (API 36).

## Build and test

You need **JDK 17** and the **Android SDK Platform 37.1**.

```bash
git clone https://github.com/Jaganath-MSJ/Dinam.git
cd Dinam
./gradlew assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/`.

| Task | Command |
|---|---|
| Unit tests | `./gradlew testDebugUnitTest` |
| Lint | `./gradlew lintDebug` |
| Device tests | `./gradlew connectedDebugAndroidTest` |

Run the device tests on an emulator, not on a phone where you use Dinam: Gradle can uninstall the app, and its data, when they finish.

Release builds use the debug key unless a git-ignored `keystore.properties` file provides an upload key. The top of [`app/build.gradle.kts`](app/build.gradle.kts) shows its format.

## Project structure

```
app/src/main/java/com/dinam/app/
├── data/       Room database, migrations, settings, repositories, backup
├── rules/      Plain Kotlin rules: streaks, day kinds, sleep and work hours
├── notify/     Reminder planning, scheduling and notifications
├── ui/         Compose screens, design system, navigation, icons
└── widget/     Home screen widgets and app-icon shortcuts
app/schemas/      Room schema history, used by the migration tests
baselineprofile/  Generates the baseline profile and measures start-up
```

## Feedback and security

- **Bugs and ideas:** [open an issue](https://github.com/Jaganath-MSJ/Dinam/issues/new/choose), or use Settings › About › Send feedback in the app.
- **Security problems:** please report them privately, as described in [SECURITY.md](SECURITY.md).
- **Changes in each version:** [CHANGELOG.md](CHANGELOG.md).

## Licence

Copyright © 2026 Jaganath-MSJ. All rights reserved. You can read the code here, but you can't reuse or redistribute it without permission. See [LICENSE](LICENSE).

The bundled fonts and open-source libraries keep their own licences. The font licences are in [`app/src/main/assets/licenses`](app/src/main/assets/licenses).
