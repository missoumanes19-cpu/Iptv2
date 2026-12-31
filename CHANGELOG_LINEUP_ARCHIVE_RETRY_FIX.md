# ANES TV — Line-up archive retry fix

## Changes
- ESPN archive entries with only one team's starting XI are no longer treated as complete.
- The updater preserves an already verified side and retries the missing side.
- Events for which ESPN has not published a line-up are retained with a retry timestamp, so later scheduled runs can retry instead of silently losing the fixture.
- Repeated workflow runs avoid re-requesting the same event within an 18-minute window.
- When the updater merges ESPN archive data into the current fixtures, each missing side is filled independently; existing API-Football line-ups are preserved.

## Why this addresses the observed screen
The player had already identified Fulham vs Arsenal and displayed the correct fixture/date, but both line-up fields were empty. That points to missing line-up data in the JSON feed/archive, not to the dialog layout. The updater previously skipped completed ESPN events once both sides were present, but it did not reliably retry partial or unpublished line-ups. This change makes archive retrieval retryable and prevents a one-sided result from blocking later completion.

## Validation
- Python source and the embedded workflow script are syntax-checked.
- A full Android Gradle build still needs to run in GitHub Actions; this archive does not include a Gradle wrapper.
