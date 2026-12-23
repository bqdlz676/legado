#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
落文 · 地形 R2：中国 z7–z9 Terrarium 瓦片部署 / 抓取 / 索引 / 与世界层对照
================================================================================

职责（D-13 R2；只产数据，不改 Kotlin）：
  - 覆盖中国全境（含海南、台湾、南海诸岛至曾母暗沙纬度范围），bbox 见
    terrain_common.CN_BBOX；编码沿用同一 Terrarium 公式，不另立口径。
  - 已存在瓦片不重下；快照命中走离线；单瓦片失败重试三次（terrain_common），
    缺口逐条记 `cn/_missing.tsv`，不许插值编造高程。
  - 写 `cn/_index.json`：每级列数 / 行数 / 瓦片数 / 字节 / bbox / 与世界层
    同级可重叠区的采样重合度（对照世界层最近已部署级 z5）。

用法：
  python3 data_scripts/fetch-height-cn.py
  python3 data_scripts/fetch-height-cn.py --levels z7,z8
  python3 data_scripts/fetch-height-cn.py --offline
  python3 data_scripts/fetch-height-cn.py --check
"""

import argparse
import csv
import gzip
import json
import os
import sys
from datetime import datetime, timedelta, timezone
from pathlib import Path

import terrain_common as tc

ROOT = tc.ROOT
CN = tc.CN_ROOT
WORLD = tc.WORLD_ROOT
DATE = datetime.now(timezone(timedelta(hours=8))).strftime("%Y%m%d")
SNAP = tc.CACHE_ROOT / f"terrarium-{DATE}" / "china"
CN_LEVELS = [7, 8, 9]
# 内置 / 按需分档：160MiB 内置预算（2026-12-16 口令放宽）已被世界层 z2–z4 占用，中国三级全部按需下载档。
TIER = {7: "onDemand", 8: "onDemand", 9: "onDemand"}
WORLD_REF_LEVEL = 5  # 世界层最近已部署级（z5）；z7+ 无 world 同级片可对照。
OVERLAP_GRID = 32  # 对照采样网格 32×32 点


# ----------------------------------------------------------------------------
# 瓦片解码缓存（LRU 轻量；对照采样只读含样本点的瓦片）
# ----------------------------------------------------------------------------


class TileCache:
    def __init__(self, root: Path):
        self.root = root
        self._mem = {}

    def get(self, z, x, y):
        key = (z, x, y)
        if key in self._mem:
            return self._mem[key]
        body = tc.read_deployed_tile(self.root, z, x, y)
        if body is None:
            return None
        dec = tc.decode_png(body)
        self._mem[key] = dec
        if len(self._mem) > 256:  # 轻量回收，避免 z9 全量驻留
            self._mem.pop(next(iter(self._mem)))
        return dec

    def sample(self, z, lon, lat):
        """在指定级别双线性采样；瓦片缺失返回 None。"""
        n = 2 ** z
        x, y = tc.lonlat_to_tile(lon, lat, z)
        dec = self.get(z, x, y)
        if dec is None:
            return None
        w, h, ch, px = dec
        lon_w, lat_n, lon_e, lat_s = tc.tile_bounds(z, x, y)
        fx = (lon - lon_w) / (lon_e - lon_w) * (w - 1)
        fy = (lat_n - lat) / (lat_n - lat_s) * (h - 1)
        return tc.bilinear_elev(px, ch, w, h, fx, fy)


def overlap_with_world(z: int, cache: TileCache):
    """cn 本级 vs 世界层 z5 对照：网格采样，返回重合度统计。

    重合度口径：同一点两级采样差 ≤1m 计吻合；另给平均 / 最大绝对偏差。
    z5 为粗概括级，与 z7+ 细节级存在分辨率差，偏差如实登记，不做平差。
    """
    wcache = TileCache(WORLD)
    west, east = tc.CN_BBOX["west"], tc.CN_BBOX["east"]
    south, north = tc.CN_BBOX["south"], tc.CN_BBOX["north"]
    diffs, matched, samples = [], 0, 0
    for i in range(OVERLAP_GRID):
        for j in range(OVERLAP_GRID):
            lon = west + (east - west) * i / (OVERLAP_GRID - 1)
            lat = south + (north - south) * j / (OVERLAP_GRID - 1)
            a = cache.sample(z, lon, lat)
            b = wcache.sample(WORLD_REF_LEVEL, lon, lat)
            if a is None or b is None:
                continue
            samples += 1
            d = abs(a - b)
            diffs.append(d)
            if d <= 1.0:
                matched += 1
    if not diffs:
        return {"worldLevel": WORLD_REF_LEVEL, "samples": 0, "matched": 0,
                "within1mRatio": None, "meanAbsDiffM": None, "maxAbsDiffM": None}
    return {
        "worldLevel": WORLD_REF_LEVEL,
        "samples": samples,
        "matched": matched,
        "within1mRatio": round(matched / samples, 4),
        "meanAbsDiffM": round(sum(diffs) / len(diffs), 2),
        "maxAbsDiffM": round(max(diffs), 2),
    }


# ----------------------------------------------------------------------------
# 部署 / 索引
# ----------------------------------------------------------------------------


def deploy_level(z: int, offline: bool):
    level_dir = CN / f"z{z}"
    level_dir.mkdir(parents=True, exist_ok=True)
    coords = tc.cn_tile_range(z)
    tiles, missing = [], []

    for x, y in coords:
        body, why = tc.fetch_tile(z, x, y, offline, SNAP)
        if body is None:
            b = tc.tile_bounds(z, x, y)
            missing.append({"x": x, "y": y, "reason": why,
                            "bounds": [round(b[0], 5), round(b[1], 5),
                                       round(b[2], 5), round(b[3], 5)]})
            continue
        asset = level_dir / f"{x}_{y}.png"
        if not asset.exists():
            asset.write_bytes(body)
        tiles.append((x, y, body))

    plain = sum(len(b) for _x, _y, b in tiles)
    gz = sum(len(gzip.compress(b, 9)) for _x, _y, b in tiles)
    defects = []
    for x, y, body in tiles:
        _w, _h, _ch, _mn, _mx, _mean, _c, dlist = tc.scan_tile(body)
        for px, py, rgb, ev in dlist:
            defects.append((z, x, y, px, py, *rgb, ev,
                             "source_outlier_physical_range"))

    cols = max(x for x, _y, _b in tiles) - min(x for x, _y, _b in tiles) + 1
    rows = max(y for _x, y, _b in tiles) - min(y for _x, y, _b in tiles) + 1
    index = {
        "layer": "terrain-china",
        "schemaVersion": 1,
        "encoding": {
            "format": "terrarium",
            "formula": "elevation = R*256 + G + B/256 - 32768",
            "channels": "RGB",
            "tileSize": tc.TILE_SIZE,
            "unit": "meter",
        },
        "level": z,
        "tier": TIER[z],
        "tileCount": len(tiles),
        "grid": {"columns": cols, "rows": rows},
        "coverage": tc.CN_BBOX,
        "plainBytes": plain,
        "gzipBytes": gz,
        "missing": [[m["x"], m["y"]] for m in missing],
        "defectPixels": len(defects),
        "source": {
            "name": "Mapzen/TileZen Terrarium elevation tiles (AWS Open Data bucket elevation-tiles-prod)",
            "urlTemplate": tc.URL_TEMPLATE,
            "snapshotDate": DATE,
        },
        "license": {"spdx": "PD/CC0-equivalent", "file": "LICENSE.txt"},
        "generatedAt": datetime.now(timezone(timedelta(hours=8))).isoformat(),
    }
    (level_dir / "_index.json").write_text(
        json.dumps(index, ensure_ascii=False, indent=1), encoding="utf-8")
    return index, tiles, missing, defects


def write_missing(levels_missing, path: Path):
    path.parent.mkdir(parents=True, exist_ok=True)
    with path.open("w", encoding="utf-8", newline="") as f:
        w = csv.writer(f, delimiter="\t")
        w.writerow(["level", "x", "y", "lon_w", "lat_n", "lon_e", "lat_s", "reason"])
        for z, missing in levels_missing:
            for m in missing:
                w.writerow([z, m["x"], m["y"], *m["bounds"], m["reason"]])


def write_defects(records, path: Path):
    path.parent.mkdir(parents=True, exist_ok=True)
    with path.open("w", encoding="utf-8", newline="") as f:
        w = csv.writer(f, delimiter="\t")
        w.writerow(["level", "x", "y", "pixelX", "pixelY", "r", "g", "b",
                    "elevM", "reason"])
        for r in records:
            w.writerow(r)


def check_level(z: int):
    problems, defects = [], 0
    level_dir = CN / f"z{z}"
    idx_path = level_dir / "_index.json"
    if not idx_path.exists():
        return [f"z{z}: 缺 _index.json"], 0, 0, 0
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
    return problems, len(on_disk), plain, defects


def main():
    ap = argparse.ArgumentParser(description="地形 R2 中国 z7–z9 Terrarium 部署")
    ap.add_argument("--levels", default=",".join(str(z) for z in CN_LEVELS))
    ap.add_argument("--check", action="store_true")
    ap.add_argument("--offline", action="store_true")
    args = ap.parse_args()

    levels = [int(p.lstrip("z")) for p in args.levels.split(",")]
    offline = args.offline or os.environ.get("LEGADO_DATA_OFFLINE") == "1"

    if args.check:
        all_problems = []
        for z in levels:
            problems, count, plain, defects = check_level(z)
            all_problems += problems
            print(f"z{z}: 瓦片 {count} / 明文 {plain} B / 坏点 {defects} / "
                  f"问题 {len(problems)}")
            for p in problems:
                print("  - " + p)
        if all_problems:
            print("TERRAIN-CN: FAIL")
            sys.exit(1)
        print("TERRAIN-CN: OK")
        return

    level_index, all_missing, all_defects = {}, [], []
    cache = TileCache(CN)
    for z in levels:
        index, tiles, missing, defects = deploy_level(z, offline)
        level_index[z] = index
        all_missing.append((z, missing))
        all_defects += defects
        print(f"z{z}: 瓦片 {index['tileCount']} / 缺口 {len(missing)} / "
              f"明文 {index['plainBytes']} B")

    # 对照世界层 z5（只读含样本点瓦片，不全量驻留）。
    for z in levels:
        level_index[z]["overlapWithWorld"] = overlap_with_world(z, cache)

    summary = {
        "layer": "terrain-china",
        "schemaVersion": 1,
        "encoding": {"format": "terrarium",
                     "formula": "elevation = R*256 + G + B/256 - 32768",
                     "tileSize": tc.TILE_SIZE, "unit": "meter"},
        "coverage": tc.CN_BBOX,
        "levels": {
            str(z): {
                "tier": level_index[z]["tier"],
                "grid": level_index[z]["grid"],
                "tileCount": level_index[z]["tileCount"],
                "plainBytes": level_index[z]["plainBytes"],
                "gzipBytes": level_index[z]["gzipBytes"],
                "coverage": tc.CN_BBOX,
                "overlapWithWorld": level_index[z]["overlapWithWorld"],
            } for z in levels
        },
        "missingFile": "_missing.tsv",
        "defectFile": "_defects.tsv",
        "generatedAt": datetime.now(timezone(timedelta(hours=8))).isoformat(),
    }
    (CN / "_index.json").write_text(
        json.dumps(summary, ensure_ascii=False, indent=1), encoding="utf-8")
    write_missing(all_missing, CN / "_missing.tsv")
    write_defects(all_defects, CN / "_defects.tsv")

    total = sum(i["plainBytes"] for i in level_index.values())
    total_tiles = sum(i["tileCount"] for i in level_index.values())
    print(f"TERRAIN-CN: OK（级别 z{levels[0]}-z{levels[-1]} / 瓦片 {total_tiles} / "
          f"明文 {total} B）")


if __name__ == "__main__":
    main()
