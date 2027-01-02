#!/usr/bin/env bash
# Stage only the website, not the Android project or deployment credentials.
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p public
cp -r index.html tv.html tv.css premium.css anime.json video-sources.json manifest.webmanifest sw.js icon.svg animerotv-icon.webp robots.txt sitemap.xml sitemap.txt googleb421855ada6b6390.html googleb85cd770f0dd3f43.html assets intro subtitles public/
node scripts/web-routes.test.cjs
node scripts/christmas.test.cjs
node scripts/stage-web-routes.cjs public
python3 scripts/stage_dragon_ball.py
# Validate Chainsaw Man S1 independently of the catalog, before publishing any tracks.
python3 - <<'CHAINSAW_CHECK'
from pathlib import Path
from scripts.stage_dragon_ball import normalize

tracks = set()
for n in range(1, 13):
    path = Path(f"public/subtitles/114410/season-1/ep{n:02d}-ro-plain.srt")
    data = path.read_bytes()
    if not 0 < len(data) < 500_000 or data.count(b"-->") < 100 or normalize(data, n) != data or data in tracks:
        raise SystemExit(f"Invalid, incomplete or duplicate Chainsaw Man track: {path}")
    tracks.add(data)
print("Validated 12 Romanian Chainsaw Man S1 subtitle tracks")
CHAINSAW_CHECK

# Sword Art Online: validate all Romanian S1-S2 tracks and exact catalog links.
python3 - <<'SAO_CHECK'
import json, re
from pathlib import Path
from urllib.parse import urlparse, parse_qs

catalog = json.loads(Path("public/anime.json").read_text(encoding="utf-8"))
anime = [a for a in catalog if a.get("id") == 11757]
assert len(anime) == 1 and anime[0].get("completed") is False
episodes = anime[0]["episoade"]
expected = {(s,n) for s,count in [(1,25),(2,24)] for n in range(1,count+1)}
assert len(episodes) == 49 and {(e["sezon"],e["nr"]) for e in episodes} == expected
tracks = set()
for e in episodes:
    s,n = e["sezon"],e["nr"]
    rel = f"subtitles/45782/season-{s}/ep{n:02d}-ro-plain.srt"
    track = Path("public") / rel
    raw = track.read_bytes()
    text = raw.decode("utf-8")
    assert 0 < len(raw) < 500000 and len(re.findall(r"(?m)^\d\d:\d\d:\d\d,\d{3} --> \d\d:\d\d:\d\d,\d{3}", text)) >= 100
    assert raw not in tracks
    tracks.add(raw)
    source = e["surse"][0]
    url = urlparse(source["embed"])
    q = parse_qs(url.query)
    assert source["limba"] == "ro" and url.netloc == "bingeapi.st" and url.path == f"/embed/tv/45782/{s}/{n}"
    assert q.get("sub_url") == ["https://anime-ro-tv.web.app/" + rel]
print("Validated 49 Sword Art Online Romanian subtitle tracks and catalog URLs")
SAO_CHECK
node scripts/dragon-ball.test.cjs
python3 scripts/stage_berserk.py
# Accept the prepared archive as a single upload; publish only validated WebVTT files.
# The Apothecary Diaries S1: publish 24 licensed Romanian subtitle tracks.
apothecary_zip="subtitles/www.subs.ro_the-apothecary-diaries-kusuriya-no-hitorigoto-sezonul-1-2023.zip"
if [[ -f "$apothecary_zip" ]]; then
  python3 - "$apothecary_zip" <<'APOTHECARY_SUBTITLES'
import re, sys, zipfile
from pathlib import Path
# Optional timing estimate based on S01E01. Keep both existing tracks.
def retime_timestamp(match):
    h, m, s, ms = map(int, match.groups())
    original = ((h * 60 + m) * 60 + s) * 1000 + ms
    t = (original * 1001 + 480) // 960 - 10600
    if t < 0:
        raise ValueError("Negative retimed cue")
    return f"{t // 3600000:02}:{t // 60000 % 60:02}:{t // 1000 % 60:02},{t % 1000:03}"

def advance_timestamp(match):
    h, m, s, ms = map(int, match.groups())
    t = ((h * 60 + m) * 60 + s) * 1000 + ms - 5300
    if t < 0:
        raise ValueError("Subtitle starts before zero after adjustment")
    return f"{t // 3600000:02}:{t // 60000 % 60:02}:{t // 1000 % 60:02},{t % 1000:03}"

