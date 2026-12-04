#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
落文 · 战役局部高精度地形 z10（含 z9 过渡父片）部署 / 校验 / 索引（20261202 波次）
================================================================================

边界（本单硬约束）：
  - 只新增 ``map/heightmaps/battle/`` 下 z10 邻域片与 z9 过渡父片、本级索引 / 台账；
    不动 world/z2–z8 既有片与脚本、不动 ``map/campaigns/``、``map/water/``、``books/``、
    ``.kt``、总纲契约；不跑 ``data-manifest.py --update``；不做全框 z9 外推。
  - 编码口径照抄 z8：Terrarium，
    ``elevation = R*256 + G + B/256 - 32768``，PNG RGB 8-bit 非隔行，256×256；
    源片原样落盘，不解码重编，避免二次精度损失。

取数范围：``map/campaigns/`` 154 场 ``terrainFocus.center``（WGS-84 [经度, 纬度]）：
  - z10：中心片必须命中；其 8 邻片尽量取，越界钳到 [0, 1023]；单片失败记 pending，
    不插值、不邻域均值补窟窿、不许复制同片凑满 9 片。
  - z9：中心片父级坐标各取 1 片作缩放过渡桥（战场视角 ↔ 世界 z8 之间），失败同样记 pending。

取数顺序：已部署资产 → 本地快照 ``_cache/terrarium-20261202/battle-z10|z9/`` →
在线 S3 白名单回源；单片总耗时预算 ≤120s（terrain_common 25s 超时 ×3 重试）；
失败记 pending 继续。

校验口径（沿用 z8）：
  - 可解码；256×256；8-bit RGB；非整片全 0；片内极值落在 [-500, 9000] m 记正常；
    片内出现低于 -500 m 的深水像素记为缺陷但保留，reason 注明「深水真实值」；
    物理区间 [-12000, 9000] m 外的孤立像素逐条进 ``_defects.tsv``。

用法：
  python3 data_scripts/fetch-height-battle-z10.py            # 取数 + 校验 + 写索引
  python3 data_scripts/fetch-height-battle-z10.py --check     # 只读校验，不联网不写盘
  python3 data_scripts/fetch-height-battle-z10.py --offline   # 只用本地快照
  python3 data_scripts/fetch-height-battle-z10.py --idempotent  # 离线重建幂等 + 抽样联网复核
