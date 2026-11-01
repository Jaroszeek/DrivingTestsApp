#!/usr/bin/env python3
"""
Konwersja oficjalnej bazy pytań Ministerstwa Infrastruktury do formatu aplikacji Prawko Prestige.

Wynik w folderze --out:
  questions.json   pytania (UTF-8, bez wcięć)
  manifest.json    wersja danych, SHA256 pytań, adresy, rozmiar paczki mediów, examConfig
  media/           filmy MP4 (H.264, maks. 720p) i zdjęcia WebP (maks. 1280 px)
  sample/          40 pytań kategorii B z mediami do testów lokalnych (src/debug/assets/sample)

Szczegóły i instrukcja krok po kroku: tools/README.md
"""
from __future__ import annotations

import argparse
import hashlib
import json
import math
import os
import random
import re
import shutil
import subprocess
import sys
import unicodedata
from collections import Counter, defaultdict
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

# Mapowanie kolumn arkusza: pole -> możliwe nagłówki.
# Nagłówki porównujemy bez wielkości liter, polskich znaków i nadmiarowych spacji.
# Jeśli ministerstwo zmieni układ arkusza, wystarczy poprawić ten słownik.
COLUMN_MAP: dict[str, list[str]] = {
    "id": ["Numer pytania", "Nr pytania"],
    "text": ["Pytanie", "Treść pytania"],
    "A": ["Odpowiedź A"],
    "B": ["Odpowiedź B"],
    "C": ["Odpowiedź C"],
    "correct": ["Poprawna odp", "Poprawna odpowiedź"],
    "media": ["Media", "Nazwa media"],
    "points": ["Liczba punktów", "Punkty"],
    "categories": ["Kategorie", "Kategoria"],
}
REQUIRED = ["id", "text", "correct", "points", "categories"]

VIDEO_EXT = {".wmv", ".mp4", ".avi", ".mov", ".mkv", ".mpg", ".mpeg", ".m4v"}
IMAGE_EXT = {".jpg", ".jpeg", ".png", ".bmp", ".gif", ".webp", ".tif", ".tiff"}

# Identyczne z przykładem w CLAUDE.md.
EXAM_CONFIG = {
    "totalTimeSeconds": 1500,
    "basicReadSeconds": 20,
    "basicAnswerSeconds": 15,
    "specialistSeconds": 50,
    "variants": {
        "FULL": {"basic": {"3": 10, "2": 6, "1": 4}, "specialist": {"3": 6, "2": 4, "1": 2}, "passPoints": 68},
        "BASIC_ONLY": {"basic": {"3": 10, "2": 6, "1": 4}, "specialist": {}, "passPoints": 43},
        "SPEC_ONLY": {"basic": {}, "specialist": {"3": 6, "2": 4, "1": 2}, "passPoints": 26},
    },
}

SAMPLE_SIZE = 40
SAMPLE_CATEGORY = "B"


def norm(text: object) -> str:
    """Nagłówek bez wielkości liter, polskich znaków i podwójnych spacji."""
    s = str(text or "").strip().lower().replace("ł", "l")
    s = "".join(c for c in unicodedata.normalize("NFKD", s) if not unicodedata.combining(c))
    return " ".join(s.split())


def cell(value: object) -> str:
    return "" if value is None else str(value).strip()


def find_columns(header: list[object]) -> dict[str, int]:
    names = [norm(h) for h in header]
    columns: dict[str, int] = {}
    for field, candidates in COLUMN_MAP.items():
        for c in candidates:
            if norm(c) in names:
                columns[field] = names.index(norm(c))
                break
    missing = [f for f in REQUIRED if f not in columns]
    if missing:
        raise SystemExit(f"Brak kolumn {missing} w arkuszu. Popraw COLUMN_MAP w convert.py. Nagłówki: {header}")
    return columns


def media_kind(name: str) -> str | None:
    ext = Path(name).suffix.lower()
    if ext in VIDEO_EXT:
        return "VIDEO"
    if ext in IMAGE_EXT:
        return "IMAGE"
    return None


def output_media_name(name: str, kind: str) -> str:
    # Tylko bezpieczne znaki: GitHub zamienia spacje w nazwach plików wydania na kropki,
    # a spacja w adresie i tak wymagałaby kodowania. „5-9.2021 bis.wmv” -> „5-9.2021_bis.mp4”.
    stem = re.sub(r"[^A-Za-z0-9._-]+", "_", Path(name).stem)
    return stem + (".mp4" if kind == "VIDEO" else ".webp")