archive = Path(sys.argv[1])
target = Path("public/subtitles/220542/season-1")
target.mkdir(parents=True, exist_ok=True)
with zipfile.ZipFile(archive) as z:
    matches = {}
    for entry in z.infolist():
        m = re.fullmatch(r"The\.Apothecary\.Diaries\.S01\.VOYO\.WEB-DL/E(\d{2})\.srt", entry.filename)
        if not m:
            continue
        episode = int(m.group(1))
        if not 1 <= episode <= 24 or episode in matches or entry.file_size > 250_000:
            raise SystemExit("Invalid Apothecary Diaries subtitle archive")
        data = z.read(entry)
        for encoding in ("utf-8-sig", "cp1250", "cp1252"):
            try:
                content = data.decode(encoding)
                break
            except UnicodeDecodeError:
                continue
        else:
            raise SystemExit("Unknown subtitle encoding")
        if not re.search(r"\d\d:\d\d:\d\d[,\.]\d{3}\s*-->\s*\d\d:\d\d:\d\d[,\.]\d{3}", content):
            raise SystemExit("Subtitle timing missing")
        matches[episode] = content.replace("\r\n", "\n").replace("\r", "\n")
    if set(matches) != set(range(1,25)):
        raise SystemExit("Expected exactly 24 Apothecary Diaries subtitles")
    for episode, content in sorted(matches.items()):
        (target / f"ep{episode:02d}-ro.srt").write_text(content, encoding="utf-8")
        import html
        blocks = []
        shifted = []
        retimed = []
        for i, block in enumerate(re.split(r"\n[ \t]*\n+", content.strip()), 1):
            _, timing, dialogue = block.split("\n", 2)
            plain = html.unescape(re.sub(r"<[^>]+>|\{\\[^}]*\}", "", dialogue)).strip()
            if not plain:
                raise ValueError("Empty subtitle cue")
            blocks.append(f"{i}\n{timing}\n{plain}")
            adjusted = re.sub(r"(\d\d):(\d\d):(\d\d),(\d{3})", advance_timestamp, timing)
            shifted.append(f"{i}\n{adjusted}\n{plain}")
            scaled = re.sub(r"(\d\d):(\d\d):(\d\d),(\d{3})", retime_timestamp, timing)
            retimed.append(f"{i}\n{scaled}\n{plain}")
        (target / f"ep{episode:02d}-ro-sync2.srt").write_text("\n\n".join(retimed) + "\n", encoding="utf-8")
        (target / f"ep{episode:02d}-ro-minus5300ms.srt").write_text("\n\n".join(shifted) + "\n", encoding="utf-8")
        (target / f"ep{episode:02d}-ro-plain.srt").write_text("\n\n".join(blocks) + "\n", encoding="utf-8")
print("Staged 24 Apothecary Diaries Romanian subtitles and plain copies")
APOTHECARY_SUBTITLES
fi

sd_zip="subtitles/www.subs.ro_sakamoto-days-sezonul-1-2025.zip"
if [[ -f "$sd_zip" ]]; then
  python3 - "$sd_zip" <<'PY'
import re, sys, zipfile, pathlib, html
out = pathlib.Path('public/subtitles/sakamoto-days/season-1')
out.mkdir(parents=True, exist_ok=True)
with zipfile.ZipFile(sys.argv[1]) as archive:
    for ep in range(1,23):
        options = [n for n in archive.namelist() if f'S01E{ep:02d}.' in n and n.endswith('-VARYG.srt')]
        name = min(options, key=lambda n: ('REPACK' not in n, 'MULTi' in n, n))
        data = archive.read(name).decode('utf-8-sig').replace('\r','')
        data = html.unescape(re.sub(r'<[^>\n]*>|\{\\[^}]*\}', '', data))
        cues = []
        for block in re.split(r'\n[ \t]*\n+', data.strip()):
            lines = block.strip().splitlines()
            if len(lines)<2 or ' --> ' not in lines[1]:
                raise ValueError(name)
            if ''.join(lines[2:]).strip():
                cues.append(str(len(cues)+1)+'\n'+'\n'.join(lines[1:]))
        if not cues:
            raise ValueError(name)
        (out / f'ep{ep:02d}-ro-plain.srt').write_text('\n\n'.join(cues)+'\n', encoding='utf-8')
PY
  rm -f "public/$sd_zip"
fi

fma_zip="subtitles/AnimeRoTV-FMA-subtitles.zip"
if [[ -f "$fma_zip" ]]; then
  python3 - "$fma_zip" <<'PY'
import sys
import zipfile
from pathlib import Path
expected = {f"subtitles/5114/ep{i:02d}-ro.vtt" for i in range(1, 65)}
with zipfile.ZipFile(sys.argv[1]) as archive:
    names = [entry.filename for entry in archive.infolist() if not entry.is_dir()]
    if len(names) != 64 or set(names) != expected:
        raise SystemExit("Expected exactly 64 consecutively numbered FMA WebVTT files")
    for name in sorted(expected):
        info = archive.getinfo(name)
        if not 0 < info.file_size < 500_000:
            raise SystemExit(f"Unexpected subtitle size: {name}")
        data = archive.read(name)
        content = data.decode("utf-8-sig")
        if not content.startswith("WEBVTT") or "-->" not in content:
            raise SystemExit(f"Invalid WebVTT: {name}")
        target = Path("public") / name
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_bytes(data)
        if name.endswith(".vtt"):
            import re
            import html
            cues = []
            for block in re.split(r"\n[ \t]*\n", content.replace("\r\n", "\n").strip()):
                lines = block.splitlines()
                if not lines or lines[0].startswith(("NOTE", "STYLE", "REGION")):
                    continue
                for index, line in enumerate(lines):
                    match = re.match(r"^(\d{2}:\d{2}:\d{2}\.\d{3})\s+-->\s+(\d{2}:\d{2}:\d{2}\.\d{3})(?:\s|$)", line)
                    if match:
                        body = html.unescape(re.sub(r"<[^>]*>", "", "\n".join(lines[index+1:]))).strip()
                        if body:
                            start, end = (x.replace(".", ",") for x in match.groups())
                            cues.append(f"{len(cues)+1}\n{start} --> {end}\n{body}")
                        break
            expected_count = len(re.findall(r"^\d{2}:\d{2}:\d{2}\.\d{3}\s+-->", content, re.M))
            if not cues or len(cues) != expected_count:
                raise SystemExit(f"Subtitle conversion mismatch: {name}: {len(cues)} / {expected_count}")
            target.with_suffix(".srt").write_text("\n\n".join(cues) + "\n", encoding="utf-8")
            print(f"Staged {target.with_suffix('.srt').name}: {len(cues)} cues")