"""

import argparse
import csv
import gzip
import json
import math
import os
import struct
import sys
from pathlib import Path

import terrain_common as tc

ROOT = tc.ROOT
ASSET_ROOT = tc.ASSET_ROOT
BATTLE_ROOT = tc.BATTLE_ROOT
CAMPAIGN_DIR = ROOT / "app" / "src" / "main" / "assets" / "map" / "campaigns"
SNAP_ROOT = tc.CACHE_ROOT / "terrarium-20261202"
Z = 10
Z9 = 9
DATE_TAG = "20261202"

# 战役场景合理高程带（米）：低于 -500 为陆架 / 海域真实深水，高于 9000 为离谱高值。
BAND_MIN = -500.0
BAND_MAX = 9000.0

Z10_DIR = BATTLE_ROOT / f"z{Z}"
Z9_DIR = BATTLE_ROOT / f"z{Z9}"
INDEX_PATH = BATTLE_ROOT / "_index.json"
MISSING_PATH = BATTLE_ROOT / "_missing.tsv"
DEFECT_PATH = BATTLE_ROOT / "_defects.tsv"


# ----------------------------------------------------------------------------
# 战役清单
# ----------------------------------------------------------------------------

def load_campaigns():
    """读 154 场战役；返回 [(slug, title, lon, lat)]，按 slug 排序保证索引确定性。"""
    out = []
    for f in sorted(CAMPAIGN_DIR.glob("*.json")):
        d = json.loads(f.read_text(encoding="utf-8"))
        focus = d.get("terrainFocus") or {}
        center = focus.get("center")
        if not center or len(center) != 2:
            continue
        lon, lat = float(center[0]), float(center[1])
        out.append((d["id"], d.get("title", ""), lon, lat))
    out.sort(key=lambda t: t[0])
    return out


def neighbors(z: int, cx: int, cy: int):
    """z10 中心片 + 8 邻片（越界钳到投影有效范围）；返回 [(x, y, role)]。

    钳边后偏移可能重合到同一坐标：按坐标去重，中心片角色优先，避免同一源片
    在同场槽位里重复登记（去重是几何层动作，不是复制同片凑数）。
    """
    n = 2 ** z
    seen = {}
    order = [(0, 0, "center")] + [(dx, dy, "neighbor")
                                  for dx in (-1, 0, 1) for dy in (-1, 0, 1)
                                  if not (dx == 0 and dy == 0)]
    for dx, dy, role in order:
        x = max(0, min(n - 1, cx + dx))
        y = max(0, min(n - 1, cy + dy))
        if (x, y) not in seen:
            seen[(x, y)] = role
    return [(x, y, role) for (x, y), role in seen.items()]


# ----------------------------------------------------------------------------
# 单片结构校验（与 z8 同一 IHDR 口径）
# ----------------------------------------------------------------------------

def ihdr_rgb(body: bytes):
    """读 IHDR：必须 8-bit 彩色 RGB（color type 2）非隔行。"""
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
    """校验单片；返回 (stats, reasons, pixel_defects)。

    stats: dict(min/max/mean/center/width/height/channels)；
    reasons: 片级缺陷成因列表（空 = 正常片）；深水片追加「深水真实值」；
    pixel_defects: 物理区间外孤立像素记录。
    """
    ihdr_rgb(body)
    w, h, ch, mn, mx, mean, center, dlist = tc.scan_tile(body)
    if (w, h) != (tc.TILE_SIZE, tc.TILE_SIZE):
        raise ValueError(f"size {w}x{h} != 256x256")
    if ch != 3:
        raise ValueError(f"channels={ch} != 3")
    reasons = []
    if mx - mn < 0.5 and abs(center) < 0.5:
        reasons.append("flat_zero_elevation")
    if mn < BAND_MIN or mx > BAND_MAX:
        reasons.append("out_of_band_elevation")
        if mn < BAND_MIN:
            reasons.append("深水真实值")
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

def fetch_one(level: int, x: int, y: int, slug: str, offline: bool):
    """返回 (body, reason)；body 为 None 时记 pending。

    顺序：已部署资产 → 本地快照 → 在线 S3；在线片先验可解码再落快照，坏片不进缓存。
    """
    snap_tag = f"battle-z{level}"
    asset = BATTLE_ROOT / f"z{level}" / slug / f"{x}_{y}.png"
    snap = SNAP_ROOT / snap_tag / slug / f"{x}_{y}.png"
    if asset.exists() and asset.stat().st_size > 0:
        return asset.read_bytes(), "deployed"
    if snap.exists() and snap.stat().st_size > 0:
        return snap.read_bytes(), "snapshot"
    if offline:
        return None, "offline_missing"
    url = tc.URL_TEMPLATE.format(z=level, x=x, y=y)
    try:
        body = tc.http_get(url)
        tc.decode_png(body)  # 先验可解码再落快照
    except Exception as e:
        return None, f"fetch_error:{type(e).__name__}:{e}"
    snap.parent.mkdir(parents=True, exist_ok=True)
    snap.write_bytes(body)
    return body, "downloaded"


def store(level: int, slug: str, x: int, y: int, body: bytes):
    """资产 / 快照双写：缺哪补哪，已存在则保持原样（源片原样落盘）。"""
    snap_tag = f"battle-z{level}"
    asset = BATTLE_ROOT / f"z{level}" / slug / f"{x}_{y}.png"
    snap = SNAP_ROOT / snap_tag / slug / f"{x}_{y}.png"
    if not asset.exists():
        asset.parent.mkdir(parents=True, exist_ok=True)
        asset.write_bytes(body)
    if not snap.exists():
        snap.parent.mkdir(parents=True, exist_ok=True)
        snap.write_bytes(body)


def build_index(offline: bool, write: bool):
    """扫描 154 场取数 + 校验，组装索引；write=True 时落盘资产 / 快照 / 台账 / 索引。"""
    BATTLE_ROOT.mkdir(parents=True, exist_ok=True)
    battles, missing, defect_tiles, pixel_defects = [], [], [], []
    plain = gz = 0
    tile_count = 0
    pending_count = 0

    for slug, title, lon, lat in load_campaigns():
        cx, cy = tc.lonlat_to_tile(lon, lat, Z)
        x9, y9 = tc.lonlat_to_tile(lon, lat, Z9)
        entry = {
            "slug": slug,
            "title": title,
            "center": [lon, lat],
            "centerTile": [cx, cy],
            "z9ParentTile": [x9, y9],
            "tiles": [],
            "pending": [],
            "minElevM": None,
            "maxElevM": None,
            "defectPixels": 0,
        }

        # ---- z10：中心片 + 8 邻片 ----
        battle_shas = {}
        for x, y, role in neighbors(Z, cx, cy):
            body, why = fetch_one(Z, x, y, slug, offline)
            if body is None:
                entry["pending"].append({"level": Z, "x": x, "y": y,
                                         "role": role, "reason": why})
                missing.append({"slug": slug, "level": Z, "x": x, "y": y,
                                "role": role, "reason": why})
                continue
            try:
                stats, reasons, dlist = validate(body)
            except Exception as e:
                entry["pending"].append({"level": Z, "x": x, "y": y,
                                         "role": role, "reason": f"decode_error:{e}"})
                missing.append({"slug": slug, "level": Z, "x": x, "y": y,
                                "role": role, "reason": f"decode_error:{e}"})
                continue

            sha = tc.sha256_bytes(body)
            # 防自复制：同场不同坐标若字节一致，只登记不复制，标 duplicate_sha 备注。
            dup = sha in battle_shas
            battle_shas[sha] = (x, y)
            t = {"x": x, "y": y, "role": role, "bytes": len(body), "sha256": sha,
                 "minElevM": stats["minElevM"], "maxElevM": stats["maxElevM"],
                 "meanElevM": stats["meanElevM"],
                 "width": stats["width"], "height": stats["height"],
                 "channels": stats["channels"]}
            if dup:
                t["note"] = "duplicate_sha_source"
            entry["tiles"].append(t)
            tile_count += 1
            plain += len(body)
            gz += len(gzip.compress(body, 9))
            entry["minElevM"] = stats["minElevM"] if entry["minElevM"] is None \
                else min(entry["minElevM"], stats["minElevM"])
            entry["maxElevM"] = stats["maxElevM"] if entry["maxElevM"] is None \
                else max(entry["maxElevM"], stats["maxElevM"])
            entry["defectPixels"] += len(dlist)

            if reasons:
                defect_tiles.append({"slug": slug, "level": Z, "x": x, "y": y,
                                     "role": role, "reason": ";".join(reasons),
                                     "minElevM": stats["minElevM"],
                                     "maxElevM": stats["maxElevM"]})
            for px, py, rgb, ev in dlist:
                pixel_defects.append((slug, Z, x, y, px, py, rgb[0], rgb[1], rgb[2],
                                      ev, "source_outlier_physical_range"))

            if write:
                store(Z, slug, x, y, body)

        # ---- z9：过渡父片（缩放桥），失败记 pending 不补片 ----
        body9, why9 = fetch_one(Z9, x9, y9, slug, offline)
        if body9 is None:
            entry["pending"].append({"level": Z9, "x": x9, "y": y9,
                                     "role": "z9_parent", "reason": why9})
            missing.append({"slug": slug, "level": Z9, "x": x9, "y": y9,
                            "role": "z9_parent", "reason": why9})
        else:
            try:
                stats9, reasons9, dlist9 = validate(body9)
                entry["z9"] = {"x": x9, "y": y9, "bytes": len(body9),
                               "sha256": tc.sha256_bytes(body9),
                               "minElevM": stats9["minElevM"],
                               "maxElevM": stats9["maxElevM"],
                               "meanElevM": stats9["meanElevM"],
                               "width": stats9["width"], "height": stats9["height"],
                               "channels": stats9["channels"]}
                plain += len(body9)
                gz += len(gzip.compress(body9, 9))
                entry["minElevM"] = stats9["minElevM"] if entry["minElevM"] is None \
                    else min(entry["minElevM"], stats9["minElevM"])
                entry["maxElevM"] = stats9["maxElevM"] if entry["maxElevM"] is None \
                    else max(entry["maxElevM"], stats9["maxElevM"])
                entry["defectPixels"] += len(dlist9)
                for px, py, rgb, ev in dlist9:
                    pixel_defects.append((slug, Z9, x9, y9, px, py, rgb[0], rgb[1],
                                          rgb[2], ev, "source_outlier_physical_range"))
                if write:
                    store(Z9, slug, x9, y9, body9)
            except Exception as e:
                entry["pending"].append({"level": Z9, "x": x9, "y": y9,
                                        "role": "z9_parent",
                                        "reason": f"decode_error:{e}"})
                missing.append({"slug": slug, "level": Z9, "x": x9, "y": y9,
                                "role": "z9_parent", "reason": f"decode_error:{e}"})

        pending_count += len(entry["pending"])
        battles.append(entry)

    index = {
        "layer": "terrain-battle-local",
        "schemaVersion": 1,
        "encoding": {
            "format": "terrarium",
            "formula": "elevation = R*256 + G + B/256 - 32768",
            "channels": "RGB",
            "tileSize": tc.TILE_SIZE,
            "unit": "meter",
        },
        "level": Z,
        "transitionLevel": Z9,
        "coveragePolicy": "per_campaign_3x3_neighborhood_plus_z9_parent",
        "bandMeters": {"min": BAND_MIN, "max": BAND_MAX},
        "physicalRangeMeters": {"min": tc.ELEV_MIN, "max": tc.ELEV_MAX},
        "battleCount": len(battles),
        "tileCount": tile_count,
        "plainBytes": plain,
        "gzipBytes": gz,
        "pendingCount": pending_count,
        "pending": missing,
        "missingFile": "_missing.tsv",
        "defectTiles": defect_tiles,
        "defectPixels": len(pixel_defects),
        "defectFile": "_defects.tsv",
        "battles": battles,
        "source": {
            "name": "Mapzen/TileZen Terrarium elevation tiles (AWS Open Data bucket elevation-tiles-prod)",
            "urlTemplate": tc.URL_TEMPLATE,
            "snapshotDate": DATE_TAG,
        },
        "license": {"spdx": "PD/CC0-equivalent", "file": "LICENSE.txt"},
        # 日期级时间戳（非 ISO 时刻）：重建索引字节不变，满足幂等比对口径。
        "generatedAt": "2026-12-02",
    }

    if write:
        write_missing(missing)
        write_defects(pixel_defects)
        INDEX_PATH.write_text(json.dumps(index, ensure_ascii=False, indent=1),
                              encoding="utf-8")
    return index, missing, defect_tiles, pixel_defects


def write_missing(rows):
    with MISSING_PATH.open("w", encoding="utf-8", newline="") as f:
        w = csv.writer(f, delimiter="\t")
        w.writerow(["slug", "level", "x", "y", "role", "reason"])
        for m in rows:
            w.writerow([m["slug"], m["level"], m["x"], m["y"], m["role"], m["reason"]])


def write_defects(records):
    with DEFECT_PATH.open("w", encoding="utf-8", newline="") as f:
        w = csv.writer(f, delimiter="\t")
        w.writerow(["slug", "level", "x", "y", "pixelX", "pixelY", "r", "g", "b",
                    "elevM", "reason"])
        for r in records:
            w.writerow(r)


# ----------------------------------------------------------------------------
# 只读校验
# ----------------------------------------------------------------------------

def check():
    problems = []
    if not INDEX_PATH.exists():
        print("battle: 缺 _index.json")
        return 1
    idx = json.loads(INDEX_PATH.read_text(encoding="utf-8"))
    plain = 0
    seen = set()
    online_tiles = []

    for b in idx["battles"]:
        slug = b["slug"]
        for entry in b["tiles"]:
            name = f"{entry['x']}_{entry['y']}.png"
            seen.add((Z, slug, name))
            body = (Z10_DIR / slug / name).read_bytes()
            plain += len(body)
            online_tiles.append((Z, slug, entry))
            if len(body) != entry["bytes"]:
                problems.append(f"{slug}/{name}: 字节 {len(body)} ≠ 索引 {entry['bytes']}")
            if tc.sha256_bytes(body) != entry["sha256"]:
                problems.append(f"{slug}/{name}: sha256 与索引不一致")
            try:
                stats, reasons, _d = validate(body)
            except Exception as e:
                problems.append(f"{slug}/{name}: 解码失败 {e}")
                continue
            if stats["minElevM"] != entry["minElevM"] or stats["maxElevM"] != entry["maxElevM"]:
                problems.append(f"{slug}/{name}: 极值与索引不一致")
        if "z9" in b:
            z9e = b["z9"]
            name = f"{z9e['x']}_{z9e['y']}.png"
            seen.add((Z9, slug, name))
            body = (Z9_DIR / slug / name).read_bytes()
            plain += len(body)
            online_tiles.append((Z9, slug, z9e))
            if len(body) != z9e["bytes"] or tc.sha256_bytes(body) != z9e["sha256"]:
                problems.append(f"z9 {slug}/{name}: 字节 / sha256 与索引不一致")
            try:
                validate(body)
            except Exception as e:
                problems.append(f"z9 {slug}/{name}: 解码失败 {e}")

    # 磁盘多余片对账（未登记的资产不应存在）。
    for level, level_dir in ((Z, Z10_DIR), (Z9, Z9_DIR)):
        if not level_dir.exists():
            continue
        for p in level_dir.glob("*/*.png"):
            if (level, p.parent.name, p.name) not in seen:
                problems.append(f"磁盘多出未登记片 {p.relative_to(BATTLE_ROOT)}")

    if plain != idx["plainBytes"]:
        problems.append(f"索引明文 {idx['plainBytes']} ≠ 磁盘 {plain}")

    for p in problems:
        print("  - " + p)
    print(f"battle-z{Z}: 战役 {idx['battleCount']} / 瓦片 {idx['tileCount']} / "
          f"明文 {plain} B / pending {idx['pendingCount']} / "
          f"缺陷片 {len(idx['defectTiles'])} / 坏点像素 {idx['defectPixels']} / "
          f"问题 {len(problems)}")
    if problems:
        print("TERRAIN-BATTLE-Z10: FAIL")
        return 1
    print("TERRAIN-BATTLE-Z10: OK")
    return 0


# ----------------------------------------------------------------------------
# 幂等：离线重建索引两次字节一致；抽样 3 片联网重取比对 sha
# ----------------------------------------------------------------------------

def idempotency_probe():
    idx = json.loads(INDEX_PATH.read_text(encoding="utf-8"))

    # 离线重建：只读已部署 / 快照，不联网不写盘，组装同一索引对象两次。
    rebuilt1, _m1, _d1, _p1 = build_index(offline=True, write=False)
    rebuilt2, _m2, _d2, _p2 = build_index(offline=True, write=False)
    h1 = tc.sha256_bytes(canonical(rebuilt1))
    h2 = tc.sha256_bytes(canonical(rebuilt2))
    print(f"IDEMPOTENT 离线重建第一次 sha256: {h1}")
    print(f"IDEMPOTENT 离线重建第二次 sha256: {h2}")
    if h1 != h2:
        print("TERRAIN-BATTLE-Z10: IDEMPOTENCE FAIL（两次重建不一致）")
        return 1

    # 重建对象与落盘索引逐片对账（字节 / sha / 极值）。
    disk = {}
    for b in idx["battles"]:
        for e in b["tiles"]:
            disk[(Z, b["slug"], e["x"], e["y"])] = e
        if "z9" in b:
            disk[(Z9, b["slug"], b["z9"]["x"], b["z9"]["y"])] = b["z9"]
    mismatch = 0
    for b in rebuilt1["battles"]:
        for e in b["tiles"]:
            old = disk.get((Z, b["slug"], e["x"], e["y"]))
            if old is None or old["sha256"] != e["sha256"] or old["bytes"] != e["bytes"]:
                mismatch += 1
        if "z9" in b:
            old = disk.get((Z9, b["slug"], b["z9"]["x"], b["z9"]["y"]))
            if old is None or old["sha256"] != b["z9"]["sha256"]:
                mismatch += 1
    if mismatch:
        print(f"TERRAIN-BATTLE-Z10: 重建与索引不一致片数 {mismatch}")
        return 1

    # 抽样 3 片（首 / 中 / 末）联网重取，sha 与登记比对。
    flat = []
    for b in idx["battles"]:
        for e in b["tiles"]:
            flat.append((Z, b["slug"], e))
        if "z9" in b:
            flat.append((Z9, b["slug"], b["z9"]))
    picks = [flat[0], flat[len(flat) // 2], flat[-1]]
    online_bad = 0
    for level, slug, e in picks:
        url = tc.URL_TEMPLATE.format(z=level, x=e["x"], y=e["y"])
        try:
            body = tc.http_get(url)
            sha = tc.sha256_bytes(body)
            mark = "一致" if sha == e["sha256"] else "不一致"
            if sha != e["sha256"]:
                online_bad += 1
            print(f"IDEMPOTENT 抽样 z{level} {slug}/{e['x']}_{e['y']} 联网重取 sha {mark}")
        except Exception as ex:
            online_bad += 1
            print(f"IDEMPOTENT 抽样 z{level} {slug}/{e['x']}_{e['y']} 重取失败 "
                  f"{type(ex).__name__}:{ex}")

    # 资产与快照逐片 sha 对账。
    snap_mismatch = 0
    for level, level_dir in ((Z, Z10_DIR), (Z9, Z9_DIR)):
        if not level_dir.exists():
            continue
        for p in level_dir.glob("*/*.png"):
            body = p.read_bytes()
            snap = SNAP_ROOT / f"battle-z{level}" / p.parent.name / p.name
            if snap.exists() and tc.sha256_bytes(snap.read_bytes()) != tc.sha256_bytes(body):
                snap_mismatch += 1
    print(f"IDEMPOTENT 资产/快照 sha 不一致片数: {snap_mismatch}")
    if online_bad or snap_mismatch:
        print("TERRAIN-BATTLE-Z10: IDEMPOTENCE FAIL")
        return 1
    print("TERRAIN-BATTLE-Z10: IDEMPOTENCE OK")
    return 0


def main():
    ap = argparse.ArgumentParser(description="战役局部 z10 地形部署 / 校验")
    ap.add_argument("--check", action="store_true", help="只读校验，不联网不写盘")
    ap.add_argument("--offline", action="store_true")
    ap.add_argument("--idempotent", action="store_true", help="重建幂等与抽样联网复核")
    args = ap.parse_args()
    offline = args.offline or os.environ.get("LEGADO_DATA_OFFLINE") == "1"

    if args.check:
        return check()
    if args.idempotent:
        return idempotency_probe()

    index, missing, defects, pix = build_index(offline=offline, write=True)
    print(f"battle-z{Z}: 战役 {index['battleCount']} / 落盘 {index['tileCount']} / "
          f"pending {len(missing)} / 缺陷片 {len(defects)} / 坏点像素 {len(pix)} / "
          f"明文 {index['plainBytes']} B")
    rc = idempotency_probe()
    return rc


if __name__ == "__main__":
    sys.exit(main())
