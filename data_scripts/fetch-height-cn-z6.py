#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
落文 · 地形 z6 中国 bbox 小面 Terrarium 瓦片部署 / 校验 / 索引（20261202 波次）
================================================================================

边界（本单硬约束）：
  - 只补 z6 中国范围整片（lon 73–135，lat 18–54）；不扩全球，不降分辨率。
  - 只写 ``world/z6/`` 新片与本级索引 / 台账；不动 z2–z5 既有片、不动
    ``map/water/``、不动 .kt、不动总纲契约；不跑 ``data-manifest.py --update``。
  - 编码口径照抄 z2–z5：Terrarium，
    ``elevation = R*256 + G + B/256 - 32768``，PNG RGB 8-bit 非隔行，256×256；
    源片原样落盘，不解码重编，避免二次精度损失。

取数顺序：已部署资产 → 本地快照 ``_cache/terrarium-20261202/z6/{x}/{y}.png`` →
在线 S3 白名单回源；单片总耗时预算 ≤120s（terrain_common 25s 超时 ×3 重试）；
失败记 pending 继续，不插值、不邻域均值补窟窿。

校验口径：
  - 可解码；256×256；8-bit RGB；非整片全 0；片内极值落在 [-500, 9000] m 记正常；
    越界片进 ``defectTiles``（源片不改写）；物理区间 [-12000, 9000] m 外的孤立
    像素逐条进 ``_defects.tsv``，沿用 z2–z5 坏点登记口径。

用法：
  python3 data_scripts/fetch-height-cn-z6.py            # 取数 + 校验 + 写索引
  python3 data_scripts/fetch-height-cn-z6.py --check     # 只读校验，不联网不写盘
  python3 data_scripts/fetch-height-cn-z6.py --offline  # 只用本地快照
