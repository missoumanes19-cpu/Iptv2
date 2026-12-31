# Automatic EPG and team-search behavior

- The football line-up match picker now clears its search text and closes the team search immediately after a match is selected.
- Reopening the match picker starts with an empty search field; closing it clears the search text.
- After a profile is activated and its live-channel inventory loads, ANES TV automatically attempts to download its XMLTV guide.
- Xtream profiles use the standard `xmltv.php` endpoint with the saved account credentials.
- M3U URL and imported M3U file profiles use the `url-tvg` or `x-tvg-url` attribute from the `#EXTM3U` header.
- XMLTV programmes are indexed by their channel IDs and used when the corresponding channel's EPG is requested.
- Xtream short-EPG remains as a fallback when the downloaded XMLTV guide has no matching channel.
- Stalker portals without a known standard XMLTV endpoint safely continue without a bulk EPG download; this does not block server connection or playback.

Build note: this environment does not contain a Gradle wrapper or installed Gradle, so an Android build/test run could not be performed here.