def split_into_releases(questions: list[dict], tag: str, per_release: int) -> None:
    """
    GitHub przyjmuje najwyżej 1000 plików w jednym wydaniu, więc media rozkładamy na wydania
    tag-1, tag-2, ... Pole media dostaje postać „tag-1/plik.mp4”, a mediaBaseUrl wskazuje
    na .../releases/download/, więc aplikacja nadal skleja adres jako mediaBaseUrl + media.
    """
    names = sorted({q["media"] for q in questions if q["media"]})
    folder = {name: f"{tag}-{i // per_release + 1}" for i, name in enumerate(names)}
    for q in questions:
        if q["media"]:
            q["media"] = f"{folder[q['media']]}/{q['media']}"


def parse_row(row: tuple, cols: dict[str, int]) -> tuple[dict | None, str | None]:
    """Zwraca (pytanie, None) albo (None, powód pominięcia)."""
    get = lambda f: cell(row[cols[f]]) if f in cols and cols[f] < len(row) else ""
    raw_id = get("id")
    try:
        qid = int(float(raw_id))
    except ValueError:
        return None, f"niepoprawny numer pytania: {raw_id!r}"
    answers = {k: get(k) for k in ("A", "B", "C") if get(k)}
    # Typ rozpoznajemy po tym, czy pytanie ma odpowiedzi A/B/C.
    qtype = "SPECIALIST" if len(answers) == 3 else "BASIC"
    correct = get("correct").upper()
    if qtype == "BASIC":
        correct = {"T": "T", "TAK": "T", "N": "N", "NIE": "N"}.get(correct, "")
    elif correct not in answers:
        correct = ""
    if not correct:
        return None, f"pytanie {qid}: nieznana poprawna odpowiedź {get('correct')!r}"
    try:
        points = int(float(get("points")))
    except ValueError:
        return None, f"pytanie {qid}: niepoprawna liczba punktów {get('points')!r}"
    categories = sorted({c.strip().upper() for c in get("categories").split(",") if c.strip()})
    media_src = get("media") or None
    kind = media_kind(media_src) if media_src else None
    return {
        "id": qid,
        "type": qtype,
        "text": get("text"),
        "answers": answers if qtype == "SPECIALIST" else None,
        "correct": correct,
        "points": points,
        "categories": categories,
        "media": output_media_name(media_src, kind) if kind else None,
        "mediaType": kind,
        "_source": media_src if kind else None,
    }, None


def read_questions(xlsx: Path) -> tuple[list[dict], list[str]]:
    import openpyxl

    wb = openpyxl.load_workbook(xlsx, read_only=True, data_only=True)
    ws = wb.worksheets[0]
    rows = ws.iter_rows(values_only=True)
    cols = find_columns(list(next(rows)))
    questions, skipped, seen = [], [], set()
    for row in rows:
        if not any(v is not None and str(v).strip() for v in row):
            continue
        q, reason = parse_row(row, cols)
        if q is None:
            skipped.append(reason)
        elif q["id"] in seen:
            skipped.append(f"pytanie {q['id']}: zdublowany numer")
        else:
            seen.add(q["id"])
            questions.append(q)
    return questions, skipped


def filter_categories(questions: list[dict], allowed: set[str] | None) -> list[dict]:
    if not allowed:
        return questions
    out = []
    for q in questions:
        cats = [c for c in q["categories"] if c in allowed]
        if cats:
            out.append({**q, "categories": cats})
    return out


def ffmpeg_command(src: Path, dst: Path, kind: str) -> list[str]:
    base = ["ffmpeg", "-y", "-loglevel", "error", "-threads", "1", "-i", str(src)]
    if kind == "VIDEO":
        # H.264, maks. 720p, CRF 26, veryfast, faststart; dźwięk tylko jeśli jest w oryginale.
        return base + [
            "-map", "0:v:0", "-map", "0:a?",
            "-vf", "scale=-2:'min(720,ih)'",
            "-c:v", "libx264", "-preset", "veryfast", "-crf", "26", "-pix_fmt", "yuv420p",
            "-c:a", "aac", "-b:a", "96k",
            "-movflags", "+faststart",
            str(dst),
        ]
    return base + ["-vf", "scale='min(1280,iw)':-1", "-c:v", "libwebp", "-quality", "80", str(dst)]


