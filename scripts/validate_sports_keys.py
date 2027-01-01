#!/usr/bin/env python3
"""Check every match data source used by the project, without printing secrets or response bodies."""
import json
import os
import sys
import time
import urllib.error
import urllib.request

FEED = "https://raw.githubusercontent.com/missoumanes19-cpu/Iptv2/main/"


def check(label, url, secret=None, header=None, expect=None, optional=False):
    """Returns False when the source is unusable. An optional source without a key is skipped."""
    headers = {"User-Agent": "ANES-TV-Source-Validator/1.0"}
    if secret:
        key = os.environ.get(secret, "").strip()
        if not key:
            print(f"{label}: {'SKIPPED' if optional else 'MISSING'} (secret {secret} is not configured)")
            return optional
        headers[header] = key
    try:
        with urllib.request.urlopen(urllib.request.Request(url, headers=headers), timeout=20) as response:
            body = json.load(response)
        # API-Football answers HTTP 200 for a wrong key and reports it in "errors".
        if isinstance(body, dict) and body.get("errors"):
            print(f"{label}: REJECTED (the provider returned an error: key, quota or plan)")
            return False
        if expect is not None and not (isinstance(body, dict) and expect in body):
            print(f"{label}: UNEXPECTED RESPONSE")
            return False
        print(f"{label}: OK")
        return True
    except urllib.error.HTTPError as exc:
        print(f"{label}: REJECTED (HTTP {exc.code})")
    except Exception as exc:
        print(f"{label}: UNAVAILABLE ({type(exc).__name__})")
    return False


def main():
    today = time.strftime("%Y-%m-%d", time.gmtime())
    results = [
        check("API-Football", "https://v3.football.api-sports.io/status",
              "APIFOOTBALL_KEY", "x-apisports-key", expect="response"),
        check("ESPN", "https://site.api.espn.com/apis/site/v2/sports/soccer/eng.1/scoreboard", expect="events"),
        check("SportAPI", f"https://sportapi.ai/api/fixtures/date/{today}",
              "SPORTAPI_KEY", "X-Api-Key", expect="data", optional=True),
        check("football-data.org", "https://api.football-data.org/v4/competitions/PL",
              "FOOTBALLDATA_KEY", "X-Auth-Token", expect="code"),
        check("ANES feed matches.json", FEED + "matches.json"),
        check("ANES feed lineups.json", FEED + "lineups.json"),
    ]
    if not all(results):
        print("One or more sources failed. Secret values were not displayed.")
        return 1
    print("All checked sources passed.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
