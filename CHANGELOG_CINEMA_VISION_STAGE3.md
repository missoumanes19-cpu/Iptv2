# ANES TV – Cinema Vision Stage 3

## Changes
- Added `Cinema Vision` as an additional selectable interface style.
- Cinema Vision uses a black/red palette, larger rounded cards, cinematic menu tiles, and a poster-oriented browser based on the existing media services.
- Existing `Classic`, `Horizon`, and `Premium` styles remain available.
- The selected interface style is persisted in the existing app preferences.
- Settings now opens on the Interface Style tab so the style selector/reference layout is immediately visible.
- The app startup destination remains the existing Home screen; no forced Settings onboarding was added.

## Validation
- Source-level checks performed for the new style wiring across Store, ViewModel, Theme, Settings, Home, and shared cards.
- A Gradle build was not run in this environment; run `./gradlew testDebugUnitTest` and `./gradlew assembleRelease` in Android Studio or CI before publishing.
