# VYORA visual direction

## Brand

VYORA is a premium, calm, high-contrast music product. The interface should feel immersive without sacrificing readability or playback controls.

## Visual language

- Base surfaces: near-black graphite (`#0B0B10`, `#12121A`).
- Primary accent: electric violet (`#9B7CFF`).
- Secondary accent: icy blue (`#78CFFF`).
- Text: warm white (`#F5F3FA`) and muted gray (`#9A96A6`).
- Surfaces: translucent glass-like panels used sparingly, with subtle borders and restrained blur.
- Artwork: large, edge-to-edge album art is the hero element on the Now Playing screen.
- Motion: short, soft transitions; avoid excessive bouncing, flashing, or always-on animation.

## Navigation

Bottom navigation: Home, Explore, Library, Playlists, Profile. The mini-player sits immediately above navigation and remains reachable throughout the main app.

## Core screens

### Home

- Greeting and compact search entry.
- Continue listening row.
- Curated mixes and new releases.
- Personalized sections only when enough listening history exists; otherwise show editorial/default collections.

### Explore

- Search field with recent queries.
- Browse by genre, mood, and activity.
- Search results grouped by tracks, artists, albums, and playlists.
- Clearly distinguish metadata results from playable sources.

### Now Playing

- Dominant square/portrait artwork with a dynamic but restrained ambient background.
- Track title and artist, favorite action.
- Seek bar with elapsed and remaining time.
- Previous, play/pause, next, shuffle, repeat, and queue.
- Lyrics entry point and output/device route where supported.

### Lyrics

- Center the active line and de-emphasize surrounding lines.
- Smoothly follow timestamped lyrics without jumping during manual scroll.
- Offer plain-text mode when timestamps are unavailable.
- Show a clear unavailable state rather than inventing lyrics.

### Library

- Favorites, playlists, albums, artists, listening history, and local audio.
- Sorting and filtering without hiding core playback actions.

## Accessibility and usability

- Maintain readable contrast on all glass surfaces.
- Support system font scaling and screen readers.
- Minimum 48dp touch targets.
- Do not rely on color alone for playback state.
- Respect reduced-motion preferences.
- Keep primary playback controls reachable with one hand.

## Design acceptance criteria

- A screen must remain legible over bright and dark album artwork.
- The mini-player must not overlap bottom navigation or system gesture areas.
- Loading, empty, offline, unavailable, and provider-error states must be designed explicitly.
- Artwork, lyrics, and audio availability must be represented independently.