PY
  test "$(find public/subtitles/5114 -maxdepth 1 -name 'ep??-ro.vtt' -type f | wc -l)" -eq 64
  test "$(find public/subtitles/5114 -maxdepth 1 -name 'ep??-ro.srt' -type f | wc -l)" -eq 64
  echo 'Staged 64 FMA WebVTT and 64 SRT subtitles'
  rm -f public/subtitles/AnimeRoTV-FMA-subtitles.zip
fi
# Accept either the prepared archives or the original user-uploaded subtitle archives.
opm_zip="subtitles/AnimeRoTV-OnePunchMan-S3-subtitles.zip"
opm_s1_zip="subtitles/AnimeRoTV-OnePunchMan-S1-subtitles.zip"
opm_original_s3="subtitles/www.subs.ro_one-punch-man-one-punch-man-wanpanman-sezonul-3-2015.zip"
opm_original_s1="subtitles/www.subs.ro_one-punch-man-one-punch-man-wanpanman-sezonul-1-2015.zip"
if [[ ! -f "$opm_zip" && -f "$opm_original_s3" ]]; then opm_zip="$opm_original_s3"; fi
if [[ ! -f "$opm_s1_zip" && -f "$opm_original_s1" ]]; then opm_s1_zip="$opm_original_s1"; fi
for season in 1 3; do
  if [[ "$season" == 1 ]]; then archive="$opm_s1_zip"; else archive="$opm_zip"; fi
  [[ -f "$archive" ]] || continue
  python3 - "$archive" "$season" <<'PY'
import re
import sys
import zipfile
from pathlib import Path
archive_path, season = sys.argv[1], int(sys.argv[2])
episodes = set(range(1 if season == 1 else 0, 13))
original = Path(archive_path).name.startswith("www.subs.ro_")
files = {}
with zipfile.ZipFile(archive_path) as archive:
    for info in archive.infolist():
        if info.is_dir():
            continue
        name = info.filename
        if not 0 < info.file_size < 500_000:
            raise SystemExit(f"Unexpected subtitle size: {name}")
        if original:
            pattern = r"One-Punch\.Man\.S01E(\d{2})\.WEB\.ro\.srt" if season == 1 else r"\[SubsPlease\] One-Punch Man S3 - (\d{2}) \(1080p\) \[[0-9A-F]{8}\]\.srt"
            match = re.fullmatch(pattern, Path(name).name)
        else:
            match = re.fullmatch(rf"subtitles/30276/season-{season}/ep(\d{{2}})-ro\.srt", name)
        if not match or int(match[1]) not in episodes:
            raise SystemExit(f"Unexpected subtitle filename: {name}")
        episode = int(match[1])
        encoding = "cp1250" if original and season == 1 else "utf-8-sig"
        content = archive.read(info).decode(encoding).replace("\r\n", "\n").replace("\r", "\n")
        if not re.search(r"(?m)^\s*\d{2}:\d{2}:\d{2},\d{3}\s*-->\s*\d{2}:\d{2}:\d{2},\d{3}", content):
            raise SystemExit(f"Invalid SRT: {name}")
        if episode in files and files[episode] != content:
            raise SystemExit(f"Conflicting subtitle versions: episode {episode}")
        files[episode] = content
if set(files) != episodes:
    raise SystemExit(f"Missing episode subtitles: {episodes - set(files)}")
for episode, content in sorted(files.items()):
    target = Path(f"public/subtitles/30276/season-{season}/ep{episode:02d}-ro.srt")
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_bytes(content.encode("utf-8"))
    # Use the same plain SRT structure as the successful episode 2 test.
    blocks = re.split(r"\n[ \t]*\n", content.strip())
    plain = []
    for block in blocks:
        lines = block.splitlines()
        if len(lines) < 3 or not re.fullmatch(r"\d+", lines[0].strip()) or not re.fullmatch(r"\d{2}:\d{2}:\d{2},\d{3} --> \d{2}:\d{2}:\d{2},\d{3}", lines[1]):
            raise SystemExit(f"Invalid OPM subtitle cue: season {season} episode {episode}")
        body = re.sub(r"</?(?:i|b|u|font)(?:\s+[^>]*)?>", "", "\n".join(lines[2:]), flags=re.I)
        if not body.strip():
            raise SystemExit(f"Empty OPM subtitle cue: season {season} episode {episode}")
        plain.append(f"{len(plain)+1}\n{lines[1]}\n{body}")
    if not plain or len(plain) != len(blocks):
        raise SystemExit("OPM subtitle conversion mismatch")
    if season == 1 and episode == 2 and len(plain) != 290:
        raise SystemExit("Unexpected OPM episode 2 cue count")
    target.with_name(f"ep{episode:02d}-ro-plain.srt").write_bytes(("\n\n".join(plain)+"\n").encode("utf-8"))
    print(f"Staged OPM S{season}E{episode:02d} plain SRT: {len(plain)} cues")
