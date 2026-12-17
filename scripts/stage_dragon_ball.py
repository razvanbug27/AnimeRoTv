"""Stage the Romanian Dragon Ball SRTs and check their deployed catalog and URLs."""
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from urllib.request import Request, urlopen
import argparse
import re
import time
import zipfile

ARCHIVE = Path("www.subs.ro_dragon-ball-1986.zip")
PUBLIC = Path("public")
SITE = "https://anime-ro-tv.web.app/"
EXPECTED = set(range(1, 154))
STAMP = r"\d{2}:[0-5]\d:[0-5]\d,\d{3}"
TIMING = re.compile(rf"({STAMP})[ \t]+-->[ \t]+({STAMP})")
STYLE = re.compile(r"</?(?:i|b|u|font)(?:\s+[^>]*)?>", re.I)


def relative_path(episode):
    return f"subtitles/12609/season-1/ep{episode:02d}-ro-plain.srt"


def normalize(data, episode):
    try:
        text = data.decode("utf-8-sig")
    except UnicodeDecodeError:
        text = data.decode("cp1250")
    text = text.replace("\r\n", "\n").replace("\r", "\n").strip()
    cues = []
    previous = ""
    for i, block in enumerate(re.split(r"\n(?:[ \t]*\n)+", text), 1):
        lines = block.splitlines()
        if len(lines) < 3 or lines[0].strip() != str(i):
            raise ValueError(f"Bad cue number in episode {episode}, cue {i}")
        timing = TIMING.fullmatch(lines[1].strip())
        if not timing or not previous <= timing[1] < timing[2]:
            raise ValueError(f"Bad timing in episode {episode}, cue {i}")
        previous = timing[1]
        body = STYLE.sub("", "\n".join(lines[2:])).strip()
        if not body or "-->" in body or "\0" in body:
            raise ValueError(f"Bad subtitle in episode {episode}, cue {i}")
        cues.append(f"{i}\n{timing[1]} --> {timing[2]}\n{body}")
    return ("\n\n".join(cues) + "\n").encode("utf-8")


def stage():
    files = {}
    with zipfile.ZipFile(ARCHIVE) as archive:
        for info in archive.infolist():
            if info.is_dir():
                continue
            match = re.fullmatch(r"(\d{3}) - [^/\\]+\.srt", info.filename, re.I)
            if not match or not 0 < info.file_size < 500_000:
                raise ValueError(f"Unexpected Dragon Ball file: {info.filename}")
            ep = int(match[1])
            if ep not in EXPECTED or ep in files:
                raise ValueError(f"Unexpected or duplicate Dragon Ball episode {ep}")
            files[ep] = normalize(archive.read(info), ep)
    if files.keys() != EXPECTED:
        raise ValueError(f"Missing Dragon Ball episodes: {sorted(EXPECTED - files.keys())}")
    if len(set(files.values())) != len(EXPECTED):
        raise ValueError("Duplicate Dragon Ball subtitle contents")
    for ep, data in files.items():
        dest = PUBLIC / relative_path(ep)
        dest.parent.mkdir(parents=True, exist_ok=True)
        dest.write_bytes(data)
    print(f"Staged {len(files)} Dragon Ball SRTs ({sum(d.count(b'-->') for d in files.values())} cues)")


def verify(path):
    expected = (PUBLIC / path).read_bytes()
    request = Request(SITE + ("" if path == "index.html" else path), headers={"Origin": "https://bingeapi.st", "Cache-Control": "no-cache"})
    for attempt in range(6):
        try:
            with urlopen(request, timeout=20) as response:
                if response.status != 200 or response.geturl() != request.full_url:
                    raise ValueError("Expected HTTP 200 without redirects")
                if response.read(len(expected) + 1) != expected:
                    raise ValueError("Deployed content differs from staged file")
                if path.endswith(".srt"):
                    headers = response.headers
                    if headers.get("Access-Control-Allow-Origin") != "*":
                        raise ValueError("Missing subtitle CORS")
                    if headers.get_content_type() != "text/plain" or headers.get_content_charset() != "utf-8":
                        raise ValueError("Expected text/plain UTF-8")
            return
        except (OSError, ValueError) as error:
            if attempt == 5:
                raise RuntimeError(f"Could not verify {path}: {error}") from error
            time.sleep(2 ** attempt)


def verify_live():
    verify("anime.json")
    verify("index.html")
    print("Verified live Dragon Ball catalog and player code on Firebase Hosting", flush=True)
    with ThreadPoolExecutor(max_workers=4) as pool:
        list(pool.map(verify, map(relative_path, sorted(EXPECTED))))
    print("Verified all 153 Dragon Ball SRT URLs on Firebase (HTTP 200, exact bytes, CORS, text/plain UTF-8)")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--verify-live", action="store_true")
    if parser.parse_args().verify_live:
        verify_live()
    else:
        stage()
