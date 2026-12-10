#!/usr/bin/env python3
"""Validate and normalize a rights-cleared HxH SRT archive, without deploying it."""
import argparse
import re
import zipfile
from pathlib import Path
import unicodedata

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("archive", type=Path)
parser.add_argument("--output", type=Path, help="Optional output directory for authorized subtitles")
args = parser.parse_args()
name = re.compile(r"Hunter\.x\.Hunter\.\(2011\)\.S(\d{2})E(\d{2,3})\.WEBRip\.Netflix\.ro\.srt", re.I)
timing = re.compile(r"(\d{2}:\d{2}:\d{2},\d{3})[ \t]*-->[ \t]*(\d{2}:\d{2}:\d{2},\d{3})")
ranges = [(1,26),(27,38),(39,58),(59,75),(76,136),(137,148)]
files = {}
with zipfile.ZipFile(args.archive) as z:
    for info in z.infolist():
        if info.is_dir():
            continue
        match = name.fullmatch(Path(info.filename).name)
        if not match or not 0 < info.file_size < 500_000:
            raise SystemExit(f"Unexpected file: {info.filename}")
        season, ep = map(int, match.groups())
        if not 1 <= season <= 6 or not ranges[season-1][0] <= ep <= ranges[season-1][1] or ep in files:
            raise SystemExit(f"Wrong episode mapping: {info.filename}")
        raw = z.read(info)
        try:
            content = raw.decode("utf-8-sig")
        except UnicodeDecodeError:
            content = raw.decode("cp1250")
        content = unicodedata.normalize("NFC",content.replace("\r\n","\n").replace("\r","\n"))
        blocks = re.split(r"\n[ \t]*\n",content.strip())
        cues = []
        last = ""
        for block in blocks:
            lines = block.splitlines()
            if len(lines) < 3 or not lines[0].strip().isdigit():
                raise SystemExit(f"Invalid SRT block in episode {ep}")
            m = timing.fullmatch(lines[1].strip())
            if not m or m[1] >= m[2] or (last and m[1] < last):
                raise SystemExit(f"Invalid timing in episode {ep}, cue {lines[0]}")
            last = m[1]
            body = "\n".join(lines[2:])
            body = re.sub(r"</?(?:i|b|u|font)(?:\s+[^>]*)?>","",body,flags=re.I)
            if not body.strip():
                raise SystemExit(f"Empty cue in episode {ep}")
            cues.append(f"{len(cues)+1}\n{m[1]} --> {m[2]}\n{body}")
        if not cues:
            raise SystemExit(f"No cues in episode {ep}")
        files[ep] = "\n\n".join(cues)+"\n"
        print(f"Episode {ep:03d}: {len(cues)} valid cues")
if set(files) != set(range(1,149)):
    raise SystemExit("Missing episodes: "+str(sorted(set(range(1,149))-set(files))))
if args.output:
    args.output.mkdir(parents=True,exist_ok=True)
    for ep, content in sorted(files.items()):
        (args.output/f"ep{ep:03d}-ro.srt").write_text(content,encoding="utf-8")
print("Validated 148 consecutive episodes.")
