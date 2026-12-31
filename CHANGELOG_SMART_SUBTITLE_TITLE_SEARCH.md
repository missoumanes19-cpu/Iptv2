# ANES TV - Smart Subtitle Title Search

## Changes
- Smart subtitle lookup no longer forces English for every title.
- Searches the original IPTV title first in the user's selected subtitle language.
- Translates the movie title itself to English and retries the selected subtitle language.
- Falls back to English subtitles for the original and translated title queries, then translates subtitle text to the selected language when needed.
- Reuses subtitles found directly in the requested language without translating them again.
- Updates cache keys to v2 so old English-only cache entries are not reused.
- CC AI source subtitle lookup also tries the original and translated English title.

## Validation
- Source changes inspected for call-site compatibility.
- Gradle compilation was not run: this project archive does not contain `gradlew`, and the environment does not have a system `gradle` executable.
