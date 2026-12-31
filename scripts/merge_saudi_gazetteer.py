#!/usr/bin/env python3
"""
Merge Saudi Arabian desert landmarks from:
  1) app/src/main/assets/saudi_desert_names.json
  2) app/src/main/assets/saudi_gazetteer.tsv.gz
  3) GeoNames SA dump (https://download.geonames.org/export/dump/SA.zip, 25s timeout)

Extracts Arabic desert/natural/rural features inside Saudi bounds (15.5..32.5 N, 34.0..56.0 E),
classifies them into Sayarati's exact desert categories, deduplicates within 0.03 degrees,
and writes the compressed TSV atomically to app/src/main/assets/saudi_gazetteer.tsv.gz.

Uses Python standard library only.
"""

from __future__ import annotations

import gzip
import io
import json
import os
import re
import sys
import urllib.request
import zipfile
from pathlib import Path

ROOT_DIR = Path(__file__).resolve().parent.parent
ASSETS_DIR = ROOT_DIR / "app" / "src" / "main" / "assets"
CURATED_JSON_PATH = ASSETS_DIR / "saudi_desert_names.json"
GAZETTEER_GZ_PATH = ASSETS_DIR / "saudi_gazetteer.tsv.gz"

GEONAMES_SA_URL = "https://download.geonames.org/export/dump/SA.zip"
DOWNLOAD_TIMEOUT_SEC = 25

LAT_MIN, LAT_MAX = 15.5, 32.5
LNG_MIN, LNG_MAX = 34.0, 56.0
DEDUP_DEG = 0.03

ARABIC_RE = re.compile(r"[\u0600-\u06FF]")
CLEAN_ARABIC_RE = re.compile(r"^[\u0600-\u06FF0-9\s\-\(\)«»/\.]+$")
MULTI_SPACE_RE = re.compile(r"\s+")

VALID_KINDS = {
    "wadi", "sabkha", "fayad", "rawda", "ta3s", "nafud",
    "jabal", "dahl", "laba", "reserve", "hijra", "water",
}

ALLOWED_FEATURE_CLASSES = {"T", "H", "V", "L", "P"}

EXCLUDED_FEATURE_CODES = {
    "PPLC", "PPLA", "PPLX", "PPLCH", "PPLH", "PPLQ", "PPLW",
    "BLDG", "HTL", "MALL", "AIRP", "AIRF", "SCH", "HSP", "STDM",
}

EXCLUDED_NAME_TOKENS = (
    "شارع", "طريق", "مسجد", "جامع", "مدرسة", "مستشفى", "فندق",
    "محطة", "بقالة", "سوبرماركت", "مول", "مطار", "جامعة", "كلية",
    "بنك", "مصرف", "شركة", "عمارة", "برج", "حي ",
)


def normalize_arabic(text: str) -> str:
    s = MULTI_SPACE_RE.sub(" ", text.strip())
    s = s.replace("أ", "ا").replace("إ", "ا").replace("آ", "ا")
    s = s.replace("ة", "ه").replace("ى", "ي")
    return s


def pick_arabic_name(primary: str, alternates: str) -> str | None:
    candidates: list[str] = []
    if primary:
        candidates.append(primary.strip())
    if alternates:
        for alt in alternates.split(","):
            a = alt.strip()
            if a:
                candidates.append(a)

    best: str | None = None
    best_score = -1
    for c in candidates:
        if len(c) < 2 or len(c) > 64:
            continue
        if not ARABIC_RE.search(c):
            continue
        if not CLEAN_ARABIC_RE.match(c):
            continue
        if any(tok in c for tok in EXCLUDED_NAME_TOKENS):
            continue
        arabic_chars = len(ARABIC_RE.findall(c))
        if arabic_chars < 2:
            continue
        score = arabic_chars * 2 - abs(len(c) - 16)
        if score > best_score:
            best_score = score
            best = MULTI_SPACE_RE.sub(" ", c)
    return best


