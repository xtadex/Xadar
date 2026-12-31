#!/usr/bin/env python3
"""Builds app/src/main/assets/sky.json: every star brighter than magnitude 6 and the 88 constellations.

    python scripts/build-sky.py hygdata_v40.csv.gz western/index.json

Star data: HYG database, https://github.com/astronexus/HYG-Database (CC BY-SA 4.0)
Lines: Stellarium's "western" sky culture, https://github.com/Stellarium/stellarium-skycultures (CC BY-SA)
Star ids are Hipparcos (HIP) numbers; positions are J2000, in degrees.
"""
import csv
import gzip
import json
import math
import sys
from pathlib import Path

LIMIT = 6.0


def pairs(lines):
    seen, out = set(), []
    for line in lines:
        ids = [i for i in line if isinstance(i, int)]  # a line may start with a style such as "thin"
        for a, b in zip(ids, ids[1:]):
            if a != b and frozenset((a, b)) not in seen:
                seen.add(frozenset((a, b)))
                out.append([a, b])
    return out


def centre(stars):
    x = y = z = 0.0
    for s in stars:
        ra, dec = math.radians(s["ra"]), math.radians(s["dec"])
        x += math.cos(dec) * math.cos(ra)
        y += math.cos(dec) * math.sin(ra)
        z += math.sin(dec)
    return round(math.degrees(math.atan2(y, x)) % 360, 3), round(math.degrees(math.atan2(z, math.hypot(x, y))), 3)


def main():
    catalogue, culture = sys.argv[1:3]
    figures = [(c["common_name"]["native"], pairs(c["lines"]))
               for c in json.load(open(culture, encoding="utf-8"))["constellations"]]
    needed = {i for _, p in figures for pair in p for i in pair}
    stars = {}
    with gzip.open(catalogue, "rt", encoding="utf-8", newline="") as f:
        for r in csv.DictReader(f):
            if not r["hip"]:
                continue
            hip, mag = int(r["hip"]), float(r["mag"])
            # Fainter stars are kept only where a constellation line ends at them.
            if (mag < LIMIT or hip in needed) and (hip not in stars or mag < stars[hip]["mag"]):
                star = {"id": hip, "ra": round(float(r["ra"]) * 15, 4), "dec": round(float(r["dec"]), 4), "mag": mag}
                if r["proper"]:
                    star["name"] = r["proper"]
                stars[hip] = star
    missing = needed - stars.keys()
    if missing:
        print("Lines left out, star not in the catalogue:", sorted(missing))
    constellations = []
    for name, p in sorted(figures):
        p = [q for q in p if q[0] in stars and q[1] in stars]
        ra, dec = centre([stars[i] for i in sorted({i for q in p for i in q})])
        constellations.append({"name": name, "ra": ra, "dec": dec, "lines": p})
    out = Path(__file__).resolve().parent.parent / "app/src/main/assets/sky.json"
    data = {"stars": sorted(stars.values(), key=lambda s: (s["mag"], s["id"])), "constellations": constellations}
    out.write_text(json.dumps(data, ensure_ascii=False, separators=(",", ":")) + "\n", encoding="utf-8")
    print(f"{len(stars)} stars, {len(constellations)} constellations, {out.stat().st_size // 1000} kB")


if __name__ == "__main__":
    main()