print(f"Staged {len(files)} OPM season {season} SRT subtitles")
PY
done
# Publish only extracted subtitle files, not archives.
for archive in "$opm_zip" "$opm_s1_zip" "$opm_original_s1" "$opm_original_s3"; do
  rm -f "public/$archive"
done
# Import the prepared Romanian Jujutsu Kaisen S1 archive.
jjk_zip=""
for candidate in "subtitles/AnimeRoTV_Jujutsu_Kaisen_S01_RO_E01-E13.zip" "subtitles/AnimeRoTV_Jujutsu_Kaisen_S01_RO_E01-E13(1).zip"; do
  if [[ -f "$candidate" ]]; then
    if [[ -n "$jjk_zip" ]]; then
      echo "Keep only one Jujutsu Kaisen subtitle archive" >&2
      exit 1
    fi
    jjk_zip="$candidate"
  fi
done
if [[ -n "$jjk_zip" ]]; then
  python3 - "$jjk_zip" <<'PY'
import re
import sys
import zipfile
from pathlib import Path
expected = {f"subtitles/95479/s01/ep{i:02d}-ro.srt" for i in range(1, 14)}
cue = re.compile(r"(?m)^[ \t]*(\d+)[ \t]*\n(\d{2}:\d{2}:\d{2},\d{3} --> \d{2}:\d{2}:\d{2},\d{3})[ \t]*\n")
with zipfile.ZipFile(sys.argv[1]) as archive:
    entries = [info for info in archive.infolist() if not info.is_dir()]
    if len(entries) != 13 or {info.filename for info in entries} != expected:
        raise SystemExit("Expected exactly JJK S1 episodes 01–13")
    for info in sorted(entries, key=lambda x: x.filename):
        if not 0 < info.file_size < 500_000:
            raise SystemExit(f"Unexpected subtitle size: {info.filename}")
        content = archive.read(info).decode("utf-8-sig").replace("\r\n", "\n").replace("\r", "\n")
        matches = list(cue.finditer(content))
        if not matches or content[:matches[0].start()].strip():
            raise SystemExit(f"Invalid SRT: {info.filename}")
        if [int(m[1]) for m in matches] != list(range(1, len(matches)+1)):
            raise SystemExit(f"Unexpected subtitle numbering: {info.filename}")
        plain, normal = [], []
        for i, match in enumerate(matches):
            end = matches[i+1].start() if i+1 < len(matches) else len(content)
            original = "\n".join(line for line in content[match.end():end].strip().splitlines() if line.strip())
            body = re.sub(r"</?(?:i|b|u|font)(?:\s+[^>]*)?>", "", original, flags=re.I)
            if not body.strip():
                raise SystemExit(f"Empty subtitle cue: {info.filename} #{i+1}")
            normal.append(f"{i+1}\n{match[2]}\n{original}")
            plain.append(f"{i+1}\n{match[2]}\n{body}")
        target = Path("public/subtitles/95479/season-1") / Path(info.filename).name
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_text("\n\n".join(normal)+"\n", encoding="utf-8")
        target.with_name(target.stem + "-plain.srt").write_text("\n\n".join(plain)+"\n", encoding="utf-8")
        print(f"Staged JJK {target.name}: {len(plain)} cues")
PY
  rm -f "public/$jjk_zip"
fi
# Publish the rights-cleared HxH archive with absolute episode numbering (cue-header parser).
hxh_zip="subtitles/www.subs.ro_hunter-x-hunter-sezoanele-1-6-2011.zip"
if [[ -f "$hxh_zip" ]]; then
  python3 scripts/stage_hxh.py "$hxh_zip" --output public/subtitles/11061/season-1
  test "$(find public/subtitles/11061/season-1 -maxdepth 1 -name 'ep???-ro.srt' -type f | wc -l)" -eq 148
  rm -f "public/$hxh_zip"
fi
# Monster: user has confirmed permission to distribute these subtitles.
monster_zip="subtitles/Monster-subtitles.zip"
rm -f public/subtitles/www.subs.ro_monster-sezonul-1-2004.rar public/subtitles/www.subs.ro_monster-sezonul-1-2004.zip public/subtitles/Monster-subtitles.zip
if [[ -f "$monster_zip" ]]; then
  rm -rf public/subtitles/19
  python3 - "$monster_zip" --output public/subtitles/19 --rights-cleared <<'MONSTER_PY'
#!/usr/bin/env python3
"""Validate and convert a rights-cleared local Monster SRT set to WebVTT.

Accept a genuine ZIP or a local extracted directory. This tool neither downloads
nor deploys any content. Use only subtitles you are authorized to distribute.
"""
import argparse
from pathlib import Path
import re
import tempfile
import zipfile

NAME = re.compile(r"^\[AnimeKayo\] Monster - (\d{2}) - .+\.srt$", re.I)
TIME = re.compile(r"^(\d{2}:\d{2}:\d{2},\d{3})[ \t]+-->[ \t]+(\d{2}:\d{2}:\d{2},\d{3})[ \t]*$")
EXPECTED = set(range(1, 75))


