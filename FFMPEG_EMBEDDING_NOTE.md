# FFmpeg Android embedding — pending binary build

The current project has an executable-based `FfmpegRunner`, but the supplied ZIP does not contain an Android FFmpeg executable or native build output. No unknown precompiled binary has been inserted.

For a genuinely embedded engine, build FFmpeg for both ABIs currently targeted by this project:
- `arm64-v8a`
- `armeabi-v7a`

The original FFmpegKit project was retired; its successor FFmpegKitNext is source-distributed. FFmpegKit's documented default build is LGPL-3.0, while builds enabling GPL components become GPL-3.0. The project must include the exact corresponding license texts, source-offer/source materials and notices for the selected build. Avoid non-free components.

After a verified Android executable build is available, package it as:
- `app/src/main/assets/ffmpeg/arm64-v8a/ffmpeg`
- `app/src/main/assets/ffmpeg/armeabi-v7a/ffmpeg`

Then extract the device-matching asset to `filesDir/ffmpeg/ffmpeg` at first run and set executable permission. Do not use a desktop/Linux binary or a `.so` renamed to `ffmpeg`.
