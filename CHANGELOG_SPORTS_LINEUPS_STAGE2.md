# ANES TV — Sports Lineups Stage 2

## Final one-button behavior
- The existing `التشكيلة` button is the only lineup entry point.
- Removed the manual fixture picker and any extra match-search/list UI from the lineup dialog.
- The app searches the current fixtures and the historical `lineups.json` archive together.
- Fixtures are primarily identified by provider match ID. Cross-provider copies are merged only when date, home/away teams, and kickoff time (within 15 minutes) agree.
- Repeated meetings between the same teams remain separate fixtures; an explicit date in the channel/EPG title is used to disambiguate them.
- If the teams cannot be matched safely, or multiple historical fixtures remain ambiguous, the app does not guess.
- A correctly identified fixture with no published lineup displays `التشكيلة غير متوفرة`.
- Current/official lineup data is kept first. The scheduled API-Football lineup fetch now runs in its kickoff window even when an older lineup exists, allowing official data to replace historical fallback data. ESPN/SportAPI archive data fills missing sides only.

## Validation
- Python syntax check passed for `scripts/sportapi_lineups.py`.
- Source-level checks confirmed current + archive lookup, fixture-ID identity, date/kickoff matching, no manual picker, and the unavailable state.
- A Gradle build was not run: this archive does not contain `gradlew` / Gradle Wrapper and no system Gradle executable is available in the environment.