def milliseconds(stamp):
    h, m, s, ms = map(int, re.split("[:,]", stamp))
    if m >= 60 or s >= 60:
        raise ValueError(f"Invalid timestamp: {stamp}")
    return ((h * 60 + m) * 60 + s) * 1000 + ms


def convert(text):
    text = text.replace("\r\n", "\n").replace("\r", "\n").strip("\ufeff \n\t")
    blocks = re.split(r"\n[ \t]*\n", text)
    cues = []
    previous = -1
    for block in blocks:
        lines = block.splitlines()
        if len(lines) < 3 or not lines[0].strip().isdigit():
            raise ValueError("Malformed SRT cue")
        timing = TIME.fullmatch(lines[1].strip())
        if not timing:
            raise ValueError("Malformed SRT timing")
        start, end = timing.groups()
        start_ms, end_ms = milliseconds(start), milliseconds(end)
        if end_ms <= start_ms or start_ms < previous:
            raise ValueError("Invalid or out-of-order cue")
        previous = start_ms
        body = "\n".join(lines[2:]).strip()
        if not body:
            raise ValueError("Empty cue")
        cues.append(f"{start.replace(',', '.')} --> {end.replace(',', '.')}\n{body}")
    if not cues:
        raise ValueError("No subtitle cues")
    return "WEBVTT\n\n" + "\n\n".join(cues) + "\n", len(cues)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("input", type=Path, help="Local ZIP archive or extracted subtitle directory")
    parser.add_argument("--output", type=Path, required=True, help="New output directory")
    parser.add_argument("--encoding", choices=["utf-8-sig", "cp1250", "cp1252"], default="utf-8-sig")
    parser.add_argument("--rights-cleared", action="store_true", help="Confirm rights to use the subtitles")
    args = parser.parse_args()
    if not args.rights_cleared:
        parser.error("Use --rights-cleared only if you have the required rights.")
    if not args.input.exists() or args.output.exists():
        parser.error("Input must exist and output must not exist.")
    files = {}

    def add(name, size, read):
        match = NAME.fullmatch(Path(name).name)
        if not match:
            raise SystemExit(f"Unexpected subtitle filename: {name}")
        episode = int(match[1])
        if episode not in EXPECTED or episode in files:
            raise SystemExit(f"Unexpected or duplicate episode: {episode}")
        if not 0 < size < 500_000:
            raise SystemExit(f"Unexpected subtitle size: episode {episode}")
        files[episode] = read()

    if args.input.is_dir():
        for path in args.input.rglob("*"):
            if not path.is_symlink() and path.is_file() and path.suffix.lower() == ".srt":
                add(path.name, path.stat().st_size, path.read_bytes)
    elif zipfile.is_zipfile(args.input):
        with zipfile.ZipFile(args.input) as archive:
            for info in archive.infolist():
                if not info.is_dir() and info.filename.lower().endswith(".srt"):
                    add(info.filename, info.file_size, lambda: archive.read(info))
    else:
        parser.error("Input is not a valid ZIP or directory.")
    if set(files) != EXPECTED:
        raise SystemExit(f"Missing episodes: {sorted(EXPECTED - set(files))}")
    converted = {}
    for episode, data in sorted(files.items()):
        try:
            content = data.decode(args.encoding).replace("\r\n", "\n").replace("\r", "\n").strip("\ufeff \n\t")
            vtt, count = convert(content)
            converted[episode] = (content + "\n", vtt, count)
        except (UnicodeError, ValueError) as error:
            raise SystemExit(f"Episode {episode}: {error}") from error
    args.output.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=args.output.parent) as tmp:
        staged = Path(tmp) / "validated"
        staged.mkdir()
        for episode, (srt, vtt, count) in converted.items():
            (staged / f"ep{episode:02d}-ro.srt").write_text(srt, encoding="utf-8")
            (staged / f"ep{episode:02d}-ro.vtt").write_text(vtt, encoding="utf-8")
            print(f"Episode {episode:02d}: {count} cues")
        staged.rename(args.output)
    print(f"Validated and converted {len(converted)} episodes. Nothing published.")


if __name__ == "__main__":
    main()
MONSTER_PY
  test "$(find public/subtitles/19 -maxdepth 1 -name 'ep??-ro.srt' -type f | wc -l)" -eq 74
  test "$(find public/subtitles/19 -maxdepth 1 -name 'ep??-ro.vtt' -type f | wc -l)" -eq 74
fi
if [[ -f assets/AnimeRoTv_Christmas_Final_No_Voice.mp4 ]]; then
  cp assets/AnimeRoTv_Christmas_Final_No_Voice.mp4 public/assets/xmas-intro.mp4
elif [[ -f assets/xmas-intro.mp4 ]]; then
  cp assets/xmas-intro.mp4 public/assets/xmas-intro.mp4
elif [[ -f assets/AnimeRoTv_Christmas_Final_No_Voice.mov ]]; then
  ffmpeg -hide_banner -loglevel error -y -i assets/AnimeRoTv_Christmas_Final_No_Voice.mov -map 0:v:0 -map 0:a:0 -c:v libx264 -preset fast -crf 18 -pix_fmt yuv420p -c:a aac -b:a 192k -movflags +faststart public/assets/xmas-intro.mp4
