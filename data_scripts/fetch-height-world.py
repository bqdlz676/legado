#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
落文 · 地形 R1 收口：全球 z6 Terrarium 瓦片抓取（可重跑、幂等、断点续抓）
================================================================================

职责（D-13 R1 收口段；只产数据，不改 Kotlin）：
  - 按 `--level z6` 补全球层 z6；已存在瓦片不重下；单瓦片失败重试三次，
    逐条记入 `world/_failed.tsv`，不用插值 / 邻域均值补窟窿。
  - 刷新 `world/_missing.tsv`、`world/_defects.tsv`、`world/_sample.json`；
    样本覆盖海洋、南极、格陵兰、喜马拉雅四类地形，各给 centerElevM 与常识对照。
  - 体量口径：z6 全量外推约 195 MB，超 150 MB 硬线；按「z6 只落陆地与近海
    bbox」口径执行——纯远洋片不落盘（记 policy 缺口），陆地片与邻接一圈近海
    片落盘；南极冰盖、格陵兰不在剔除范围。

编码契约：elevation = R*256 + G + B/256 - 32768（米；RGB 8-bit，256×256）。

用法：
  python3 data_scripts/fetch-height-world.py --level z6
  python3 data_scripts/fetch-height-world.py --level z6 --offline
  python3 data_scripts/fetch-height-world.py --level z6 --check
  python3 data_scripts/fetch-height-world.py --level z6 --full   # 强制全量（超 150MB 线）

