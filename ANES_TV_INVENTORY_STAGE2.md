# ANES TV – Independent Inventories / Stage 2

## Changes
- Server profiles are now persisted in separate buckets by source type: Xtream, M3U URL, M3U file, and Stalker. Online-config profiles use a separate `profiles_online` bucket.
- The legacy `profiles` preference is still read so existing installations can migrate without losing saved profiles. Deletion removes a profile from all buckets.
- Online server selection is populated from the Online inventory only; the Xtream saved-server list is filtered to Xtream profiles and excludes Online profiles.
- HTTP/media caches are namespaced by a hash of the individual profile key. Xtream and M3U cache entries therefore cannot overwrite another profile's inventory.
- Stalker now requests Live TV, VOD, and Series lists where the portal supports the corresponding API actions. Series episodes are requested separately and playback links are resolved at playback time.
- Stalker normalized inventories and episode lists are cached in the individual profile cache, with stale inventory fallback for list requests.
- Inventory counts (Live/VOD/Series) and last-updated timestamps are persisted per profile. The saved Xtream profile row displays counts and includes a refresh-inventory action that reloads all three kinds for that profile only.

## Important compatibility notes
- Stalker/MAG portals are not fully standardized. VOD, series, episode and playback actions vary by provider. This implementation tries common `vod` and `series` actions; a provider that uses proprietary actions may still require a provider-specific adapter.
- M3U sources do not provide a standard series metadata/episode API. Their parsed items remain limited to what the playlist actually contains.
- The project was not compiled in this environment because neither a Gradle wrapper nor a system Gradle executable is available. Run `gradle testDebugUnitTest` and `gradle assembleRelease` (or the project's configured CI workflow) before distributing the APK.
