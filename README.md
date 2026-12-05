# VYORA

**Music without limits.**

VYORA — Android-first music discovery and playback app with synchronized lyrics, rich metadata, album artwork, playlists, and a premium dark Liquid Glass interface.

> Project version: `0.0.1`  
> Status: foundation / planning  
> Primary branch: `main`

## Product principles

- Discover music through permitted catalog APIs and provider-supported playback paths.
- Never bypass DRM, paywalls, access controls, or provider restrictions.
- Show synchronized lyrics when licensed or otherwise lawfully available; fall back to plain lyrics or a clear unavailable state.
- Keep provider integrations modular so sources can be added or replaced independently.
- Separate metadata discovery from audio playback: finding a track does not imply that its audio stream is available for playback.

## Planned features

- Home feed with recently played items, curated collections, and recommendations.
- Search for tracks, artists, albums, and playlists.
- Track details with artwork, credits, release metadata, and lyrics.
- Synchronized line-by-line lyrics where timestamped data is available.
- Queue, shuffle, repeat, favorites, and user playlists.
- Playback history and local audio library.
- Background playback, media notification, lock-screen controls, and headset actions.
- Equalizer and crossfade where supported by the device and playback engine.
- Offline cache only for local files or content whose provider explicitly permits downloads.
- Russian and English localization.

## Technology direction

### Android

- Kotlin
- Jetpack Compose + Material 3, with a custom VYORA design system
- AndroidX Media3 for playback and media sessions
- Room for local library, queue, and cached metadata
- DataStore for preferences
- Coroutines + Flow
- Hilt for dependency injection

### Backend (introduced when needed)

- Kotlin/Ktor or Go HTTP API (final choice after the first vertical slice)
- PostgreSQL for accounts, playlists, and user library synchronization
- Redis only when caching or job coordination demonstrably needs it
- Provider adapters for catalog search, artwork, and lyrics metadata

## Architecture

```text
android/
  app/                 # Application shell and navigation
  core/designsystem/   # Colors, typography, shapes, components
  core/model/          # Shared domain models
  core/network/        # HTTP client and API contracts
  core/database/       # Room database
  core/player/         # Media3 playback and media session
  feature/home/        # Home and recommendations
  feature/search/      # Catalog search
  feature/lyrics/      # Lyrics view and synchronization
  feature/library/     # Favorites, playlists, history, local files
  feature/settings/    # Preferences and localization
backend/               # Optional account and sync API
  api/
  providers/
  domain/
docs/                  # Architecture decisions, API contracts, design specs
```

## Initial milestones

1. **Foundation:** Android project, build configuration, design tokens, navigation shell.
2. **Playback vertical slice:** local audio import, Media3 playback, queue, background controls.
3. **Discovery:** provider adapter interface, metadata search, artwork lookup, attribution and provider-specific availability states.
4. **Lyrics:** plain and timestamped lyrics, synchronization, language fallback.
5. **Library:** favorites, playlists, history, persistence.
6. **Polish:** accessibility, localization, performance, testing, release pipeline.

## Provider integration requirements

Every provider adapter must document:

- Supported regions and authentication requirements.
- Whether it provides metadata, artwork, lyrics, audio playback, or downloads.
- Attribution and caching requirements.
- Rate limits, terms, and licensing constraints.
- Failure behavior and user-facing availability states.

## Development status

This repository currently contains the product foundation. No production audio catalog or streaming capability is claimed until a provider integration is implemented and verified.