def classify_desert_kind(name: str, fclass: str = "", fcode: str = "") -> str | None:
    n = normalize_arabic(name)
    fc = fcode.upper()
    fcl = fclass.upper()

    if any(k in n for k in ("محميه", "منتزه", "متنزه")) or fc in {"RESN", "RESW", "PRK"}:
        return "reserve"
    if any(k in n for k in ("سبخه", "مملحه")) or fc in {"FLTT", "SALT"}:
        return "sabkha"
    if any(k in n for k in ("وادي", "شعيب", "شعاب", "مسيل", "تلع", "رجله")) or fc in {"WAD", "WADI", "STM", "STMI", "VAL"}:
        return "wadi"
    if any(k in n for k in ("روضه", "رياض")):
        return "rawda"
    if any(k in n for k in ("فيضه", "فياض", "خبرا", "خبراء", "نقر", "نقره", "سحاه", "واحه", "مزارع")) or fc in {"OAS", "MDW", "GRSLD"}:
        return "fayad"
    if any(k in n for k in ("طعس", "طعوس", "نقا", "قوز")):
        return "ta3s"
    if any(k in n for k in ("نفود", "عرق", "عريق", "دهناء", "صحراء", "رمل", "رمال", "كثبان", "ربع خالي")) or fc in {"DUNE", "SAND", "DSRT", "ERG"}:
        return "nafud"
    if any(k in n for k in ("دحل", "غار", "كهف", "مغاره")) or fc in {"CAVE", "SINK"}:
        return "dahl"
    if any(k in n for k in ("حره", "لابه")) or fc in {"LAVA"}:
        return "laba"
    if any(k in n for k in ("بئر", "بير", "قليب", "عد ", "عين ", "غدير", "مورد", "ماء", "مويه", "قلب", "بركه", "سد ")) or fc in {"WLL", "WLLS", "SPNG", "SPNT", "WTRH", "PND", "LK", "RSV"}:
        return "water"
    if any(k in n for k in ("جبل", "ضلع", "ابرق", "خشم", "ريع", "حزم", "قاره", "رجم", "هضبه", "جال", "طويق", "قمه", "تله", "صفراء", "سمر")) or fc in {"MT", "MTS", "PK", "PKS", "HLL", "HLLS", "RDGE", "PLAT", "MESA", "BLF", "CAPE", "PASS", "CRQ"}:
        return "jabal"
    if any(k in n for k in ("هجره", "قريه", "مركز", "مورد", "محله")) or (fcl == "P" and fc in {"PPL", "PPLL", "PPLS", "FRM", "FRMS"}):
        return "hijra"

    if fcl == "T":
        return "jabal"
    if fcl == "H":
        return "water"
    if fcl == "V":
        return "fayad"
    if fcl == "L":
        return "reserve"
    return None


def assign_rank(kind: str, fcode: str = "", population: int = 0) -> int:
    fc = fcode.upper()
    if kind in {"reserve", "nafud"}:
        return 2
    if kind == "jabal":
        return 2 if fc in {"MT", "MTS", "PK"} else 3
    if kind == "wadi":
        return 3
    if kind == "hijra":
        if population >= 5000:
            return 2
        if population >= 500:
            return 3
        return 4
    if kind in {"dahl", "laba"}:
        return 3
    return 4


def in_saudi_bounds(lat: float, lng: float) -> bool:
    return LAT_MIN <= lat <= LAT_MAX and LNG_MIN <= lng <= LNG_MAX


class SpatialDeduplicator:
    """Deduplicates entries with the same normalized Arabic name within 0.03 degrees."""

    def __init__(self, threshold_deg: float = DEDUP_DEG) -> None:
        self.threshold = threshold_deg
        self.by_name: dict[str, list[tuple[float, float, int]]] = {}
        self.entries: list[tuple[str, str, float, float, int]] = []

    def add(self, name: str, kind: str, lat: float, lng: float, rank: int) -> bool:
        clean_name = MULTI_SPACE_RE.sub(" ", name.strip())
        if not clean_name or not in_saudi_bounds(lat, lng):
            return False
        norm_kind = kind if kind in VALID_KINDS else (classify_desert_kind(clean_name) or "fayad")
        norm_rank = max(1, min(4, int(rank)))
        key = normalize_arabic(clean_name)

        existing = self.by_name.get(key)
        if existing:
            for idx, (elat, elng, erank) in enumerate(existing):
                if abs(lat - elat) <= self.threshold and abs(lng - elng) <= self.threshold:
                    # Keep the higher-priority (lower rank number) record
                    if norm_rank < erank:
                        existing[idx] = (elat, elng, norm_rank)
                    return False

        self.by_name.setdefault(key, []).append((lat, lng, norm_rank))
        self.entries.append((clean_name, norm_kind, round(lat, 5), round(lng, 5), norm_rank))
        return True


def load_curated_json(dedup: SpatialDeduplicator) -> int:
    if not CURATED_JSON_PATH.exists():
        return 0
    added = 0
    try:
        data = json.loads(CURATED_JSON_PATH.read_text(encoding="utf-8"))
        for row in data:
            if not isinstance(row, dict):
                continue
            name = str(row.get("n", "")).strip()
            kind = str(row.get("k", "")).strip()
            lat = float(row.get("la", 0.0))
            lng = float(row.get("lo", 0.0))
            rank = int(row.get("r", 2))
            if dedup.add(name, kind, lat, lng, rank):
                added += 1
    except Exception as exc:
        print(f"[merge_saudi_gazetteer] Warning reading curated JSON: {exc}", file=sys.stderr)
    return added


