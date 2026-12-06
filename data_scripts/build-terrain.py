#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
落文 · 地形全球底图 R1 构建脚本（可重跑，幂等；纯标准库，不引第三方包）
================================================================================

职责边界（本件只产数据，不改 Kotlin）：
  - 取 Mapzen/TileZen Terrarium 高程瓦片（AWS Open Data 桶 elevation-tiles-prod）；
  - 原样落快照（data_scripts/_cache/terrarium-<日期>/），登记来源 / 许可 / sha256；
  - 原样部署到 app/src/main/assets/map/heightmaps/world/z{z}/{x}_{y}.png
    （不解码重编，保留 Terrarium 原始 RGB 编码，避免精度损失）；
  - 逐级写 _index.json（瓦片数 / 覆盖范围 / 明文字节 / gzip 字节 / 来源 / 许可 / 缺口）；
  - 缺口逐条记入 terrain_missing.tsv（镜像 _missing.tsv 随资产下发），不静默跳过。

编码口径（与 HeightMapDecoder 同一基准；2D 晕渲/等高线、3D 沙盘隆起、3D 地球球面
位移三处共用同一份数据，不许各存一套）：
  elevation = R*256 + G + B/256 - 32768   （米；PNG RGB，8-bit，256×256）

用法：
  python3 data_scripts/build-terrain.py                  # 在线构建 z2,z3,z4,z5
  python3 data_scripts/build-terrain.py --levels z4,z5  # 限定级别
  python3 data_scripts/build-terrain.py --offline        # 只用本地快照，不联网
  python3 data_scripts/build-terrain.py --check         # 只校验现有产物，不写盘

环境变量 LEGADO_DATA_OFFLINE=1 等同 --offline。
"""

import argparse
import csv
import gzip
import hashlib
import json
import math
import os
import random
import struct
import sys
import urllib.error
import urllib.request
import zlib
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime, timezone, timedelta
from pathlib import Path

# 共享解码 / 几何 / 白名单口径（与 R1 世界层、R3 战场层同一套，避免公式漂移）。
sys.path.insert(0, str(Path(__file__).resolve().parent))
import terrain_common as tc

# ----------------------------------------------------------------------------
# 路径与常量
# ----------------------------------------------------------------------------

ROOT = Path(__file__).resolve().parent.parent
CACHE_ROOT = ROOT / "data_scripts" / "_cache"
DATE = datetime.now(timezone(timedelta(hours=8))).strftime("%Y%m%d")
SNAP_ROOT = CACHE_ROOT / f"terrarium-{DATE}"
ASSET_ROOT = ROOT / "app" / "src" / "main" / "assets" / "map" / "heightmaps" / "world"
PUBLIC_ROOT = ROOT.parent / "luowen-data" / "data" / "geo" / "terrain"
MISSING_NAME = "terrain_missing.tsv"

URL_TEMPLATE = "https://s3.amazonaws.com/elevation-tiles-prod/terrarium/{z}/{x}/{y}.png"
UA = "luowen-terrain-r1/1.0 (+local; Mapzen Terrarium snapshot)"
TILE_SIZE = 256
ELEV_MIN, ELEV_MAX = -12000.0, 9000.0  # 规格验收区间（米）
# R1 世界层默认认证档位：z2–z8。z6–z8 已部署且索引自洽（check_level 零问题），
# 纳入 --check 认证范围（D-P4）；z9+ 不在世界层口径内。
DEFAULT_LEVELS = [2, 3, 4, 5, 6, 7, 8]
MAX_WORKERS = 4
TIMEOUT = 25
RETRIES = 2
VALID_LAT = 85.05112878  # Web Mercator 有效纬度边界

# ---- R2 中国层（z7–z9）口径：与 R1 world 同一 Terrarium 编码，不另立公式 ----
# 覆盖范围含全国、港澳台、海南、南海诸岛；bbox 与 terrain_common 单点维护，避免两套框漂移。
CN_BBOX = tc.CN_BBOX
CN_LEVELS = [7, 8, 9]
CN_BUILTIN_LEVELS = [7]   # 60 MiB 红线：仅 z7 内置进 APK；z8/z9 按需下载，只落快照暂存。
CN_ASSET_ROOT = ASSET_ROOT.parent / "china"
LEGACY_PNG = ROOT / "app" / "src" / "main" / "assets" / "map" / "china_height.png"


def resolve_snapshot(offline: bool) -> tuple[Path, str]:
    """定位 Terrarium 快照目录，返回 (目录路径, 快照日期串 YYYYMMDD)。

    在线：沿用当日目录 ``terrarium-<YYYYMMDD>``，不存在则新建续写。
    离线：glob ``terrarium-*`` 取字典序最新一条（后缀即 YYYYMMDD，字典序=时间序）；
    一条快照目录都没有时硬报错退出码 2，不回落到空目录假装构建成功。
    反例边界：glob 命中的非目录条目一律剔除；目录名后缀非 8 位数字的也剔除。
    """
    today = datetime.now(timezone(timedelta(hours=8))).strftime("%Y%m%d")
    if offline:
        cands = sorted(
            p for p in CACHE_ROOT.glob("terrarium-*")
            if p.is_dir() and p.name[len("terrarium-"):].isdigit()
        )
        if not cands:
            print("TERRAIN: FAIL --offline 但 _cache/ 下没有 terrarium-<日期> 快照；"
                  "请先在线回源落快照，禁止空快照兜底", file=sys.stderr)
            sys.exit(2)
        latest = cands[-1]
        return latest, latest.name[len("terrarium-"):]
    return CACHE_ROOT / f"terrarium-{today}", today

LICENSE_TEXT = """\
落文项目 · 地形全球底图 R1 数据许可存档
======================================

数据来源
--------
- 瓦片服务：AWS Open Data 公开桶 `elevation-tiles-prod`，Terrarium 编码 PNG 瓦片。
  URL 模板：https://s3.amazonaws.com/elevation-tiles-prod/terrarium/{z}/{x}/{y}.png
