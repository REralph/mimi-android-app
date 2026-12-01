# Mimi — Android

![Kotlin](https://img.shields.io/badge/Kotlin-2.4-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)
![Android](https://img.shields.io/badge/Android-7.0%2B-3DDC84?logo=android&logoColor=white)
![Tests](https://img.shields.io/badge/tests-836%20passing-brightgreen)
![License: MIT](https://img.shields.io/badge/License-MIT-green.svg)

**Mimi** is a personal life-organiser made of two apps I designed and built: this **Android app** and a
[Windows desktop companion](https://github.com/REralph/mimi-desktop) that syncs with it over home Wi-Fi.

On the phone, Mimi keeps:

- **Habits and streaks** on a big month calendar: a streak habit that fills itself in, the habits that break
  it, a year overview and a "life in months" grid.
- **Work shifts** shared by a rota app, with a day-off countdown and "smart days" that move repeating tasks
  onto days off.
- **Tasks, recurring chores and events**, a **gym log** and a **dream journal**.
- **Skin-care and supplements planners** (doses checked against NHS/EFSA upper limits) and a **Vitality**
  card that turns each day into points.
- **Ask Mimi**, an in-app voice assistant for quick questions and ticks (what's left today, the next day off).

## Try it (Android 7.0 or newer)

1. On the phone, download `Mimi-android-1.1.apk` from the [latest release](https://github.com/REralph/mimi-android-app/releases/latest).
2. Open it, and allow your browser or files app to install apps when Android asks.

It is a development build rather than a Play Store release, so Android or Play Protect may warn before
installing. Mimi starts with no data; the [desktop app](https://github.com/REralph/mimi-desktop) can pair with
it over home Wi-Fi.

## Highlights

- **Phone ↔ PC sync with its own secure protocol.** The phone serves a small HTTP API on the home network.
  Requests are signed with **HMAC-SHA256** (timestamp + nonce, so they can't be replayed) and responses are
  encrypted with **AES-256-GCM** using keys derived from a pairing key shared by **QR code**. Edits made on the
  PC arrive as commands the phone validates; edits made while it is away wait in an outbox, and the later
  change wins.
- **Room** database with schema migrations, **WorkManager** for reminders and background work, and a
  **Jetpack Compose** UI with its own neon "glass" look.
- **Plain, tested rules**: the planners, the streak logic and the Vitality points are plain Kotlin covered by
  836 unit tests, and several files are shared byte-for-byte with the desktop app so the two can't drift
  apart.

## Build

Requires the Android SDK (Android Studio) and JDK 17.

```bash
gradlew assembleDebug        # build the APK (app/build/outputs/apk/debug)
gradlew testDebugUnitTest    # run the unit tests
```

The app starts with no data. This public copy uses the application ID `io.github.reralph.mimi`.

## Licence

[MIT](LICENSE) © 2026 Ralph Estrocio
