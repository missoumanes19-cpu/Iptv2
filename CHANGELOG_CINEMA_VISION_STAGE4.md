# ANES TV — Cinema Vision Full UI Stage 4

## Included
- Preserved the original project tree and overlaid the independent-inventory Stage 2 source changes.
- Kept Classic as a selectable style and added persistent Cinema Vision style support.
- Extended Cinema Vision styling through shared cards, channel rows, poster cards, navigation chips, focus rings, app theme surfaces, home/menu, settings, server source cards, radio, language, and search surfaces.
- Cinema Vision uses a black / deep charcoal base with coordinated red accents and red focus outlines for remote navigation.
- Existing navigation destinations and app entry point are unchanged; the current Home remains the startup destination.
- Settings style selector continues to offer Cinema Vision, Premium, Horizon, and Classic.
- Retained the independent-inventory Stage 2 files for per-profile/source inventory work.

## Important validation notes
- ZIP integrity was checked after packaging.
- Gradle compilation and device testing were not run in this environment.
- Verify each screen on Android phone and Android TV, especially D-pad focus, Radio controls, source cards, and screen density.
- Stalker VOD / series visibility depends on the actual portal API response and must be validated against the user's portal.
