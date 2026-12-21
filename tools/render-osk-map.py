#!/usr/bin/env python3
"""Render the public KARETA/OSM city extract into one offline map image."""
import base64
import gzip
import json
import math
import sys
from pathlib import Path
from PIL import Image, ImageDraw

WIDTH, HEIGHT = 1280, 900
WEST, EAST, SOUTH, NORTH = 82.44, 82.68, 49.895, 50.005

def merc(lat):
    return math.asinh(math.tan(math.radians(lat)))

def pixel(pair):
    lon, lat = pair[:2]
    return ((lon - WEST) * WIDTH / (EAST - WEST),
            (merc(NORTH) - merc(lat)) * HEIGHT / (merc(NORTH) - merc(SOUTH)))

def render(source, output):
    features = json.loads(gzip.decompress(base64.b64decode(source["data"])))["features"]
    canvas = Image.new("RGB", (WIDTH, HEIGHT), "#eeefe5")
    draw = ImageDraw.Draw(canvas)
    rank = {"residential": 1, "unclassified": 1, "tertiary": 2, "secondary": 3, "primary": 4, "trunk": 5}
    ordered = sorted(features, key=lambda f: (
        {"water": 0, "land": 0, "green": 0, "landuse": 0, "road": 2}.get(f["properties"]["kind"], 1),
        rank.get(f["properties"]["class"], 0)))
    for feature in ordered:
        props, geom = feature["properties"], feature["geometry"]
        kind, typ, coords = props["kind"], geom["type"], geom["coordinates"]
        if typ == "Polygon" and coords:
            draw.polygon([pixel(p) for p in coords[0]], fill="#a9d7de" if kind == "water" else "#dbe6cd")
        elif typ == "LineString" and len(coords) > 1:
            xy = [pixel(p) for p in coords]
            if kind in ("water", "waterway"):
                draw.line(xy, fill="#85becf", width=4, joint="curve")
            elif kind == "road":
                major = rank.get(props["class"].replace("_link", ""), 0)
                if major == 0:
                    continue
                width = max(2, major + 1)
                if major >= 3:
                    draw.line(xy, fill="#cbb997", width=width+2, joint="curve")
                draw.line(xy, fill="#ffefc9" if major >= 3 else "#ffffff", width=width, joint="curve")
    canvas.quantize(colors=32).save(output, optimize=True)

if __name__ == "__main__":
    render(json.loads(Path(sys.argv[1]).read_text()), sys.argv[2])
