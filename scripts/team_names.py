"""Strict team-name comparison shared by the match updaters (no substring matching)."""
import re
import unicodedata

NOISE = {"fc", "cf", "afc", "sc", "ac", "cd", "ud", "rc", "rcd", "club", "de", "and"}
GROUPS = [
    ("wolverhampton wanderers", "wolves"), ("tottenham hotspur", "tottenham", "spurs"),
    ("brighton hove albion", "brighton"), ("west ham united", "west ham"),
    ("newcastle united", "newcastle"), ("leeds united", "leeds"),
    ("nottingham forest", "nott m forest"), ("manchester city", "man city"),
    ("manchester united", "man united", "man utd"), ("paris saint germain", "paris sg", "psg"),
    ("inter", "internazionale", "inter milan", "internazionale milano"),
    ("bayern munich", "bayern munchen", "bayern"), ("atletico madrid", "atletico"),
    ("athletic", "athletic bilbao"), ("real betis", "betis", "real betis balompie"),
    ("real sociedad", "real sociedad futbol"), ("celta vigo", "celta"),
    ("alaves", "deportivo alaves"), ("sporting cp", "sporting lisbon"),
    ("ivory coast", "cote d ivoire"), ("czech republic", "czechia"),
    ("united states", "usa"), ("south korea", "korea republic"),
    ("dr congo", "congo dr"), ("cape verde", "cabo verde", "cape verde islands"),
]


def _plain(name):
    text = unicodedata.normalize("NFKD", (name or "").lower())
    text = "".join(c for c in text if not unicodedata.combining(c))
    return " ".join(w for w in re.split(r"[\W_]+", text) if w and w not in NOISE)


ALIASES = {_plain(alias): _plain(group[0]) for group in GROUPS for alias in group}


def norm(name):
    plain = _plain(name)
    return ALIASES.get(plain, plain)


def same(a, b):
    return bool(norm(a)) and norm(a) == norm(b)