def convert_one(src: Path, dst: Path, kind: str) -> str | None:
    """Konwertuje jeden plik; pomija, jeśli wynik jest nowszy od źródła. Zwraca błąd albo None."""
    if dst.exists() and dst.stat().st_mtime >= src.stat().st_mtime:
        return None
    tmp = dst.with_name(dst.stem + ".tmp" + dst.suffix)
    dst.parent.mkdir(parents=True, exist_ok=True)
    result = subprocess.run(ffmpeg_command(src, tmp, kind), capture_output=True, text=True)
    if result.returncode != 0:
        tmp.unlink(missing_ok=True)
        return f"{src.name}: {result.stderr.strip()[:300]}"
    tmp.replace(dst)
    return None


def convert_media(questions: list[dict], media_dir: Path, out_media: Path) -> tuple[list[str], list[str]]:
    """Zwraca (brakujące pliki, błędy ffmpeg)."""
    if shutil.which("ffmpeg") is None:
        raise SystemExit("Nie znaleziono ffmpeg. Zainstaluj go i dodaj do PATH (zobacz tools/README.md).")
    from tqdm import tqdm

    out_media.mkdir(parents=True, exist_ok=True)
    index = {p.name.lower(): p for p in media_dir.rglob("*") if p.is_file()}
    jobs, missing = {}, []
    for q in questions:
        src_name = q["_source"]
        if not src_name:
            continue
        src = index.get(src_name.lower())
        if src is None:
            missing.append(src_name)
            q["media"] = q["mediaType"] = None  # bez pliku pytanie idzie bez mediów
            continue
        jobs[q["media"]] = (src, out_media / q["media"], q["mediaType"])

    errors = []
    with ThreadPoolExecutor(max_workers=os.cpu_count() or 4) as pool:
        futures = [pool.submit(convert_one, *job) for job in jobs.values()]
        for f in tqdm(futures, desc="Media", unit="plik"):
            if (err := f.result()) is not None:
                errors.append(err)
    return sorted(set(missing)), errors


def public(q: dict) -> dict:
    return {k: v for k, v in q.items() if not k.startswith("_")}


