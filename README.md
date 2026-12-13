# REPLAY — Live Spotify Music Journal

Native Android application (Kotlin, Jetpack Compose, Material 3, Firebase Firestore & Google Sign-In, Room SQLite cache) styled with a bright airy light theme (Poppins & DM Sans) for continuous live Spotify playback tracking, Firebase cloud archiving, Extended Streaming History JSON imports, and monthly & yearly Wrapped stories.

## UI Screenshots

| Google Sign-In | Onboarding | Home — Live Now Playing & Today |
| :---: | :---: | :---: |
| ![Google Sign-In](screenshots/00_auth_screen.png) | ![Onboarding](screenshots/01_onboarding.png) | ![Home Now Playing and Today](screenshots/02_home_now_playing_today.png) |

| Home — Top Rotation & Analytics | Discover — Top Songs | Discover — Discoveries & Top Eras |
| :---: | :---: | :---: |
| ![Home Analytics](screenshots/03_home_analytics_ai.png) | ![Discover Songs](screenshots/04_discover_songs.png) | ![Discoveries](screenshots/05_discover_discoveries.png) |

| Discover — Listening Intelligence | Chronological History | Song Archive & Cadence |
| :---: | :---: | :---: |
| ![Listening Intelligence](screenshots/06_discover_intelligence.png) | ![History](screenshots/07_history.png) | ![Song Detail](screenshots/08_song_detail.png) |

| Monthly Wrapped Story | Yearly Wrapped Story | Settings & Firebase Cloud Sync |
| :---: | :---: | :---: |
| ![Monthly Wrapped](screenshots/09_wrapped_monthly.png) | ![Yearly Wrapped](screenshots/10_wrapped_yearly.png) | ![Settings](screenshots/11_settings.png) |

## Regenerating Screenshots

All screenshots are rendered directly from the Jetpack Compose UI using Robolectric native graphics:

```bash
./gradlew :app:testDebugUnitTest --tests "com.example.UiScreenshotGeneratorTest"
```
