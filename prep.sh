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
PY
  test "$(find public/subtitles/5114 -maxdepth 1 -name 'ep??-ro.vtt' -type f | wc -l)" -eq 64
  echo 'Staged 64 FMA WebVTT subtitles'
  rm -f public/subtitles/AnimeRoTV-FMA-subtitles.zip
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
  printf '%s\n' '{"hosting":{"public":"public","ignore":["firebase.json","**/.*","**/node_modules/**"],"headers":[{"source":"/subtitles/5114/*.vtt","headers":[{"key":"Access-Control-Allow-Origin","value":"*"},{"key":"Content-Type","value":"text/vtt; charset=utf-8"}]}]}}' > firebase-deploy.json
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
  fi
  curl --fail --silent --show-error --retry 4 https://anime-ro-tv.web.app/sitemap.txt | grep -Fx 'https://anime-ro-tv.web.app/'
fi
