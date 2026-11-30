# isekai-darudere

[![Status: Under Construction](https://img.shields.io/badge/Status-Under%20Construction-F59E0B?style=for-the-badge)](#construction-roadmap)
[![Python: 3.10+](https://img.shields.io/badge/Python-3.10%2B-3776AB?style=for-the-badge&logo=python&logoColor=white)](#seasonal-generator-cli)
[![Interface: CLI](https://img.shields.io/badge/Interface-CLI%20Generator-1F2937?style=for-the-badge&logo=gnubash&logoColor=white)](#seasonal-generator-cli)
[![Java: 17](https://img.shields.io/badge/Java-17-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)](#tech-stack--requirements)
[![Platform: Android](https://img.shields.io/badge/Android-API%2024%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white)](#tech-stack--requirements)
[![APIs: Jikan & AniList](https://img.shields.io/badge/APIs-MAL%20(Jikan)%20%2F%20AniList-2E51A2?style=for-the-badge&logo=myanimelist&logoColor=white)](#how-it-works)
[![Distribution: GitHub Releases](https://img.shields.io/badge/Releases-Seasonal%20Lists%20%2B%20APK-181717?style=for-the-badge&logo=github&logoColor=white)](#how-it-works)
[![License: MIT (scripts/)](https://img.shields.io/badge/License-MIT%20(scripts%2F)-yellow.svg?style=for-the-badge)](#license)

> [!WARNING]
> **🚧 UNDER CONSTRUCTION — WORK IN PROGRESS 🚧**
>
> The seasonal **Python CLI list generator** (`scripts/`) is live and tested, **but the GitHub Actions auto-release workflow and Android app refactor are not built yet**. The `/app` and `Backend/` directories still contain the inherited [**Kaleo**](https://github.com/GeorgieBognalbal/Kaleo) campus codebase while migration is underway.

Zero-dependency **Python 3 CLI** seasonal isekai list generator paired with an **optional offline-first Android companion**, built around **MyAnimeList (via Jikan)** and **AniList**—so you don't have to manually dig through seasonal charts or rebuild what MAL already does.

*"Too lazy to hunt down every new isekai, sequel, and OVA every anime season—so each season's list gets built and pushed to GitHub Releases. Watch for notifications, read the lineup, and download whatever you want (or skip it)."*

| Status | CLI Generator | Core Output | Notifications | Primary Tracker |
| --- | --- | --- | --- | --- |
| Under Construction *(CLI Ready)* | **Python 3.10+** *(stdlib only)* | `.json` · `.csv` · `.md` · `.xml` *(+ planned `.apk`)* | GitHub **Watch → Releases** + planned Android alerts | **MyAnimeList** *(links straight to MAL)* |

---

## How It Works

Instead of trying to replace **MAL**, **isekai-darudere** stays lightweight and focuses on one job: **curating each season's isekai drop in one downloadable release.**

### 1. Seasonal Isekai List Pipeline *(Python CLI → GitHub Releases)*
- **Dual-Source Seasonal Fetch**: Queries public **Jikan v4 (MAL REST API)** (filtering `themes`/`genres` for `Isekai`, `mal_id = 62`) and **AniList GraphQL** (`tag_in: ["Isekai"]`), merging and deduplicating entries by `mal_id` with automatic fallback if one source is unreachable.
- **Rate-Limit Friendly**: Paces Jikan calls (~`1 req/s`), retries `HTTP 429` / `5xx` honoring `Retry-After`, and reads `relations` + `nextAiringEpisode` directly from AniList to avoid hammering APIs.
- **Missing Sequel & OVA Check**: Flags linked `PREQUEL`, `SEQUEL`, `SIDE_STORY`, `OVA`, `SPECIAL`, and `MOVIE` entries alongside main seasonal drops so renamed continuations don't slip past you.
- **Downloadable Release Assets *(Take It or Leave It)***:
  - `isekai-<season>.json` — Structured list consumed by scripts or the Android companion.
  - `isekai-<season>.csv` / `.md` — Portable spreadsheet or GitHub Release notes table.
  - `mal-import-isekai-<season>.xml` *(opt-in via `--mal-xml`)* — MyAnimeList XML import file *(sets `<update_on_import>1</update_on_import>` and `<my_status>Plan to Watch</my_status>`, which will overwrite existing list statuses for shows already on your MAL list)*.
  - `isekai-darudere.apk` *(planned)* — Optional Android companion build.

### 2. 🚧 Optional Android Companion App (`/app`) *(Planned Refactor)*
For people who also want the list offline on their phone (without running any backend server), the forked **Kaleo** Android base adapts into a minimal seasonal reader & notifier:
- **No Backend Server Needed**: Replaces `API_BASE_URL` in `AnnouncementSyncWorker.java` with a direct `HttpURLConnection` fetch to the latest **GitHub Release JSON** (or Jikan/AniList directly).
- **Offline Cache & Search**: Keeps seasonal lists cached locally in **Room SQLite + FTS** (`AnnouncementDatabase.java`, `AnnouncementFts.java`) for fast search across long isekai titles.
- **Phone Alerts & Calendar**: Uses `SyncScheduler.java` (`WorkManager`) + `KaleoNotifications.java` to notify only when unseen seasonal entries appear, and `CampusDates.java` to surface premiere/airing dates on the Calendar tab.
- **MAL Deep-Links**: Tapping any entry opens its **MAL** page (`permalink`) so your actual watch tracking stays on MAL.

---

## Seasonal Generator CLI

Requires **Python 3.10+** with **zero third-party dependencies** (standard library only).

### Quick Start

```bash
# Generate lists for the current anime season (outputs to dist/<season>-<year>/)
python3 scripts/generate_seasonal_isekai.py

# Preview the next season without writing files
python3 scripts/generate_seasonal_isekai.py --next-season --dry-run

# Target a specific season, include continuing cours, and also generate MAL XML
python3 scripts/generate_seasonal_isekai.py --season fall --year 2026 --include-continuing --mal-xml

# Query a single upstream source only
python3 scripts/generate_seasonal_isekai.py --source anilist --out-dir dist/fall-2026
```

### CLI Options

| Option | Default | Description |
| --- | --- | --- |
| `--tag TAG` | `Isekai` | Target AniList/MAL tag or genre name |
| `--mal-genre-id ID` | `62` | MyAnimeList genre/theme ID for Jikan |
| `--season {winter,spring,summer,fall}` | Current quarter | Target anime season |
| `--year YEAR` | Current year | Target release year |
| `--next-season` | `false` | Advance one quarter past the resolved season (`FALL → WINTER` increments year) |
| `--source {both,jikan,anilist}` | `both` | Upstream APIs to query (falls back to the working source if one fails in `both` mode) |
| `--formats FORMATS` | `TV,ONA,MOVIE,OVA,SPECIAL` | Comma-separated anime formats to include |
| `--include-continuing` | `false` | Include multi-cour carryovers continuing from previous seasons |
| `--include-adult` | `false` | Include 18+/adult-rated entries |
| `--out-dir PATH` | `dist/<season>-<year>` | Directory where `.json`, `.csv`, `.md`, and optional `.xml` files are written |
| `--mal-xml` | `false` | Also emit a MyAnimeList import `.xml` file |
| `--dry-run` | `false` | Fetch and print summary lines without writing files |

### Running CLI Tests

```bash
python3 -m unittest discover -s scripts -p "test_*.py" -v
```

Runs the offline test suite (mocked Jikan/AniList payloads, season rollover, sequel flagging, `429` retry handling, source fallback, and JSON/CSV/Markdown/XML output verification).

---

## Fork Adaptation Mapping

| Target Role | Existing Kaleo Component | Planned Adaptation |
| --- | --- | --- |
| **Release / Jikan Sync** | `AnnouncementSyncWorker.java` | Replace `API_BASE_URL` sync with direct `HttpURLConnection` fetch of the latest GitHub Release `isekai-*.json` |
| **Offline Seasonal Cache & Search** | `AnnouncementDatabase.java`, `AnnouncementFts.java`, `AnnouncementRepository.java` | Store seasonal lists offline with instant FTS search across long titles |
| **Seasonal Entry Model** | `AnnouncementEntity.java` | Map MAL/AniList ID, title, synopsis, season tag, relation flags (sequel/OVA), cover image URL, and MAL link (`permalink`) |
| **Premiere / Airing Calendar** | `CampusDates.java` | Map premiere dates and `nextAiringEpisode` schedules into the calendar & reminder pipeline |
| **New Season Alerts** | `SyncScheduler.java`, `KaleoNotifications.java`, `KaleoReminders.java` | Notify when a new seasonal release or unseen isekai entry lands |
| **Cover Art** | `Glide 4.16.0` (`app/build.gradle.kts`) | Already configured for loading anime cover posters |
| **Optional Q&A / Cleanup** | `LocalNanoAIEngine.java`, `CloudAIAdapter.java` | Strip `lspu_student_handbook.json` and campus keywords (either simplify to basic filtering or retarget for quick seasonal queries) |
| **Legacy Server Pipeline** | `Backend/` & `API_BASE_URL` / `API_KEY` | Remove completely once GitHub Releases sync replaces the Flask backend |

---

## 🚧 Construction Roadmap

- [x] Fork offline-first Android base (`Room` + `FTS` + `WorkManager` + `Glide` + `KaleoNotifications`)
- [x] Add seasonal isekai list generator CLI & offline unit tests (`scripts/generate_seasonal_isekai.py`)
- [ ] Set up GitHub Actions workflow to publish seasonal lists (`.json`, `.csv`, `.md`, `.xml`) and `.apk` builds to **GitHub Releases**
- [ ] Strip legacy `Backend/`, `API_BASE_URL`, `API_KEY`, and `lspu_student_handbook.json`
- [ ] Refactor `AnnouncementSyncWorker.java` & `AnnouncementEntity.java` to consume the seasonal release JSON and link directly to **MAL**
- [ ] Rename Android `namespace` / `applicationId` and UI strings from `Kaleo` / `campussync` to `isekai-darudere`

---

## Current Repository Structure

```text
isekai-darudere/
├── scripts/
│   ├── LICENSE                                     # MIT License (scoped to scripts/)
│   ├── generate_seasonal_isekai.py                 # Zero-dependency seasonal CLI generator (Jikan + AniList)
│   └── test_generate_seasonal_isekai.py            # Offline unit tests (unittest + mocked payloads)
├── app/                                            # Android application (Java 17; upstream Kaleo base)
│   ├── build.gradle.kts                            # Gradle config (Room, WorkManager, Glide)
│   └── src/main/
│       ├── assets/
│       │   └── lspu_student_handbook.json          # Legacy upstream KB (scheduled for removal)
│       ├── java/com/example/campussync/
│       │   ├── ai/                                 # LocalNanoAIEngine & CloudAIAdapter
│       │   ├── calendar/                           # CampusDates calendar parser
│       │   ├── data/
│       │   │   ├── local/                          # Room DB, DAO, Entity, FTS & offline repo
│       │   │   ├── model/                          # ChatMessage model
│       │   │   └── repository/                     # AnnouncementRepository
│       │   ├── notifications/                      # KaleoNotifications & KaleoReminders
│       │   ├── sync/                               # SyncScheduler & SyncState
│       │   ├── util/                               # MarkdownFormatter
│       │   ├── workers/                            # AnnouncementSyncWorker
│       │   ├── KaleoApp.java                       # Application entry point
│       │   ├── MainActivity.java                   # Main UI host
│       │   └── SplashActivity.java                 # Splash launcher
│       └── res/                                    # Layouts, drawables & string resources
├── Backend/                                        # Legacy upstream Python pipeline (to be removed)
├── .gitattributes                                  # Git line-ending configuration
├── .gitignore                                      # Ignores Gradle builds, local.properties & dist/
├── build.gradle.kts                                # Top-level Gradle build script
├── settings.gradle.kts                             # Gradle project settings
└── README.md                                       # Project documentation
```

---

## Tech Stack & Requirements

- **Seasonal List CLI**: **Python 3.10+** *(standard library only—no `pip` packages required)*
- **Automation & Distribution**: **Jikan v4 (MAL API)** · **AniList GraphQL** → **GitHub Releases** *(via planned GitHub Actions)*
- **Android Companion**: **Java 17**, **Android Studio** (Jellyfish / Ladybug or newer), **JDK 17**
- **Android SDK**: `compileSdk 36` · `minSdk 24` · `targetSdk 36`
- **Android Libraries**: **AndroidX Room (`2.7.2`)**, **AndroidX WorkManager (`2.10.2`)**, **Glide (`4.16.0`)**

---

## Building the Current Base App

While the Android refactor is in progress, the Gradle project builds as the upstream **Kaleo** base:

1. Clone the repository and open it in **Android Studio**:
   ```bash
   git clone https://github.com/Airless-KV/isekai-darudere.git
   ```
2. *(Optional)* Add a Gemini API key in `local.properties` (excluded from Git) if testing cloud AI fallback:
   ```properties
   campussync.geminiApiKey=your-gemini-api-key
   ```
3. Sync Gradle and run the `app` configuration on an emulator or Android device (`API 24+`).

---

## Automated Releases & In-App Sync

- **GitHub Actions (`.github/workflows/release.yml`)**:
  - **Seasonal Schedule**: Runs at the start (`Jan 1, Apr 1, Jul 1, Oct 1`) and end (`Mar 30, Jun 30, Sep 30, Dec 30`) of each anime season. End-of-season runs delete the `-start` release and publish the final seasonal release (on Dec 30, all 4 seasons of the year are bundled into a single `<year>` release).
  - **Manual Backfill (`workflow_dispatch`)**: Supports `seasonal`, `decades` (1980s–2000s), `yearly` (2010–present), and `all` modes.
  - **Outputs**: Publishes `.json`, `.csv`, `.md`, and `.xml` (including `score`, `studio`, and continuing multi-season shows via `--include-continuing`) alongside the debug `.apk`.
- **In-App Release Sync (`SeasonalReleaseClient.java`)**: Fetches `.json`, `.csv`, `.md`, and `.xml` assets directly from GitHub Releases so any APK version can pull the latest lists without visiting the releases page.

---

## Upstream Attribution

Forked from [**GeorgieBognalbal/Kaleo**](https://github.com/GeorgieBognalbal/Kaleo), originally built as an offline-first campus announcement & AI assistant app. **isekai-darudere** pairs a standalone seasonal isekai CLI generator with an optional Android companion adapted from Kaleo's Room/FTS, WorkManager, calendar, and notification pipeline.

---

## License

- **`scripts/`**: Licensed under the [MIT License](scripts/LICENSE).
- **`app/` & `Backend/`**: Inherited from [**GeorgieBognalbal/Kaleo**](https://github.com/GeorgieBognalbal/Kaleo) (no upstream license, so copyright applies).
