"""Prepare complete seasons for the existing AnimeRoTv player. Python 3.11+, ffmpeg/ffprobe.

python3 scripts/import_seasons.py /private/seasons.csv /tmp/atv-batch https://media.example.org

CSV header: id,title,season,number,total,language,file
Use the site's ID (not necessarily MAL), official episode count, and either a relative
MP4 path under the CSV directory or an authorized HTTPS URL on --source-host.
Example: 123,Example,1,1,2,ro,example/01.mp4
         123,Example,1,2,2,ro,example/02.mp4
Use ro for Romanian audio or subtitles already in the picture. No external tracks
are imported. Use single-audio files. Do not commit the CSV, signed links,
credentials, or media. Only use trusted files and an authorized source host.

The local run produces media/ plus draft/ in a NEW directory outside the site.
With --upload remote:bucket/subdir, rclone copies media/ under the supplied
public base, without deletion. Only after HTTPS Range checks is verified/
created. Review the JSON diff before publishing. Changing anime.json on main
can trigger Discord announcements. No commit, deploy or announcement is made here.
"""
import argparse
import csv
import hashlib
import json
import math
import re
import shutil
import subprocess
import tempfile
from pathlib import Path
from urllib.parse import urlsplit
from urllib.request import HTTPRedirectHandler, Request, build_opener

ROOT = Path(__file__).resolve().parents[1]


class NoRedirect(HTTPRedirectHandler):
    def redirect_request(self, *args):
        return None


HTTP = build_opener(NoRedirect)


def https(url):
    u = urlsplit(url)
    if (u.scheme != 'https' or not u.hostname or u.username is not None
            or u.password is not None or u.fragment or u.port not in (443, None)
            or any(c.isspace() or c == chr(92) for c in url)):
        raise ValueError('Invalid HTTPS media URL')
    return u


def read_plan(csv_path, hosts):
    seasons, titles, seen = {}, {}, set()
    with csv_path.open(encoding='utf-8-sig', newline='') as f:
        for line, row in enumerate(csv.DictReader(f), 2):
            aid, season, n, total = (int(row[k]) for k in ('id', 'season', 'number', 'total'))
            title, lang, src = (row[k].strip() for k in ('title', 'language', 'file'))
            if not (1 <= aid <= 2147483647 and 1 <= season <= 100 and 1 <= n <= total <= 5000
                    and 1 <= len(title) <= 200 and lang in 'ro en ja fr es de it pt und'.split()
                    and titles.setdefault(aid, title) == title):
                raise ValueError(f'Invalid metadata on row {line}')
            if urlsplit(src).scheme:
                if https(src).hostname not in hosts:
                    raise ValueError(f'Unapproved source host on row {line}')
            else:
                src = (csv_path.parent / src).resolve()
                if not src.is_relative_to(csv_path.parent) or not src.is_file():
                    raise ValueError(f'Missing or out-of-scope file on row {line}')
            count, episodes = seasons.setdefault((aid, season), (total, {}))
            if count != total or n in episodes or src in seen:
                raise ValueError(f'Conflicting count or duplicate on row {line}')
            episodes[n] = (src, lang)
            seen.add(src)
    if not seasons:
        raise ValueError('Empty batch')
    for key, (total, episodes) in seasons.items():
        missing = sorted(set(range(1, total+1)) - episodes.keys())
        if missing:
            raise ValueError(f'{key}: missing episodes {missing}')
    return seasons, titles


def download(url, dest):
    with HTTP.open(url, timeout=60) as response:
        size = int(response.headers.get('Content-Length', 0))
        if (response.status != 200 or response.headers.get_content_type() not in
                ('video/mp4', 'application/octet-stream') or size <= 0):
            raise ValueError('Expected an MP4 file with known length')
        if size * 2 > shutil.disk_usage(dest.parent).free:
            raise ValueError('Insufficient local space for download and remux')
        with dest.open('xb') as f:
            shutil.copyfileobj(response, f, 1024*1024)
        if dest.stat().st_size != size:
            raise ValueError('Incomplete download')


def prepare(src, folder):
    folder.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=folder) as temp:
        if isinstance(src, str):
            local = Path(temp)/'input.mp4'
            download(src, local)
            src = local
        with src.open('rb') as f:
            if f.read(12)[4:8] != b'ftyp':
                raise ValueError('Not an MP4 container')
        original = json.loads(subprocess.check_output([
            'ffprobe', '-v', 'error', '-protocol_whitelist', 'file', '-f', 'mov',
            '-show_streams', '-of', 'json', src]))
        kinds = [s['codec_type'] for s in original['streams'] if not s.get('disposition', {}).get('attached_pic')]
        if kinds.count('audio') != 1 or kinds.count('video') != 1 or 'subtitle' in kinds:
            raise ValueError('Prepare a single video and audio track, with subtitles in the picture if needed')
        partial = Path(temp)/'ready.mp4'
        subprocess.run(['ffmpeg', '-nostdin', '-v', 'error', '-xerror', '-protocol_whitelist',
                        'file', '-f', 'mov', '-i', src, '-map', '0:V:0', '-map', '0:a:0',
                        '-map_metadata', '-1', '-map_chapters', '-1', '-c', 'copy',
                        '-movflags', '+faststart', partial], check=True)
        info = json.loads(subprocess.check_output([
            'ffprobe', '-v', 'error', '-show_streams', '-show_format', '-of', 'json', partial]))
        video, audio = info['streams']
        duration = float(info['format']['duration'])
        if (video['codec_name'] != 'h264' or video.get('pix_fmt') != 'yuv420p'
                or audio['codec_name'] != 'aac' or not math.isfinite(duration) or duration <= 0):
            raise ValueError('Expected H.264 8-bit 4:2:0 and AAC')
        with partial.open('rb') as f:
            digest = hashlib.file_digest(f, 'sha256').hexdigest()
        target = folder / (digest + '.mp4')
        partial.rename(target)
        return target


