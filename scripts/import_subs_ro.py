"""Import only operator-approved, redistribution-authorized subtitle files."""
import io
import json
import os
import re
import sys
import urllib.request
import zipfile
from pathlib import Path
from urllib.parse import urlparse

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "subtitles" / "generated"
API = "https://api.subs.ro/v1.0"
MAX_ARCHIVE = 20 * 1024 * 1024
MAX_TEXT = 2 * 1024 * 1024


class SafeRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        parsed = urlparse(newurl)
        if parsed.scheme != "https" or parsed.hostname not in (
            "api.subs.ro", "subs.ro", "cdn.subs.ro"
        ) or parsed.username or parsed.password or parsed.port:
            raise ValueError("Unapproved redirect")
        target = super().redirect_request(req, fp, code, msg, headers, newurl)
        if parsed.hostname not in ("api.subs.ro", "subs.ro"):
            target.remove_header("X-subs-api-key")
        return target


def get(path, key, limit):
    req = urllib.request.Request(
        API + path, headers={"X-Subs-Api-Key": key, "User-Agent": "AnimeRoTv subtitle importer"}
    )
    with urllib.request.build_opener(SafeRedirect()).open(req, timeout=20) as res:
        data = res.read(limit + 1)
    if len(data) > limit:
        raise ValueError("Response exceeds size limit")
    return data


def positive(value):
    if type(value) is not int or not 1 <= value <= 999999999:
        raise ValueError("Invalid numeric identifier")
    return value


def choose_member(z, season, episode, explicit=None, absolute_episode=None):
    files = [i for i in z.infolist() if not i.is_dir()
             and i.filename.lower().endswith(".srt")
             and i.file_size <= MAX_TEXT]
    if explicit is not None:
        matches = [i for i in files if i.filename == explicit]
    else:
        pattern = re.compile(
            rf"(?<![a-z0-9])(?:s0*{season}[ ._-]*e0*{episode}|0*{season}x0*{episode})(?![a-z0-9])",
            re.I,
        )
        matches = [i for i in files if pattern.search(i.filename.replace("\\", "/").split("/")[-1])]
        if not matches and absolute_episode is not None:
            number = positive(absolute_episode)
            # Absolute-numbered anime packs: match a whole episode number, not 10/100.
            absolute = re.compile(
                rf"(?i)(?:^|[^a-z0-9])(?:bleach[ ._-]*(?:ep(?:isode)?[ ._-]*)?0*{number}(?![a-z0-9])|(?:ep(?:isode)?[ ._-]*)0*{number}(?=[ ._-]|\s|\[|$))"
            )
            bare = re.compile(rf"^0*{number}$")
            for i in files:
                stem = i.filename.replace("\\", "/").split("/")[-1][:-4]
                if re.search(r"(?i)(?:s\d+[ ._-]*e\d+|\d+x\d+)", stem):
                    continue
                # Strip leading release-group tags before looking at episode numbering.
                stem = re.sub(r"^(?:\[[^\]]+\][ ._-]*)+", "", stem)
                if absolute.search(stem) or bare.fullmatch(stem):
                    matches.append(i)
    if len(matches) != 1:
        raise ValueError("No unique SRT for episode; specify exact archive member")
    return matches[0]


def to_srt(data):
    for encoding in ("utf-8-sig", "cp1250"):
        try:
            text = data.decode(encoding)
            break
        except UnicodeDecodeError:
            continue
    else:
        raise ValueError("Unsupported subtitle encoding")
    text = text.replace("\r\n", "\n").replace("\r", "\n").strip()
    if not re.search(r"(?m)^\d{2,}:\d{2}:\d{2},\d{3} --> \d{2,}:\d{2}:\d{2},\d{3}", text):
        raise ValueError("Not a valid SRT")
    return text + "\n"


def approved_rows():
    rows = json.loads((ROOT / "subtitles" / "approved.json").read_text(encoding="utf-8"))
    if not isinstance(rows, list) or len(rows) > 250:
        raise ValueError("Expected at most 250 approved episodes")
    return rows


def main():
    key = os.environ.get("SUBS_API_KEY", "").strip()
    OUT.mkdir(parents=True, exist_ok=True)
    for old in OUT.glob("*.srt"):
        old.unlink()
    manifest = {}
    details, archives = {}, {}
    rows = approved_rows()
    if not key:
        print("::warning::Subs.ro secret missing; preserving existing player fallback.")
        rows = []
    else:
        try:
            quota = json.loads(get("/quota", key, MAX_TEXT))
            if quota.get("status") != 200 or not isinstance(quota.get("quota"), dict):
                raise ValueError("Unexpected quota response")
            print("Subs.ro authentication successful.")
        except Exception as exc:
            print("::warning::Subs.ro authentication check failed:", type(exc).__name__, file=sys.stderr)
            rows = []
    for row in rows:
        stage = "configuration"
        try:
            if row.get("redistribution_authorized") is not True:
                continue
            tmdb, season, episode = (positive(row[k]) for k in ("tmdb", "season", "episode"))
            entry = f"{tmdb}-{season}-{episode}"
            if entry in manifest:
                continue
            # Check the specifically approved archive through the documented details endpoint.
            wanted = positive(row["subtitle_id"])
            stage = "archive metadata"
            if wanted not in details:
                details[wanted] = json.loads(get(f"/subtitle/{wanted}", key, MAX_TEXT)).get("item", {})
            item = details[wanted]
            imdb = str(row.get("imdb", ""))
            matches_id = str(item.get("tmdbid")) == str(tmdb) or (
                re.fullmatch(r"tt\d+", imdb) and str(item.get("imdbid")) == imdb
            )
            if str(item.get("id")) != str(wanted) or item.get("language") != "ro" or not matches_id:
                raise ValueError("Approved Romanian archive metadata does not match title")
            stage = "archive download"
            if wanted not in archives:
                archives[wanted] = get(f"/subtitle/{wanted}/download", key, MAX_ARCHIVE)
            stage = "ZIP and episode selection"
            with zipfile.ZipFile(io.BytesIO(archives[wanted])) as z:
                member = choose_member(z, season, episode, row.get("member"), row.get("absolute_episode"))
                stage = "SRT validation"
                content = to_srt(z.read(member))
            name = entry + ".srt"
            (OUT / name).write_text(content, encoding="utf-8")
            manifest[entry] = "subtitles/generated/" + name
            print(f"Prepared subtitle {entry} from archive {wanted}.")
        except Exception as exc:
            # Never log headers, API keys, subtitle text or exception URLs.
            print(f"::warning::Subtitle import failed during {stage}: {type(exc).__name__}", file=sys.stderr)
    (OUT / "manifest.json").write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8")
    print(f"Prepared {len(manifest)} approved subtitles.")


if __name__ == "__main__":
    main()
