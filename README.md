# isekai-darudere-app

[![Status: Under Construction](https://img.shields.io/badge/Status-Under%20Construction-F59E0B?style=for-the-badge)](#ci--apk-releases)
[![Java: 17](https://img.shields.io/badge/Java-17-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)](#tech-stack--requirements)
[![Platform: Android](https://img.shields.io/badge/Android-API%2024%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white)](#tech-stack--requirements)
[![Data Source: GitHub Releases](https://img.shields.io/badge/Releases-Airless--KV%2Fisekai--darudere-181717?style=for-the-badge&logo=github&logoColor=white)](#features)
[![Primary Tracker: MyAnimeList](https://img.shields.io/badge/Tracker-MyAnimeList%20%2F%20AniList-2E51A2?style=for-the-badge&logo=myanimelist&logoColor=white)](#features)

> [!WARNING]
> **🚧 UNDER CONSTRUCTION — WORK IN PROGRESS 🚧**
>
> The Android companion has been migrated to `com.airlesskv.isekaidarudere` and builds/syncs with [`Airless-KV/isekai-darudere`](https://github.com/Airless-KV/isekai-darudere/releases), **but UI polish, custom app/notification icons, and signed release builds are still in progress**. Only debug APKs are built right now.

Offline-first Android companion for [**Airless-KV/isekai-darudere**](https://github.com/Airless-KV/isekai-darudere) — browse each season's isekai anime lineup, filter sequels/reverse isekai/VRMMO titles, track premiere countdowns, and ask offline or Gemini-backed questions without running any backend server.

---

## Features

- **Serverless GitHub Releases Sync**: `SeasonalReleaseClient` + `SeasonalSyncWorker` (`WorkManager`) pull `.json` datasets directly from [`Airless-KV/isekai-darudere`](https://github.com/Airless-KV/isekai-darudere/releases).
- **Season & Year Picker**: Switch between the latest seasonal drop, past seasons, and compiled yearly archives; previously fetched seasons stay cached offline in **Room SQLite + FTS4** (`AnimeDatabase`, `AnimeFts`). Share or export `mal-import-*.xml` and `.csv` assets straight from the picker.
- **Lineup Search & Filters**: Search titles, studios, and genres with FTS4, filter by `New`, `Sequels`, `Standard`, `Reverse`, `VRMMO`, or format (`TV`, `Movie`, `ONA`, `OVA/Special`), view cover art via **Glide**, and open entries directly on **MyAnimeList** or **AniList**.
- **Ask AI Tab**: `LocalNanoAIEngine` answers seasonal questions offline (airing days, sequels/prequels, reverse isekai, VRMMO trapped shows, top-rated picks, keyword search) and optionally uses `CloudAIAdapter` (Gemini) when online and configured.
- **Airing Schedule & Reminders**: `AnimeSchedule` surfaces premiere dates and `nextAiringAt` episode countdowns with optional Google Calendar sync, while `IsekaiNotifications` and `PremiereReminders` alert on new seasonal drops and upcoming premieres.

---

## Repository Structure

```text
isekai-darudere-app/
├── .github/workflows/release.yml                   # Runs ./gradlew test & publishes debug APK on v* tags/dispatch
├── app/
│   ├── build.gradle.kts                            # com.airlesskv.isekaidarudere (Room, WorkManager, Glide)
│   └── src/
│       ├── main/java/com/airlesskv/isekaidarudere/
│       │   ├── ai/                                 # LocalNanoAIEngine & CloudAIAdapter (anime Q&A)
│       │   ├── calendar/                           # AnimeSchedule premiere & next-episode extractor
│       │   ├── data/
│       │   │   ├── local/                          # AnimeEntity, AnimeFts, AnimeDao, AnimeDatabase
│       │   │   ├── model/                          # ChatMessage
│       │   │   └── repository/                     # AnimeRepository & SeasonalDatasetParser
│       │   ├── notifications/                      # IsekaiNotifications & PremiereReminders
│       │   ├── sync/                               # SyncScheduler & SyncState
│       │   ├── ui/                                 # UiKit, AnimeCardBinder, SeasonPickerDialog
│       │   ├── util/                               # MarkdownFormatter
│       │   ├── workers/                            # SeasonalSyncWorker
│       │   ├── IsekaiApp.java                      # Application entry point
│       │   ├── MainActivity.java                   # Lineup, Ask AI & Schedule host
│       │   ├── SeasonalReleaseClient.java          # GitHub Releases API client
│       │   └── SplashActivity.java                 # Animated splash launcher
│       └── test/java/com/airlesskv/isekaidarudere/ # JVM unit tests
├── build.gradle.kts
├── settings.gradle.kts
└── README.md
```

---

## Tech Stack & Requirements

- **Language & JDK**: Java 17
- **Android SDK**: `compileSdk 36` · `minSdk 24` · `targetSdk 36`
- **Libraries**: AndroidX Room (`2.7.2`), AndroidX WorkManager (`2.10.2`), AndroidX SwipeRefreshLayout (`1.1.0`), Glide (`4.16.0`)

---

## Building & Running

1. Clone the repository and open it in **Android Studio** (or build via CLI):
   ```bash
   git clone https://github.com/Airless-KV/isekai-darudere-app.git
   ```
2. *(Optional)* Add a Gemini API key in `local.properties` (excluded from Git) to enable online AI answers in the **Ask AI** tab:
   ```properties
   isekai.geminiApiKey=your-gemini-api-key
   ```
3. Run unit tests and build the debug APK:
   ```bash
   ./gradlew test assembleDebug
   ```
4. Install on an Android emulator or device (`API 24+`) from Android Studio (**Run `app`**) or via `adb`:
   ```bash
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```

---

## CI & APK Releases

- **CI Checks**: Pushes and pull requests to `main` run `./gradlew test` and `./gradlew assembleDebug` via [`.github/workflows/release.yml`](.github/workflows/release.yml).
- **APK Publishing**: Pushing a `v*` tag (or running `workflow_dispatch`) attaches the built debug `.apk` to a GitHub Release.

---

## Upstream Attribution

Originally forked from [**GeorgieBognalbal/Kaleo**](https://github.com/GeorgieBognalbal/Kaleo) (whose Room/FTS, WorkManager, calendar, and notification architecture inspired this companion app). Seasonal anime data generation scripts and list releases live separately in [**Airless-KV/isekai-darudere**](https://github.com/Airless-KV/isekai-darudere).
