#!/usr/bin/env python3
"""Validate GitHub Actions sports API secrets without printing secret values."""
import os
import sys
import urllib.error
import urllib.request


def check(name: str, url: str, header: str) -> bool:
    key = os.environ.get(name, "").strip()
    if not key:
        print(f"{name}: MISSING (secret is not configured or was not passed to the job)")
        return False
    req = urllib.request.Request(url, headers={header: key, "User-Agent": "ANES-TV-Key-Validator/1.0"})
    try:
        with urllib.request.urlopen(req, timeout=20) as response:
            ok = 200 <= response.status < 300
            print(f"{name}: {'VALID' if ok else 'REJECTED'} (HTTP {response.status})")
            return ok
    except urllib.error.HTTPError as exc:
        # Never print response bodies; providers may echo request metadata.
        print(f"{name}: REJECTED (HTTP {exc.code})")
        return False
    except Exception as exc:
        print(f"{name}: UNAVAILABLE ({type(exc).__name__}); check network/provider status")
        return False


results = [
    check("APIFOOTBALL_KEY", "https://v3.football.api-sports.io/status", "x-apisports-key"),
    check("FOOTBALLDATA_KEY", "https://api.football-data.org/v4/competitions/PL", "X-Auth-Token"),
]
if not all(results):
    print("One or more credentials could not be validated. Secret values were not displayed.")
    sys.exit(1)
print("All configured sports API credentials passed their provider-specific checks.")
