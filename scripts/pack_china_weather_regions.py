"""Pack the DataV.GeoAtlas province-level *_full.json files for offline weather lookup."""
import hashlib
import json
import math
import struct
import sys
from pathlib import Path

MUNICIPALITIES = {11: 16, 12: 16, 31: 16, 50: 38}
MAINLAND = (11, 12, 13, 14, 15, 21, 22, 23, 31, 32, 33, 34, 35, 36, 37, 41,
            42, 43, 44, 45, 46, 50, 51, 52, 53, 54, 61, 62, 63, 64, 65)
SCALE = 100_000


def to_gcj(lon, lat):
    """Public GCJ-02 offset approximation; see the source notice alongside the asset."""
    x, y = lon - 105, lat - 35
    pi = math.pi
    common = (20 * math.sin(6 * x * pi) + 20 * math.sin(2 * x * pi)) * 2 / 3
    dy = -100 + 2*x + 3*y + .2*y*y + .1*x*y + .2*math.sqrt(abs(x)) + common
    dx = 300 + x + 2*y + .1*x*x + .1*x*y + .1*math.sqrt(abs(x)) + common
    dy += (20*math.sin(y*pi) + 40*math.sin(y*pi/3) +
           160*math.sin(y*pi/12) + 320*math.sin(y*pi/30)) * 2/3
    dx += (20*math.sin(x*pi) + 40*math.sin(x*pi/3) +
           150*math.sin(x*pi/12) + 300*math.sin(x*pi/30)) * 2/3
    rad = lat*pi/180
    ee, radius = .00669342162296594323, 6378245.0
    m = 1 - ee * math.sin(rad)**2
    return lon + dx*180*math.sqrt(m)/(radius*math.cos(rad)*pi), lat + dy*180*m**1.5/(radius*(1-ee)*pi)


def wgs_quantized(lon, lat):
    x, y = lon, lat
    for _ in range(3):
        gx, gy = to_gcj(x, y)
        x += lon - gx
        y += lat - gy
    return round(x * SCALE), round(y * SCALE)


def ring(points):
    result = []
    for lon, lat, *_ in points:
        if not (70 <= lon <= 140 and 0 <= lat <= 56):
            raise ValueError((lon, lat))
        xy = wgs_quantized(lon, lat)
        if not result or xy != result[-1]:
            result.append(xy)
    if len(result) > 1 and result[-1] == result[0]:
        result.pop()
    return result


def main(src, assets):
    rows = {}
    hashes = []
    for province in MAINLAND:
        raw = (src / f"{province}.json").read_bytes()
        hashes.append(f"{province}0000: {hashlib.sha256(raw).hexdigest()}")
        features = json.loads(raw)["features"]
        expected_level = "district" if province in MUNICIPALITIES else "city"
        if province in MUNICIPALITIES and len(features) != MUNICIPALITIES[province]:
            raise ValueError(f"Unexpected district count: {province}")
        for feature in features:
            p, g = feature["properties"], feature["geometry"]
            code, name = int(p["adcode"]), p["name"]
            if code in rows or code // 10000 != province or p["level"] != expected_level or not name:
                raise ValueError((code, name))
            source_polygons = g["coordinates"] if g["type"] == "MultiPolygon" else [g["coordinates"]]
            if g["type"] not in {"MultiPolygon", "Polygon"}:
                raise ValueError(g["type"])
            polygons = []
            for polygon in source_polygons:
                outer, *holes = [ring(r) for r in polygon]
                if len(outer) >= 3:
                    polygons.append([outer, *(h for h in holes if len(h) >= 3)])
            if not polygons:
                raise ValueError(f"No polygons for {code}")
            rows[code] = (name, polygons)
    with (assets / "china-weather-regions.bin").open("wb") as out:
        out.write(struct.pack(">IH", 0x44474731, len(rows)))
        # Check province-administered cities/counties before encompassing prefectures.
        for code, (name, polygons) in sorted(rows.items(), key=lambda row: (row[0] % 10000 < 9000, row[0])):
            encoded = name.encode("utf-8")
            if any(ord(c) == 0 or ord(c) > 0xffff for c in name):
                raise ValueError(name)  # Java modified UTF differs for these characters.
            pts = [pt for poly in polygons for boundary in poly for pt in boundary]
            x, y = zip(*pts)
            out.write(struct.pack(">IH", code, len(encoded)))
            out.write(encoded)
            out.write(struct.pack(">iiiiH", min(x), min(y), max(x), max(y), len(polygons)))
            for polygon in polygons:
                out.write(struct.pack(">H", len(polygon)))
                for boundary in polygon:
                    out.write(struct.pack(">H", len(boundary)))
                    out.write(struct.pack(f">{len(boundary)*2}i", *(v for pt in boundary for v in pt)))
    (assets / "china-weather-sources.txt").write_text(
        "Source: Alibaba Cloud DataV.GeoAtlas. Data used for local weather lookup, not a displayed map.\n"
        "https://datav.aliyun.com/portal/school/atlas/atlas_publish\n"
        "https://geo.datav.aliyun.com/areas_v3/bound/{province-adcode}_full.json\n"
        "GCJ-02 coordinates approximately inverted to WGS84 and quantized to 1e-5 degree.\n"
        "Offset approximation reference: https://github.com/wandergis/coordtransform\n"
        f"Features: {len(rows)}; original SHA-256 by source administrative code:\n" + "\n".join(hashes) + "\n",
        encoding="utf-8")
    print(f"{len(rows)} regions: {sum(code//10000 in MUNICIPALITIES for code in rows)} municipality districts/counties")


if __name__ == "__main__":
    main(Path(sys.argv[1]), Path(sys.argv[2]))
