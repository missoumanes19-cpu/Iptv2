# ANES TV – Independent UI Design System

## What changed
- Added independent visual profiles for Home, Movies, Series, Live TV, Radio, Servers, Settings, and Video Player.
- Each profile stores its own palette and layout personality in the `anes_screen_designs` SharedPreferences file.
- Added **Settings → General → Independent screen designs** to choose a screen, palette, and layout personality, or reset that screen to the app defaults.
- Home, Movies, Live TV, and the Series browser select their own profile as the user switches sections.
- Series details, Radio, Servers, Settings, and Player each use their matching profile.
- Player accent controls now follow the selected player palette.

## Persistence
Preferences are local to the device and independent of the existing app settings. Keys use `<screen>_palette` and `<screen>_style`. Resetting one screen removes only its two keys.

## Preserved
No repository, API, server/account, playback, subtitle, or navigation logic was intentionally changed. The existing destinations and callbacks remain in place; the design editor is an additional settings destination.

## Build validation
The source was updated and statically inspected. A Gradle compile could not be run in this environment because the project archive does not include `gradlew` and the environment has no system `gradle` executable. Run `./gradlew :app:assembleDebug` in the Android project environment (or add the standard Gradle wrapper) to perform the full Android build.
