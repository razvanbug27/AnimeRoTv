"""Validate and stage the uploaded Berserk (1997) Romanian SRT archive."""
from pathlib import Path
from concurrent.futures import ThreadPoolExecutor
from stage_dragon_ball import normalize, verify
from urllib.parse import quote
import argparse
import json
import re
import zipfile

ARCHIVE = Path("subtitles/www.subs.ro_berserk-kenpuu-denki-berserk-sezonul-1-1997.zip")
BASE = "https://anime-ro-tv.web.app/"
EXPECTED = set(range(1, 26))
SERVERS = "80,85,87,81,95,96,86,88,93,84,82,92,91,94"
PUBLIC = Path("public")
NAME = re.compile(r"(?:^|/)Berserk\.1997\.S01E(\d{2})\..*\.srt$", re.I)

def path(ep):
    return f"subtitles/35935/season-1/ep{ep:02d}-ro-plain.srt"

def embed(ep):
    return (f"https://bingeapi.st/embed/tv/35935/1/{ep}?sub_url="
            + quote(BASE + path(ep), safe="")
            + "&sub_label=" + quote("Română [AnimeRoTv]", safe="")
            + "&color=ef4444&bg=d02f2f&servers=" + SERVERS)

def check_catalog():
    titles = [a for a in json.loads(Path("anime.json").read_text(encoding="utf-8")) if a.get("id") == 33]
    if len(titles) != 1 or len(titles[0].get("episoade", [])) != 25:
        raise ValueError("Missing or incomplete Berserk catalog")
    for ep, entry in enumerate(titles[0]["episoade"], 1):
        if entry.get("nr") != ep or entry.get("sezon") != 1 or entry.get("surse") != [{"nume": "BingeAPI", "embed": embed(ep), "limba": "ro"}]:
            raise ValueError(f"Incorrect Berserk source for S01E{ep:02d}")

def stage():
    check_catalog()
    tracks = {}
    with zipfile.ZipFile(ARCHIVE) as archive:
        for entry in archive.infolist():
            if entry.is_dir():
                continue
            match = NAME.search(entry.filename)
            if not match:
                raise ValueError(f"Unexpected Berserk archive member: {entry.filename}")
            ep = int(match.group(1))
            if ep not in EXPECTED or ep in tracks or not 0 < entry.file_size < 500_000:
                raise ValueError(f"Unexpected or duplicate Berserk episode: {ep}")
            raw = archive.read(entry)
            data = normalize(raw, ep)
            if data.count(b"-->") != raw.count(b"-->") or data.count(b"-->") < 100:
                raise ValueError(f"Incomplete Berserk subtitles for episode {ep}")
            tracks[ep] = data
    if set(tracks) != EXPECTED or len(set(tracks.values())) != 25:
        raise ValueError("Missing or duplicate Berserk subtitle tracks")
    for ep, data in tracks.items():
        dest = PUBLIC / path(ep)
        dest.parent.mkdir(parents=True, exist_ok=True)
        dest.write_bytes(data)
    (PUBLIC / ARCHIVE).unlink(missing_ok=True)
    print(f"Validated and staged {len(tracks)} distinct Berserk S1 SRTs ({sum(d.count(b'-->') for d in tracks.values())} cues)")

def verify_live():
    with ThreadPoolExecutor(max_workers=4) as pool:
        list(pool.map(verify, map(path, sorted(EXPECTED))))
    print("Verified 25 Berserk SRT URLs: HTTP 200, exact bytes, CORS, text/plain UTF-8")

if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--verify-live", action="store_true")
    args = parser.parse_args()
    verify_live() if args.verify_live else stage()
