# ANES TV — Subtitle Engine Stage 3

## Changes
- External subtitle import now recognizes SubRip (`.srt`), WebVTT (`.vtt`), Advanced SubStation Alpha (`.ass`) and SubStation Alpha (`.ssa`).
- WebVTT is normalized to SubRip before passing it to Media3; cue timestamps and cue text are retained while WebVTT markup is stripped.
- ASS/SSA files are retained as ASS-family text and declared to Media3 with `MimeTypes.TEXT_SSA`.
- Imported subtitle files are checked for timed cues before they are attached to the player.
- Subtitle timing can be changed in 0.5–10 second increments (advance or delay) from Subtitle Appearance & Settings. Positive values delay subtitles.
- Subtitle timing, preferred subtitle track, text size, text color and background are stored under the active profile key. Legacy global style values remain as migration fallbacks.
- Selecting a subtitle language/track or turning subtitles off stores that choice for the active profile and restores it when a matching track becomes available.

## Important implementation notes
- Media3 remains responsible for decoding and rendering supported subtitle formats. Device/Media3 decoder support for ASS/SSA styling can vary; the source file is preserved rather than flattened.
- Translation remains limited to SRT/WebVTT input because ASS/SSA styling and event metadata should not be destroyed by text-only translation.
- The source project did not include a Gradle wrapper script and this environment has no installed Gradle/Kotlin compiler, so a local Android build could not be run. Please run the repository's CI build or `gradle :app:assembleDebug` in an Android/Gradle environment before publishing.
