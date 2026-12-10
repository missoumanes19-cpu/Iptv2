# ANES TV – Responsive Android Phone & Android TV

## Layout strategy
The native Compose UI now classifies the available window in dp (not raw pixels):
- Compact: narrow phones.
- Medium: regular phone portrait.
- Expanded: phone landscape and tablets.
- TV: Android TV / 720p–1080p logical layouts.
- TV Large: wide 4K logical layouts.

Android density converts 720p, 1080p and 4K physical pixels into dp. Layout decisions use the available dp width and the Android TV UI mode, so the app does not assume that every TV reports the same density.

## Changes
- Main activity follows device rotation (`fullSensor`); player remains landscape.
- Home menu and content posters use adaptive grids based on available width.
- Shared channel rows, poster labels, navigation chips and buttons use responsive dimensions.
- TV focus rings scale with the window class; clickable Compose cards remain focusable for D-pad navigation.
- Touch targets have a responsive minimum size.
- Series artwork, server cards and radio globe scale with the available layout class.
- App content max width increased to allow large TV layouts while remaining centered.

## Layout test matrix
| Target | Representative dp size | Expected class | Checks |
|---|---:|---|---|
| Small phone portrait | 320 × 640 | Compact | Compact cards, no horizontal overflow |
| Phone portrait | 393 × 852 | Medium | Touch targets, text ellipsis, poster grid |
| Phone landscape | 740 × 360 | Expanded | Wider content and adaptive columns |
| Android TV 720p | 1280 × 720 | TV | Large focus ring, D-pad navigation |
| Android TV 1080p | 1280 × 720 logical (density-dependent) | TV | Readable viewing-distance controls |
| Android TV 4K | 1920 × 1080 logical (density-dependent) | TV Large | Larger cards, spacing and focus ring |

## Automated checks
`app/src/test/java/com/anes/tv/ui/ResponsiveLayoutTest.kt` covers window classification and adaptive grid column calculation.

## Manual device validation still required
Run the app on emulator/device profiles for the matrix above. Verify D-pad focus order across the home menu, category tabs, poster cards, server actions, radio controls, settings controls and player controls. Also verify that no screen has clipped text or off-screen controls in both phone orientations.

A Gradle build and emulator screenshots were not run in this environment because Gradle and the Android SDK are not installed here.
