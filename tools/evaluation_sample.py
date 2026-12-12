"""Prepare desktop evaluation manifests from local Parquet shards.

Usage: python tools/evaluation_sample.py OUTPUT OLD_TEST_GLOB TEST_0 TEST_1 MULTI
Requires DuckDB and Pillow. Keep OUTPUT outside the source tree. Images and
metadata belong to their original datasets and must not be committed here.
"""
import hashlib
import io
import sys
from pathlib import Path

import duckdb
from PIL import Image


def digest(data):
    with Image.open(io.BytesIO(data)) as image:
        return hashlib.sha256(image.convert("RGB").tobytes()).digest()


def manifest(output, name, rows):
    root = output / name
    root.mkdir(parents=True, exist_ok=False)
    with (root / "truth.tsv").open("w", encoding="utf8") as handle:
        for i, (country, images) in enumerate(rows):
            fields = [country]
            for j, data in enumerate(images):
                path = root / f"{i}_{j}.jpg"
                path.write_bytes(data)
                fields.append(str(path.resolve()))
            print(*fields, sep="\t", file=handle)


def main(output, old_test, first, second, multi):
    assets = Path(__file__).resolve().parents[1] / "app/src/main/assets"
    labels = set((assets / "labels.txt").read_text(encoding="utf8").splitlines())
    codes = {s.split("\t")[0]: s.split("\t")[1] for s in
             (assets / "world.tsv").read_text(encoding="utf8").splitlines()}
    con = duckdb.connect()
    con.execute("SET threads=1")
    old = con.execute("SELECT image.bytes FROM read_parquet(?)", [old_test]).fetchall()
    if len(old) != 400:
        raise ValueError("Expected all 400 old development images")
    seen = {digest(data) for data, in old}
    singles, extra = [], []
    for shard in [first, second]:
        rows = con.execute("""SELECT label, image.bytes FROM read_parquet(?)
            ORDER BY sha256(image.bytes) LIMIT 900""", [shard]).fetchall()
        chosen = []
        for country, data in rows:
            if digest(data) not in seen:
                chosen.append((country, [data]))
            if len(chosen) == 250:
                break
        if len(chosen) != 250:
            raise ValueError("Not enough new test images")
        singles.extend(chosen[:200])
        extra.extend(chosen[200:])
    manifest(output, "single", singles)
    manifest(output, "extra", extra)
    groups = con.execute("""SELECT country_code, panoid, count(*) FROM read_parquet(?)
        GROUP BY 1, 2 ORDER BY sha256(panoid)""", [multi]).fetchall()
    chosen = [(codes[code], key) for code, key, n in groups
              if n == 4 and codes.get(code) in labels][:50]
    images = {key: [] for country, key in chosen}
    rows = con.execute("""SELECT panoid, image.bytes FROM read_parquet(?)
        WHERE panoid IN (SELECT unnest(?)) ORDER BY image_id""", [multi, list(images)])
    for key, data in rows.fetchall():
        images[key].append(data)
    if len(images) != 50 or any(len(group) != 4 for group in images.values()):
        raise ValueError("Expected 50 groups with four distinct headings")
    manifest(output, "multi", [(country, images[key]) for country, key in chosen])


if __name__ == "__main__":
    if len(sys.argv) != 6:
        raise SystemExit(__doc__)
    main(Path(sys.argv[1]), *sys.argv[2:])
