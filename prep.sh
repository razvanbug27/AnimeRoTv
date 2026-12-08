#!/usr/bin/env bash
# Stage only the website, not the Android project or deployment credentials.
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p public
cp -r index.html tv.html tv.css anime.json video-sources.json manifest.webmanifest sw.js icon.svg animerotv-icon.webp robots.txt sitemap.xml sitemap.txt googleb421855ada6b6390.html assets subtitles public/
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
  curl --fail --silent --show-error --retry 4 https://anime-ro-tv.web.app/sitemap.txt | grep -Fx 'https://anime-ro-tv.web.app/'
fi
