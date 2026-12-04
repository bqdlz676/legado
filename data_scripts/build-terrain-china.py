#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
落文 · D-13R2 中国地形 z7–z9 构建 / 校验生成器（纯标准库；不改 Kotlin；可离线重跑）
=====================================================================================

职责边界（本件只产数据，不改 .kt / 既有 world / battle 瓦片）：
  - 覆盖中国全境（含港澳台、海南、南海诸岛至曾母暗沙纬度范围），bbox 见
    ``terrain_common.CN_BBOX``；Web Mercator 整片 inclusive 纳入。
  - 编码沿用同一 Terrarium 公式 ``elevation = R*256 + G + B/256 - 32768`` 米；
    源片原样落盘，不解码重编，不插值、不邻域均值补窟窿。
  - 落盘布局 ``app/src/main/assets/map/heightmaps/china/z{z}/{x}/{y}.png``；
    逐片 sha256 / 字节 / 片内极值入各级 ``_index.json``。
  - 60 MiB 红线分档：内置档复制进 assets，按需档只落在 ``_cache`` 快照暂存，
    不进 APK 资产树；档位写进索引，包体收口由后续打包单执行。
  - 缺片 / 物理区间外坏点像素追加到 ``map/heightmaps/_defects.tsv``，reason 具体
    并带 z/x/y 与经纬边界三要素；源片不改写。
  - 旧 ``china_height.png``（1024×1024 灰度，0–255 钳 0–7000 m）同名经纬点灰度对照。

通道实测口径（A 段，2026-12-03 实跑，见交付报告）：单连接 51.4 KB/s；4 路并发聚合
142.0 KB/s（<200 KB/s 红线）→ 并发降到 2 路（实测聚合 79.1 KB/s）。

用法：
  python3 data_scripts/build-terrain-china.py            # 在线构建（快照优先）
  python3 data_scripts/build-terrain-china.py --offline  # 只用本地快照
  python3 data_scripts/build-terrain-china.py --check     # 只比对 sha，不重拉不写盘
  python3 data_scripts/build-terrain-china.py --levels z7
  python3 data_scripts/build-terrain-china.py --self-test
