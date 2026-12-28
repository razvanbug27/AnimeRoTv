"""Run with python3 scripts/test_import_seasons.py (Python 3.11+, ffmpeg and ffprobe)."""
import csv
import json
import subprocess
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch
from io import BytesIO

import import_seasons as imp


def fixture(base):
    rows = []
    for n, color in enumerate(('blue', 'green'), 1):
        src = base / f'{n}.mp4'
        subprocess.run(['ffmpeg', '-v', 'error', '-nostdin', '-f', 'lavfi', '-i',
                        f'color=c={color}:s=160x90:r=12', '-f', 'lavfi', '-i',
                        'anullsrc=r=44100:cl=stereo', '-t', '6', '-c:v', 'libx264',
                        '-pix_fmt', 'yuv420p', '-c:a', 'aac', src], check=True)
        rows.append([900001, 'Test', 1, n, 2, 'ro', src.name])
    manifest = base/'episodes.csv'
    with manifest.open('w', newline='') as f:
        writer = csv.writer(f)
        writer.writerow(['id','title','season','number','total','language','file'])
        writer.writerows(rows)
    return manifest


class ImportTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.base = Path(temp.name).resolve()
        self.csv = fixture(self.base)
        self.out = self.base/'out'
        self.catalog = [
            dict(id=900001, titlu='Test', episoade=[dict(nr=1, surse=['old']), dict(nr=1, sezon=2, surse=['keep'])]),
            dict(id=900002, titlu='Other', episoade=[])]
        (self.base/'anime.json').write_text(json.dumps(self.catalog))
        (self.base/'video-sources.json').write_text('{"anime":{}}')

    def stage(self):
        return imp.stage(*imp.read_plan(self.csv, []), self.out, 'https://media.example', self.base)

    def test_isolated_staging(self):
        files = self.stage()
        self.assertEqual(len(files), 2)
        self.assertEqual(json.loads((self.base/'anime.json').read_text()), self.catalog)
        shows = json.loads((self.out/'draft/anime.json').read_text())
        self.assertEqual(shows[1], self.catalog[1])
        self.assertEqual([x['surse'] for x in shows[0]['episoade']], [[], ['keep'], []])
        direct = json.loads((self.out/'draft/video-sources.json').read_text())['anime']['900001']
        self.assertEqual([x['url'] for x in direct], list(files))
        self.assertEqual([x['number'] for x in direct], [1,2])
        self.assertFalse((self.out/'verified').exists())

    def test_missing_duplicate_unapproved(self):
        manifest = self.csv.read_text()
        for bad in (manifest.replace(',2,ro,', ',3,ro,'), manifest.replace(',2,2,', ',1,2,'),
                    manifest.replace('1.mp4','https://foreign.example/movie.mp4')):
            self.csv.write_text(bad)
            with self.assertRaises(ValueError):
                self.stage()
        self.assertFalse((self.out/'draft').exists())

    def test_fake_mp4(self):
        (self.base/'2.mp4').write_bytes(b'<html>Embed</html>')
        with self.assertRaisesRegex(ValueError, 'Not an MP4'):
            self.stage()
        self.assertFalse((self.out/'draft').exists())

    def test_duplicate_content(self):
        (self.base/'2.mp4').write_bytes((self.base/'1.mp4').read_bytes())
        with self.assertRaisesRegex(ValueError, 'Same video'):
            self.stage()
        self.assertFalse((self.out/'draft').exists())

    def test_seek(self):
        data = bytes(range(160))
        file = self.base/'probe.mp4'
        file.write_bytes(data)
        def part(start):
            r = BytesIO(data[start:start+64])
            r.status = 206
            from email.message import Message
            r.headers = Message()
            r.headers['Content-Type'] = 'video/mp4'
            r.headers['Content-Range'] = f'bytes {start}-{start+63}/160'
            return r
        url = 'https://media.example/test.mp4'
        with patch.object(imp.HTTP, 'open', side_effect=[part(0), part(96)]):
            imp.verify(url, file)
        with patch.object(imp.HTTP, 'open', side_effect=[part(0), part(0)]):
            with self.assertRaises(ValueError):
                imp.verify(url, file)


if __name__ == '__main__':
    unittest.main()