elif [[ -f assets/xmas-intro.mov ]]; then
  ffmpeg -hide_banner -loglevel error -y -i assets/xmas-intro.mov -i assets/xmas-intro.mp3 -map 0:v:0 -map 1:a:0 -c:v libx264 -preset fast -crf 20 -pix_fmt yuv420p -c:a aac -b:a 96k -af apad -shortest -movflags +faststart public/assets/xmas-intro.mp4
fi
echo "Website files staged in public/"
if [[ "${1:-}" == deploy ]]; then
  # Use an explicit config so a mistyped local public directory cannot deploy a placeholder.
  printf '%s\n' '{"hosting":{"public":"public","ignore":["firebase.json","**/.*","**/node_modules/**"],"headers":[{"source":"/subtitles/65931/season-1/ep01-ro-plain.srt","headers":[{"key":"Access-Control-Allow-Origin","value":"*"},{"key":"Content-Type","value":"text/plain; charset=utf-8"},{"key":"Cache-Control","value":"no-cache, max-age=0, must-revalidate"}]},{"source":"/subtitles/45782/season-1/*.srt","headers":[{"key":"Access-Control-Allow-Origin","value":"*"},{"key":"Content-Type","value":"text/plain; charset=utf-8"},{"key":"Cache-Control","value":"no-cache, max-age=0, must-revalidate"}]},{"source":"/subtitles/45782/season-2/*.srt","headers":[{"key":"Access-Control-Allow-Origin","value":"*"},{"key":"Content-Type","value":"text/plain; charset=utf-8"},{"key":"Cache-Control","value":"no-cache, max-age=0, must-revalidate"}]},{"source":"/subtitles/35935/season-1/*.srt","headers":[{"key":"Access-Control-Allow-Origin","value":"*"},{"key":"Content-Type","value":"text/plain; charset=utf-8"},{"key":"Cache-Control","value":"no-cache, max-age=0, must-revalidate"}]},{"source":"/subtitles/220542/season-1/*.srt","headers":[{"key":"Access-Control-Allow-Origin","value":"*"},{"key":"Content-Type","value":"text/plain; charset=utf-8"},{"key":"Cache-Control","value":"no-cache, max-age=0, must-revalidate"}]},{"source":"/subtitles/sakamoto-days/season-1/*.srt","headers":[{"key":"Access-Control-Allow-Origin","value":"*"},{"key":"Content-Type","value":"text/plain; charset=utf-8"},{"key":"Cache-Control","value":"no-cache, max-age=0, must-revalidate"}]},{"source":"/subtitles/12609/season-1/*.srt","headers":[{"key":"Access-Control-Allow-Origin","value":"*"},{"key":"Content-Type","value":"text/plain; charset=utf-8"},{"key":"Cache-Control","value":"no-cache, max-age=0, must-revalidate"}]},{"source":"/subtitles/5114/*.vtt","headers":[{"key":"Access-Control-Allow-Origin","value":"*"},{"key":"Content-Type","value":"text/vtt; charset=utf-8"},{"key":"Cache-Control","value":"no-cache, max-age=0, must-revalidate"}]},{"source":"/subtitles/19/*.srt","headers":[{"key":"Access-Control-Allow-Origin","value":"*"},{"key":"Content-Type","value":"text/plain; charset=utf-8"},{"key":"Cache-Control","value":"no-cache, max-age=0, must-revalidate"}]},{"source":"/subtitles/19/*.vtt","headers":[{"key":"Access-Control-Allow-Origin","value":"*"},{"key":"Content-Type","value":"text/vtt; charset=utf-8"},{"key":"Cache-Control","value":"no-cache, max-age=0, must-revalidate"}]},{"source":"/subtitles/5114/*.srt","headers":[{"key":"Access-Control-Allow-Origin","value":"*"},{"key":"Content-Type","value":"text/plain; charset=utf-8"},{"key":"Cache-Control","value":"no-cache, max-age=0, must-revalidate"}]},{"source":"/subtitles/30276/season-3/*.srt","headers":[{"key":"Access-Control-Allow-Origin","value":"*"},{"key":"Content-Type","value":"text/plain; charset=utf-8"},{"key":"Cache-Control","value":"no-cache, max-age=0, must-revalidate"}]},{"source":"/subtitles/30276/season-1/*.srt","headers":[{"key":"Access-Control-Allow-Origin","value":"*"},{"key":"Content-Type","value":"text/plain; charset=utf-8"},{"key":"Cache-Control","value":"no-cache, max-age=0, must-revalidate"}]},{"source":"/subtitles/114410/season-1/*.srt","headers":[{"key":"Access-Control-Allow-Origin","value":"*"},{"key":"Content-Type","value":"text/plain; charset=utf-8"},{"key":"Cache-Control","value":"no-cache, max-age=0, must-revalidate"}]},{"source":"/subtitles/95479/season-1/*.srt","headers":[{"key":"Access-Control-Allow-Origin","value":"*"},{"key":"Content-Type","value":"text/plain; charset=utf-8"},{"key":"Cache-Control","value":"no-cache, max-age=0, must-revalidate"}]},{"source":"/subtitles/11061/season-1/*.srt","headers":[{"key":"Access-Control-Allow-Origin","value":"*"},{"key":"Content-Type","value":"text/plain; charset=utf-8"},{"key":"Cache-Control","value":"no-cache, max-age=0, must-revalidate"}]},{"source":"/assets/sync-firebase-config.json","headers":[{"key":"Access-Control-Allow-Origin","value":"*"},{"key":"Cache-Control","value":"no-store"},{"key":"Content-Type","value":"application/json; charset=utf-8"}]}],"redirects":[{"source":"/download","destination":"https://github.com/razvanbug27/AnimeRoTv/releases/latest/download/app-debug.apk","type":302},{"source":"/download/","destination":"https://github.com/razvanbug27/AnimeRoTv/releases/latest/download/app-debug.apk","type":302}]}}' > firebase-deploy.json
  # Resolve the registered public Web SDK configuration using the existing authenticated CLI.
  # Hosting remains independent: a missing Sync setup cannot break unrelated website publishing.
  node sync-backend/export-web-config.cjs public/assets/sync-firebase-config.json || echo "Sync setup still required; no credentials or guessed config published."
  test -s public/index.html && test -s public/tv.html && test -s public/tv.css && test -s public/premium.css && test -s public/assets/web-aesthetic.css
  firebase deploy --config firebase-deploy.json --only hosting --project anime-ro-tv
  python3 - <<'CHAINSAW_LIVE'