- 编码规范：Mapzen/TileZen Terrarium（elevation = R*256 + G + B/256 - 32768，单位米）。
- 快照日期：__DATE__。

底层高程源构成（该桶瓦片由下列公开全球 DEM 派生）
--------------------------------------------------
- ETOPO1 / ETOPO 系列：NOAA（美国国家海洋和大气管理局），美国联邦政府作品，公有领域。
- SRTM：NASA / USGS，美国联邦政府作品，公有领域。
- GMTED2010：USGS / NASA / USDA，公开全球 DEM。
- 海洋水深（bathymetry）：公开全球海洋高程模型派生。
- 本项目未使用 OSM / ODbL 任何数据；零 copyleft 红线遵守项目规格 §数据源许可。

许可口径与存疑说明
------------------
- 该 S3 桶本身未随附独立 LICENSE 文件；按项目数据源规则，底层 DEM 主体为美国联邦
  政府作品（Public Domain）或公开许可全球 DEM，本项目按 PD / CC0 等价口径使用与再分发。
- 存疑登记：若 R2 中国高精度层复用 ASTER GDEM 派生分量，须另行核对 METI/NASA 的
  署名与再分发条款；本 R1 全球底图不含需要署名义务的 NC 分量。
- 快照内逐瓦片 sha256 见 `_manifest.tsv`，可回源核对。
"""

# ----------------------------------------------------------------------------
# 几何与编码小工具
# ----------------------------------------------------------------------------


def tile_bounds(z, x, y):
    """Web Mercator 瓦片经纬度边界：(lon_w, lat_n, lon_e, lat_s)。"""
    n = 2 ** z
    lon_w = x / n * 360.0 - 180.0
    lon_e = (x + 1) / n * 360.0 - 180.0
    lat_n = math.degrees(math.atan(math.sinh(math.pi * (1 - 2 * y / n))))
    lat_s = math.degrees(math.atan(math.sinh(math.pi * (1 - 2 * (y + 1) / n))))
    return lon_w, lat_n, lon_e, lat_s


def sha256_bytes(b):
    return hashlib.sha256(b).hexdigest()


def _paeth(a, b, c):
    p = a + b - c
    pa, pb, pc = abs(p - a), abs(p - b), abs(p - c)
    return a if pa <= pb and pa <= pc else (b if pb <= pc else c)


def decode_png(buf):
    """纯标准库 PNG 解码：支持 8-bit 灰度 / RGB / 调色板 / GA / RGBA，非隔行。

    返回 (w, h, channels, pixel bytearray)。不依赖 Pillow / imagemagick。
    """
    if buf[:8] != b"\x89PNG\r\n\x1a\n":
        raise ValueError("not a PNG signature")
    pos = 8
    idat = b""
    ihdr = None
    plte = b""
    while pos < len(buf):
        ln = struct.unpack(">I", buf[pos:pos + 4])[0]
        typ = buf[pos + 4:pos + 8]
        chunk = buf[pos + 8:pos + 8 + ln]
        if typ == b"IHDR":
            ihdr = struct.unpack(">IIBBBBB", chunk)
        elif typ == b"PLTE":
            plte = chunk
        elif typ == b"IDAT":
            idat += chunk
        elif typ == b"IEND":
            break
        pos += 12 + ln
    if ihdr is None:
        raise ValueError("missing IHDR")
    w, h, bd, ct, _comp, _filt, inter = ihdr
    if bd != 8 or inter != 0:
        raise ValueError(f"unsupported bitdepth={bd} interlace={inter}")
    ch = {0: 1, 2: 3, 3: 1, 4: 2, 6: 4}[ct]
    raw = zlib.decompress(idat)
    stride = w * ch
    out = bytearray(h * stride)
    prev = bytearray(stride)
    p = 0
    for r in range(h):
        f = raw[p]
        p += 1
        line = bytearray(raw[p:p + stride])
        p += stride
        for i in range(stride):
            a = line[i - ch] if i >= ch else 0
            b = prev[i]
            c = prev[i - ch] if i >= ch else 0
            if f == 1:
                line[i] = (line[i] + a) & 255
            elif f == 2:
                line[i] = (line[i] + b) & 255
            elif f == 3:
                line[i] = (line[i] + ((a + b) // 2)) & 255
            elif f == 4:
                line[i] = (line[i] + _paeth(a, b, c)) & 255
            elif f != 0:
                raise ValueError(f"unknown PNG filter {f}")
        out[r * stride:r * stride + stride] = line
        prev = line
    if ct == 3:  # 调色板索引展开为 RGB
        rgb = bytearray(w * h * 3)
        for i, idx in enumerate(out):
            rgb[i * 3:i * 3 + 3] = plte[idx * 3:idx * 3 + 3]
        return w, h, 3, rgb
    return w, h, ch, out


def pixel_elev(px, ch, i):
    """按 Terrarium 公式解一个像素的高程（米）。"""
    if ch == 1 or ch == 2:
        r = g = b = px[i]
    else:
        r, g, b = px[i], px[i + 1], px[i + 2]
    return r * 256 + g + b / 256.0 - 32768.0


def scan_tile(body):
    """返回 (w,h,ch,min,max,mean,center,defects)。

    defects：物理高程区间 [-12000,9000] 之外的像素（源片坏点，逐条登记，不改写源片）。
    """
    w, h, ch, px = decode_png(body)
    n = len(px) // ch
    mn, mx, acc = 1e18, -1e18, 0.0
    defects = []
    for ry in range(h):
        for rx in range(w):
            i = (ry * w + rx) * ch
            e = pixel_elev(px, ch, i)
            if e < mn:
                mn = e
            if e > mx:
                mx = e
            acc += e
            if e < ELEV_MIN or e > ELEV_MAX:
                rgb = (px[i], px[i + 1] if ch >= 3 else px[i],
                       px[i + 2] if ch >= 3 else px[i])
                defects.append((rx, ry, rgb, round(e, 1)))
    ci = ((h // 2) * w + (w // 2)) * ch
    center = pixel_elev(px, ch, ci)
    return w, h, ch, mn, mx, acc / n, center, defects


# ----------------------------------------------------------------------------
# 取数（快照优先；在线回源；离线只读本快照）
# ----------------------------------------------------------------------------


def http_get(url):
    last = "fetch_failed"
    for _ in range(RETRIES + 1):
        try:
            req = urllib.request.Request(url, headers={"User-Agent": UA})
            with urllib.request.urlopen(req, timeout=TIMEOUT) as resp:
                return resp.status, resp.read()
        except urllib.error.HTTPError as e:
            last = f"http_{e.code}"
            if e.code == 404:
                break
        except Exception as e:  # 网络层异常（超时 / 代理断连等）允许重试
            last = type(e).__name__
    raise RuntimeError(last)


def fetch_tile_at(z, x, y, offline, snap_root):
    """返回 (body, reason)；body 为 None 时 reason 记录缺口成因。

    snap_root 区分世界层 / 中国层快照目录，避免两套金字塔清单混写。
    """
    snap = snap_root / f"z{z}" / str(x) / f"{y}.png"
    if snap.exists() and snap.stat().st_size > 0:
        return snap.read_bytes(), "snapshot"
    if offline:
        return None, "offline_missing"
    url = URL_TEMPLATE.format(z=z, x=x, y=y)
    try:
        status, body = http_get(url)
        if status != 200:
            return None, f"http_{status}"
        decode_png(body)  # 先验可解码再落快照，坏片不进缓存
        snap.parent.mkdir(parents=True, exist_ok=True)
        snap.write_bytes(body)
        return body, "downloaded"
    except Exception as e:
        msg = str(e) or type(e).__name__
        return None, f"decode_error:{msg}" if "not a PNG" in msg or "IHDR" in msg else f"fetch_error:{msg}"


def fetch_tile(z, x, y, offline):
    """R1 世界层取数薄封装（快照目录为 SNAP_ROOT）。"""
    return fetch_tile_at(z, x, y, offline, SNAP_ROOT)


# ----------------------------------------------------------------------------
# 构建 / 部署 / 索引
# ----------------------------------------------------------------------------


def write_missing_tsv(levels_missing, path):
    path.parent.mkdir(parents=True, exist_ok=True)
    with path.open("w", encoding="utf-8", newline="") as f:
        w = csv.writer(f, delimiter="\t")
        w.writerow(["level", "x", "y", "lon_w", "lat_n", "lon_e", "lat_s", "reason"])
        for z, missing in levels_missing:
            for m in missing:
                w.writerow([z, m["x"], m["y"], *m["bounds"], m["reason"]])


def write_defects_tsv(levels_defects, path):
    path.parent.mkdir(parents=True, exist_ok=True)
    with path.open("w", encoding="utf-8", newline="") as f:
        w = csv.writer(f, delimiter="\t")
        w.writerow(["level", "x", "y", "pixelX", "pixelY", "r", "g", "b",
                    "elevM", "reason"])
        for z, tiles in levels_defects:
            for x, y, dlist in tiles:
                for px, py, rgb, ev in dlist:
                    w.writerow([z, x, y, px, py, *rgb, ev,
                                "source_outlier_physical_range"])


def build_level(z, offline):
    n = 2 ** z
    asset_level = ASSET_ROOT / f"z{z}"
    asset_level.mkdir(parents=True, exist_ok=True)
    coords = [(x, y) for y in range(n) for x in range(n)]

    tiles = []  # (x, y, body, sha256, plain, gzip)
    missing = []

    def job(xy):
        x, y = xy
        body, why = fetch_tile(z, x, y, offline)
        return x, y, body, why

    with ThreadPoolExecutor(max_workers=MAX_WORKERS) as ex:
        for x, y, body, why in ex.map(job, coords):
            if body is None:
                lon_w, lat_n, lon_e, lat_s = tile_bounds(z, x, y)
                missing.append({
                    "x": x, "y": y, "reason": why,
                    "bounds": [round(lon_w, 5), round(lat_n, 5),
                               round(lon_e, 5), round(lat_s, 5)],
                })
                continue
            tiles.append((x, y, body, sha256_bytes(body),
                          len(body), len(gzip.compress(body, 9))))

    # 部署：原样拷贝到资产目录；清理上一轮遗留、本轮已不在集合内的旧瓦片。
    current = {f"{x}_{y}.png" for x, y, *_ in tiles}
    for old in asset_level.glob("*.png"):
        if old.name not in current:
            old.unlink()
    for x, y, body, _sha, _plain, _gz in tiles:
        (asset_level / f"{x}_{y}.png").write_bytes(body)

    plain = sum(t[4] for t in tiles)
    gz = sum(t[5] for t in tiles)
    missing.sort(key=lambda m: (m["y"], m["x"]))

    defects = []  # (x, y, defects)；源片越界像素逐条登记，不改写源 PNG
    for x, y, body, _sha, _p, _g in tiles:
        _w, _h, _ch, _mn, _mx, _mean, _c, dlist = scan_tile(body)
        if dlist:
            defects.append((x, y, dlist))

    # 快照清单（逐瓦片 sha256 / 字节，供回源核对）；表头在 main 启动时一次性写入。
    snap_level = SNAP_ROOT / f"z{z}"
    snap_level.mkdir(parents=True, exist_ok=True)
    with (SNAP_ROOT / "_manifest.tsv").open("a", encoding="utf-8", newline="") as f:
        mw = csv.writer(f, delimiter="\t")
        for x, y, _body, sha, size, _g in tiles:
            mw.writerow([z, x, y, size, sha])

    index = {
        "layer": "terrain-world",
        "schemaVersion": 1,
        "encoding": {
            "format": "terrarium",
            "formula": "elevation = R*256 + G + B/256 - 32768",
            "channels": "RGB",
            "tileSize": TILE_SIZE,
            "unit": "meter",
        },
        "level": z,
        "tileCount": len(tiles),
        "coverage": {"west": -180.0, "east": 180.0,
                     "south": -VALID_LAT, "north": VALID_LAT},
        "plainBytes": plain,
        "gzipBytes": gz,
        "source": {
            "name": "Mapzen/TileZen Terrarium elevation tiles (AWS Open Data bucket elevation-tiles-prod)",
            "urlTemplate": URL_TEMPLATE,
            "snapshotDate": DATE,
        },
        "license": {"spdx": "PD/CC0-equivalent", "file": "LICENSE.txt"},
        "missing": [[m["x"], m["y"]] for m in missing],
        "missingFile": "_missing.tsv",
        "defectPixels": sum(len(d[2]) for d in defects),
        "defectFile": "_defects.tsv",
        "generatedAt": datetime.now(timezone(timedelta(hours=8))).isoformat(),
    }
    (asset_level / "_index.json").write_text(
        json.dumps(index, ensure_ascii=False, indent=1), encoding="utf-8")
    return index, tiles, missing, defects


# ----------------------------------------------------------------------------
# 抽样自证：1 海洋 + 1 极地 + 1 高山 + 2 随机（确定性种子，重跑不变）
# ----------------------------------------------------------------------------


def pick_samples(level_tiles):
    z = max(level_tiles)  # 取已部署的最大级别，细节最足
    rng = random.Random(20261202)
    recs = []
    for x, y, body, _sha, _plain, _gz in level_tiles[z]:
        _w, _h, _ch, mn, mx, mean, center, _def = scan_tile(body)
        lon_w, lat_n, lon_e, lat_s = tile_bounds(z, x, y)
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

    ocean = first(lambda r: r["meanElevM"] < -3000) or first(lambda r: r["meanElevM"] < -500)
    polar = (first(lambda r: r["centerLat"] < -60 and r["maxElevM"] > 1500,
                   key=lambda r: r["maxElevM"])
             or first(lambda r: r["centerLat"] < -60)
             or first(lambda r: abs(r["centerLat"]) > 60))
    mountain = first(lambda r: r["maxElevM"] > 4000 and r["centerLat"] > 15,
                     key=lambda r: r["maxElevM"]) or first(
        lambda r: r["maxElevM"] > 3000, key=lambda r: r["maxElevM"])
    for rec, kind, note in (
        (ocean, "ocean", "深海负高程；公开常识：洋盆水深数千米，海沟更深"),
        (polar, "polar", "极地；公开常识：南极冰盖内陆海拔可达 2000–4000m，周边海床为负高程"),
        (mountain, "mountain", "高山；公开常识：青藏高原平均 >4000m，喜马拉雅主峰超 8000m"),
    ):
        if rec:
            rec["kind"] = kind
            rec["commonSense"] = note

    picked = [r for r in (ocean, polar, mountain) if r]
    used = {(r["x"], r["y"]) for r in picked}
    rest = [r for r in recs if (r["x"], r["y"]) not in used]
    rng.shuffle(rest)
    for rec in rest[:2]:
        rec["kind"] = "random"
        picked.append(rec)
    return {"seed": 20261202, "level": z, "tiles": picked}


# ----------------------------------------------------------------------------
# 校验（--check）
# ----------------------------------------------------------------------------


def check_level(z):
    """返回 (problems, tile_count, plain_bytes, missing_count, defects)。

    problems：结构性硬伤（解码 / 尺寸 / 命名 / 索引一致性）；defects：源片物理区间
    外的坏点像素（已登记，不改写源片；渲染侧钳制口径留 R4 规格）。
    """
    problems = []
    defects = []
    asset_level = ASSET_ROOT / f"z{z}"
    index_path = asset_level / "_index.json"
    if not index_path.exists():
        return [f"z{z}: 缺 _index.json"], 0, 0, 0, []
    index = json.loads(index_path.read_text(encoding="utf-8"))

    on_disk = sorted(p.name for p in asset_level.glob("*.png"))
    if len(on_disk) != index["tileCount"]:
        problems.append(
            f"z{z}: 索引计数 {index['tileCount']} 与磁盘瓦片数 {len(on_disk)} 不一致")

    plain = 0
    for name in on_disk:
        body = (asset_level / name).read_bytes()
        plain += len(body)
        try:
            w, h, _ch, _mn, _mx, _mean, _center, dlist = scan_tile(body)
        except Exception as e:
            problems.append(f"z{z}/{name}: 解码失败 {e}")
            continue
        if (w, h) != (TILE_SIZE, TILE_SIZE):
            problems.append(f"z{z}/{name}: 尺寸 {w}x{h} ≠ {TILE_SIZE}x{TILE_SIZE}")
        stem = name[:-4]
        if "_" not in stem or not all(p.isdigit() for p in stem.split("_")):
            problems.append(f"z{z}/{name}: 瓦片命名不符 x_y.png")
        x_s, y_s = stem.split("_")
        for px, py, rgb, ev in dlist:
            defects.append((int(x_s), int(y_s), px, py, *rgb, ev))

    missing = index.get("missing", [])
    for x, y in missing:  # 缺口清单里的瓦片不得残留在资产目录
        if (asset_level / f"{x}_{y}.png").exists():
            problems.append(f"z{z}: 缺口 {x}_{y}.png 仍在磁盘")
    if plain != index["plainBytes"]:
        problems.append(f"z{z}: 索引明文字节 {index['plainBytes']} 与磁盘 {plain} 不一致")
    if index.get("defectPixels", 0) != len(defects):
        problems.append(f"z{z}: 索引坏点数 {index.get('defectPixels', 0)} 与实扫 {len(defects)} 不一致")
    return problems, len(on_disk), plain, len(missing), defects


# ----------------------------------------------------------------------------
# 公开子集同步（PD/CC0 口径，随 luowen-data 出库）
# ----------------------------------------------------------------------------


def publish_public(levels):
    PUBLIC_ROOT.mkdir(parents=True, exist_ok=True)
    (PUBLIC_ROOT / "LICENSE.txt").write_text(
        LICENSE_TEXT.replace("__DATE__", DATE), encoding="utf-8")
    for z in levels:
        src = ASSET_ROOT / f"z{z}"
        dst = PUBLIC_ROOT / "world" / f"z{z}"
        dst.mkdir(parents=True, exist_ok=True)
        for p in src.glob("*.png"):
            (dst / p.name).write_bytes(p.read_bytes())
        idx = src / "_index.json"
        if idx.exists():
            (dst / "_index.json").write_bytes(idx.read_bytes())
    for side in ("_missing.tsv", "_defects.tsv", "_sample.json"):  # 清单与抽样随公开子集出库
        src = ASSET_ROOT / side
        if src.exists():
            (PUBLIC_ROOT / side).write_bytes(src.read_bytes())


# ----------------------------------------------------------------------------
# R2 中国层（z7–z9）：范围切片 / 取数校验 / 部署 / 索引 / 缺口与坏点台账
# ----------------------------------------------------------------------------


_CN_SNAP_DIRS_CACHE = None


def cn_snapshot_dirs():
    """全部 Terrarium 快照下的 china 目录，按日期字典序升序（旧→新）。结果缓存，避免逐片 glob。"""
    global _CN_SNAP_DIRS_CACHE
    if _CN_SNAP_DIRS_CACHE is not None:
        return _CN_SNAP_DIRS_CACHE
    out = []
    for p in sorted(CACHE_ROOT.glob("terrarium-*/china")):
        if p.is_dir() and p.parent.name[len("terrarium-"):].isdigit():
            out.append(p)
    _CN_SNAP_DIRS_CACHE = out
    return out


def cn_locate_body(z, x, y):
    """先查内置资产树（嵌套布局 z{z}/{x}/{y}.png），再依次查各快照 china 目录。

    返回 (body, source)；都没有时 (None, None)。只读不改源片。
    """
    asset = CN_ASSET_ROOT / f"z{z}" / str(x) / f"{y}.png"
    if asset.exists() and asset.stat().st_size > 0:
        return asset.read_bytes(), "asset"
    for snap in reversed(cn_snapshot_dirs()):
        p = snap / f"z{z}" / str(x) / f"{y}.png"
        if p.exists() and p.stat().st_size > 0:
            return p.read_bytes(), "snapshot"
    return None, None


def cn_online_fetch(z, x, y, offline, snap_root):
    """在线回源同一 AWS 桶；先验可解码再落当日快照，坏片不进缓存。

    返回 (body, reason)；失败 body=None，reason 带具体成因，供缺口台账三要素登记。
    """
    if offline:
        return None, "offline_missing"
    url = tc.URL_TEMPLATE.format(z=z, x=x, y=y)
    try:
        body = tc.http_get(url)
        tc.decode_png(body)  # 先验可解码，坏片不落快照
        snap = snap_root / f"z{z}" / str(x)
        snap.mkdir(parents=True, exist_ok=True)
        (snap / f"{y}.png").write_bytes(body)
        return body, "downloaded"
    except Exception as e:
        return None, f"fetch_error:{type(e).__name__}:{e}"


def _cn_old_entries(level_asset):
    """读上一轮级索引：sha → 条目；源片未变时复用上一轮片内极值，避免全像素复扫。"""
    p = level_asset / "_index.json"
    if not p.exists():
        return {}
    try:
        old = json.loads(p.read_text(encoding="utf-8"))
    except Exception:
        return {}
    return {e["sha256"]: e for e in old.get("tiles", [])}


def cn_build_level(z, offline, snap_root):
    """构建一级中国层：取数 → 解码/尺寸/值域校验 → 部署 → 扫描坏点 → 写级索引。

    内置档 z7 落资产树；按需档 z8/z9 只落快照暂存，不进 APK 资产树。
    源片不改写；缺片 / 越界像素逐条登记，不占位伪造高程。
    """
    coords = tc.cn_tile_range(z)
    level_asset = CN_ASSET_ROOT / f"z{z}"
    level_asset.mkdir(parents=True, exist_ok=True)
    old_by_sha = _cn_old_entries(level_asset)

    old_index = {}
    if (level_asset / "_index.json").exists():
        try:
            old_index = json.loads((level_asset / "_index.json").read_text(encoding="utf-8"))
        except Exception:
            old_index = {}
    old_level_gz = old_index.get("gzipBytes")

    tiles, missing, defect_rows = [], [], []
    bodies = {}
    keep = z in CN_BUILTIN_LEVELS
    reused_all = True

    def job(xy):
        x, y = xy
        body, source = cn_locate_body(z, x, y)
        if body is None:
            body, why = cn_online_fetch(z, x, y, offline, snap_root)
        else:
            why = source
        return x, y, body, why

    # 2 路并发：实测 S3 聚合带宽 <200 KB/s 红线，降并发避免抢占（沿用 R2 通道结论）。
    with ThreadPoolExecutor(max_workers=2) as ex:
        for x, y, body, why in ex.map(job, coords):
            if body is None:
                b = tc.tile_bounds(z, x, y)
                missing.append({"x": x, "y": y, "reason": why,
                                "bounds": [round(b[0], 5), round(b[1], 5),
                                           round(b[2], 5), round(b[3], 5)]})
                continue
            sha = tc.sha256_bytes(body)
            # 逐片入库前先验可解码与尺寸；解不开 / 非 256 的片不进索引，登记缺口不改写源片。
            try:
                w, h, _ch, _px = tc.decode_png(body)
            except Exception as ex:
                b = tc.tile_bounds(z, x, y)
                missing.append({"x": x, "y": y,
                                "reason": f"decode_error:{type(ex).__name__}",
                                "bounds": [round(b[0], 5), round(b[1], 5),
                                           round(b[2], 5), round(b[3], 5)]})
                continue
            if (w, h) != (tc.TILE_SIZE, tc.TILE_SIZE):
                b = tc.tile_bounds(z, x, y)
                missing.append({"x": x, "y": y,
                                "reason": f"bad_dim:{w}x{h}",
                                "bounds": [round(b[0], 5), round(b[1], 5),
                                           round(b[2], 5), round(b[3], 5)]})
                continue
            prev = old_by_sha.get(sha)
            is_new = prev is None
            if not is_new:
                rec = {"x": x, "y": y, "bytes": len(body), "sha256": sha,
                       "minElevM": prev["minElevM"], "maxElevM": prev["maxElevM"],
                       "meanElevM": prev["meanElevM"],
                       "gzipBytes": prev.get("gzipBytes")}
            else:
                _w, _h, _ch, mn, mx, mean, _c, dlist = tc.scan_tile(body)
                rec = {"x": x, "y": y, "bytes": len(body), "sha256": sha,
                       "minElevM": round(mn, 1), "maxElevM": round(mx, 1),
                       "meanElevM": round(mean, 1),
                       "gzipBytes": len(gzip.compress(body, 9))}
                reused_all = False
                for px_, py_, rgb, ev in dlist:
                    defect_rows.append((z, x, y, px_, py_, *rgb, ev,
                                        "source_outlier_physical_range"))
            tiles.append(rec)
            # 内置档部署、或新片待算 gzip 时保留字节；其余逐片用完即弃（4GB 红线）。
            if keep or is_new:
                bodies[(x, y)] = body

    # 部署：内置档写资产树（嵌套布局）；清理上一轮遗留、本轮已不在集合内的旧瓦片。
    if z in CN_BUILTIN_LEVELS:
        current = {(t["x"], t["y"]) for t in tiles}
        for old in level_asset.rglob("*.png"):
            ox, oy = old.parent.name, old.stem
            if (int(ox), int(oy)) not in current:
                old.unlink()
        for t in tiles:
            dst = level_asset / str(t["x"]) / f"{t['y']}.png"
            dst.parent.mkdir(parents=True, exist_ok=True)
            dst.write_bytes(bodies[(t["x"], t["y"])])

    plain = sum(t["bytes"] for t in tiles)
    if missing:
        reused_all = False
    if reused_all and old_level_gz is not None:
        gz = old_level_gz
    else:
        for t in tiles:
            if t["gzipBytes"] is None:
                t["gzipBytes"] = len(gzip.compress(bodies[(t["x"], t["y"])], 9))
        gz = sum(t["gzipBytes"] for t in tiles)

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
        "tier": "builtin" if z in CN_BUILTIN_LEVELS else "onDemand",
        "deployedToAssets": z in CN_BUILTIN_LEVELS,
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
        "missingFile": "_missing.tsv",
        "defectPixels": len(defect_rows),
        "defectFile": "../_defects.tsv",
        "tiles": sorted(tiles, key=lambda t: (t["y"], t["x"])),
        "source": {
            "name": "Mapzen/TileZen Terrarium elevation tiles (AWS Open Data bucket elevation-tiles-prod)",
            "urlTemplate": tc.URL_TEMPLATE,
            "snapshotDirs": [p.name for p in cn_snapshot_dirs()],
        },
        "license": {"spdx": "PD/CC0-equivalent", "file": "LICENSE.txt"},
    }
    (level_asset / "_index.json").write_text(
        json.dumps(index, ensure_ascii=False, indent=1), encoding="utf-8")
    return index, tiles, missing, defect_rows


def cn_write_defects(defect_rows, missing_by_level):
    """根 _defects.tsv：recordType 口径；中国层越界像素 + 缺片逐条登记，去重排序。

    不改写源片；world / battle 各自层级的缺陷台账不动。
    """
    path = CN_ASSET_ROOT.parent / "_defects.tsv"
    header = ["recordType", "level", "x", "y", "pixelX", "pixelY", "r", "g", "b",
              "elevM", "lon_w", "lat_n", "lon_e", "lat_s", "reason"]
    existing = set()
    if path.exists():
        rows = list(csv.reader(path.open(encoding="utf-8"), delimiter="\t"))
        existing = {"\t".join(r) for r in rows[1:] if r}

    def mk(record_type, z, x, y, px, py, r, g, b, ev, bounds, reason):
        return "\t".join([record_type, str(z), str(x), str(y), str(px), str(py),
                           str(r), str(g), str(b), str(ev),
                           *[str(v) for v in bounds], reason])

    for z, x, y, px_, py_, r, g, b, ev, reason in defect_rows:
        bb = tc.tile_bounds(z, x, y)
        existing.add(mk("pixel_out_of_band", z, x, y, px_, py_, r, g, b, ev,
                        [round(bb[0], 5), round(bb[1], 5), round(bb[2], 5),
                         round(bb[3], 5)], reason))
    for z, missing in missing_by_level:
        for m in missing:
            existing.add(mk("tile_missing", z, m["x"], m["y"], "", "", "", "", "",
                            "", m["bounds"], m["reason"]))
    path.parent.mkdir(parents=True, exist_ok=True)
    with path.open("w", encoding="utf-8", newline="") as f:
        w = csv.writer(f, delimiter="\t")
        w.writerow(header)
        for line in sorted(existing):
            w.writerow(line.split("\t"))


def cn_write_missing(missing_by_level):
    """中国层缺片清单：level/x/y + 经纬边界 + reason，三要素齐全。"""
    path = CN_ASSET_ROOT / "_missing.tsv"
    path.parent.mkdir(parents=True, exist_ok=True)
    with path.open("w", encoding="utf-8", newline="") as f:
        w = csv.writer(f, delimiter="\t")
        w.writerow(["level", "x", "y", "lon_w", "lat_n", "lon_e", "lat_s", "reason"])
        for z, missing in missing_by_level:
            for m in missing:
                w.writerow([z, m["x"], m["y"], *m["bounds"], m["reason"]])


def cn_write_summary(level_indexes):
    """汇总级 _index.json：确定性序列化，不含生成时间戳，保证连跑两次字节不变。"""
    levels = {}
    for z, idx in level_indexes.items():
        levels[str(z)] = {
            "tier": idx["tier"],
            "deployedToAssets": idx["deployedToAssets"],
            "tileCount": idx["tileCount"],
            "plainBytes": idx["plainBytes"],
            "gzipBytes": idx["gzipBytes"],
            "missing": idx["missing"],
            "defectPixels": idx["defectPixels"],
        }
    summary = {
        "layer": "terrain-china",
        "schemaVersion": 1,
        "encoding": {
            "format": "terrarium",
            "formula": "elevation = R*256 + G + B/256 - 32768",
            "tileSize": tc.TILE_SIZE,
            "unit": "meter",
        },
        "coverage": CN_BBOX,
        "coverageNote": "全国 + 港澳台 + 海南 + 南海诸岛（南界 3.0°N 覆盖曾母暗沙）",
        "redlineMiB": 60.0,
        "builtinLevels": CN_BUILTIN_LEVELS,
        "onDemandLevels": [z for z in CN_LEVELS if z not in CN_BUILTIN_LEVELS],
        "levels": levels,
        "defectFile": "../_defects.tsv",
        "source": {
            "name": "Mapzen/TileZen Terrarium elevation tiles (AWS Open Data bucket elevation-tiles-prod)",
            "urlTemplate": tc.URL_TEMPLATE,
        },
        "license": {"spdx": "PD/CC0-equivalent", "file": "LICENSE.txt"},
    }
    (CN_ASSET_ROOT / "_index.json").write_text(
        json.dumps(summary, ensure_ascii=False, indent=1), encoding="utf-8")


def cn_check_level(z):
    """中国层结构校验：解码 / 尺寸 / sha-字节 / 索引一致性；返回 (problems,count,plain,missing,defects)。"""
    problems, defects = [], []
    level_asset = CN_ASSET_ROOT / f"z{z}"
    ip = level_asset / "_index.json"
    if not ip.exists():
        return [f"z{z}: 缺 _index.json"], 0, 0, 0, []
    index = json.loads(ip.read_text(encoding="utf-8"))

    required = set(tc.cn_tile_range(z))
    indexed = {(e["x"], e["y"]) for e in index["tiles"]}
    plain = 0
    bodies = []
    for e in index["tiles"]:
        body, _src = cn_locate_body(z, e["x"], e["y"])
        if body is None:
            problems.append(f"z{z}/{e['x']}/{e['y']}: 片缺失")
            continue
        plain += len(body)
        if len(body) != e["bytes"] or tc.sha256_bytes(body) != e["sha256"]:
            problems.append(f"z{z}/{e['x']}/{e['y']}: sha/字节与索引不符")
            continue
        bodies.append((e, body))
    # 解码 / 尺寸只做确定性抽样（种子固定，重跑同批）；逐片可解性在构建入库时已验。
    rng = random.Random(20261203 + z)
    sample = rng.sample(bodies, min(12, len(bodies)))
    for e, body in sample:
        try:
            w, h, _ch, _px = tc.decode_png(body)
        except Exception as ex:
            problems.append(f"z{z}/{e['x']}/{e['y']}: 解码失败 {ex}")
            continue
        if (w, h) != (tc.TILE_SIZE, tc.TILE_SIZE):
            problems.append(f"z{z}/{e['x']}/{e['y']}: 尺寸 {w}x{h} 非 256")
    for xy in required - indexed:
        problems.append(f"z{z}: 要求瓦片 {xy[0]}_{xy[1]} 未入索引")
    if plain != index["plainBytes"]:
        problems.append(f"z{z}: 索引明文字节 {index['plainBytes']} ≠ 实况 {plain}")
    return problems, len(index["tiles"]), plain, len(index.get("missing", [])), defects


# ----------------------------------------------------------------------------
# 主流程
# ----------------------------------------------------------------------------


def parse_levels(text):
    out = []
    for part in text.split(","):
        part = part.strip().lower()
        if part.startswith("z"):
            part = part[1:]
        out.append(int(part))
    return out


def main_china(args, offline):
    """R2 中国层 z7–z9 构建 / 校验分支（编码与 R1 world 同一 Terrarium 公式）。"""
    levels = parse_levels(args.levels) if args.levels else CN_LEVELS
    snap_root = CACHE_ROOT / f"terrarium-{DATE}" / "china"

    if args.check:
        all_problems, total_tiles, total_plain, total_missing = [], 0, 0, 0
        for z in levels:
            problems, count, plain, missing, defects = cn_check_level(z)
            all_problems += problems
            total_tiles += count
            total_plain += plain
            total_missing += missing
            print(f"z{z}: 瓦片 {count} / 缺口 {missing} / 明文 {plain} B / "
                  f"坏点 {len(defects)} / 问题 {len(problems)}")
            for p in problems:
                print("  - " + p)
        if all_problems:
            print(f"TERRAIN-CN: FAIL（{len(all_problems)} 项问题）")
            sys.exit(1)
        rng = f"z{levels[0]}-z{levels[-1]}"
        print(f"TERRAIN-CN: OK（级别 {rng} / 瓦片 {total_tiles} / 缺口 "
              f"{total_missing} / 明文字节 {total_plain}）")
        return

    level_indexes, all_missing, all_defects = {}, [], []
    for z in levels:
        index, _tiles, missing, defects = cn_build_level(z, offline, snap_root)
        level_indexes[z] = index
        all_missing.append((z, missing))
        all_defects += defects
        print(f"z{z} [{index['tier']}]: 瓦片 {index['tileCount']} / 缺口 {len(missing)} / "
              f"明文 {index['plainBytes']} B / gzip {index['gzipBytes']} B")

    # 汇总只覆盖本轮已构建级别；增量跑级不互相覆盖既有级别记录。
    cn_write_summary(level_indexes)
    cn_write_defects(all_defects, all_missing)
    cn_write_missing(all_missing)

    total_tiles = sum(i["tileCount"] for i in level_indexes.values())
    total_missing = sum(len(m) for _, m in all_missing)
    plain_total = sum(i["plainBytes"] for i in level_indexes.values())
    gz_total = sum(i["gzipBytes"] for i in level_indexes.values())
    builtin = [z for z in levels if z in CN_BUILTIN_LEVELS]
    ondemand = [z for z in levels if z not in CN_BUILTIN_LEVELS]
    print(f"TERRAIN-CN: OK（级别 z{levels[0]}-z{levels[-1]} / 瓦片 {total_tiles} / "
          f"缺口 {total_missing} / 明文 {plain_total} B / gzip {gz_total} B）")
    print(f"TERRAIN-CN: 分档 内置 z{builtin} / 按需下载 z{ondemand}")


def main():
    ap = argparse.ArgumentParser(description="地形底图 R1 世界层 / R2 中国层 构建校验")
    ap.add_argument("--region", choices=["world", "china"], default="world")
    ap.add_argument("--levels", default=None)
    ap.add_argument("--check", action="store_true", help="只校验，不写盘不联网")
    ap.add_argument("--offline", action="store_true", help="只用本地快照")
    ap.add_argument("--update", action="store_true", help="在线回源（默认行为）")
    args = ap.parse_args()

    offline = args.offline or os.environ.get("LEGADO_DATA_OFFLINE") == "1"

    # 快照目录按离线/在线解析：离线取 _cache/terrarium-* 最新一条，在线取当日目录。
    global SNAP_ROOT, DATE
    SNAP_ROOT, DATE = resolve_snapshot(offline)

    if args.region == "china":
        main_china(args, offline)
        return

    levels = parse_levels(args.levels) if args.levels else DEFAULT_LEVELS

    if args.check:
        all_problems, total_tiles, total_plain, total_missing = [], 0, 0, 0
        total_defects = 0
        for z in levels:
            problems, count, plain, missing, defects = check_level(z)
            all_problems += problems
            total_tiles += count
            total_plain += plain
            total_missing += missing
            total_defects += len(defects)
            print(f"z{z}: 瓦片 {count} / 缺口 {missing} / 明文 {plain} B / "
                  f"坏点 {len(defects)} / 问题 {len(problems)}")
            for p in problems:
                print("  - " + p)
        if all_problems:
            print(f"TERRAIN: FAIL（{len(all_problems)} 项问题）")
            sys.exit(1)
        rng = f"z{levels[0]}-z{levels[-1]}"
        print(f"TERRAIN: OK（级别 {rng} / 瓦片 {total_tiles} / 缺口 {total_missing} / 明文字节 {total_plain}）")
        if total_defects:
            print(f"TERRAIN: 坏点登记 {total_defects} 像素（见 _defects.tsv，源片未改写）")
        return

    SNAP_ROOT.mkdir(parents=True, exist_ok=True)
    with (SNAP_ROOT / "_manifest.tsv").open("w", encoding="utf-8", newline="") as f:
        csv.writer(f, delimiter="\t").writerow(["level", "x", "y", "bytes", "sha256"])
    (SNAP_ROOT / "LICENSE.txt").write_text(
        LICENSE_TEXT.replace("__DATE__", DATE), encoding="utf-8")
    (SNAP_ROOT / "SOURCES.md").write_text(
        "# Terrarium 快照来源登记\n\n"
        f"- 源：AWS Open Data `elevation-tiles-prod` Terrarium PNG\n"
        f"- URL 模板：{URL_TEMPLATE}\n"
        f"- 快照日期：{DATE}\n"
        "- 许可：见 LICENSE.txt（PD/CC0 等价口径；存疑说明见该文件）\n",
        encoding="utf-8")

    level_tiles, all_missing, all_defects = {}, [], []
    for z in levels:
        index, tiles, missing, defects = build_level(z, offline)
        level_tiles[z] = tiles
        all_missing.append((z, missing))
        all_defects.append((z, defects))
        print(f"z{z}: 瓦片 {index['tileCount']} / 缺口 {len(missing)} / "
              f"明文 {index['plainBytes']} B / gzip {index['gzipBytes']} B")

    write_missing_tsv(all_missing, SNAP_ROOT / MISSING_NAME)
    write_missing_tsv(all_missing, ASSET_ROOT / "_missing.tsv")
    write_defects_tsv(all_defects, SNAP_ROOT / "_defects.tsv")
    write_defects_tsv(all_defects, ASSET_ROOT / "_defects.tsv")

    sample = pick_samples(level_tiles)
    (ASSET_ROOT / "_sample.json").write_text(
        json.dumps(sample, ensure_ascii=False, indent=1), encoding="utf-8")

    publish_public(levels)

    total_tiles = sum(len(v) for v in level_tiles.values())
    total_missing = sum(len(m) for _, m in all_missing)
    total_plain = sum(i["plainBytes"] for i in
                      [json.loads((ASSET_ROOT / f"z{z}" / "_index.json")
                                  .read_text(encoding="utf-8")) for z in levels])
    rng = f"z{levels[0]}-z{levels[-1]}"
    print(f"TERRAIN: OK（级别 {rng} / 瓦片 {total_tiles} / 缺口 {total_missing} / 明文字节 {total_plain}）")


if __name__ == "__main__":
    main()
