# Subs.ro pentru AnimeRoTv

Integrarea folosește API-ul Subs.ro v1.0 în jobul GitHub Pages, nu în browser. Cheia nu este publicată. Nu este necesar un server separat.

1. Regenerează cheia din contul Subs.ro.
2. În GitHub, Settings → Secrets and variables → Actions → New repository secret, creează `SUBS_API_KEY` cu cheia nouă.
3. În `subtitles/approved.json`, adaugă doar episoade și arhive pentru care ai dreptul de redistribuire. Fișierul este inițial gol intenționat.
4. După integrarea PR-ului în main, rulează Actions → Deploy AnimeRoTv website → Run workflow (sau publică o schimbare în lista aprobată).

Model de intrare (numerele sunt exemple fictive, nu ID-uri confirmate):

```json
[
  {
    "tmdb": 123,
    "season": 1,
    "episode": 1,
    "subtitle_id": 456,
    "redistribution_authorized": true
  }
]
```

ID-ul subtitrării este cel din rezultatul API Subs.ro. Dacă arhiva are nume ambigue, indică și `"member": "folder/Show.S01E01.srt"` (numele exact din ZIP). Importatorul verifică limba română și ID-ul TMDB, descarcă arhiva o singură dată pe rulare și extrage doar fișierul SRT selectat. Arhivele RAR și ASS nu sunt acceptate în această versiune. Verifică sincronizarea cu sursa video înainte de aprobare.

Fișierele generate sunt incluse numai în artefactul Pages, nu în commit. Playerul primește URL-ul HTTPS al subtitrării prin sub_url și sub_label; fără fișier valid păstrează configurația originală. Un nou deploy regenerează lista. API-ul are cote; folosește liste aprobate mici și nu rula inutil. Nu publica fișiere pentru care nu ai drepturi și nu introduce cheia în cod, JSON sau URL.

Documentație: https://subs.ro/api și https://bingeapi.com/docs/.
