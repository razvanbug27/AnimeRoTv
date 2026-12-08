#!/usr/bin/env bash
# Stage only the website, not the Android project or deployment credentials.
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p public
cp -r index.html tv.html tv.css anime.json video-sources.json manifest.webmanifest sw.js icon.svg animerotv-icon.webp robots.txt sitemap.xml sitemap.txt googleb421855ada6b6390.html assets subtitles public/
# Accept the prepared archive as a single upload; publish only validated WebVTT files.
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
# One-Punch Man S3: keep episode 00 as a separate recap.
opm_zip="subtitles/AnimeRoTV-OnePunchMan-S3-subtitles.zip"
if [[ -f "$opm_zip" ]]; then
  python3 - "$opm_zip" <<'PY'
import re
import sys
import zipfile
from pathlib import Path
expected = {f"subtitles/30276/season-3/ep{i:02d}-ro.srt" for i in range(13)}
with zipfile.ZipFile(sys.argv[1]) as archive:
    names = [entry.filename for entry in archive.infolist() if not entry.is_dir()]
    if len(names) != 13 or set(names) != expected:
        raise SystemExit("Expected OPM S3 episodes 00 through 12")
    for name in sorted(expected):
        info = archive.getinfo(name)
        if not 0 < info.file_size < 500_000:
            raise SystemExit(f"Unexpected subtitle size: {name}")
        data = archive.read(name)
        content = data.decode("utf-8-sig")
        if not re.search(r"(?m)^\s*\d{2}:\d{2}:\d{2},\d{3}\s*-->\s*\d{2}:\d{2}:\d{2},\d{3}", content):
            raise SystemExit(f"Invalid SRT: {name}")
        target = Path("public") / name
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_bytes(data)
PY
  rm -f public/subtitles/AnimeRoTV-OnePunchMan-S3-subtitles.zip
  echo 'Staged 13 OPM season 3 SRT subtitles'
fi
# One-Punch Man S1: episodes 01 through 12.
opm_s1_zip="subtitles/AnimeRoTV-OnePunchMan-S1-subtitles.zip"
if [[ -f "$opm_s1_zip" ]]; then
  python3 - "$opm_s1_zip" <<'PY'
import re
import sys
import zipfile
from pathlib import Path
expected = {f"subtitles/30276/season-1/ep{i:02d}-ro.srt" for i in range(1, 13)}
with zipfile.ZipFile(sys.argv[1]) as archive:
    names = [entry.filename for entry in archive.infolist() if not entry.is_dir()]
    if len(names) != 12 or set(names) != expected:
        raise SystemExit("Expected OPM S1 episodes 01 through 12")
    for name in sorted(expected):
        info = archive.getinfo(name)
        if not 0 < info.file_size < 500_000:
            raise SystemExit(f"Unexpected subtitle size: {name}")
        data = archive.read(name)
        content = data.decode("utf-8-sig")
        if not re.search(r"(?m)^\s*\d{2}:\d{2}:\d{2},\d{3}\s*-->\s*\d{2}:\d{2}:\d{2},\d{3}", content):
            raise SystemExit(f"Invalid SRT: {name}")
        target = Path("public") / name
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_bytes(data)
PY
  rm -f public/subtitles/AnimeRoTV-OnePunchMan-S1-subtitles.zip
  echo 'Staged 12 OPM season 1 SRT subtitles'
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
  printf '%s\n' '{"hosting":{"public":"public","ignore":["firebase.json","**/.*","**/node_modules/**"],"headers":[{"source":"/subtitles/5114/*.vtt","headers":[{"key":"Access-Control-Allow-Origin","value":"*"},{"key":"Content-Type","value":"text/vtt; charset=utf-8"},{"key":"Cache-Control","value":"no-cache, max-age=0, must-revalidate"}]},{"source":"/subtitles/5114/*.srt","headers":[{"key":"Access-Control-Allow-Origin","value":"*"},{"key":"Content-Type","value":"text/plain; charset=utf-8"},{"key":"Cache-Control","value":"no-cache, max-age=0, must-revalidate"}]},{"source":"/subtitles/30276/season-3/*.srt","headers":[{"key":"Access-Control-Allow-Origin","value":"*"},{"key":"Content-Type","value":"text/plain; charset=utf-8"},{"key":"Cache-Control","value":"no-cache, max-age=0, must-revalidate"}]},{"source":"/subtitles/30276/season-1/*.srt","headers":[{"key":"Access-Control-Allow-Origin","value":"*"},{"key":"Content-Type","value":"text/plain; charset=utf-8"},{"key":"Cache-Control","value":"no-cache, max-age=0, must-revalidate"}]}]}}' > firebase-deploy.json
  test -s public/index.html && test -s public/tv.html && test -s public/tv.css
  firebase deploy --config firebase-deploy.json --only hosting --project anime-ro-tv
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
  curl --fail --silent --show-error --retry 4 https://anime-ro-tv.web.app/sitemap.txt | grep -Fx 'https://anime-ro-tv.web.app/'
fi