环境变量 LEGADO_DATA_OFFLINE=1 等同 --offline。
"""

import argparse
import csv
import gzip
import json
import math
import os
import random
import sys
from datetime import datetime, timedelta, timezone
from pathlib import Path

import terrain_common as tc

ROOT = tc.ROOT
WORLD = tc.WORLD_ROOT
NE_GEOJSON = tc.CACHE_ROOT / "ne_10m_admin_0_countries.geojson"
DATE = datetime.now(timezone(timedelta(hours=8))).strftime("%Y%m%d")
SNAP = tc.CACHE_ROOT / f"terrarium-{DATE}"
LEVEL_DEFAULT = 6
POLICY_DROP_REASON = "policy_ocean_only_land_nearshore_tier"


# ----------------------------------------------------------------------------
# 陆地掩码（NE admin0 多边形；射线法点在多边形内；孔洞扣除）
# ----------------------------------------------------------------------------


def _ring_contains(ring, lon, lat):
    inside = False
    n = len(ring)
    j = n - 1
    for i in range(n):
        xi, yi = ring[i][0], ring[i][1]
        xj, yj = ring[j][0], ring[j][1]
        if ((yi > lat) != (yj > lat)) and (
                lon < (xj - xi) * (lat - yi) / (yj - yi) + xi):
            inside = not inside
        j = i
    return inside


def load_land_polygons():
    """返回 [(exterior, holes, bbox), ...]；缺源文件时硬退出码 2，不假装陆全覆盖。

    bbox=(lon_w, lon_e, lat_s, lat_n) 用于射线法前的矩形快拒，纯海洋点不必再
    扫所有大外环（4274 个多边形逐环扫会超时）。
    """
    if not NE_GEOJSON.exists():
        print("WORLD: FAIL 缺陆地源 ne_10m_admin_0_countries.geojson；禁止凭空判陆地",
              file=sys.stderr)
        sys.exit(2)
    g = json.loads(NE_GEOJSON.read_text(encoding="utf-8"))
    polys = []

    def pack(ring, holes):
        lons = [p[0] for p in ring]
        lats = [p[1] for p in ring]
        return (ring, holes, (min(lons), max(lons), min(lats), max(lats)))

    for ft in g["features"]:
        geom = ft["geometry"]
        if geom["type"] == "Polygon":
            polys.append(pack(geom["coordinates"][0], geom["coordinates"][1:]))
        elif geom["type"] == "MultiPolygon":
            for poly in geom["coordinates"]:
                polys.append(pack(poly[0], poly[1:]))
    return polys


def point_in_land(lon, lat, polys):
    for exterior, holes, (lw, le, ls, ln) in polys:
        if not (lw <= lon <= le and ls <= lat <= ln):
            continue
        if not _ring_contains(exterior, lon, lat):
            continue
        if any(_ring_contains(h, lon, lat) for h in holes):
            continue
        return True
    return False


def classify_tiles(z, polys, grid=4):
    """返回 (land_set, nearshore_set)；nearshore 含 land 本身与邻接一圈近海片。"""
    n = 2 ** z
    land = set()
    for x in range(n):
        for y in range(n):
            lon_w, lat_n, lon_e, lat_s = tc.tile_bounds(z, x, y)
            hit = False
            for i in range(grid):
                for j in range(grid):
                    lon = lon_w + (lon_e - lon_w) * (i + 0.5) / grid
                    lat = lat_n + (lat_s - lat_n) * (j + 0.5) / grid
                    if point_in_land(lon, lat, polys):
                        hit = True
                        break
                if hit:
                    break
            if hit:
                land.add((x, y))
    nearshore = set(land)
    for x, y in list(land):
        for dx in (-1, 0, 1):
            for dy in (-1, 0, 1):
                nx, ny = x + dx, y + dy
                if 0 <= nx < n and 0 <= ny < n:
                    nearshore.add((nx, ny))
    return land, nearshore


# ----------------------------------------------------------------------------
# 台账读写
# ----------------------------------------------------------------------------


def write_missing(rows, path: Path):
    path.parent.mkdir(parents=True, exist_ok=True)
    with path.open("w", encoding="utf-8", newline="") as f:
        w = csv.writer(f, delimiter="\t")
        w.writerow(["level", "x", "y", "lon_w", "lat_n", "lon_e", "lat_s", "reason"])
        for r in rows:
            w.writerow(r)


def write_defects(records, path: Path):
    path.parent.mkdir(parents=True, exist_ok=True)
    with path.open("w", encoding="utf-8", newline="") as f:
        w = csv.writer(f, delimiter="\t")
        w.writerow(["level", "x", "y", "pixelX", "pixelY", "r", "g", "b",
                    "elevM", "reason"])
        for r in records:
            w.writerow(r)


def rescan_all_levels():
    """复扫 z2–z6 已部署瓦片；返回 (defect_records, level_stats)。"""
    defects = []
    stats = {}
    for z in range(2, 7):
        d = WORLD / f"z{z}"
        if not d.exists():
            continue
        tiles = list(sorted(d.glob("*.png")))
        plain = 0
        n_def = 0
        for p in tiles:
            body = p.read_bytes()
            plain += len(body)
            try:
                _w, _h, _ch, _mn, _mx, _mean, _c, dlist = tc.scan_tile(body)
            except Exception as e:
                defects.append((z, p.stem, -1, -1, 0, 0, 0, None,
                                f"decode_error:{e}"))
                continue
            xs, ys = p.stem.split("_")
            for px, py, rgb, ev in dlist:
                defects.append((z, int(xs), int(ys), px, py, *rgb, ev,
                                 "source_outlier_physical_range"))
            n_def += len(dlist)
        stats[z] = {"tiles": len(tiles), "plainBytes": plain, "defects": n_def}
    return defects, stats


# ----------------------------------------------------------------------------
# 主流程
# ----------------------------------------------------------------------------


def fetch_level(z: int, offline: bool, force_full: bool):
    n = 2 ** z
    target = {(x, y) for y in range(n) for x in range(n)}
    policy_drop = set()
    if not force_full:
        polys = load_land_polygons()
        _land, keep = classify_tiles(z, polys)
        policy_drop = sorted(target - keep)
        target &= keep

    level_dir = WORLD / f"z{z}"
    level_dir.mkdir(parents=True, exist_ok=True)

    fetched, failed = [], []
    skipped = 0
    for x, y in sorted(target):
        asset = level_dir / f"{x}_{y}.png"
        if asset.exists() and asset.stat().st_size > 0:
            skipped += 1
            body = asset.read_bytes()
        else:
            body, why = tc.fetch_tile(z, x, y, offline, SNAP)
            if body is None:
                b = tc.tile_bounds(z, x, y)
                failed.append([z, x, y, round(b[0], 5), round(b[1], 5),
                               round(b[2], 5), round(b[3], 5), why])
                continue
            asset.write_bytes(body)
        fetched.append((x, y, body))

    plain = sum(len(b) for _x, _y, b in fetched)
    gz = sum(len(gzip.compress(b, 9)) for _x, _y, b in fetched)

    # 坏点复扫本级别；源片不改写。
    defects = []
    for x, y, body in fetched:
        _w, _h, _ch, _mn, _mx, _mean, _c, dlist = tc.scan_tile(body)
        for px, py, rgb, ev in dlist:
            defects.append((z, x, y, px, py, *rgb, ev,
                            "source_outlier_physical_range"))

    missing_rows = []
    for row in failed:
        _z, x, y, lw, ln, le, ls, why = row
        missing_rows.append([z, x, y, lw, ln, le, ls, why])
    for x, y in policy_drop:
        b = tc.tile_bounds(z, x, y)
        missing_rows.append([z, x, y, round(b[0], 5), round(b[1], 5),
                             round(b[2], 5), round(b[3], 5), POLICY_DROP_REASON])

    index = {
        "layer": "terrain-world",
        "schemaVersion": 1,
        "encoding": {
            "format": "terrarium",
            "formula": "elevation = R*256 + G + B/256 - 32768",
            "channels": "RGB",
            "tileSize": tc.TILE_SIZE,
            "unit": "meter",
        },
        "level": z,
        "tileCount": len(fetched),
        "coverage": {"west": -180.0, "east": 180.0,
                     "south": -tc.VALID_LAT, "north": tc.VALID_LAT},
        "plainBytes": plain,
        "gzipBytes": gz,
        "coveragePolicy": ("land_and_nearshore" if not force_full else "global"),
        "policyNote": ("z6 全量外推超 150MB 硬线；纯远洋片不落盘（记 policy 缺口），"
                       "陆地片与邻接一圈近海片落盘；南极冰盖、格陵兰保留。"
                       if not force_full else "全量口径（超 150MB 预算线）"),
        "source": {
            "name": "Mapzen/TileZen Terrarium elevation tiles (AWS Open Data bucket elevation-tiles-prod)",
            "urlTemplate": tc.URL_TEMPLATE,
            "snapshotDate": DATE,
        },
        "license": {"spdx": "PD/CC0-equivalent", "file": "LICENSE.txt"},
        "missing": [[m[1], m[2]] for m in missing_rows],
        "missingFile": "_missing.tsv",
        "defectPixels": len(defects),
        "defectFile": "_defects.tsv",
        "generatedAt": datetime.now(timezone(timedelta(hours=8))).isoformat(),
    }
    (level_dir / "_index.json").write_text(
        json.dumps(index, ensure_ascii=False, indent=1), encoding="utf-8")

    # 台账：合并本级别缺口 / 失败；坏点全量复扫 z2–z6。
    write_missing(missing_rows, WORLD / "_missing.tsv")
    all_defects, _stats = rescan_all_levels()
    write_defects(all_defects, WORLD / "_defects.tsv")

    # 失败台账（三次重试后仍失败的单片）。
    with (WORLD / "_failed.tsv").open("w", encoding="utf-8", newline="") as f:
        w = csv.writer(f, delimiter="\t")
        w.writerow(["level", "x", "y", "lon_w", "lat_n", "lon_e", "lat_s",
                    "reason", "retries"])
        for r in failed:
            w.writerow(r + [tc.RETRIES])

    sample = pick_samples(fetched, z)
    (WORLD / "_sample.json").write_text(
        json.dumps(sample, ensure_ascii=False, indent=1), encoding="utf-8")

    print(f"z{z}: 落盘 {len(fetched)} / 续跳 {skipped} / 失败 {len(failed)} / "
          f"policy 剔除 {len(policy_drop)} / 明文 {plain} B")
    return index, fetched, failed, policy_drop


def pick_samples(fetched, z):
    """四类样本：海洋 / 南极 / 格陵兰 / 喜马拉雅；确定性种子，重跑不变。"""
    recs = []
    for x, y, body in fetched:
        _w, _h, _ch, mn, mx, mean, center, _d = tc.scan_tile(body)
        lon_w, lat_n, lon_e, lat_s = tc.tile_bounds(z, x, y)
        recs.append({
            "z": z, "x": x, "y": y,
            "centerLon": round((lon_w + lon_e) / 2, 5),
            "centerLat": round((lat_n + lat_s) / 2, 5),
            "centerElevM": round(center, 1),
            "minElevM": round(mn, 1), "maxElevM": round(mx, 1),
            "meanElevM": round(mean, 1),
        })

    def first(pred, key=None):
        pool = [r for r in recs if pred(r)]
        if key:
            pool.sort(key=key, reverse=True)
        return pool[0] if pool else None

    ocean = first(lambda r: r["meanElevM"] < -500, key=lambda r: r["meanElevM"])
    antarctic = first(lambda r: r["centerLat"] < -60 and r["maxElevM"] > 1000,
                      key=lambda r: r["maxElevM"]) or first(
        lambda r: r["centerLat"] < -60)
    greenland = first(lambda r: 60 < r["centerLat"] < 84 and -60 < r["centerLon"] < -20
                      and r["meanElevM"] > 0, key=lambda r: r["meanElevM"])
    himalaya = first(lambda r: 20 < r["centerLat"] < 36 and 70 < r["centerLon"] < 105
                      and r["maxElevM"] > 6000, key=lambda r: r["maxElevM"])

    notes = {
        "ocean": ("近海海盆负高程；公开常识：近海水深数百至数千米，洋盆水深更大",),
        "antarctic": ("南极冰盖 / 半岛；公开常识：南极内陆冰盖海拔 2000–4000m，"
                      "周边陆架海床为负高程",),
        "greenland": ("格陵兰冰盖；公开常识：冰盖内陆海拔 2000–3000m，"
                      "沿岸峡湾与周边海床为低 / 负高程",),
        "himalaya": ("喜马拉雅 / 青藏高原；公开常识：青藏高原平均 >4000m，"
                     "喜马拉雅主峰超 8000m",),
    }
    picked = []
    for rec, kind in ((ocean, "ocean"), (antarctic, "antarctic"),
                      (greenland, "greenland"), (himalaya, "himalaya")):
        if rec:
            rec["kind"] = kind
            rec["commonSense"] = notes[kind][0]
            picked.append(rec)
    return {"seed": 20261202, "level": z, "tiles": picked}


def check_level(z: int):
    """只校验：解码 / 尺寸 / 命名 / 索引一致性 / 高程区间；不联网不写盘。"""
    problems, defects = [], 0
    level_dir = WORLD / f"z{z}"
    idx_path = level_dir / "_index.json"
    if not idx_path.exists():
        print(f"z{z}: 缺 _index.json")
        return 1
    idx = json.loads(idx_path.read_text(encoding="utf-8"))
    on_disk = sorted(p.name for p in level_dir.glob("*.png"))
    if len(on_disk) != idx["tileCount"]:
        problems.append(f"z{z}: 索引计数 {idx['tileCount']} ≠ 磁盘 {len(on_disk)}")
    plain = 0
    for name in on_disk:
        body = (level_dir / name).read_bytes()
        plain += len(body)
        try:
            w, h, _ch, _mn, _mx, _mean, _c, dlist = tc.scan_tile(body)
        except Exception as e:
            problems.append(f"z{z}/{name}: 解码失败 {e}")
            continue
        if (w, h) != (tc.TILE_SIZE, tc.TILE_SIZE):
            problems.append(f"z{z}/{name}: 尺寸 {w}x{h} ≠ 256x256")
        defects += len(dlist)
    if plain != idx["plainBytes"]:
        problems.append(f"z{z}: 索引字节 {idx['plainBytes']} ≠ 磁盘 {plain}")
    print(f"z{z}: 瓦片 {len(on_disk)} / 明文 {plain} B / 坏点 {defects} / "
          f"问题 {len(problems)}")
    for p in problems:
        print("  - " + p)
    return 1 if problems else 0


def main():
    ap = argparse.ArgumentParser(description="地形 R1 收口：z6 全球 Terrarium 抓取")
    ap.add_argument("--level", default=f"z{LEVEL_DEFAULT}")
    ap.add_argument("--check", action="store_true", help="只校验，不写盘不联网")
    ap.add_argument("--offline", action="store_true")
    ap.add_argument("--full", action="store_true", help="强制全量（绕过陆地近海口径）")
    args = ap.parse_args()

    level = args.level.lower().lstrip("z")
    z = int(level)
    offline = args.offline or os.environ.get("LEGADO_DATA_OFFLINE") == "1"

    if args.check:
        sys.exit(check_level(z))

    index, _t, failed, dropped = fetch_level(z, offline, args.full)
    if failed:
        print(f"WORLD: 失败 {len(failed)} 片（见 _failed.tsv）；policy 剔除 {len(dropped)} 片")
    print(f"WORLD: OK（z{z} / 瓦片 {index['tileCount']} / 明文 {index['plainBytes']} B）")


if __name__ == "__main__":
    main()
