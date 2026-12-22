# FFmpeg integration (LGPL-only)

- Dependency: `dev.ffmpegkit-maintained:ffmpeg-kit-full:8.1.7`
- FFmpeg: n8.1.2 / 8.1 LTS
- License: LGPL-3.0. Do not replace with a `*-gpl` artifact unless the app's licensing strategy is deliberately changed.
- Android minimum: API 24 (Android 7.0).
- Published native ABIs: `arm64-v8a` and `x86_64`. 32-bit `armeabi-v7a` and `x86` are not published by this package.
- The dependency is packaged into the APK/AAB; no runtime download of the FFmpeg executable is required.
- The old `filesDir/ffmpeg/ffmpeg` executable lookup has been removed. `FfmpegRunner` invokes the bundled native library through FFmpegKit.
- Corresponding source/build provenance: https://github.com/ffmpegkit-maintained/ffmpeg/tree/corresponding-source/f81a7d4
- License notice: `app/src/main/assets/licenses/FFMPEG-LGPL-NOTICE.txt`

The full LGPL compliance process for a public release must include the corresponding source/build materials and the third-party notices from the resolved AAR. The Gradle dependency must resolve from Maven Central during CI/build.
