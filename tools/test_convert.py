"""Test convert.py na małym sztucznym arkuszu. Uruchom: python -m unittest tools/test_convert.py"""
import hashlib
import json
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
import convert  # noqa: E402

HEADER = ["Lp.", "Numer pytania", "Pytanie", "Odpowiedź A", "Odpowiedź B", "Odpowiedź C",
          "Poprawna odp", "Media", "Zakres struktury", "Liczba punktów", "Kategorie"]
ROWS = [
    [1, 101, "Czy możesz wyprzedzać?", None, None, None, "T", "AK_101.wmv", "PODSTAWOWY", 3, "A,B,C"],
    [2, 102, "Czy musisz się zatrzymać?", None, None, None, "Nie", "znak_102.jpg", "PODSTAWOWY", 2, "B"],
    [3, 201, "Jaka prędkość?", "30 km/h", "50 km/h", "70 km/h", "B", None, "SPECJALISTYCZNY", 1, "B, T"],
    [4, 202, "Tylko dla C", "a", "b", "c", "C", None, "SPECJALISTYCZNY", 2, "C"],
    [5, "x", "Zły numer", None, None, None, "T", None, "PODSTAWOWY", 1, "B"],
    [6, 103, "Zła odpowiedź", None, None, None, "Może", None, "PODSTAWOWY", 1, "B"],
]


class ConvertTest(unittest.TestCase):
    def setUp(self):
        import openpyxl

        self.dir = Path(tempfile.mkdtemp())
        wb = openpyxl.Workbook()
        ws = wb.active
        ws.append(HEADER)
        for r in ROWS:
            ws.append(r)
        self.xlsx = self.dir / "baza.xlsx"
        wb.save(self.xlsx)

    def run_convert(self, *extra):
        out = self.dir / "out"
        text = convert.run([
            "--xlsx", str(self.xlsx), "--out", str(out), "--data-version", "7",
            "--base-url-questions", "https://cdn.example/gh/u/r@v7",
            "--base-url-media", "https://media.example/m", *extra,
        ])
        return out, text

    def test_mapowanie_i_manifest(self):
        out, text = self.run_convert()
        raw = (out / "questions.json").read_bytes()
        questions = {q["id"]: q for q in json.loads(raw)}
        self.assertEqual(sorted(questions), [101, 102, 201, 202])

        basic = questions[101]
        self.assertEqual(basic["type"], "BASIC")
        self.assertIsNone(basic["answers"])
        self.assertEqual(basic["media"], "AK_101.mp4")
        self.assertEqual(basic["mediaType"], "VIDEO")
        self.assertEqual(questions[102]["correct"], "N")
        self.assertEqual(questions[102]["media"], "znak_102.webp")

        spec = questions[201]
        self.assertEqual(spec["type"], "SPECIALIST")
        self.assertEqual(spec["answers"], {"A": "30 km/h", "B": "50 km/h", "C": "70 km/h"})
        self.assertEqual(spec["categories"], ["B", "T"])
        self.assertNotIn("_source", spec)

        manifest = json.loads((out / "manifest.json").read_text("utf-8"))
        self.assertEqual(manifest["dataVersion"], 7)
        self.assertEqual(manifest["questionsSha256"], hashlib.sha256(raw).hexdigest())
        self.assertEqual(manifest["questionsUrl"], "https://cdn.example/gh/u/r@v7/questions.json")
        self.assertEqual(manifest["mediaBaseUrl"], "https://media.example/m/")
        self.assertEqual(manifest["examConfig"]["variants"]["FULL"]["passPoints"], 68)
        self.assertIn("Pominięte wiersze: 2", text)

    def test_filtr_kategorii(self):
        out, _ = self.run_convert("--category-filter", "C")
        questions = json.loads((out / "questions.json").read_text("utf-8"))
        self.assertEqual(sorted(q["id"] for q in questions), [101, 202])
        self.assertTrue(all(q["categories"] == ["C"] for q in questions))

    def test_zestaw_testowy(self):
        out, _ = self.run_convert()
        sample = json.loads((out / "sample" / "questions.json").read_text("utf-8"))
        self.assertEqual(sorted(q["id"] for q in sample), [101, 102, 201])
        manifest = json.loads((out / "sample" / "manifest.json").read_text("utf-8"))
        raw = (out / "sample" / "questions.json").read_bytes()
        self.assertEqual(manifest["questionsSha256"], hashlib.sha256(raw).hexdigest())

    def test_bezpieczne_nazwy_mediow(self):
        self.assertEqual(convert.output_media_name("5-9.2021 bis.wmv", "VIDEO"), "5-9.2021_bis.mp4")
        self.assertEqual(convert.output_media_name("IMG 1(2).jpg", "IMAGE"), "IMG_1_2_.webp")

    def test_podzial_na_wydania(self):
        out, _ = self.run_convert("--media-release-tag", "media-v7", "--media-per-release", "1")
        questions = {q["id"]: q for q in json.loads((out / "questions.json").read_text("utf-8"))}
        # Posortowane nazwy: AK_101.mp4 -> wydanie 1, znak_102.webp -> wydanie 2.
        self.assertEqual(questions[101]["media"], "media-v7-1/AK_101.mp4")
        self.assertEqual(questions[102]["media"], "media-v7-2/znak_102.webp")
        self.assertIsNone(questions[201]["media"])

    def test_polecenie_ffmpeg(self):
        cmd = convert.ffmpeg_command(Path("a.wmv"), Path("a.mp4"), "VIDEO")
        for part in ["libx264", "26", "veryfast", "+faststart", "0:a?"]:
            self.assertIn(part, cmd)
        img = convert.ffmpeg_command(Path("a.jpg"), Path("a.webp"), "IMAGE")
        self.assertIn("libwebp", img)
        self.assertIn("80", img)


if __name__ == "__main__":
    unittest.main()
