# Flutter MediaKit/MPV → Kotlin Media3/ExoPlayer

This migration keeps the Flutter implementation as the behavioral reference and uses Media3-native controls where MPV options have no direct equivalent.

## Implemented in the native player

- Buffer policy ported from `legacy_flutter_reference/lib/services/playback_tuning.dart` into `PlayerTuning`: base and boosted wait/read-ahead plans, three-minute stall thresholds, and four-minute calm-down policy.
- Memory target capped at 64 MiB on normal devices and 32 MiB on constrained devices; back buffer disabled for live and constrained playback.
- ExoPlayer `DefaultLoadControl` applies min/max buffer and playback/rebuffer thresholds.
- Decoder fallback enabled through `DefaultRenderersFactory`.
- Aspect handling maps the native settings to FIT, ZOOM, and FILL.
- Existing native audio/subtitle track selectors and subtitle styling remain in place.
- Adaptive recovery now observes genuine rebuffer events after first readiness. At 2/4/6 events in a rolling three-minute window, it steps down to the next supported lower-bitrate video track. After four calm minutes, it clears the forced video override and returns control to ExoPlayer adaptive selection.

## MPV options that are not one-to-one

- `hwdec` / explicit software decoding: Media3 selects platform decoders. Decoder fallback is enabled, but it is not a guaranteed MPV-style hardware/software switch.
- `framedrop`, `vd-lavc-fast`, `vd-lavc-skiploopfilter`, scaling filters, interpolation and `autosync`: these are MPV/FFmpeg-specific. ExoPlayer uses Android MediaCodec and Surface rendering; no fake MPV option mapping is applied.
- `audio-delay`: Media3's public ExoPlayer API does not expose a general per-stream audio renderer delay equivalent. It must not be represented as implemented until a dedicated audio sink/renderer solution is added and device-tested.
- `demuxer-readahead-secs` / `cache-secs`: represented approximately by `DefaultLoadControl` time buffers. The network loader and container demuxer remain Media3-managed.

## Validation status

Source-level changes are included in this archive. A Gradle wrapper is not present in this project archive and Gradle is not installed in the execution environment, so an APK build and device playback test could not be run here. Run `./gradlew :app:assembleDebug` in the Android project after adding/using the project's Gradle wrapper, then test HLS live, VOD, external subtitles, audio/video sync, and low-memory Android TV devices.
