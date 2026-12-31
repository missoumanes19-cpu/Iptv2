#!/usr/bin/env python3
"""Fill missing line-ups in matches.json from SportAPI (https://sportapi.ai).

Requests are made only around kick-off and are capped per day. The key is never printed.
"""
import json
import os
import re
import time
import unicodedata
import urllib.error
import urllib.request
from datetime import datetime
from zoneinfo import ZoneInfo

BASE = "https://sportapi.ai/api/"
DAILY_LIMIT = int(os.environ.get("SPORTAPI_DAILY_LIMIT", "200"))  # free plan: 1000 a day, 7000 a month


def load(name, default):
    if not os.path.exists(name):
        return default
    with open(name, encoding="utf-8") as f:
        return json.load(f)


def save(name, data):
    with open(name, "w", encoding="utf-8") as f:
        json.dump(data, f, ensure_ascii=False, indent=2)


def norm(name):
    text = unicodedata.normalize("NFKD", name.lower()).encode("ascii", "ignore").decode()
    return " ".join(w for w in re.split(r"[^a-z0-9]+", text) if w and w not in {"fc", "cf", "afc", "sc"})


def same(a, b):
    a, b = norm(a), norm(b)
    return bool(a and b) and (a in b or b in a)


def row(position):
    """Pitch row from a position name; row 1 is the goalkeeper."""
    p = (position or "").lower()
    if "keeper" in p:
        return 1
    if "defensive mid" in p:
        return 3
    if "attacking mid" in p:
        return 5
    if "mid" in p:
        return 4
    if "back" in p or "defen" in p:
        return 2
    return 6


def lineup(side):
    starters = sorted(side.get("starters", []), key=lambda p: row(p.get("position")))
    if len(starters) != 11:
        return None
    counts, players = {}, []
    for p in starters:
        r = row(p.get("position"))
        counts[r] = counts.get(r, 0) + 1
        players.append({"n": p.get("shirt") or 0, "name": p.get("name", ""), "grid": f"{r}:{counts[r]}"})
    formation = "-".join(str(counts[r]) for r in sorted(counts) if r > 1)
    return {"formation": formation, "players": players}


def main():
    key = os.environ.get("SPORTAPI_KEY", "").strip()
    if not key:
        print("SPORTAPI_KEY: MISSING, skipped")
        return
    matches = load("matches.json", [])
    now = time.time()
    wanted = [m for m in matches
              if not (m.get("homeLineup") and m.get("awayLineup"))
              and -3 * 3600 < m["startTimeMs"] / 1000 - now < 3600]
    if not wanted:
        print("SportAPI: no match needs a line-up now")
        return

    day = time.strftime("%Y-%m-%d", time.gmtime(now))
    cache = load("sportapi_cache.json", {})
    if cache.get("day") != day:
        cache = {"day": day, "used": 0}

    def api(path):
        if cache["used"] >= DAILY_LIMIT:
            raise SystemExit("SportAPI: daily limit reached")
        cache["used"] += 1
        save("sportapi_cache.json", cache)
        time.sleep(1)
        req = urllib.request.Request(BASE + path, headers={"X-Api-Key": key, "User-Agent": "ANES-TV/1.0"})
        with urllib.request.urlopen(req, timeout=30) as response:
            return json.load(response)

    fixtures, changed = {}, False
    for match in wanted[:10]:
        start = match["startTimeMs"] / 1000
        # The provider's match calendar is kept in Central European time.
        date = datetime.fromtimestamp(start, ZoneInfo("Europe/Paris")).strftime("%Y-%m-%d")
        if date not in fixtures:
            fixtures[date] = api(f"fixtures/date/{date}").get("data", [])
        fixture_id = None
        for f in fixtures[date]:
            kickoff = datetime.fromisoformat(f["kickoff_utc"].replace("Z", "+00:00")).timestamp()
            if (abs(kickoff - start) < 3600
                    and any(same(f.get(k) or "", match["homeTeam"]) for k in ("home_team", "home_short"))
                    and any(same(f.get(k) or "", match["awayTeam"]) for k in ("away_team", "away_short"))):
                fixture_id = f["id"]
                break
        if fixture_id is None:
            continue
        answer = api(f"fixtures/{fixture_id}/lineups")
        if not answer.get("available"):
            continue
        for side, field in (("home", "homeLineup"), ("away", "awayLineup")):
            result = lineup((answer.get("data") or {}).get(side) or {})
            if result and not match.get(field):
                match[field] = result
                changed = True

    if changed:
        save("matches.json", matches)
    print(f"SportAPI: updated={changed}, requests today={cache['used']}")


if __name__ == "__main__":
    try:
        main()
    except urllib.error.HTTPError as e:
        raise SystemExit(f"SportAPI: REJECTED (HTTP {e.code}); 401 = wrong key, 429 = limit reached")
