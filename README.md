# REPLAY — Personal Spotify Music Journal

Private, local-first native Android application (Kotlin, Jetpack Compose, Room SQLite, Material 3) for deep Spotify listening analytics, monthly & yearly Wrapped stories, Extended Streaming History JSON archiving, live playback tracking, and OpenRouter AI (`openai/gpt-5-nano`) music insights.

## UI Screenshots

| Onboarding | Home — Now Playing & Today | Home — KPIs & Top Rotation |
| :---: | :---: | :---: |
| ![Onboarding](screenshots/01_onboarding.png) | ![Home Now Playing and Today](screenshots/02_home_now_playing_today.png) | ![Home Analytics](screenshots/03_home_analytics_ai.png) |

| Discover — Top Songs | Discover — Discoveries & Spotify Top Eras | Discover — AI Critic & Intelligence |
| :---: | :---: | :---: |
| ![Discover Songs](screenshots/04_discover_songs.png) | ![Discoveries](screenshots/05_discover_discoveries.png) | ![AI Critic and Intelligence](screenshots/06_discover_intelligence.png) |

| Chronological History | Song Archive & Cadence | Monthly Wrapped Story |
| :---: | :---: | :---: |
| ![History](screenshots/07_history.png) | ![Song Detail](screenshots/08_song_detail.png) | ![Monthly Wrapped](screenshots/09_wrapped_monthly.png) |

| Yearly Wrapped Story | Settings, Import & Data Control |
| :---: | :---: |
| ![Yearly Wrapped](screenshots/10_wrapped_yearly.png) | ![Settings](screenshots/11_settings.png) |

## Regenerating Screenshots

All screenshots are rendered directly from the Jetpack Compose UI using Robolectric native graphics:

```bash
./gradlew :app:testDebugUnitTest --tests "com.example.UiScreenshotGeneratorTest"
```