def verify(url, path):
    size = path.stat().st_size
    with path.open('rb') as f:
        for start in (0, size-64):
            region = f'{start}-{start+63}'
            req = Request(url, headers={'Range': 'bytes='+region, 'Accept-Encoding': 'identity'})
            with HTTP.open(req, timeout=30) as resp:
                f.seek(start)
                if (resp.status != 206 or resp.headers.get_content_type() != 'video/mp4'
                        or resp.headers.get('Content-Range') != f'bytes {region}/{size}'
                        or resp.read(65) != f.read(64)):
                    raise ValueError('Failed public playback/seek test: '+url)


def stage(plan, titles, out, base, root=ROOT):
    catalog = json.loads((root/'anime.json').read_text(encoding='utf-8'))
    sources = json.loads((root/'video-sources.json').read_text(encoding='utf-8'))
    series = {int(a['id']): a for a in catalog}
    uploads, hashes = {}, set()
    for (aid, season), (total, episodes) in sorted(plan.items()):
        if aid not in series:
            series[aid] = dict(id=aid, titlu=titles[aid], episoade=[])
            catalog.append(series[aid])
        show = series[aid]
        if show['titlu'] != titles[aid]:
            raise ValueError(f'Check existing title and site ID {aid}')
        existing = {ep['nr']: ep for ep in show['episoade'] if int(ep.get('sezon', 1)) == season}
        if any(n > total for n in existing):
            raise ValueError(f'Existing season is longer: {aid} S{season}')
        direct = sources['anime'].setdefault(str(aid), [])
        if any(int(e.get('season', 1)) == season for e in direct):
            raise ValueError(f'Direct sources already present: {aid} S{season}')
        for n in range(1, total+1):
            src, language = episodes[n]
            print(f'Preparing {aid} S{season} E{n}/{total}', flush=True)
            path = prepare(src, out/'media'/str(aid)/str(season))
            if path.name in hashes:
                raise ValueError('Same video in multiple episodes')
            hashes.add(path.name)
            url = base+'/'+path.relative_to(out/'media').as_posix()
            uploads[url] = path
            ep = existing.get(n)
            if ep is None:
                ep = dict(nr=n, sezon=season, titlu=f'Episodul {n}')
                show['episoade'].append(ep)
            # Only the staged copy of this episode loses its iframe options.
            ep['surse'] = []
            direct.append(dict(season=season, number=n, kind='mp4', label='AnimeRoTv',
                               language=language, url=url))
    draft = out/'draft'
    draft.mkdir()
    for filename, obj in [('anime.json', catalog), ('video-sources.json', sources)]:
        (draft/filename).write_text(json.dumps(obj, indent=2, ensure_ascii=False)+'\n', encoding='utf-8')
    return uploads


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('csv', type=Path)
    parser.add_argument('output', type=Path)
    parser.add_argument('base_url')
    parser.add_argument('--source-host', action='append', default=[])
    parser.add_argument('--upload', help='Configured rclone destination for this public media prefix')
    args = parser.parse_args()
    base = args.base_url.rstrip('/')
    out = args.output.resolve()
    if https(base).query or '?' in base or out.is_relative_to(ROOT):
        parser.error('Use a public HTTPS base and a new output folder outside the repo')
    if args.upload and (not re.fullmatch(r'[a-zA-Z0-9][\w-]*:[\w.-]+(?:/[\w.-]+)*', args.upload)
                        or {'.', '..'} & set(args.upload.split(':', 1)[-1].split('/'))):
        parser.error('Invalid rclone destination')
    plan, titles = read_plan(args.csv.resolve(), args.source_host)
    out.mkdir()
    uploads = stage(plan, titles, out, base)
    print(f'{len(uploads)} episodes, {sum(p.stat().st_size for p in uploads.values())} bytes')
    if args.upload:
        subprocess.run(['rclone', 'copy', '--immutable', '--checksum', out/'media', args.upload], check=True)
        for url, path in uploads.items():
            verify(url, path)
        shutil.copytree(out/'draft', out/'verified')
        print('Storage verified. Review both JSON files before deployment.')
    else:
        print('Local draft only. No public media uploaded or verified.')


if __name__ == '__main__':
    main()
