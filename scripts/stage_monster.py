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