def write_json(path: Path, data: object) -> bytes:
    raw = json.dumps(data, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(raw)
    return raw


def build_manifest(questions_raw: bytes, args: argparse.Namespace, pack_mb: int) -> dict:
    return {
        "dataVersion": args.data_version,
        "minAppVersion": args.min_app_version,
        "questionsUrl": args.base_url_questions.rstrip("/") + "/questions.json",
        "questionsSha256": hashlib.sha256(questions_raw).hexdigest(),
        "mediaBaseUrl": args.base_url_media.rstrip("/") + "/",
        "offlinePackSizeMb": pack_mb,
        "examConfig": EXAM_CONFIG,
    }


def pick_sample(questions: list[dict], seed: int = 1) -> list[dict]:
    """40 pytań kategorii B, po równo z każdej pary (typ, waga)."""
    rnd = random.Random(seed)
    groups = defaultdict(list)
    for q in questions:
        if SAMPLE_CATEGORY in q["categories"]:
            groups[(q["type"], q["points"])].append(q)
    for g in groups.values():
        rnd.shuffle(g)
    picked: list[dict] = []
    keys = sorted(groups)
    while len(picked) < SAMPLE_SIZE and any(groups.values()):
        for k in keys:
            if groups[k] and len(picked) < SAMPLE_SIZE:
                picked.append(groups[k].pop())
    return sorted(picked, key=lambda q: q["id"])


def report(questions: list[dict], skipped: list[str], missing: list[str], errors: list[str]) -> str:
    lines = [f"Pytań razem: {len(questions)}"]
    per_cat = defaultdict(Counter)
    weights = defaultdict(Counter)
    for q in questions:
        for c in q["categories"]:
            per_cat[c][q["type"]] += 1
        weights[q["type"]][q["points"]] += 1
    lines.append("Kategoria  BASIC  SPECIALIST")
    for c in sorted(per_cat):
        lines.append(f"{c:<10} {per_cat[c]['BASIC']:>5}  {per_cat[c]['SPECIALIST']:>10}")
    for t in ("BASIC", "SPECIALIST"):
        dist = ", ".join(f"{p} pkt: {n}" for p, n in sorted(weights[t].items(), reverse=True))
        lines.append(f"Wagi {t}: {dist or 'brak'}")
    lines.append(f"Pominięte wiersze: {len(skipped)}")
    lines += [f"  {s}" for s in skipped[:20]]
    lines.append(f"Brakujące pliki mediów: {len(missing)}")
    lines += [f"  {m}" for m in missing[:50]]
    if errors:
        lines.append(f"Błędy konwersji: {len(errors)}")
        lines += [f"  {e}" for e in errors[:20]]
    return "\n".join(lines)


def parse_args(argv: list[str] | None) -> argparse.Namespace:
    p = argparse.ArgumentParser(description="Konwersja bazy pytań MI do formatu Prawko Prestige")
    p.add_argument("--xlsx", type=Path, required=True, help="oficjalny arkusz bazy pytań")
    p.add_argument("--media", type=Path, help="folder z oryginalnymi mediami (bez tego media nie są konwertowane)")
    p.add_argument("--out", type=Path, required=True, help="folder wyjściowy")
    p.add_argument("--category-filter", default="", help="np. B albo B,A (domyślnie wszystkie)")
    p.add_argument("--data-version", type=int, required=True)
    p.add_argument("--min-app-version", type=int, default=1)
    p.add_argument("--base-url-questions", required=True, help="adres folderu z questions.json")
    p.add_argument("--base-url-media", required=True, help="adres folderu z mediami")
    p.add_argument("--media-release-tag", default="",
                   help="np. media-v1: media w podfolderach media-v1-1, media-v1-2, ... (po jednym na wydanie GitHub);"
                        " wtedy --base-url-media to https://github.com/USER/REPO/releases/download/")
    p.add_argument("--media-per-release", type=int, default=950, help="maks. plików w jednym wydaniu (GitHub: 1000)")
    p.add_argument("--explanations", type=Path, default=Path(__file__).with_name("explanations.json"),
                   help="wyjaśnienia {\"id\": \"tekst\"}; pytania bez wpisu nie mają wyjaśnienia")
    return p.parse_args(argv)


def add_explanations(questions: list[dict], path: Path) -> None:
    """Wyjaśnienia nie są w arkuszu MI, tylko w osobnym pliku, więc przetrwają ponowną konwersję."""
    texts = json.loads(path.read_text(encoding="utf-8")) if path.exists() else {}
    for q in questions:
        if str(q["id"]) in texts:
            q["explanation"] = texts[str(q["id"])]


def run(argv: list[str] | None = None) -> str:
    args = parse_args(argv)
    allowed = {c.strip().upper() for c in args.category_filter.split(",") if c.strip()} or None
    questions, skipped = read_questions(args.xlsx)
    questions = filter_categories(questions, allowed)
    add_explanations(questions, args.explanations)
    if args.media_release_tag:
        split_into_releases(questions, args.media_release_tag, args.media_per_release)
    out_media = args.out / "media"
    missing, errors = convert_media(questions, args.media, out_media) if args.media else ([], [])

    raw = write_json(args.out / "questions.json", [public(q) for q in questions])
    used = {q["media"] for q in questions if q["media"]}
    pack_bytes = sum((out_media / m).stat().st_size for m in used if (out_media / m).exists())
    write_json(args.out / "manifest.json", build_manifest(raw, args, math.ceil(pack_bytes / 1024 / 1024)))

    # Mały zestaw do testów lokalnych (kopiuj do app/src/debug/assets/sample/).
    sample = pick_sample(questions)
    sample_dir = args.out / "sample"
    sample_raw = write_json(sample_dir / "questions.json", [public(q) for q in sample])
    (sample_dir / "media").mkdir(parents=True, exist_ok=True)
    sample_bytes = 0
    for q in sample:
        src = out_media / q["media"] if q["media"] else None
        if src and src.exists():
            (sample_dir / "media" / q["media"]).parent.mkdir(parents=True, exist_ok=True)
            shutil.copy2(src, sample_dir / "media" / q["media"])
            sample_bytes += src.stat().st_size
    write_json(sample_dir / "manifest.json", build_manifest(sample_raw, args, math.ceil(sample_bytes / 1024 / 1024)))

    text = report(questions, skipped, missing, errors)
    print(text)
    return text


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8")  # polskie znaki w konsoli Windows
    run(sys.argv[1:])