from concurrent.futures import ThreadPoolExecutor
from scripts.stage_dragon_ball import verify

paths = [f"subtitles/114410/season-1/ep{n:02d}-ro-plain.srt" for n in range(1, 13)]
with ThreadPoolExecutor(max_workers=4) as pool:
    list(pool.map(verify, paths))
print("Verified 12 Chainsaw Man Firebase URLs for BingeAPI: HTTP 200, exact bytes, CORS, text/plain UTF-8")
CHAINSAW_LIVE

  python3 - <<'SAO_LIVE'
from concurrent.futures import ThreadPoolExecutor
from scripts.stage_dragon_ball import verify
paths = [f"subtitles/45782/season-{s}/ep{n:02d}-ro-plain.srt" for s,count in [(1,25),(2,24)] for n in range(1,count+1)]
with ThreadPoolExecutor(max_workers=6) as pool:
    list(pool.map(verify, paths))
print("Verified 49 Sword Art Online Firebase URLs (exact bytes, CORS, text/plain UTF-8)")
SAO_LIVE
  python3 scripts/stage_dragon_ball.py --verify-live
  python3 scripts/stage_berserk.py --verify-live
  if [[ -f "$fma_zip" ]]; then
    # Check every public subtitle against the staged file and its CORS/MIME headers.
    tmp="$(mktemp -d)"
    trap 'rm -rf "$tmp"' EXIT
    for ep in $(seq -w 1 64); do
      file="ep${ep}-ro.vtt"
      echo "Checking $file"
      curl --fail --silent --show-error --retry 6 --retry-all-errors --retry-delay 5 --connect-timeout 10 --max-time 20 \
        -H 'Origin: https://bingeapi.st' -H 'Cache-Control: no-cache' -D "$tmp/headers" \
        "https://anime-ro-tv.web.app/subtitles/5114/$file" -o "$tmp/subtitle"
      cmp "$tmp/subtitle" "public/subtitles/5114/$file"
      grep -Eiq '^access-control-allow-origin:[[:space:]]*\*' "$tmp/headers"
      grep -Eiq '^content-type:[[:space:]]*text/vtt' "$tmp/headers"
    done
    echo "Verified all 64 FMA subtitle URLs and CORS headers"
    for ep in $(seq -w 1 64); do
      file="ep${ep}-ro.srt"
      curl --fail --silent --show-error --retry 6 --retry-all-errors --retry-delay 5 --connect-timeout 10 --max-time 20 \
        -H 'Origin: https://bingeapi.st' -D "$tmp/headers" \
        "https://anime-ro-tv.web.app/subtitles/5114/$file" -o "$tmp/subtitle"
      cmp "$tmp/subtitle" "public/subtitles/5114/$file"
      grep -Eiq '^access-control-allow-origin:[[:space:]]*\*' "$tmp/headers"
      grep -Eiq '^content-type:[[:space:]]*text/plain' "$tmp/headers"
    done
    echo "Verified all 64 FMA SRT URLs and headers"
  fi
  if [[ -f "$opm_zip" ]]; then
    opm_tmp="$(mktemp -d)"
    for ep in $(seq -w 0 12); do
      file="ep${ep}-ro.srt"
      curl --fail --silent --show-error --retry 6 --retry-all-errors --retry-delay 5 --connect-timeout 10 --max-time 20 \
        -H 'Origin: https://bingeapi.st' -D "$opm_tmp/headers" \
        "https://anime-ro-tv.web.app/subtitles/30276/season-3/$file" -o "$opm_tmp/subtitle"
      cmp "$opm_tmp/subtitle" "public/subtitles/30276/season-3/$file"
      grep -Eiq '^access-control-allow-origin:[[:space:]]*\*' "$opm_tmp/headers"
      grep -Eiq '^content-type:[[:space:]]*text/plain' "$opm_tmp/headers"
    done
    rm -rf "$opm_tmp"
    echo "Verified all 13 OPM S3 subtitle URLs and headers"
  fi
  if [[ -f "$opm_s1_zip" ]]; then
    opm_s1_tmp="$(mktemp -d)"
    for ep in $(seq -w 1 12); do
      file="ep${ep}-ro.srt"
      curl --fail --silent --show-error --retry 6 --retry-all-errors --retry-delay 5 --connect-timeout 10 --max-time 20 \
        -H 'Origin: https://bingeapi.st' -D "$opm_s1_tmp/headers" \
        "https://anime-ro-tv.web.app/subtitles/30276/season-1/$file" -o "$opm_s1_tmp/subtitle"
      cmp "$opm_s1_tmp/subtitle" "public/subtitles/30276/season-1/$file"
      grep -Eiq '^access-control-allow-origin:[[:space:]]*\*' "$opm_s1_tmp/headers"
      grep -Eiq '^content-type:[[:space:]]*text/plain' "$opm_s1_tmp/headers"
    done
    rm -rf "$opm_s1_tmp"
    echo "Verified all 12 OPM S1 subtitle URLs and headers"
  fi
  for season in 1 3; do
    if [[ "$season" == 1 ]]; then archive="$opm_s1_zip"; first=1; else archive="$opm_zip"; first=0; fi
    [[ -f "$archive" ]] || continue
    plain_tmp="$(mktemp -d)"
    for number in $(seq "$first" 12); do
      printf -v file 'ep%02d-ro-plain.srt' "$number"
      path="subtitles/30276/season-$season/$file"
      curl --fail --silent --show-error --retry 6 --retry-all-errors --retry-delay 5 --connect-timeout 10 --max-time 20 \
        -H 'Origin: https://bingeapi.st' -D "$plain_tmp/headers" \
        "https://anime-ro-tv.web.app/$path" -o "$plain_tmp/subtitle"
      cmp "$plain_tmp/subtitle" "public/$path"
      grep -Eiq '^access-control-allow-origin:[[:space:]]*\*' "$plain_tmp/headers"
      grep -Eiq '^content-type:[[:space:]]*text/plain' "$plain_tmp/headers"
    done
    rm -rf "$plain_tmp"
    echo "Verified all plain SRT URLs for OPM season $season"
  done
  if [[ -n "$jjk_zip" ]]; then
    jjk_tmp="$(mktemp -d)"
    for ep in $(seq -w 1 13); do
      for suffix in "-ro.srt" "-ro-plain.srt"; do
        path="subtitles/95479/season-1/ep${ep}${suffix}"
        curl --fail --silent --show-error --retry 6 --retry-all-errors --retry-delay 5 --connect-timeout 10 --max-time 20 \
          -H 'Origin: https://bingeapi.st' -D "$jjk_tmp/headers" \
          "https://anime-ro-tv.web.app/$path" -o "$jjk_tmp/subtitle"
        cmp "$jjk_tmp/subtitle" "public/$path"
        grep -Eiq '^access-control-allow-origin:[[:space:]]*\*' "$jjk_tmp/headers"
        grep -Eiq '^content-type:[[:space:]]*text/plain' "$jjk_tmp/headers"
      done
    done
    rm -rf "$jjk_tmp"
    echo "Verified all 13 JJK SRT and plain SRT subtitle URLs"
  fi
  if [[ -f "$hxh_zip" ]]; then
    hxh_tmp="$(mktemp -d)"
    for ep in $(seq -w 1 148); do
      path="subtitles/11061/season-1/ep${ep}-ro.srt"
      curl --fail --silent --show-error --retry 4 --retry-all-errors --connect-timeout 10 --max-time 20 -H 'Origin: https://example.com' -D "$hxh_tmp/headers" "https://anime-ro-tv.web.app/$path" -o "$hxh_tmp/subtitle"
      cmp "$hxh_tmp/subtitle" "public/$path"
      grep -Eiq '^access-control-allow-origin:[[:space:]]*\*' "$hxh_tmp/headers"
      grep -Eiq '^content-type:[[:space:]]*text/plain' "$hxh_tmp/headers"
    done
    rm -rf "$hxh_tmp"
    echo "Verified all 148 HxH SRT URLs and headers"
  fi
  if [[ -f "$monster_zip" ]]; then
    monster_tmp="$(mktemp -d)"
    for ep in $(seq -w 1 74); do
      path="subtitles/19/ep${ep}-ro.srt"
      curl --fail --silent --show-error --retry 4 --retry-all-errors --connect-timeout 10 --max-time 20 -H 'Origin: https://bingeapi.st' -D "$monster_tmp/headers" "https://anime-ro-tv.web.app/$path" -o "$monster_tmp/subtitle"
      cmp "$monster_tmp/subtitle" "public/$path"
      grep -Eiq '^access-control-allow-origin:[[:space:]]*\*' "$monster_tmp/headers"
      grep -Eiq '^content-type:[[:space:]]*text/plain' "$monster_tmp/headers"
    done
    rm -rf "$monster_tmp"
    echo "Verified all 74 Monster SRT URLs and headers"
  fi
  curl --fail --silent --show-error --retry 4 https://anime-ro-tv.web.app/sitemap.txt | grep -Fx 'https://anime-ro-tv.web.app/'
fi
