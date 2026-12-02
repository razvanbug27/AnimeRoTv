import io
import unittest
import zipfile
from import_subs_ro import choose_member, to_srt, positive


class ImportTests(unittest.TestCase):
    def archive(self, names):
        data = io.BytesIO()
        with zipfile.ZipFile(data, "w") as z:
            for name in names:
                z.writestr(name, "synthetic fixture")
        return zipfile.ZipFile(data)

    def test_exact_episode(self):
        with self.archive(["Show.S01E01.srt", "Show.S01E10.srt", "Show.S02E01.srt"]) as z:
            self.assertEqual(choose_member(z, 1, 1).filename, "Show.S01E01.srt")

    def test_ambiguity_fails_closed(self):
        with self.archive(["A.S01E01.srt", "B.S01E01.srt"]) as z:
            with self.assertRaises(ValueError):
                choose_member(z, 1, 1)
            self.assertEqual(choose_member(z, 1, 1, "B.S01E01.srt").filename, "B.S01E01.srt")

    def test_srt(self):
        self.assertIn("Test", to_srt(b"1\r\n00:00:01,000 --> 00:00:02,000\r\nTest\r\n"))
        with self.assertRaises(ValueError):
            to_srt(b"not subtitles")

    def test_identifier(self):
        with self.assertRaises(ValueError):
            positive(True)

    def test_absolute_bleach_number(self):
        with self.archive(["[Group]Bleach_001_[ABC].srt", "Bleach_010.srt", "Bleach_100.srt"]) as z:
            self.assertEqual(choose_member(z, 1, 1, absolute_episode=1).filename, "[Group]Bleach_001_[ABC].srt")

    def test_absolute_never_selects_other_season(self):
        with self.archive(["Bleach.S02E01.srt", "Bleach_010.srt"]) as z:
            with self.assertRaises(ValueError):
                choose_member(z, 1, 1, absolute_episode=1)