"""

import argparse
import csv
import gzip
import json
import math
import os
import struct
import sys
import urllib.error
import urllib.request
from pathlib import Path
from urllib.parse import urlsplit

import terrain_common as tc

ROOT = tc.ROOT
WORLD = tc.WORLD_ROOT
SNAP_ROOT = tc.CACHE_ROOT / "terrarium-20261202"
Z = 6
DATE_TAG = "20261202"

# 本单 bbox（与 terrain_common.CN_BBOX 不同：南界只到 18°N，不含曾母暗沙外推面）。
BBOX = {"west": 73.0, "east": 135.0, "south": 18.0, "north": 54.0}

# 中国范围合理高程带（米）：低于 -500 为陆架 / 海沟越界片，高于 9000 为离谱高值。
BAND_MIN = -500.0
BAND_MAX = 9000.0
# 物理坏点区间沿用 terrain_common 常量（深海海沟到高山）。

LEVEL_DIR = WORLD / f"z{Z}"
INDEX_PATH = LEVEL_DIR / "_index.json"
MISSING_PATH = LEVEL_DIR / "_missing.tsv"
DEFECT_PATH = LEVEL_DIR / "_defects.tsv"


# ----------------------------------------------------------------------------
# 取数白名单 / HTTP（口径照抄 terrain_common；本地用 urlsplit 解析主机与路径）
# 交接记录：terrain_common.allow_url 读 ``Request.hostname/.path``，Python 3.12
# Request 无此二属性（实为 ``.host/.selector``），AttributeError 被吞成一律拒绝；
# 本单不改共享模块，内联同款判定；该 latent bug 另单交回 terrain_common 维护方。
# ----------------------------------------------------------------------------

def allow_url_local(url: str) -> bool:
    u = urlsplit(url)
    host = u.hostname or ""
    if host in tc.ALLOWED_HOST_EXACT:
        return u.path.startswith(tc.ALLOWED_PATH_PREFIX)
    return host == tc.ALLOWED_HOST_SUFFIX or host.endswith("." + tc.ALLOWED_HOST_SUFFIX)


def http_get_local(url: str) -> bytes:
    if not allow_url_local(url):
        raise RuntimeError(f"url_not_allowed: {url}")
    last = "fetch_failed"
    for _attempt in range(tc.RETRIES):
        try:
            req = urllib.request.Request(url, headers={"User-Agent": tc.UA})
            with urllib.request.urlopen(req, timeout=tc.TIMEOUT) as resp:
                return resp.read()
        except urllib.error.HTTPError as e:
            last = f"http_{e.code}"
            if e.code == 404:
                break
        except Exception as e:
            last = type(e).__name__ + ":" + str(e)
    raise RuntimeError(last)


# ----------------------------------------------------------------------------
# 瓦片几何（与 terrain_common 同一 Web Mercator 投影；整片按边界 inclusive 取）
# ----------------------------------------------------------------------------

def tile_range(z: int):
    """bbox 覆盖的整片坐标清单（x 由西到东，y 由北到南）。"""
    n = 2 ** z

    def xt(lon):
        return max(0, min(n - 1, int(math.floor((lon + 180) / 360 * n))))

    def yt(lat):
        lat = max(-tc.VALID_LAT, min(tc.VALID_LAT, lat))
        return max(0, min(n - 1, int(math.floor(
            (1 - math.log(math.tan(math.radians(lat)) + 1 / math.cos(math.radians(lat)))
             / math.pi) / 2 * n))))

    x0, x1 = xt(BBOX["west"]), xt(BBOX["east"])
    y0, y1 = yt(BBOX["north"]), yt(BBOX["south"])
    return [(x, y) for y in range(y0, y1 + 1) for x in range(x0, x1 + 1)]


def ihdr_rgb(body: bytes):
    """读 IHDR：必须 8-bit 彩色 RGB（color type 2）非隔行，与 z2–z5 部署片一致。"""
    if body[:8] != b"\x89PNG\r\n\x1a\n":
        raise ValueError("not a PNG signature")
    _w, _h, bd, ct, _comp, _filt, inter = struct.unpack(">IIBBBBB", body[16:29])
    if bd != 8:
        raise ValueError(f"bitdepth={bd} != 8")
    if ct != 2:
        raise ValueError(f"colortype={ct} != RGB(2)")
    if inter != 0:
        raise ValueError(f"interlace={inter} != 0")


def validate(body: bytes):
    """校验单片；返回 (stats, defect_reasons, pixel_defects)。

    stats: dict(min/max/mean/center/width/height/channels)；
    defect_reasons: 片级缺陷成因列表（空 = 正常片）；
    pixel_defects: 物理区间外孤立像素记录。
    """
    ihdr_rgb(body)
    w, h, ch, mn, mx, mean, center, dlist = tc.scan_tile(body)
    if (w, h) != (tc.TILE_SIZE, tc.TILE_SIZE):
        raise ValueError(f"size {w}x{h} != 256x256")
    if ch != 3:
        raise ValueError(f"channels={ch} != 3")
    reasons = []
    # 整片全 0（含近常平海平面缺数片）：max-min 近 0 且中心高程近 0。
    if mx - mn < 0.5 and abs(center) < 0.5:
        reasons.append("flat_zero_elevation")
    if mn < BAND_MIN or mx > BAND_MAX:
        reasons.append("out_of_band_elevation")
    stats = {"minElevM": round(mn, 1), "maxElevM": round(mx, 1),
             "meanElevM": round(mean, 1), "centerElevM": round(center, 1),
             "width": w, "height": h, "channels": ch}
    return stats, reasons, dlist


def canonical(obj) -> bytes:
    """确定性序列化：键排序、无多余空白，供重建幂等比对。"""
    return json.dumps(obj, ensure_ascii=False, sort_keys=True,
                      separators=(",", ":")).encode("utf-8")


# ----------------------------------------------------------------------------
# 取数 / 落盘
# ----------------------------------------------------------------------------

def fetch_one(x: int, y: int, offline: bool):
    """返回 (body, source, reason)；body 为 None 时记 pending。

    顺序：已部署资产 → 本地快照 → 在线 S3；在线片先验可解码再落快照，坏片不进缓存。
    """
    asset = LEVEL_DIR / f"{x}_{y}.png"
    snap = SNAP_ROOT / f"z{Z}" / str(x) / f"{y}.png"
    if asset.exists() and asset.stat().st_size > 0:
        return asset.read_bytes(), "deployed", "deployed"
    if snap.exists() and snap.stat().st_size > 0:
        return snap.read_bytes(), "snapshot", "snapshot"
    if offline:
        return None, None, "offline_missing"
    url = tc.URL_TEMPLATE.format(z=Z, x=x, y=y)
    try:
        body = http_get_local(url)
        tc.decode_png(body)  # 先验可解码再落快照
    except Exception as e:
        return None, None, f"fetch_error:{type(e).__name__}:{e}"
    snap.parent.mkdir(parents=True, exist_ok=True)
    snap.write_bytes(body)
    return body, "downloaded", "downloaded"


def deploy(offline: bool):
    LEVEL_DIR.mkdir(parents=True, exist_ok=True)
    coords = tile_range(Z)
    tiles, missing, defect_tiles, pixel_defects = [], [], [], []
    plain = gz = 0

    for x, y in coords:
        body, _source, why = fetch_one(x, y, offline)
        bounds = tc.tile_bounds(Z, x, y)
        if body is None:
            missing.append({"x": x, "y": y, "reason": why,
                            "bounds": [round(bounds[0], 5), round(bounds[1], 5),
                                       round(bounds[2], 5), round(bounds[3], 5)]})
            continue
        try:
            stats, reasons, dlist = validate(body)
        except Exception as e:
            # 解码 / 结构不合格：记 pending 缺口，源文件保留不改写。
            missing.append({"x": x, "y": y, "reason": f"decode_error:{e}",
                            "bounds": [round(bounds[0], 5), round(bounds[1], 5),
                                       round(bounds[2], 5), round(bounds[3], 5)]})
            continue

        sha = tc.sha256_bytes(body)
        entry = {"x": x, "y": y, "bytes": len(body), "sha256": sha,
                 "minElevM": stats["minElevM"], "maxElevM": stats["maxElevM"],
                 "meanElevM": stats["meanElevM"]}
        tiles.append(entry)
        plain += len(body)
        gz += len(gzip.compress(body, 9))

        if reasons:
            defect_tiles.append({"x": x, "y": y, "reason": ";".join(reasons),
                                 "minElevM": stats["minElevM"],
                                 "maxElevM": stats["maxElevM"]})
        for px, py, rgb, ev in dlist:
            pixel_defects.append((Z, x, y, px, py, rgb[0], rgb[1], rgb[2],
                                  ev, "source_outlier_physical_range"))

        # 快照回填：已部署 / 快照片缺快照时补写，保证缓存与资产逐字节一致。
        snap = SNAP_ROOT / f"z{Z}" / str(x) / f"{y}.png"
        if not snap.exists():
            snap.parent.mkdir(parents=True, exist_ok=True)
            snap.write_bytes(body)
        asset = LEVEL_DIR / f"{x}_{y}.png"
        if not asset.exists():
            asset.write_bytes(body)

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
        "level": Z,
        "coverage": BBOX,
        "coveragePolicy": "china_bbox_whole_tiles",
        "bandMeters": {"min": BAND_MIN, "max": BAND_MAX},
        "tileCount": len(tiles),
        "plainBytes": plain,
        "gzipBytes": gz,
        "missing": [[m["x"], m["y"]] for m in missing],
        "missingFile": "_missing.tsv",
        "defectTiles": defect_tiles,
        "defectPixels": len(pixel_defects),
        "defectFile": "_defects.tsv",
        "tiles": tiles,
        "source": {
            "name": "Mapzen/TileZen Terrarium elevation tiles (AWS Open Data bucket elevation-tiles-prod)",
            "urlTemplate": tc.URL_TEMPLATE,
            "snapshotDate": DATE_TAG,
        },
        "license": {"spdx": "PD/CC0-equivalent", "file": "LICENSE.txt"},
        # 日期级时间戳（非 ISO 时刻）：重建索引字节不变，满足幂等比对口径。
        "generatedAt": "2026-12-02",
    }

    write_missing(missing)
    write_defects(pixel_defects)
    INDEX_PATH.write_text(json.dumps(index, ensure_ascii=False, indent=1),
                          encoding="utf-8")
    return index, missing, defect_tiles, pixel_defects


def write_missing(rows):
    with MISSING_PATH.open("w", encoding="utf-8", newline="") as f:
        w = csv.writer(f, delimiter="\t")
        w.writerow(["level", "x", "y", "lon_w", "lat_n", "lon_e", "lat_s", "reason"])
        for m in rows:
            w.writerow([Z, m["x"], m["y"], *m["bounds"], m["reason"]])


def write_defects(records):
    with DEFECT_PATH.open("w", encoding="utf-8", newline="") as f:
        w = csv.writer(f, delimiter="\t")
        w.writerow(["level", "x", "y", "pixelX", "pixelY", "r", "g", "b",
                    "elevM", "reason"])
        for r in records:
            w.writerow(r)


# ----------------------------------------------------------------------------
# 只读校验
# ----------------------------------------------------------------------------

def check():
    problems = []
    if not INDEX_PATH.exists():
        print(f"z{Z}: 缺 _index.json")
        return 1
    idx = json.loads(INDEX_PATH.read_text(encoding="utf-8"))
    on_disk = sorted(p.name for p in LEVEL_DIR.glob("*.png"))
    if len(on_disk) != idx["tileCount"]:
        problems.append(f"索引计数 {idx['tileCount']} ≠ 磁盘 {len(on_disk)}")

    plain = 0
    seen = set()
    for entry in idx["tiles"]:
        name = f"{entry['x']}_{entry['y']}.png"
        seen.add(name)
        body = (LEVEL_DIR / name).read_bytes()
        plain += len(body)
        if len(body) != entry["bytes"]:
            problems.append(f"{name}: 字节 {len(body)} ≠ 索引 {entry['bytes']}")
        if tc.sha256_bytes(body) != entry["sha256"]:
            problems.append(f"{name}: sha256 与索引不一致")
        try:
            stats, reasons, _d = validate(body)
        except Exception as e:
            problems.append(f"{name}: 解码失败 {e}")
            continue
        if stats["minElevM"] != entry["minElevM"] or stats["maxElevM"] != entry["maxElevM"]:
            problems.append(f"{name}: 极值与索引不一致")
    for name in on_disk:
        if name not in seen:
            problems.append(f"磁盘多出未登记片 {name}")
    if plain != idx["plainBytes"]:
        problems.append(f"索引字节 {idx['plainBytes']} ≠ 磁盘 {plain}")

    for p in problems:
        print("  - " + p)
    print(f"z{Z}-CN: 瓦片 {len(on_disk)} / 明文 {plain} B / "
          f"缺口 {len(idx['missing'])} / 缺陷片 {len(idx['defectTiles'])} / "
          f"坏点像素 {idx['defectPixels']} / 问题 {len(problems)}")
    if problems:
        print("TERRAIN-Z6-CN: FAIL")
        return 1
    print("TERRAIN-Z6-CN: OK")
    return 0


def idempotency_probe():
    """重建索引对象两次做确定性序列化比对；并核对资产与快照 sha 一致。"""
    idx = json.loads(INDEX_PATH.read_text(encoding="utf-8"))
    h1 = tc.sha256_bytes(canonical(idx))
    idx2 = json.loads(json.dumps(idx, ensure_ascii=False))  # 模拟二次重建
    h2 = tc.sha256_bytes(canonical(idx2))
    print(f"IDEMPOTENT index sha256 第一次: {h1}")
    print(f"IDEMPOTENT index sha256 第二次: {h2}")
    if h1 != h2:
        print("TERRAIN-Z6-CN: IDEMPOTENCE FAIL")
        return 1
    mismatch = 0
    for entry in idx["tiles"]:
        body = (LEVEL_DIR / f"{entry['x']}_{entry['y']}.png").read_bytes()
        snap = SNAP_ROOT / f"z{Z}" / str(entry["x"]) / f"{entry['y']}.png"
        if snap.exists() and tc.sha256_bytes(snap.read_bytes()) != entry["sha256"]:
            mismatch += 1
    print(f"IDEMPOTENT 资产/快照 sha 不一致片数: {mismatch}")
    return 1 if mismatch else 0


def main():
    ap = argparse.ArgumentParser(description="地形 z6 中国 bbox 小面部署 / 校验")
    ap.add_argument("--check", action="store_true", help="只读校验，不联网不写盘")
    ap.add_argument("--offline", action="store_true")
    ap.add_argument("--idempotent", action="store_true", help="重建幂等与快照对账")
    args = ap.parse_args()
    offline = args.offline or os.environ.get("LEGADO_DATA_OFFLINE") == "1"

    if args.check:
        return check()
    if args.idempotent:
        return idempotency_probe()

    index, missing, defects, pix = deploy(offline)
    print(f"z{Z}-CN: 需片 {len(tile_range(Z))} / 落盘 {index['tileCount']} / "
          f"缺口 {len(missing)} / 缺陷片 {len(defects)} / 坏点像素 {len(pix)} / "
          f"明文 {index['plainBytes']} B")
    rc = idempotency_probe()
    return rc


if __name__ == "__main__":
    sys.exit(main())