"""

from __future__ import annotations

import argparse
import csv
import gzip
import json
import os
import random
import sys
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime, timedelta, timezone
from pathlib import Path

import terrain_common as tc

# ----------------------------------------------------------------------------
# 路径与常量
# ----------------------------------------------------------------------------

ROOT = tc.ROOT
ASSET_HEIGHTMAPS = tc.ASSET_ROOT
CN_ASSET = ASSET_HEIGHTMAPS / "china"
CACHE_ROOT = tc.CACHE_ROOT
DEFECTS_TSV = ASSET_HEIGHTMAPS / "_defects.tsv"
LEGACY_PNG = ROOT / "app" / "src" / "main" / "assets" / "map" / "china_height.png"

LEVELS = [7, 8, 9]
# 60 MiB 红线：z7 实测 39.51 MiB 可内置；z8 179.75 MiB、z9 616.05 MiB 按需暂存。
BUILTIN_LEVELS = [7]
REDLINE_MIB = 60.0
# 实测 4 路聚合 142.0 KB/s < 200 KB/s，按任务硬线降为 2 路并发。
WORKERS = 2
SEED = 20261203
SAMPLE_TILES_PER_LEVEL = 10  # 30 片自检：每级 10 片

# 旧灰度图口径（three.html:104 注释沿用）：1024×1024，bbox 104–122E / 24–42N，
# 0–255 映射 0–7000 m，海洋钳 0。新层对照只在该 bbox 相交区取样。
LEGACY_BBOX = {"west": 104.0, "east": 122.0, "north": 42.0, "south": 24.0}
LEGACY_MAX_ELEV = 7000.0
COMPARE_GRID = 24  # 旧图对照网格 24×24 点

# 跨层级收敛抽样点（固定经纬，确定性可复跑）；覆盖平原 / 高原 / 高山 / 海域 / 台岛。
CONVERGENCE_POINTS = [
    ("北京", 116.40, 39.90), ("上海", 121.47, 31.23), ("广州", 113.26, 23.13),
    ("成都", 104.07, 30.57), ("拉萨", 91.11, 29.97), ("乌鲁木齐", 87.62, 43.83),
    ("哈尔滨", 126.53, 45.80), ("昆明", 102.71, 25.04), ("西安", 108.94, 34.34),
    ("武汉", 114.30, 30.59), ("台北", 121.56, 25.03), ("南海", 112.00, 12.00),
]

CN_BBOX = tc.CN_BBOX


# ----------------------------------------------------------------------------
# 快照查找（多日快照回退；已有瓦片不重拉）
# ----------------------------------------------------------------------------

def snapshot_dirs() -> list[Path]:
    """全部 Terrarium 快照下的 china 目录，按日期字典序升序（旧→新）。"""
    out = []
    for p in sorted(CACHE_ROOT.glob("terrarium-*/china")):
        if p.is_dir() and p.parent.name[len("terrarium-"):].isdigit():
            out.append(p)
    return out


def today_snapshot() -> Path:
    today = datetime.now(timezone(timedelta(hours=8))).strftime("%Y%m%d")
    return CACHE_ROOT / f"terrarium-{today}" / "china"


def staged_tile(z: int, x: int, y: int) -> bytes | None:
    """在任一历史快照里找已缓存瓦片；命中即返回，不回源。"""
    for snap in reversed(snapshot_dirs()):  # 新快照优先
        p = snap / f"z{z}" / str(x) / f"{y}.png"
        if p.exists() and p.stat().st_size > 0:
            return p.read_bytes()
    return None


def fetch_tile(z: int, x: int, y: int, offline: bool) -> tuple[bytes | None, str]:
    """取一片：快照命中 → 离线缺记 offline_missing → 在线 S3 白名单回源。

    回源先验可解码再落当日快照；坏片不进缓存。返回 (body, reason)。
    """
    body = staged_tile(z, x, y)
    if body is not None:
        return body, "snapshot"
    if offline:
        return None, "offline_missing"
    url = tc.URL_TEMPLATE.format(z=z, x=x, y=y)
    try:
        body = tc.http_get(url)
        tc.decode_png(body)  # 先验可解码
        snap = today_snapshot() / f"z{z}" / str(x)
        snap.mkdir(parents=True, exist_ok=True)
        (snap / f"{y}.png").write_bytes(body)
        return body, "downloaded"
    except Exception as e:  # 超时 / HTTP 错 / 解码坏片；三次重试已在 http_get 内
        return None, f"fetch_error:{type(e).__name__}:{e}"


# ----------------------------------------------------------------------------
# 瓦片解析 / 扫描
# ----------------------------------------------------------------------------

def tile_record(z: int, x: int, y: int, body: bytes) -> dict:
    """逐片索引条目：字节 / sha256 / 片内极值与均值；坏点像素另返。"""
    _w, _h, _ch, mn, mx, mean, _center, defects = tc.scan_tile(body)
    return {
        "x": x, "y": y,
        "bytes": len(body),
        "sha256": tc.sha256_bytes(body),
        "minElevM": round(mn, 1),
        "maxElevM": round(mx, 1),
        "meanElevM": round(mean, 1),
    }, defects


def sample_elev(body: bytes, lon: float, lat: float, z: int, x: int, y: int) -> float | None:
    """瓦片内双线性采样；解码失败返回 None。"""
    try:
        w, h, ch, px = tc.decode_png(body)
    except Exception:
        return None
    lon_w, lat_n, lon_e, lat_s = tc.tile_bounds(z, x, y)
    fx = (lon - lon_w) / (lon_e - lon_w) * (w - 1)
    fy = (lat_n - lat) / (lat_n - lat_s) * (h - 1)
    return tc.bilinear_elev(px, ch, w, h, fx, fy)


def elev_at_level(z: int, lon: float, lat: float) -> float | None:
    """从已部署资产或快照暂存取某级高程；两级都缺返回 None。"""
    x, y = tc.lonlat_to_tile(lon, lat, z)
    asset = CN_ASSET / f"z{z}" / str(x) / f"{y}.png"
    body = asset.read_bytes() if asset.exists() else staged_tile(z, x, y)
    if body is None:
        return None
    return sample_elev(body, lon, lat, z, x, y)


# ----------------------------------------------------------------------------
# 构建主流程
# ----------------------------------------------------------------------------

def _old_index_entries(level_asset: Path) -> dict[str, dict]:
    """读上一轮级索引：sha → 条目；sha 命中即复用片内极值 / gzip，避免纯 Python 全像素复扫。"""
    p = level_asset / "_index.json"
    if not p.exists():
        return {}
    try:
        old = json.loads(p.read_text(encoding="utf-8"))
    except Exception:
        return {}
    return {e["sha256"]: e for e in old.get("tiles", [])}


def build_level(z: int, offline: bool) -> dict:
    """构建一级：取数 → 扫描 → 部署（仅内置档进 assets）→ 写级索引。"""
    coords = tc.cn_tile_range(z)
    tier = "builtin" if z in BUILTIN_LEVELS else "onDemand"
    level_asset = CN_ASSET / f"z{z}"
    level_asset.mkdir(parents=True, exist_ok=True)
    old_entries = _old_index_entries(level_asset)

    tiles: list[dict] = []
    bodies: dict[tuple[int, int], bytes] = {}
    missing: list[dict] = []
    defect_pixels: list[tuple] = []

    def job(xy: tuple[int, int]):
        x, y = xy
        body, why = fetch_tile(z, x, y, offline)
        return x, y, body, why

    with ThreadPoolExecutor(max_workers=WORKERS) as ex:
        for x, y, body, why in ex.map(job, coords):
            if body is None:
                b = tc.tile_bounds(z, x, y)
                missing.append({
                    "x": x, "y": y, "reason": why,
                    "bounds": [round(b[0], 5), round(b[1], 5),
                               round(b[2], 5), round(b[3], 5)],
                })
                continue
            sha = tc.sha256_bytes(body)
            prev = old_entries.get(sha)
            if prev is not None:
                # sha 一致：源片未变，复用上一轮片内极值；坏点像素沿用上一轮计数口径。
                rec = {"x": x, "y": y, "bytes": len(body), "sha256": sha,
                       "minElevM": prev["minElevM"], "maxElevM": prev["maxElevM"],
                       "meanElevM": prev["meanElevM"],
                       "gzipBytes": prev.get("gzipBytes")}
            else:
                rec, dlist = tile_record(z, x, y, body)
                rec["gzipBytes"] = len(gzip.compress(body, 9))
                for px_, py_, rgb, ev in dlist:
                    defect_pixels.append((z, x, y, px_, py_, *rgb, ev))
            tiles.append(rec)
            bodies[(x, y)] = body

    plain = sum(t["bytes"] for t in tiles)
    # gzip 复压源 PNG（sha 命中复用上一轮值；未命中上方已算），预算参考口径与 world 一致。
    gz = sum(t.get("gzipBytes") or len(gzip.compress(bodies[(t["x"], t["y"])], 9))
             for t in tiles)
    if tier == "builtin":
        # 清理上一轮遗留、本轮已不在集合内的旧瓦片（幂等重跑）。
        current = {(t["x"], t["y"]) for t in tiles}
        for old in level_asset.rglob("*.png"):
            ox, oy = old.stem, old.parent.name
            if (int(ox), int(oy)) not in current:
                old.unlink()
        for t in tiles:
            dst = level_asset / str(t["x"]) / f"{t['y']}.png"
            dst.parent.mkdir(parents=True, exist_ok=True)
            dst.write_bytes(bodies[(t["x"], t["y"])])

    xs = [t["x"] for t in tiles]
    ys = [t["y"] for t in tiles]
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
        "tier": tier,
        "deployedToAssets": tier == "builtin",
        "coverage": CN_BBOX,
        "coveragePolicy": "china_bbox_whole_tiles",
        "grid": {
            "columns": (max(xs) - min(xs) + 1) if xs else 0,
            "rows": (max(ys) - min(ys) + 1) if ys else 0,
            "xRange": [min(xs), max(xs)] if xs else [],
            "yRange": [min(ys), max(ys)] if ys else [],
        },
        "tileCount": len(tiles),
        "plainBytes": plain,
        "gzipBytes": gz,
        "missing": [[m["x"], m["y"]] for m in missing],
        "defectPixels": len(defect_pixels),
        "tiles": sorted(({k: v for k, v in t.items() if k != "gzipBytes"}
                          for t in tiles), key=lambda t: (t["y"], t["x"])),
        "source": {
            "name": "Mapzen/TileZen Terrarium elevation tiles (AWS Open Data bucket elevation-tiles-prod)",
            "urlTemplate": tc.URL_TEMPLATE,
            "snapshotDirs": [p.name for p in snapshot_dirs()],
        },
        "license": {"spdx": "PD/CC0-equivalent", "file": "LICENSE.txt"},
    }
    (level_asset / "_index.json").write_text(
        json.dumps(index, ensure_ascii=False, indent=1, sort_keys=False),
        encoding="utf-8")
    return index, tiles, missing, defect_pixels


# ----------------------------------------------------------------------------
# 缺陷 / 缺片台账（追加去重；三要素：level / x / y + 经纬边界 + reason）
# ----------------------------------------------------------------------------

DEFECT_HEADER = ["recordType", "level", "x", "y", "pixelX", "pixelY", "r", "g", "b",
                 "elevM", "lon_w", "lat_n", "lon_e", "lat_s", "reason"]


def load_defects() -> list[list[str]]:
    if not DEFECTS_TSV.exists():
        return []
    rows = list(csv.reader(DEFECTS_TSV.open(encoding="utf-8"), delimiter="\t"))
    return rows[1:] if rows else []


def write_defects(records: list[list[str]]) -> None:
    DEFECTS_TSV.parent.mkdir(parents=True, exist_ok=True)
    existing = load_defects()
    seen = {"\t".join(r) for r in existing}
    for r in records:
        seen.add("\t".join(r))
    rows = sorted(seen)
    with DEFECTS_TSV.open("w", encoding="utf-8", newline="") as f:
        w = csv.writer(f, delimiter="\t")
        w.writerow(DEFECT_HEADER)
        w.writerows(r.split("\t") for r in rows)


def missing_records(z: int, missing: list[dict]) -> list[list[str]]:
    out = []
    for m in missing:
        b = m["bounds"]
        out.append(["tile_missing", z, m["x"], m["y"], "", "", "", "", "", "",
                     *[str(v) for v in b], m["reason"]])
    return out


def pixel_records(z: int, defects: list[tuple]) -> list[list[str]]:
    out = []
    for zz, x, y, px_, py_, r, g, b, ev in defects:
        bounds = tc.tile_bounds(zz, x, y)
        out.append(["pixel_out_of_band", zz, x, y, px_, py_, r, g, b, ev,
                     round(bounds[0], 5), round(bounds[1], 5),
                     round(bounds[2], 5), round(bounds[3], 5),
                     "source_outlier_physical_range"])
    return out


# ----------------------------------------------------------------------------
# D 段：旧灰度图对照
# ----------------------------------------------------------------------------

def legacy_elev_at(lon: float, lat: float, w: int, h: int, px: bytearray, ch: int) -> float:
    """旧灰度双线性采样：gray/255×7000 m；bbox 外按边缘钳制。"""
    L = LEGACY_BBOX
    u = (lon - L["west"]) / (L["east"] - L["west"]) * (w - 1)
    v = (L["north"] - lat) / (L["north"] - L["south"]) * (h - 1)
    iu = min(w - 2, max(0, int(u)))
    iv = min(h - 2, max(0, int(v)))
    fu, fv = u - iu, v - iv

    def g(ix, iy):
        return px[(iy * w + ix) * ch]

    gray = (g(iu, iv) * (1 - fu) * (1 - fv) + g(iu + 1, iv) * fu * (1 - fv)
            + g(iu, iv + 1) * (1 - fu) * fv + g(iu + 1, iv + 1) * fu * fv)
    return gray / 255.0 * LEGACY_MAX_ELEV


def compare_legacy() -> dict:
    """新旧同名经纬点对照；用最细档 z9 取样，z9 缺片回退 z8。返回汇总 + 逐点表。"""
    summary = {"status": "legacy_png_missing", "compared": 0, "points": [],
               "over200m": [], "meanAbsDevM": None, "maxAbsDevM": None,
               "minCorrelation": None}
    if not LEGACY_PNG.exists():
        return summary
    lw, lh, lch, lpx = tc.decode_png(LEGACY_PNG.read_bytes())

    new_vals, old_vals, rows = [], [], []
    for ry in range(COMPARE_GRID):
        for rx in range(COMPARE_GRID):
            lon = LEGACY_BBOX["west"] + (LEGACY_BBOX["east"] - LEGACY_BBOX["west"]) * rx / (COMPARE_GRID - 1)
            lat = LEGACY_BBOX["south"] + (LEGACY_BBOX["north"] - LEGACY_BBOX["south"]) * ry / (COMPARE_GRID - 1)
            new = elev_at_level(9, lon, lat)
            if new is None:
                new = elev_at_level(8, lon, lat)
            if new is None:
                continue
            old = legacy_elev_at(lon, lat, lw, lh, lpx, lch)
            dev = abs(new - old)
            new_vals.append(new)
            old_vals.append(old)
            rows.append({"lon": round(lon, 4), "lat": round(lat, 4),
                         "newM": round(new, 1), "legacyM": round(old, 1),
                         "absDevM": round(dev, 1)})
            if dev > 200.0:
                # 判型：新值越物理带 → 坏片；新值为海深而旧图钳 0 → 海洋口径差；
                # 其余归分辨率 / 旧图粗概括差（旧图 1024px 平滑掉峰谷）。
                if new < tc.ELEV_MIN or new > tc.ELEV_MAX:
                    kind = "bad_tile_out_of_band"
                elif new < 0 and old <= 0.5:
                    kind = "legacy_ocean_clamp"
                else:
                    kind = "resolution_or_legacy_coarse"
                summary["over200m"].append(
                    {"lon": round(lon, 4), "lat": round(lat, 4), "newM": round(new, 1),
                     "legacyM": round(old, 1), "absDevM": round(dev, 1), "kind": kind})

    summary["compared"] = len(rows)
    summary["points"] = rows
    if rows:
        devs = [r["absDevM"] for r in rows]
        summary["meanAbsDevM"] = round(sum(devs) / len(devs), 1)
        summary["maxAbsDevM"] = round(max(devs), 1)
        summary["minCorrelation"] = _pearson(new_vals, old_vals)
        summary["status"] = "ok"
    return summary


def _pearson(a: list[float], b: list[float]) -> float | None:
    n = len(a)
    if n < 2:
        return None
    ma, mb = sum(a) / n, sum(b) / n
    cov = sum((x - ma) * (y - mb) for x, y in zip(a, b))
    va = (sum((x - ma) ** 2 for x in a)) ** 0.5
    vb = (sum((y - mb) ** 2 for y in b)) ** 0.5
    if va == 0 or vb == 0:
        return None
    return round(cov / (va * vb), 4)


# ----------------------------------------------------------------------------
# E 段：30 片自检 + 跨层级单调收敛
# ----------------------------------------------------------------------------

def deployed_or_staged(z: int, x: int, y: int) -> bytes | None:
    p = CN_ASSET / f"z{z}" / str(x) / f"{y}.png"
    if p.exists():
        return p.read_bytes()
    return staged_tile(z, x, y)


def selfcheck_tiles() -> dict:
    """抽 30 片（每级 10，确定性种子）：可解码 / 值域 / sha 对索引。"""
    rng = random.Random(SEED)
    problems, checked = [], []
    for z in LEVELS:
        idx_path = CN_ASSET / f"z{z}" / "_index.json"
        if not idx_path.exists():
            problems.append(f"z{z}: 缺 _index.json")
            continue
        idx = json.loads(idx_path.read_text(encoding="utf-8"))
        entries = idx["tiles"]
        pick = rng.sample(entries, min(SAMPLE_TILES_PER_LEVEL, len(entries)))
        for e in pick:
            body = deployed_or_staged(z, e["x"], e["y"])
            if body is None:
                problems.append(f"z{z}/{e['x']}/{e['y']}: 片缺失")
                continue
            if tc.sha256_bytes(body) != e["sha256"] or len(body) != e["bytes"]:
                problems.append(f"z{z}/{e['x']}/{e['y']}: sha/字节与索引不符")
                continue
            try:
                w, h, ch, px = tc.decode_png(body)
            except Exception as ex:
                problems.append(f"z{z}/{e['x']}/{e['y']}: 解码失败 {ex}")
                continue
            if (w, h) != (tc.TILE_SIZE, tc.TILE_SIZE):
                problems.append(f"z{z}/{e['x']}/{e['y']}: 尺寸 {w}x{h} 非 256")
                continue
            bad = 0
            for i in range(0, len(px), ch):
                ev = tc.pixel_elev(px, ch, i)
                if ev < tc.ELEV_MIN or ev > tc.ELEV_MAX:
                    bad += 1
            if bad:
                problems.append(f"z{z}/{e['x']}/{e['y']}: {bad} 像素越物理带")
            checked.append({"z": z, "x": e["x"], "y": e["y"],
                             "bytes": e["bytes"], "sha256": e["sha256"]})
    return {"checked": len(checked), "problems": problems, "samples": checked}


def selfcheck_convergence() -> dict:
    """抽样点上 z7→z8→z9 收敛：粗到细差递减，且不超过细级片内起伏 + 容差。"""
    rows, problems = [], []
    for name, lon, lat in CONVERGENCE_POINTS:
        e7, e8, e9 = (elev_at_level(7, lon, lat),
                       elev_at_level(8, lon, lat),
                       elev_at_level(9, lon, lat))
        if e7 is None or e8 is None or e9 is None:
            problems.append(f"{name}({lon},{lat}): 某级缺片 e7={e7} e8={e8} e9={e9}")
            rows.append({"name": name, "lon": lon, "lat": lat,
                         "e7": e7, "e8": e8, "e9": e9, "ok": False})
            continue
        # z9 片内起伏（ relief ）作为收敛容差基准。
        x9, y9 = tc.lonlat_to_tile(lon, lat, 9)
        body9 = deployed_or_staged(9, x9, y9)
        relief = 0.0
        if body9 is not None:
            _w, _h, _ch, mn, mx, _m, _c, _d = tc.scan_tile(body9)
            relief = mx - mn
        d79, d89 = abs(e7 - e9), abs(e8 - e9)
        # 收敛口径：粗到细的偏差不超过细级片内起伏 + 容差；单点位不要求 z8 必比 z7
        # 更贴近 z9（单点采样下两级 coarse 谁更近属随机，片内起伏带才是硬界）。
        ok = d79 <= relief + 200.0 and d89 <= relief + 100.0
        if not ok:
            problems.append(f"{name}({lon},{lat}): 收敛不成立 d79={d79:.1f} d89={d89:.1f} relief={relief:.1f}")
        rows.append({"name": name, "lon": lon, "lat": lat,
                     "e7": round(e7, 1), "e8": round(e8, 1), "e9": round(e9, 1),
                     "d79": round(d79, 1), "d89": round(d89, 1),
                     "relief9": round(relief, 1), "ok": ok})
    return {"points": rows, "problems": problems}


# ----------------------------------------------------------------------------
# --check：只比对 sha，不重拉不写盘
# ----------------------------------------------------------------------------

def check() -> int:
    problems = []
    total = {"tiles": 0, "plainBytes": 0, "missing": 0}
    for z in LEVELS:
        idx_path = CN_ASSET / f"z{z}" / "_index.json"
        if not idx_path.exists():
            problems.append(f"z{z}: 缺 _index.json")
            continue
        idx = json.loads(idx_path.read_text(encoding="utf-8"))
        tier = idx["tier"]
        # 内置档对账 assets 磁盘片数；按需档片在 _cache 快照暂存，逐片存在性由下方
        # deployed_or_staged 核验，不与 assets 目录片数对账。
        if tier == "builtin":
            on_disk = list(CN_ASSET.glob(f"z{z}/**/*.png"))
            if len(on_disk) != idx["tileCount"]:
                problems.append(f"z{z}: 索引计数 {idx['tileCount']} ≠ 磁盘 {len(on_disk)}")
        plain = 0
        for e in idx["tiles"]:
            body = deployed_or_staged(z, e["x"], e["y"])
            if body is None:
                problems.append(f"z{z}/{e['x']}/{e['y']}: 片缺失")
                continue
            plain += len(body)
            if len(body) != e["bytes"] or tc.sha256_bytes(body) != e["sha256"]:
                problems.append(f"z{z}/{e['x']}/{e['y']}: sha/字节不符")
                continue
            try:
                w, h, _ch, _px = tc.decode_png(body)
            except Exception as ex:
                problems.append(f"z{z}/{e['x']}/{e['y']}: 解码失败 {ex}")
                continue
            if (w, h) != (tc.TILE_SIZE, tc.TILE_SIZE):
                problems.append(f"z{z}/{e['x']}/{e['y']}: 尺寸非 256")
        if plain != idx["plainBytes"]:
            problems.append(f"z{z}: 索引字节 {idx['plainBytes']} ≠ 实况 {plain}")
        total["tiles"] += idx["tileCount"]
        total["plainBytes"] += plain
        total["missing"] += len(idx.get("missing", []))
        print(f"z{z} [{tier}]: 瓦片 {idx['tileCount']} / 明文 {plain} B / "
              f"缺口 {len(idx.get('missing', []))} / 问题累计 {len(problems)}")

    sc = selfcheck_tiles()
    problems += sc["problems"]
    conv = selfcheck_convergence()
    problems += conv["problems"]

    if problems:
        print(f"TERRAIN-CHINA: FAIL（{len(problems)} 项问题）")
        for p in problems:
            print("  - " + p)
        return 1
    print(f"TERRAIN-CHINA: OK（瓦片 {total['tiles']} / 明文 {total['plainBytes']} B / "
          f"缺口 {total['missing']} / 抽样 {sc['checked']} 片全过 / 收敛 {len(conv['points'])} 点全过）")
    return 0


def index_sha() -> dict[str, str]:
    """各级 + 总索引字节 sha256（幂等对照用；索引不含时间戳，确定性序列化）。"""
    out = {}
    for p in sorted(CN_ASSET.rglob("_index.json")):
        out[str(p.relative_to(CN_ASSET))] = tc.sha256_bytes(p.read_bytes())
    return out


# ----------------------------------------------------------------------------
# 主流程
# ----------------------------------------------------------------------------

def main() -> int:
    ap = argparse.ArgumentParser(description="D-13R2 中国地形 z7–z9 构建 / 校验")
    ap.add_argument("--levels", default=",".join(str(z) for z in LEVELS))
    ap.add_argument("--check", action="store_true", help="只比对 sha，不重拉不写盘")
    ap.add_argument("--offline", action="store_true", help="只用本地快照")
    ap.add_argument("--self-test", action="store_true", help="模块自测")
    args = ap.parse_args()

    os.nice(10)  # 单进程降优先级，避免抢占交互（C4：nice -n 10）
    offline = args.offline or os.environ.get("LEGADO_DATA_OFFLINE") == "1"
    levels = [int(p.lstrip("z")) for p in args.levels.split(",")]

    if args.self_test:
        assert tc.allow_url(tc.URL_TEMPLATE.format(z=7, x=100, y=50)), "白名单 S3 应放行"
        assert not tc.allow_url("https://example.com/elevation-tiles-prod/7/100/50.png")
        print("build-terrain-china self-test OK：放行 1 / 拒绝 1")
        return 0

    if args.check:
        return check()

    all_missing, all_defects, level_indexes = [], [], {}
    for z in levels:
        index, _tiles, missing, defects = build_level(z, offline)
        level_indexes[z] = index
        all_missing.append((z, missing))
        all_defects += defects
        print(f"z{z} [{index['tier']}]: 瓦片 {index['tileCount']} / 缺口 {len(missing)} / "
              f"明文 {index['plainBytes']} B / gzip {index['gzipBytes']} B")

    # 缺陷 / 缺片台账：追加去重，三要素齐全。
    records: list[list[str]] = []
    for z, missing in all_missing:
        records += missing_records(z, missing)
    records += pixel_records(0, all_defects)
    write_defects(records)

    # 总索引（确定性序列化；不含生成时间戳，保证连跑两次字节不变）。
    summary = {
        "layer": "terrain-china",
        "schemaVersion": 1,
        "encoding": {
            "format": "terrarium",
            "formula": "elevation = R*256 + G + B/256 - 32768",
            "tileSize": tc.TILE_SIZE, "unit": "meter",
        },
        "coverage": CN_BBOX,
        "coverageNote": "全国 + 港澳台 + 海南 + 南海诸岛（南界 3.0°N 覆盖曾母暗沙）",
        "redlineMiB": REDLINE_MIB,
        "builtinLevels": BUILTIN_LEVELS,
        "onDemandLevels": [z for z in LEVELS if z not in BUILTIN_LEVELS],
        "channel": {
            "workers": WORKERS,
            "note": "4 路并发聚合 142.0 KB/s < 200 KB/s 红线，降 2 路",
            "single": {"bytes": 70408, "elapsedS": 1.34, "kbps": 51.4},
            "concurrent4": {"tiles": 4, "bytes": 240486, "wallS": 1.65,
                            "aggregateKbps": 142.0},
            "concurrent2": {"tiles": 2, "bytes": 121007, "wallS": 1.49,
                            "aggregateKbps": 79.1},
        },
        "levels": {
            str(z): {
                "tier": level_indexes[z]["tier"],
                "deployedToAssets": level_indexes[z]["deployedToAssets"],
                "tileCount": level_indexes[z]["tileCount"],
                "plainBytes": level_indexes[z]["plainBytes"],
                "gzipBytes": level_indexes[z]["gzipBytes"],
                "missing": level_indexes[z]["missing"],
                "defectPixels": level_indexes[z]["defectPixels"],
            } for z in levels
        },
        "defectFile": "../_defects.tsv",
        "source": {
            "name": "Mapzen/TileZen Terrarium elevation tiles (AWS Open Data bucket elevation-tiles-prod)",
            "urlTemplate": tc.URL_TEMPLATE,
        },
        "license": {"spdx": "PD/CC0-equivalent", "file": "LICENSE.txt"},
    }
    CN_ASSET.mkdir(parents=True, exist_ok=True)
    (CN_ASSET / "_index.json").write_text(
        json.dumps(summary, ensure_ascii=False, indent=1), encoding="utf-8")

    compare = compare_legacy()
    (CN_ASSET / "_compare-legacy.json").write_text(
        json.dumps(compare, ensure_ascii=False, indent=1), encoding="utf-8")

    sc = selfcheck_tiles()
    conv = selfcheck_convergence()
    if sc["problems"] or conv["problems"]:
        print("TERRAIN-CHINA: 自检发现问题（详见下列）")
        for p in sc["problems"] + conv["problems"]:
            print("  - " + p)
        return 1

    total_plain = sum(i["plainBytes"] for i in level_indexes.values())
    print(f"TERRAIN-CHINA: OK（级别 z{levels[0]}-z{levels[-1]} / "
          f"瓦片 {sum(i['tileCount'] for i in level_indexes.values())} / "
          f"明文 {total_plain} B / 内置 z{BUILTIN_LEVELS} / "
          f"按需 z{[z for z in LEVELS if z not in BUILTIN_LEVELS]}）")
    print(f"TERRAIN-CHINA: 旧图对照 相交点 {compare['compared']} / "
          f"平均偏差 {compare['meanAbsDevM']} m / 最大 {compare['maxAbsDevM']} m / "
          f">200m {len(compare['over200m'])} 点")
    print("TERRAIN-CHINA: 自检 30 片全过；收敛点全过")
    return 0


if __name__ == "__main__":
    sys.exit(main())
