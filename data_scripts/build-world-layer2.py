#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · 世界地名第二层装配：离线 ADM1 全量 + 重点国到村分片 + 世界古地名合并。

为什么独立成脚本
  第一层（build-world-geonames.py）只处理已落盘快照里的 ADM2+ 与 P 片；本脚本补三件
  规格要求的第二层产物，且严格只读离线快照 / 既有资产，不回写中国侧 ``shards/CN-*``：

  1. ``map/modern/world_adm1.tsv``
     全球 ADM1 离线全量，底料 ``_cache/geonames-<date>/admin1CodesASCII.txt``（GeoNames
     CC BY 4.0）。16 列与中国分片逐字对齐；``source=geonames``，``level=ADM1``，
     ``parent_code`` 为 ISO2 国家码，``code`` 用 GeoNames admin1 代码段（``CC.XX``）。
     底表本身不带坐标：能从在盘国家 zip / 既有旧表回填的回填，回填不到的坐标留空，
     不拿上级质心冒充下级点位。

  2. ``map/modern/world_shards/WW-<CC>.tsv`` + ``_index.tsv``
     在盘有效国家 zip 里切 P 级（feature class P）到村；索引记 cc/rows/bytes/sha256/
     bbox/volume。``_pending.tsv`` 登记时间盒内未取到的国家（cc/reason/triedUrls）。

  3. ``map/modern/world_places_merged.tsv``
     ``world_place.txt`` 301 条世界古地名 + ``map/campaigns/*.json`` 中 ``dir=world``
     战役的战场地名，按中文名归一去重。凑不满规格 500+ 时在报告明写差额，不编条目。

子命令（仓库根执行，纯标准库、幂等）
  python3 data_scripts/build-world-layer2.py adm1
  python3 data_scripts/build-world-layer2.py places
  python3 data_scripts/build-world-layer2.py assemble
  python3 data_scripts/build-world-layer2.py fetch --deadline 1500

口径纪律
  - 只放行 download.geonames.org；不碰 OSM/ODbL；不跑编译；不写 git。
  - 中国（CN）不在世界侧重复落片；既有 CN-* 分片只读表头对齐列序。
  - 单国失败重试 3 次（指数退避 2/4/8 秒），仍失败记 pending 继续下一国，不整单崩。
"""

from __future__ import annotations

import argparse
import datetime as _dt
import hashlib
import json
import os
import re
import sys
import time
import urllib.error
import urllib.request
import zipfile
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from world_common import (  # noqa: E402
    offline_geo_index, load_world_place_txt, load_en_gloss,
    find_book_line, norm_key, fmt5,
    SRC_GEONAMES, SRC_CLASSIC, SRC_COMMON,
)

ROOT = Path(__file__).resolve().parent.parent
CACHE_ROOT = ROOT / "data_scripts" / "_cache"
ASSETS = ROOT / "app" / "src" / "main" / "assets"
MODERN_DIR = ASSETS / "map" / "modern"
CN_SHARD_DIR = MODERN_DIR / "shards"
WORLD_SHARD_DIR = MODERN_DIR / "world_shards"
CAMPAIGN_DIR = ASSETS / "map" / "campaigns"
PLACE_TXT = ASSETS / "world_place.txt"

SOURCE_TAG = "geonames"
ALLOWED_HOST = "download.geonames.org"
BASE_URL = "https://download.geonames.org/export/dump/"
RETRY_ATTEMPTS = 3
HTTP_TIMEOUT = 90
CHUNK_BYTES = 1_000_000
# 中国侧（含港澳台）由既有 CN-* 分片覆盖，世界侧不重复落片。
EXCLUDE_CC = {"CN", "HK", "MO", "TW"}
# 非国家转储文件名（全球城市表等），不得当作 WW-<CC> 分片。
NON_COUNTRY_STEMS = {"CITIES5000", "NO-COUNTRY"}

# 重点 40 国优先序：文明古国与主线国家在前；时间盒到点即停，余下进 pending。
FOCUS_CC = [
    "IT", "GR", "EG", "TR", "IR", "IQ", "SY", "IL", "SA", "IN",
    "PK", "AF", "UZ", "KZ", "JP", "KR", "MN", "RU", "GB", "FR",
    "DE", "ES", "PT", "NL", "BE", "PL", "AT", "CH", "US", "CA",
    "MX", "BR", "AR", "PE", "CL", "MA", "DZ", "TN", "LY", "ET",
    "ZA",
]

ADM1_OUT = MODERN_DIR / "world_adm1.tsv"
PLACES_OUT = MODERN_DIR / "world_places_merged.tsv"
INDEX_OUT = WORLD_SHARD_DIR / "_index.tsv"
PENDING_OUT = WORLD_SHARD_DIR / "_pending.tsv"

PLACE_HEADER = ["name", "name_zh", "lon", "lat", "kind", "epoch",
                 "source", "confidence"]

# 域外古籍锚点种子表（S5）；与古都表共用，生成时实扫古籍回查行号。
ANCHOR_SEED = ROOT / "data_scripts" / "sources" / "world_classic_anchors.tsv"
# 每国人口大邑（PPL/PPLL ≥10 万）入表上限；行政首府（PPLC/PPLA/PPLA2/PPLG）全收，
# 上限只压人口聚落，避免一国小地名刷屏。
PER_CAP_POP = 8
# 规格下限：世界地名合并层条数门槛（规格口径 500+，本单实测目标 ≥520）。
PLACES_MIN = 520


def iso_now() -> str:
    return _dt.datetime.now().astimezone().isoformat(timespec="seconds")


def latest_stage() -> Path:
    """只认 ``geonames-YYYYMMDD`` 纯日期阶段；``geonames-cn-*`` 是中国侧快照，不混入。"""
    cands = sorted(p for p in CACHE_ROOT.glob("geonames-*")
                   if p.is_dir() and re.fullmatch(r"geonames-\d{8}", p.name))
    if not cands:
        print("[layer2] 未找到 geonames-YYYYMMDD 离线快照", file=sys.stderr)
        sys.exit(2)
    return cands[-1]


def read_cn_header() -> list[str]:
    """从既有中国分片读表头；世界侧列序逐字对齐，读不到硬失败不臆造。"""
    cn = sorted(CN_SHARD_DIR.glob("CN-*.tsv"))
    if not cn:
        print("[layer2] 中国分片目录为空，无法对齐列序", file=sys.stderr)
        sys.exit(2)
    first = cn[0].read_text(encoding="utf-8").splitlines()[0]
    if not first.startswith("#"):
        print(f"[layer2] 中国分片表头缺 # 前缀：{cn[0]}", file=sys.stderr)
        sys.exit(2)
    return first[1:].lstrip().split("\t")


def valid_coord(lat: str, lng: str) -> tuple[float, float] | None:
    try:
        la, lo = float(lat), float(lng)
    except ValueError:
        return None
    if -90 <= la <= 90 and -180 <= lo <= 180:
        return la, lo
    return None


def read_dump(zip_path: Path) -> list[list[str]]:
    """解包一国 txt；zip 损坏 / 缺成员返回空表（失败国已在 pending 登记）。"""
    try:
        with zipfile.ZipFile(zip_path) as zf:
            members = [n for n in zf.namelist()
                       if n.lower().endswith(".txt")
                       and not n.lower().startswith("readme")]
            if not members:
                return []
            text = zf.read(members[0]).decode("utf-8", errors="replace")
    except (zipfile.BadZipFile, OSError, KeyError):
        return []
    rows: list[list[str]] = []
    for ln in text.splitlines():
        if ln.strip():
            f = ln.split("\t")
            if len(f) >= 19:
                rows.append(f)
    return rows


def valid_zip(path: Path) -> bool:
    try:
        with zipfile.ZipFile(path) as zf:
            return zf.testzip() is None
    except (zipfile.BadZipFile, OSError):
        return False


# --------------------------------------------------------------------------- #
# 1. ADM1 离线全量
# --------------------------------------------------------------------------- #

def adm1_coord_map(stage: Path) -> dict[str, tuple[float, float]]:
    """geonameId -> (lng, lat)：先从在盘国家 zip 的 ADM1 行取，再用既有旧表兜底。"""
    coord: dict[str, tuple[float, float]] = {}
    for zp in stage.glob("*.zip"):
        if not valid_zip(zp):
            continue
        for f in read_dump(zp):
            if f[6] == "A" and f[7] == "ADM1":
                c = valid_coord(f[4], f[5])
                if c:
                    coord[f[0]] = (c[1], c[0])
    # 既有 world_adm.tsv（旧口径 10 列）里的 ADM1 坐标作离线兜底，不重复造数。
    legacy = MODERN_DIR / "world_adm.tsv"
    if legacy.is_file():
        for ln in legacy.read_text(encoding="utf-8").splitlines()[1:]:
            f = ln.split("\t")
            if len(f) >= 9 and f[9] == "ADM1":
                c = valid_coord(f[2], f[3])
                if c and f[8] not in coord:
                    coord[f[8]] = (c[1], c[0])
    return coord


def build_adm1(stage: Path) -> dict[str, object]:
    header = read_cn_header()
    coord = adm1_coord_map(stage)
    src = stage / "admin1CodesASCII.txt"
    if not src.is_file():
        print(f"[layer2] 缺 ADM1 底表：{src}", file=sys.stderr)
        sys.exit(2)

    rows: list[dict[str, str]] = []
    missing_coord: list[str] = []
    seen: set[str] = set()
    for ln in src.read_text(encoding="utf-8").splitlines():
        if not ln.strip():
            continue
        code_full, name, ascii_name, gid = ln.split("\t")
        cc, a1 = code_full.split(".", 1)
        if gid in seen:  # 底表实测无重复；防御性去重，不静默合并同名行。
            continue
        seen.add(gid)
        coord_s = ""
        coord_src = ""
        coord_conf = ""
        if gid in coord:
            lng, lat = coord[gid]
            coord_s = "%.6f,%.6f" % (lng, lat)
            coord_src = SOURCE_TAG
            coord_conf = "high"
        else:
            missing_coord.append(code_full)
        alias = ascii_name.strip() if ascii_name.strip() != name.strip() else ""
        row = {
            "code": code_full, "name": name.strip(), "type": "点",
            "coord": coord_s, "tier": "2", "start": "", "end": "",
            "aliases": alias, "source": SOURCE_TAG, "confidence": "medium",
            "level": "ADM1", "parent_code": cc, "minZoom": "3",
            "featured": "0", "coordSource": coord_src,
            "coordConfidence": coord_conf,
        }
        rows.append(row)

    rows.sort(key=lambda r: r["code"])
    lines = ["# " + "\t".join(header)]
    for r in rows:
        lines.append("\t".join(r[h] for h in header))
    ADM1_OUT.write_text("\n".join(lines) + "\n", encoding="utf-8")
    return {"rows": len(rows), "missing_coord": len(missing_coord),
            "missing_sample": missing_coord[:10]}


# --------------------------------------------------------------------------- #
# 3. 世界古地名合并
# --------------------------------------------------------------------------- #

def kind_from_note(note: str) -> str:
    if "都城" in note:
        return "capital"
    if "城邦" in note:
        return "city_state"
    if "圣城" in note:
        return "holy_city"
    if "战场" in note:
        return "battlefield"
    return "settlement"


def norm_zh(name: str) -> str:
    """去括号注记与空白，作为去重键；不做音译归一（避免错并）。"""
    return re.sub(r"[（(].*?[)）]", "", name).strip()


# 行政等级筛选：只收首都(PPLC)、一级行政区首府(PPLA)、重要聚落(PPLG)；
# PPLA2 及以下是区/县级驻地，粒度太细，不入合并层（分片里仍可按 zoom 查）。
ADMIN_CODES = {"PPLC", "PPLA", "PPLG"}
POP_CODES = {"PPL", "PPLL"}


def _coord_key(lon: float, lat: float) -> str:
    """坐标去重键：四舍五入到 0.01°，防止同一城址在多底表重复落行。"""
    return "%.2f,%.2f" % (round(lon, 2), round(lat, 2))


def _seed_anchors() -> list[dict[str, str]]:
    """S5：域外古籍锚点种子；token 必须能在已入库古籍内回查到行号，否则作废。"""
    anchors: list[dict[str, str]] = []
    if not ANCHOR_SEED.is_file():
        return anchors
    for ln in ANCHOR_SEED.read_text(encoding="utf-8").splitlines():
        if not ln.strip() or ln.startswith("#"):
            continue
        f = ln.split("\t")
        if len(f) < 8:
            continue
        classic, modern, _country, lon_s, lat_s, _csrc, book, _note = f[:8]
        try:
            lon, lat = float(lon_s), float(lat_s)
        except ValueError:
            continue
        if not (-90 <= lat <= 90 and -180 <= lon <= 180):
            continue
        line = find_book_line(book, classic)
        if line == 0:
            # 古籍内查不到译名：锚点不成立，不凭印象补坐标。
            continue
        anchors.append({
            "name": modern, "name_zh": modern,
            "lon": fmt5(lon), "lat": fmt5(lat),
            "kind": "settlement", "epoch": "",
            "source": f"{SRC_CLASSIC}:{book}", "confidence": "medium",
            "book": book, "line": str(line), "classic": classic,
        })
    return anchors


def build_places(stage: Path | None = None, write: bool = True) -> dict[str, object]:
    """合并世界地名：S1 旧古地名 + S2 世界战役 + S3 离线 geonames 重要聚落 +
    S4 ADM1 行政中心 + S5 域外古籍锚点。返回统计；``write=False`` 只在内存装配（供 --check）。"""
    merged: dict[str, dict[str, str]] = {}
    dup = 0
    zh_keys: set[str] = set()
    name_keys: set[str] = set()
    coord_keys: set[str] = set()
    stats = {"txt": 0, "campaign": 0, "geonames_zip": 0,
             "geonames_adm1": 0, "classic": 0, "dup": 0}

    def add(row: dict[str, str], zh: str, name: str, lon: float, lat: float) -> bool:
        nonlocal dup
        zk = norm_key(zh)
        nk = norm_key(name)
        ck = _coord_key(lon, lat)
        if zk in zh_keys or nk in name_keys or ck in coord_keys:
            dup += 1
            return False
        zh_keys.add(zk); name_keys.add(nk); coord_keys.add(ck)
        merged[zk or nk] = row
        return True

    # S1 world_place.txt：地名 纬度 经度 区域 说明（注意原表 lat 在前、lon 在后）。
    for ln in PLACE_TXT.read_text(encoding="utf-8").splitlines():
        if not ln.strip() or ln.startswith("#"):
            continue
        f = ln.split("\t")
        if len(f) < 5:
            continue
        name, lat_s, lon_s, _region, note = f[0].strip(), f[1].strip(), f[2].strip(), f[3], f[4]
        c = valid_coord(lat_s, lon_s)
        if not c:
            continue
        la, lo = c
        row = {
            "name": name, "name_zh": name,
            "lon": fmt5(lo), "lat": fmt5(la),
            "kind": kind_from_note(note), "epoch": "",
            "source": "world_place.txt", "confidence": "medium",
        }
        if add(row, name, name, lo, la):
            stats["txt"] += 1

    # S2 campaigns/*.json 中 dir=world 的战役：centerName 取地名，center=[lon, lat]。
    for jp in sorted(CAMPAIGN_DIR.glob("*.json")):
        try:
            d = json.loads(jp.read_text(encoding="utf-8"))
        except (json.JSONDecodeError, OSError):
            continue
        if d.get("dir") != "world":
            continue
        tf = d.get("terrainFocus") or {}
        cn_name = tf.get("centerName") or ""
        center = tf.get("center") or []
        name = norm_zh(cn_name)
        if not name or len(center) != 2:
            continue
        try:
            lo, la = float(center[0]), float(center[1])
        except ValueError:
            continue
        if not (-90 <= la <= 90 and -180 <= lo <= 180):
            continue
        row = {
            "name": name, "name_zh": name,
            "lon": fmt5(lo), "lat": fmt5(la),
            "kind": "battlefield", "epoch": str(d.get("era") or ""),
            "source": f"campaign:{d.get('id', jp.stem)}",
            "confidence": str(d.get("confidence") or "medium"),
        }
        if add(row, name, name, lo, la):
            stats["campaign"] += 1

    # S3 离线 geonames 快照：行政首府全收；人口大邑每国取前 PER_CAP_POP。
    gloss = load_en_gloss()
    if stage is None:
        stage = latest_stage()
    for zp in sorted(stage.glob("*.zip")):
        if not re.fullmatch(r"[A-Z]{2}.zip", zp.name):
            continue
        cc = zp.stem.upper()
        if cc in EXCLUDE_CC:
            continue
        admin: list[tuple[str, float, float, str, int]] = []
        pop: list[tuple[str, float, float, str, int]] = []
        for f in read_dump(zp):
            if f[6] != "P":
                continue
            c = valid_coord(f[4], f[5])
            if c is None:
                continue
            la, lo = c
            code, pop_s = f[7], f[14]
            population = int(pop_s) if pop_s.isdigit() else 0
            item = (f[1].strip(), lo, la, code, population)
            if code in ADMIN_CODES:
                admin.append(item)
            elif code in POP_CODES and population >= 100_000:
                pop.append(item)
        pop.sort(key=lambda r: (-r[4], r[0]))
        for name, lo, la, code, _p in admin + pop[:PER_CAP_POP]:
            zh = gloss.get(norm_key(name), name)
            row = {
                "name": name, "name_zh": zh,
                "lon": fmt5(lo), "lat": fmt5(la),
                "kind": "settlement", "epoch": "",
                "source": f"{SRC_GEONAMES}:zip:{cc}",
                "confidence": "high" if code in ADMIN_CODES else "medium",
            }
            if add(row, zh, name, lo, la):
                stats["geonames_zip"] += 1

    # S4 world_adm1.tsv 带坐标的行政中心（离线兜底，不拿上级质心冒充）。
    # 中国侧（含港澳台）由既有 CN-* 分片覆盖，世界侧不重复落片。
    adm1 = MODERN_DIR / "world_adm1.tsv"
    if adm1.is_file():
        for ln in adm1.read_text(encoding="utf-8").splitlines()[1:]:
            f = ln.split("\t")
            if len(f) < 12 or not f[3]:
                continue
            if f[11].strip() in EXCLUDE_CC:
                continue
            coord = f[3].split(",")
            if len(coord) != 2:
                continue
            c = valid_coord(coord[1], coord[0])
            if c is None:
                continue
            la, lo = c
            name = f[1].strip()
            row = {
                "name": name, "name_zh": gloss.get(norm_key(name), name),
                "lon": fmt5(lo), "lat": fmt5(la),
                "kind": "settlement", "epoch": "",
                "source": f"{SRC_GEONAMES}:adm1", "confidence": "medium",
            }
            if add(row, name, name, lo, la):
                stats["geonames_adm1"] += 1

    # S5 域外古籍锚点（行号实扫回源，查不到的种子已在 _seed_anchors 剔除）。
    for a in _seed_anchors():
        lo, la = float(a["lon"]), float(a["lat"])
        row = {k: a[k] for k in PLACE_HEADER}
        if add(row, a["name_zh"], a["name"], lo, la):
            stats["classic"] += 1

    rows = sorted(merged.values(), key=lambda r: (r["name_zh"], r["name"]))
    lines = ["# " + "\t".join(PLACE_HEADER)]
    for r in rows:
        lines.append("\t".join(r[h] for h in PLACE_HEADER))
    text = "\n".join(lines) + "\n"
    if write:
        PLACES_OUT.write_text(text, encoding="utf-8")

    missing = sum(1 for r in rows if not r["lon"] or not r["lat"])
    return {"total": len(rows), "rows": rows, "text": text,
            "missing_coord": missing, "dup": dup, **stats}


# --------------------------------------------------------------------------- #
# 2. 在盘快照 -> P 级分片 + 索引
# --------------------------------------------------------------------------- #

def assemble_shards(stage: Path) -> dict[str, object]:
    header = read_cn_header()
    WORLD_SHARD_DIR.mkdir(parents=True, exist_ok=True)
    zips = sorted(p for p in stage.glob("*.zip") if p.is_file())

    # 父级只挂 admin1/admin2 两级：转储行缺 elevation 时列会左移，admin4/admin5 槽位
    # 不可靠，不拿深级代码段做键；查不到父级留空，不拿本国末位 ADM1 顶替。
    adm1_index: dict[tuple[str, str], str] = {}
    adm2_index: dict[tuple[str, str, str], str] = {}
    p_rows: dict[str, list[dict]] = {}
    for zp in zips:
        cc = zp.stem.upper()
        if (cc in EXCLUDE_CC or cc in NON_COUNTRY_STEMS
                or not re.fullmatch(r"[A-Z]{2}", cc) or not valid_zip(zp)):
            continue
        for f in read_dump(zp):
            fclass, fcode = f[6], f[7]
            c = valid_coord(f[4], f[5])
            if c is None:
                continue
            la, lo = c
            if fclass == "A" and fcode in {"ADM1", "ADM2"}:
                a1, a2 = f[10], f[11]
                if fcode == "ADM1":
                    adm1_index[(cc, a1)] = f[0]
                else:
                    adm2_index[(cc, a1, a2)] = f[0]
            elif fclass == "P":
                p_rows.setdefault(cc, []).append({
                    "gid": f[0], "name": f[1].strip(), "lat": la, "lng": lo,
                    "f": f,
                })

    index_rows: list[dict[str, str]] = []
    total_p = 0
    for cc, plist in sorted(p_rows.items()):
        plist.sort(key=lambda x: int(x["gid"]) if x["gid"].isdigit() else 0)
        out_path = WORLD_SHARD_DIR / f"WW-{cc}.tsv"
        bbox = [180.0, 90.0, -180.0, -90.0]
        lines = ["# " + "\t".join(header)]
        for p in plist:
            f = p["f"]
            a1, a2 = f[10], f[11]
            parent_gid = adm2_index.get((cc, a1, a2)) or adm1_index.get((cc, a1))
            parent_code = parent_gid or ""
            row = {
                "code": p["gid"], "name": p["name"], "type": "点",
                "coord": "%.6f,%.6f" % (p["lng"], p["lat"]), "tier": "2",
                "start": "", "end": "", "aliases": "",
                "source": SOURCE_TAG, "confidence": "medium", "level": "P",
                "parent_code": parent_code, "minZoom": "11", "featured": "0",
                "coordSource": SOURCE_TAG, "coordConfidence": "high",
            }
            lines.append("\t".join(row[h] for h in header))
            bbox[0] = min(bbox[0], p["lng"]); bbox[1] = min(bbox[1], p["lat"])
            bbox[2] = max(bbox[2], p["lng"]); bbox[3] = max(bbox[3], p["lat"])
        text = "\n".join(lines) + "\n"
        out_path.write_text(text, encoding="utf-8")
        bbox_s = "%.6f,%.6f,%.6f,%.6f" % tuple(bbox) if plist else ""
        index_rows.append({
            "cc": cc, "rows": str(len(plist)), "bytes": str(out_path.stat().st_size),
            "sha256": hashlib.sha256(text.encode("utf-8")).hexdigest(),
            "bbox": bbox_s, "volume": "vol-01", "path": out_path,
        })
        total_p += len(plist)

    with INDEX_OUT.open("w", encoding="utf-8", newline="") as f:
        f.write("cc\trows\tbytes\tsha256\tbbox\tvolume\n")
        for r in sorted(index_rows, key=lambda x: x["cc"]):
            f.write("\t".join([r["cc"], r["rows"], r["bytes"], r["sha256"],
                               r["bbox"], r["volume"]]) + "\n")
    return {"shards": len(index_rows), "p_rows": total_p}


# --------------------------------------------------------------------------- #
# 2b. 重点国回源（3 次指数退避；失败 / 超时入 pending）
# --------------------------------------------------------------------------- #

def check_host_allowed(url: str) -> None:
    m = re.match(r"^https://([^/]+)/", url)
    if not m or m.group(1).lower() != ALLOWED_HOST:
        raise ValueError(f"域名不在放行清单内，拒绝联网：{url}")


def _http_get(url: str, range_spec: str | None) -> tuple[bytes, dict]:
    headers = {"User-Agent": "luowen-data-builder/1.0 (offline gazetteer snapshot)"}
    if range_spec:
        headers["Range"] = range_spec
    req = urllib.request.Request(url, headers=headers)
    with urllib.request.urlopen(req, timeout=HTTP_TIMEOUT) as resp:
        return resp.read(), dict(resp.headers)


def _head_length(url: str) -> int | None:
    try:
        check_host_allowed(url)
        req = urllib.request.Request(url, method="HEAD")
        with urllib.request.urlopen(req, timeout=HTTP_TIMEOUT) as resp:
            cl = resp.headers.get("Content-Length")
            return int(cl) if cl else None
    except (urllib.error.URLError, ValueError, OSError):
        return None


def download_zip(cc: str, dest: Path) -> None:
    """Range 分片逐片取并本地拼回；成功后 zipfile.testzip 校验。抛异常由上层重试。"""
    url = BASE_URL + f"{cc}.zip"
    check_host_allowed(url)
    part = dest.with_suffix(".part")
    if dest.is_file() and valid_zip(dest):
        return

    total = _head_length(url)
    have = part.stat().st_size if part.is_file() else 0
    if total is not None and have >= total:
        have = 0
        part.unlink(missing_ok=True)

    buf = part.open("ab") if have else part.open("wb")
    try:
        start = have
        while total is None or start < total:
            end = min(start + CHUNK_BYTES - 1, total - 1) if total else start + CHUNK_BYTES - 1
            body, headers = _http_get(url, f"bytes={start}-{end}")
            if total is None:
                m = re.search(r"/(\d+)$", headers.get("Content-Range") or "")
                if m:
                    total = int(m.group(1))
            if not body:
                raise OSError(f"空分片 @{start}")
            buf.write(body)
            buf.flush()
            start += len(body)
            if total is not None and start >= total:
                break
        buf.close()
        part.replace(dest)
        if not valid_zip(dest):
            raise zipfile.BadZipFile("zip testzip 校验失败")
    except Exception:
        buf.close()
        raise


def fetch_focus(stage: Path, deadline: float) -> dict[str, object]:
    pending: list[dict[str, str]] = []
    done: list[str] = []
    stage.mkdir(parents=True, exist_ok=True)
    started = time.monotonic()

    for cc in FOCUS_CC:
        if time.monotonic() - started > deadline:
            pending.append({"cc": cc, "reason": "bandwidth",
                            "triedUrls": BASE_URL + f"{cc}.zip"})
            continue
        dest = stage / f"{cc}.zip"
        if dest.is_file() and valid_zip(dest):
            done.append(cc)
            continue
        url = BASE_URL + f"{cc}.zip"
        last_err = ""
        for attempt in range(1, RETRY_ATTEMPTS + 1):
            try:
                download_zip(cc, dest)
                break
            except Exception as e:  # 单国失败不崩：退避后重试 / 记 pending。
                last_err = f"{type(e).__name__}: {e}"
                if attempt < RETRY_ATTEMPTS:
                    time.sleep(2 ** attempt)
        else:
            pending.append({"cc": cc, "reason": "bandwidth",
                            "triedUrls": url})
            print(f"[layer2] FAIL {cc}（{last_err}）", file=sys.stderr)
            continue
        done.append(cc)

    with PENDING_OUT.open("w", encoding="utf-8", newline="") as f:
        f.write("cc\treason\ttriedUrls\n")
        for r in pending:
            f.write("\t".join([r["cc"], r["reason"], r["triedUrls"]]) + "\n")
    return {"done": len(done), "done_cc": done, "pending": len(pending),
            "pending_cc": [r["cc"] for r in pending]}


def _source_tally(rows: list[dict[str, str]]) -> dict[str, int]:
    """坐标来源分级计数：geonames / 古籍锚点 / 常识（common-knowledge）。"""
    tally = {SRC_GEONAMES: 0, SRC_CLASSIC: 0, SRC_COMMON: 0}
    for r in rows:
        if r["source"].startswith(SRC_GEONAMES):
            tally[SRC_GEONAMES] += 1
        elif r["source"].startswith(SRC_CLASSIC):
            tally[SRC_CLASSIC] += 1
        else:
            tally[SRC_COMMON] += 1
    return tally


def check_places() -> int:
    """只读校验：现算结果与磁盘产物逐字节比对；缺坐标必须 0；条数达下限。"""
    res = build_places(write=False)
    problems: list[str] = []
    if PLACES_OUT.is_file():
        disk = PLACES_OUT.read_text(encoding="utf-8")
        if disk != res["text"]:
            problems.append("磁盘产物与现算结果字节不一致（需先跑 places 装配）")
    else:
        problems.append("产物缺失：world_places_merged.tsv")
    if res["missing_coord"] != 0:
        problems.append(f"缺坐标 {res['missing_coord']} 条")
    if res["total"] < PLACES_MIN:
        problems.append(f"条数 {res['total']} < 下限 {PLACES_MIN}")
    tally = _source_tally(res["rows"])
    if problems:
        for p in problems:
            print("  ✗ " + p)
        print("WORLD-PLACES: CHECK FAIL")
        return 1
    print("WORLD-PLACES: CHECK PASS（条数 %d / 缺坐标 0 / geonames %d / 古籍锚点 %d / 常识 %d）"
          % (res["total"], tally[SRC_GEONAMES], tally[SRC_CLASSIC], tally[SRC_COMMON]))
    return 0


def main() -> int:
    ap = argparse.ArgumentParser(description="世界地名第二层装配")
    ap.add_argument("cmd", nargs="?", choices=["adm1", "places", "assemble", "fetch"])
    ap.add_argument("--date", help="快照目录日期 YYYYMMDD（默认字典序最新）")
    ap.add_argument("--deadline", type=float, default=1500,
                    help="fetch 子命令时间盒（秒），到点余下国家记 pending")
    ap.add_argument("--check", action="store_true",
                    help="只读校验地名合并产物（不写盘）")
    args = ap.parse_args()

    if args.check:
        return check_places()

    if not args.cmd:
        ap.print_help()
        return 2

    stage = (CACHE_ROOT / f"geonames-{args.date}") if args.date else latest_stage()
    if not stage.is_dir():
        print(f"[layer2] 快照目录不存在：{stage}", file=sys.stderr)
        return 2

    if args.cmd == "adm1":
        res = build_adm1(stage)
        print(f"[layer2] ADM1 行 {res['rows']}；缺坐标 {res['missing_coord']}")
    elif args.cmd == "places":
        res = build_places(stage)
        tally = _source_tally(res["rows"])
        print(f"[layer2] 地名合并 {res['total']}（旧古地名 {res['txt']} / 战役 {res['campaign']} / "
              f"geonames 聚落 {res['geonames_zip']} / ADM1 中心 {res['geonames_adm1']} / "
              f"古籍锚点 {res['classic']} / 去重 {res['dup']}）；缺坐标 {res['missing_coord']}；"
              f"来源分级 geonames {tally[SRC_GEONAMES]} / 古籍锚点 {tally[SRC_CLASSIC]} / 常识 {tally[SRC_COMMON]}")
    elif args.cmd == "assemble":
        res = assemble_shards(stage)
        print(f"[layer2] 分片 {res['shards']} 片 / P 行 {res['p_rows']}")
    else:
        res = fetch_focus(stage, args.deadline)
        print(f"[layer2] 就位 {res['done']} 国；pending {res['pending']} 国")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
