"""Compare spoken directions against the 50 panoramas from evaluation_sample.py.

Usage: python tools/score_areas.py MULTI_PARQUET PREDICTIONS_TSV
Run after Evaluate. The app never receives the ground truth coordinates.
"""
import csv
import sys
from pathlib import Path

import duckdb

from cities import direction

WORDS = dict(zip("N S E W NE NW SE SW C".split(),
                 "northern southern eastern western northeastern northwestern "
                 "southeastern southwestern central".split()))


def main(shard, predictions):
    assets = Path(__file__).resolve().parents[1] / "app/src/main/assets"
    labels = set((assets / "labels.txt").read_text(encoding="utf8").splitlines())
    with (assets / "world.tsv").open(encoding="utf8") as world:
        names = {row[0]: row[1] for row in csv.reader(world, delimiter="\t")}
    locations = duckdb.connect().execute("""
        SELECT country_code, panoid, count(*), avg(latitude), avg(longitude)
        FROM read_parquet(?) GROUP BY 1,2 ORDER BY sha256(panoid)
        """, [shard]).fetchall()
    sample = [row for row in locations if row[2] == 4 and names.get(row[0]) in labels][:50]
    with open(predictions, encoding="utf8") as handle:
        rows = list(csv.reader(handle, delimiter="\t"))
    if len(rows) != 200 or len(sample) != 50:
        raise ValueError("Expected 50 panoramas with four ordered views each")
    for angle in range(4):
        spoken = country_hits = area_hits = 0
        for index, (code, _, _, lat, lon) in enumerate(sample):
            expected, _, title, speech = rows[index*4+angle]
            if names[code] != expected:
                raise ValueError("Prediction order differs from the evaluation manifest")
            words = speech.split()
            if not any(area in words for area in WORDS.values()):
                continue
            spoken += 1
            if title == expected or title.endswith(", " + expected):
                country_hits += 1
                sector = direction(code, "", lat, lon, [])
                area_hits += int(WORDS.get(sector) in words)
        print(angle+1, spoken, country_hits, area_hits)


if __name__ == "__main__":
    main(*sys.argv[1:])
