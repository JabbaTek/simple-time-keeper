# Simple Time Keeper

Simple Time Keeper is a local-first Android app for recording timed work or manual activity entries. It stores all entries in a local SQLite database on the device.

## Features

- Start and stop a timer for a new activity.
- Prompt for a description after stopping the timer.
- Save the current date, rounded-up duration in minutes, and description.
- Add manual entries with date, duration, and description.
- View recorded activity by month and year.

## Data storage

The app stores entries in a local SQLite database named `simple_time_keeper.db` with a single table named `time_entries`.

## Build locally

1. Open the project in Android Studio.
2. Allow Android Studio to use its embedded JDK and install an Android SDK if prompted.
3. Sync the Gradle project.
4. Build a debug APK from `Build > Build Bundle(s) / APK(s) > Build APK(s)`.

The generated APK is typically written to `app/build/outputs/apk/debug/app-debug.apk`.

You can copy that APK to an Android phone and install it manually.
