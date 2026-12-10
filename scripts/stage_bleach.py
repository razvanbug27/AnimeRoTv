#!/usr/bin/env python3
"""Stage the user-authorized Romanian Bleach subtitle archive without changing video sources."""
import re
import html
import unicodedata
import sys
import zipfile
from pathlib import Path

archive_path = Path(sys.argv[1])
output = Path(sys.argv[2])
name_pattern = re.compile(r"Bleach\s+(?:-\s*|ep\s*)(\d+)\s*\(.*\.srt$", re.I)
cue_pattern = re.compile(r"(?m)^[ \t]*(\d+)[ \t]*\n(\d{2}:\d{2}:\d{2},\d{3})[ \t]*-->[ \t]*(\d{2}:\d{2}:\d{2},\d{3})[^\n]*\n")
def millis(s):
    h, m, sec, ms = map(int, re.split("[:,]", s))
    return ((h * 60 + m) * 60 + sec) * 1000 + ms

def stamp(t):
    sec, ms = divmod(t, 1000)
    minutes, sec = divmod(sec, 60)
    hours, minutes = divmod(minutes, 60)
    return f"{hours:02d}:{minutes:02d}:{sec:02d},{ms:03d}"

episodes = {}
with zipfile.ZipFile(archive_path) as z:
    for info in z.infolist():
        if info.is_dir():
            continue
        name = Path(info.filename).name
        match = name_pattern.fullmatch(name)
        if not match or not 1 <= int(match[1]) <= 51 or not 0 < info.file_size < 500_000:
            raise SystemExit(f"Unexpected Bleach archive entry: {name}")
        ep = int(match[1])
        if ep == 8 and "(a)" in name:
            print("Ignoring alternate episode 8; retaining primary translation")
            continue
        if ep in episodes:
            raise SystemExit(f"Duplicate episode {ep}")
        data = z.read(info)
        try:
            content = data.decode("utf-8-sig")
        except UnicodeDecodeError:
            content = data.decode("cp1250", errors="replace")
        content = unicodedata.normalize("NFC", content.replace("\r\n", "\n").replace("\r", "\n"))
        if "\ufffd" in content:
            print(f"Warning: ep {ep} has {content.count(chr(65533))} undecodable legacy characters")
        matches = list(cue_pattern.finditer(content))
        if not matches or content[:matches[0].start()].strip() or content.count("-->") != len(matches):
            raise SystemExit(f"Invalid SRT: {name}")
        cues = []
        repaired = 0
        for i, match in enumerate(matches):
            end = matches[i+1].start() if i+1 < len(matches) else len(content)
            body = content[match.end():end].strip()
            if not body:
                raise SystemExit(f"Empty cue: {name} #{i+1}")
            start, stop = millis(match[2]), millis(match[3])
            if stop <= start:
                # A rollover typo is plausible only for a near-minute reversal.
                # Otherwise use a minimal one-second display duration.
                if 55_000 <= start - stop < 60_000:
                    stop += 60_000
                else:
                    stop = start + 1000
                repaired += 1
            cues.append((start, stop, i, body))
        cues.sort(key=lambda c: (c[0], c[2]))
        srt = "\n\n".join(f"{i}\n{stamp(a)} --> {stamp(b)}\n{body}" for i,(a,b,_,body) in enumerate(cues,1)) + "\n"
        plain_cues = []
        for a,b,_,body in cues:
            body = re.sub(r"</?(?:i|b|u|font|c)(?:[.\s][^>]*)?>", "", body, flags=re.I)
            body = html.unescape(body).translate(str.maketrans("şţŞŢ", "șțȘȚ"))
            body = "\n".join(line.strip() for line in body.splitlines() if line.strip())
            if not body:
                raise SystemExit(f"Empty plain subtitle cue: {name}")
            plain_cues.append((a,b,body))
        plain = "\n\n".join(f"{i}\n{stamp(a)} --> {stamp(b)}\n{body}" for i,(a,b,body) in enumerate(plain_cues,1)) + "\n"
        vtt = "WEBVTT\n\n" + "\n\n".join(
            f"{stamp(a).replace(',', '.')} --> {stamp(b).replace(',', '.')}\n{html.escape(body, quote=False)}"
            for a,b,body in plain_cues
        ) + "\n"
        blocks = re.split(r"\n[ \t]*\n", plain.strip())
        if len(blocks) != len(cues) or any(
            len(block.splitlines()) < 3 or block.splitlines()[0] != str(i)
            or not re.fullmatch(r"\d{2}:\d{2}:\d{2},\d{3} --> \d{2}:\d{2}:\d{2},\d{3}", block.splitlines()[1])
            for i,block in enumerate(blocks,1)
        ):
            raise SystemExit(f"Plain SRT validation failed: {name}")
        episodes[ep] = (srt, plain, vtt)
        print(f"Bleach ep {ep:02d}: {len(cues)} cues; repaired {repaired} invalid durations; last {stamp(max(c[1] for c in cues))}")
if set(episodes) != set(range(1,52)):
    raise SystemExit(f"Missing Bleach episodes: {sorted(set(range(1,52))-set(episodes))}")
output.mkdir(parents=True, exist_ok=True)
for ep,(srt,plain,vtt) in sorted(episodes.items()):
    (output / f"ep{ep:02d}-ro.srt").write_text(srt, encoding="utf-8")
    (output / f"ep{ep:02d}-ro-plain.srt").write_text(plain, encoding="utf-8")
    (output / f"ep{ep:02d}-ro.vtt").write_text(vtt, encoding="utf-8")
(output / "README.txt").write_text(
    "Bleach (2004) — Romanian subtitles, absolute episodes 1–51.\n"
    "Source archive: www.subs.ro_bleach-2004.zip; translation attributed to Dyll3r.\n"
    "Published with permission confirmed by the site operator.\n"
    "UTF-8 conversion, cue ordering, and repair of non-positive durations.\n"
    "Episode 8 primary version; timing against video is not verified.\n", encoding="utf-8")
print("Staged 51 Bleach SRT, 51 plain SRT, and 51 WebVTT files.")