def load_existing_gazetteer(dedup: SpatialDeduplicator) -> int:
    if not GAZETTEER_GZ_PATH.exists():
        return 0
    added = 0
    try:
        with gzip.open(GAZETTEER_GZ_PATH, "rt", encoding="utf-8") as fh:
            for line in fh:
                parts = line.rstrip("\r\n").split("\t")
                if len(parts) < 5:
                    continue
                try:
                    lat = float(parts[2])
                    lng = float(parts[3])
                    rank = int(parts[4])
                except ValueError:
                    continue
                if dedup.add(parts[0], parts[1], lat, lng, rank):
                    added += 1
    except Exception as exc:
        print(f"[merge_saudi_gazetteer] Warning reading existing TSV.GZ: {exc}", file=sys.stderr)
    return added


def fetch_and_merge_geonames(dedup: SpatialDeduplicator) -> int:
    added = 0
    req = urllib.request.Request(
        GEONAMES_SA_URL,
        headers={"User-Agent": "SayaratiGazetteerBuilder/1.0 (+https://github.com)"},
    )
    try:
        with urllib.request.urlopen(req, timeout=DOWNLOAD_TIMEOUT_SEC) as resp:
            raw_zip = resp.read()
    except Exception as exc:
        print(f"[merge_saudi_gazetteer] GeoNames download skipped ({exc}); keeping local gazetteer.", file=sys.stderr)
        return 0

    try:
        with zipfile.ZipFile(io.BytesIO(raw_zip)) as zf:
            target = next((n for n in zf.namelist() if n.upper().endswith("SA.TXT")), None)
            if not target:
                print("[merge_saudi_gazetteer] SA.txt not found inside SA.zip", file=sys.stderr)
                return 0
            with zf.open(target) as raw_stream:
                text_stream = io.TextIOWrapper(raw_stream, encoding="utf-8", errors="ignore")
                for line in text_stream:
                    cols = line.rstrip("\r\n").split("\t")
                    if len(cols) < 15:
                        continue
                    fclass = cols[6].strip().upper()
                    fcode = cols[7].strip().upper()
                    if fclass not in ALLOWED_FEATURE_CLASSES or fcode in EXCLUDED_FEATURE_CODES:
                        continue
                    try:
                        lat = float(cols[4])
                        lng = float(cols[5])
                    except ValueError:
                        continue
                    if not in_saudi_bounds(lat, lng):
                        continue
                    ar_name = pick_arabic_name(cols[1], cols[3])
                    if not ar_name:
                        continue
                    kind = classify_desert_kind(ar_name, fclass, fcode)
                    if not kind:
                        continue
                    try:
                        pop = int(cols[14]) if cols[14] else 0
                    except ValueError:
                        pop = 0
                    rank = assign_rank(kind, fcode, pop)
                    if dedup.add(ar_name, kind, lat, lng, rank):
                        added += 1
    except Exception as exc:
        print(f"[merge_saudi_gazetteer] Warning parsing SA.zip: {exc}", file=sys.stderr)
    return added


def write_gazetteer(entries: list[tuple[str, str, float, float, int]]) -> None:
    entries.sort(key=lambda e: (e[4], e[2], e[3], e[0]))
    ASSETS_DIR.mkdir(parents=True, exist_ok=True)
    tmp_path = GAZETTEER_GZ_PATH.with_suffix(".gz.tmp")
    with gzip.open(tmp_path, "wt", encoding="utf-8", compresslevel=9) as fh:
        for name, kind, lat, lng, rank in entries:
            fh.write(f"{name}\t{kind}\t{lat}\t{lng}\t{rank}\n")
    os.replace(tmp_path, GAZETTEER_GZ_PATH)


def main() -> int:
    dedup = SpatialDeduplicator(DEDUP_DEG)
    curated_count = load_curated_json(dedup)
    existing_count = load_existing_gazetteer(dedup)
    before_geonames = len(dedup.entries)
    geonames_added = fetch_and_merge_geonames(dedup)
    total = len(dedup.entries)

    print(
        f"[merge_saudi_gazetteer] curated={curated_count}, existing={existing_count}, "
        f"geonames_new={geonames_added}, total={total}"
    )

    if total >= before_geonames and total > 0:
        write_gazetteer(dedup.entries)
        print(f"[merge_saudi_gazetteer] Wrote {total} landmarks to {GAZETTEER_GZ_PATH}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
