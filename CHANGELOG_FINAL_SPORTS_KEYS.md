# ANES TV – Final Sports Integration Update

## Included
- Existing ESPN lineup archive integration is preserved.
- Existing API-Football and football-data match updater integration is preserved.
- Existing in-player lineup dialog and match schedule UI are preserved.
- Added a GitHub Actions workflow that validates `APIFOOTBALL_KEY` against API-Football's `/status` endpoint using `x-apisports-key`.
- Validates `FOOTBALLDATA_KEY` against football-data.org's competitions endpoint using `X-Auth-Token`.
- Validation prints only VALID/REJECTED/MISSING/UNAVAILABLE and never prints secret values or response bodies.
- The scheduled match updater now runs the same validation before fetching data.

## GitHub Secrets expected
- `APIFOOTBALL_KEY`: API-Football key only.
- `FOOTBALLDATA_KEY`: football-data.org token only.

If the check reports a key as REJECTED, replace that secret's value in GitHub Settings → Secrets and variables → Actions. Do not rename the secrets unless the workflow references are also changed.

## Scope and limitations
- This update does not add another sports provider or alter IPTV source inventories.
- ESPN remains a separate source; API-Football and football-data remain independent.
- The workflow validates credentials, not sports-data coverage for every competition or historical fixture.
- `SPORTAPI_KEY` is not consumed by the current match updater and is not validated in this release.
- A real Gradle build/test was not run in this environment because Gradle is unavailable.
