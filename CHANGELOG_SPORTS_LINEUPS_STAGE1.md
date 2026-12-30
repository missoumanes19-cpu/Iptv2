# ANES TV — Sports Lineups Stage 1

## Implemented
- Added a red-accented `التشكيلة` button beside `قائمة القنوات` in the existing live-player information row.
- The button is exposed only for live channels classified as `SPORTS`; VOD, series, movies and non-sports channels do not show it.
- Added a compact translucent overlay with both teams, formations, player numbers/names, and a mini pitch diagram.
- Added match selection when multiple fixture line-ups are available and no exact fixture can be inferred from the channel/EPG title.
- Uses the existing `MatchRepository` cache and refresh flow, and existing `SimpleMatch` / `Lineup` data; no duplicate match-data store was introduced.
- Preserves the original player layout and does not add a playback/progress bar.

## Data requirements / behavior
- Fixture JSON must contain `homeLineup` and/or `awayLineup` with `formation` and `players` (`n`, `name`, `grid`).
- If a fixture cannot be matched automatically, the lineup panel lets the user choose from available fixtures.
- If no lineup data has been published yet, the panel explains that no line-up is available; it does not invent players.

## Validation
- Source edits and archive structure reviewed.
- A Gradle build could not be run in this environment because no Gradle executable or wrapper is present in the supplied archive.
