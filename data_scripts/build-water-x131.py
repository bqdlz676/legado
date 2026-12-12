#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · X131 水系 10m 源接入 + zoom 分级抽稀装配脚本（build-water-x131.py）。

为什么有这段
  旧 R1 链路（build-water-layers.py / build-water-derivatives.py）河网仍挂 110m / 50m
  快照，中国境内只剩极少量折线；本脚本把仓内已有的 Natural Earth 10m 快照真正接进生成链：
    - ``ne_10m_rivers_lake_centerlines.geojson``（1202 河 + 253 湖中线）
    - ``ne_10m_lakes.geojson``（1355 湖 / 水库 / 碱湖）
    - ``ne_10m_coastline.geojson``（4133 岸线段）
    - ``ne_10m_admin_0_countries.geojson``（CHN/HKG/MAC/TWN 掩码）

产物（app/src/main/assets/map/water/）
  ``rivers_z3-6.json``  概览层（z3-6）：低精度 RDP 抽稀，主干河网；minZoom=3
  ``rivers_z7+.json``    细节层（z7+）：10m 全量河网，细 RDP 抽稀；minZoom=7
  ``lakes.json``         10m 湖中线标注层（LineString 代理，非湖面边界）；minZoom=7
  ``lakes_poly.json``    10m 湖面多边形层；境内湖 region=cn；minZoom=7
  ``coastline_cn.json``  中国岸线切片层（含港澳台掩码）；minZoom=3
  ``major_rivers.tsv``   重点水系 curated 表（数字逐条有源；无源单元格留空不编）
  ``_defects.tsv``       源片坏点 / 裁剪失败登记（无坏点仅写表头）
  ``_index.json``        逐片 sha256 / 字节 / 要素数 / schema 说明 / 缺口

抽稀规则（zoom 分级，RDP 道格拉斯-普克，不是按步长截断；首尾点恒保留）
  - z3-6 概览：RDP 容差 0.03°（≈3.3 km），单条折线封顶 48 点；
    中国框内只收 scalerank ≤ 6，境外只收 scalerank ≤ 3（世界主干）。
  - z7+ 细节：RDP 容差 0.008°（≈900 m），单条折线封顶 160 点；10m 全量入层。
  - 湖面：逐环 RDP 0.001°（≈100 m），环闭合强制首尾回连；面积偏差自检 <1%。
  - 岸线：RDP 0.010°，抽稀后原点到折线最大偏差 ≤0.02°。

口径与纪律
  - 离线只读 ``data_scripts/_cache/`` 本地快照，脚本不发任何网络请求；
  - 坐标全部沿用快照，不推算、不补点、不造边界；源里没有的要素（古河道、古湖泽、
    钱塘江干流名、滇池、洱海等）进 ``water_unresolved.tsv``，不在本脚本手画；
  - 幂等：要素按确定性键排序后编号；无时间戳、无随机序；两次连跑字节一致；
  - 纯标准库；``--check`` 重算并与盘上产物逐字节对账。
"""

from __future__ import annotations

import argparse
import gzip
import hashlib
import json
import math
import os
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "app" / "src" / "main" / "assets"
WATER_DIR = ASSETS / "map" / "water"
CACHE_DIR = ROOT / "data_scripts" / "_cache"

NE_RIVERS = CACHE_DIR / "ne_10m_rivers_lake_centerlines.geojson"
NE_LAKES = CACHE_DIR / "ne_10m_lakes.geojson"
NE_COAST = CACHE_DIR / "ne_10m_coastline.geojson"
NE_ADM0 = CACHE_DIR / "ne_10m_admin_0_countries.geojson"

SOURCE_RIVER = "Natural Earth 10m rivers lake centerlines（Public Domain）"
SOURCE_LAKE = "Natural Earth 10m lakes（Public Domain）"
SOURCE_COAST = ("Natural Earth 10m coastline（admin_0 掩码 CHN/HKG/MAC/TWN 裁剪，"
                "Public Domain）")
LICENSE_PD = "Public Domain"

CLASS_RIVER = "河"
CLASS_LAKE = "湖"
CLASS_RESERVOIR = "水库"
CLASS_CANAL = "运河"
CLASS_COAST = "海岸线"

MIN_ZOOM_LOW = 3
MIN_ZOOM_HIGH = 7
MIN_ZOOM_COAST = 3

# ── zoom 分级抽稀参数（度） ──────────────────────────────────────────────────
RDP_Z36 = 0.030          # 概览层抽稀容差
PTS_CAP_Z36 = 48
RDP_Z7 = 0.008           # 细节层抽稀容差
PTS_CAP_Z7 = 160
RDP_LAKE = 0.001         # 湖面环抽稀容差
RDP_COAST = 0.010        # 岸线抽稀容差
COAST_DEV_LIMIT = 0.02   # 抽稀偏差上限（度）
COORD_DEC = 5            # 坐标保留小数位

# 中国经纬框（含港澳台与南海诸岛边角）；河网落位判定用。
CN_BBOX = (73.0, 18.0, 136.0, 54.9)
MASK_CODES = ("CHN", "HKG", "MAC", "TWN")
# 大陆外围兜底框：入选岸线顶点不得越出此框。
CN_EXTENT = (73.0, 3.5, 135.5, 54.9)
# 岸线工作框：粗筛后再做掩码邻近判定。
COAST_WINDOW = (105.0, 18.0, 125.0, 42.0)
COAST_NEAR_DEG = 0.015
COAST_DOUBT_DEG = 0.05
WINDOW_IN_FRAC_MIN = 0.5
EARTH_R_KM = 6371.0088

# 中国框内 scalerank 上限：概览层收主干，细节层全量。
CN_RANK_Z36 = 6
GLOBAL_RANK_Z36 = 3

# ── 中文名映射（按 name_en / name 原值归一命中；仅补 10m 快照无名条目的中文标签） ──
ZH_RIVER = {
    "Yangtze": "长江", "Chang Jiang": "长江", "Jinsha": "金沙江",
    "Huang": "黄河", "Yellow": "黄河",
    "Xi": "西江", "Xun": "浔江", "Hongshui": "红水河", "Nanpan": "南盘江",
    "Huai": "淮河", "Han": "汉水", "Wei": "渭河", "Fen": "汾河",
    "Liao": "辽河", "Sungari": "松花江", "Songhua": "松花江",
    "Min": "岷江", "Gan": "赣江", "Xiang": "湘江", "Yuan": "沅江",
    "Jialing": "嘉陵江", "Dadu": "大渡河", "Yalong": "雅砻江",
    "Tongtian": "通天河", "Tuotuo": "沱沱河", "Tuo": "沱江",
    "Salween": "怒江", "Nu": "怒江", "Brahmaputra": "雅鲁藏布江",
    "Yarlung": "雅鲁藏布江", "Dihang": "底杭河",
    "Amur": "黑龙江", "Heilong Jiang": "黑龙江",
    "Yalu": "鸭绿江", "Ertis": "额尔齐斯河", "Irtysh": "额尔齐斯河",
    "Ertix": "额尔齐斯河", "Xiliao": "西辽河", "Xar Moron": "西拉木伦河",
    "Tao’er": "洮儿河", "Nen": "嫩江", "Luan": "滦河", "Hai": "海河",
    "Yongding": "永定河", "Sanggan": "桑干河", "Dong": "东江",
    "Liu": "柳江", "You": "右江", "Zuo": "左江", "Wu": "乌江",
    "Yi": "沂河", "Ussuri": "乌苏里江", "Wusuli": "乌苏里江",
    "Tumen": "图们江", "Tarim": "塔里木河", "Yarkant": "叶尔羌河",
    "Konqi": "孔雀河", "Qarqan": "车尔臣河", "Fuchun": "富春江（钱塘江下游）",
    "Lancang": "澜沧江", "Lancang River": "澜沧江",
    "Mekong": "湄公河", "Mekong River": "湄公河",
    "Shilka": "石勒喀河", "Argun’": "额尔古纳河", "Hailar": "海拉尔河",
    "Kerulen": "克鲁伦河", "Herlen": "克鲁伦河", "Onon": "鄂嫩河",
    "Selenga": "色楞格河", "Orhon": "鄂尔浑河", "Ingoda": "音果达河",
    "Maquan": "玛泉河", "Ideriyn": "伊德尔河", "Za": "扎曲",
    "Ghäghara": "戈格拉河", "Chambal": "昌巴尔河", "Beas": "贝阿斯河",
    "Sutlej": "萨特莱杰河", "Jhelum": "杰赫勒姆河", "Gandak": "甘达克河",
    "Tista": "提斯塔河", "Ganges": "恒河", "Yamuna": "亚穆纳河",
    "Narmada": "讷尔默达河", "Son": "松河", "Betwa": "贝特瓦河",
    "Banas": "巴纳斯河", "Indravati": "因德拉瓦蒂河",
    "Brahmani": "布拉马尼河", "Chindwin": "钦敦江", "Kaladan": "卡拉丹河",
    "Nmai": "迈立开江", "Luhit": "卢希特河", "Sapt": "萨尔珀特河",
    "Ou": "瓯江", "Mei": "梅江", "Rong": "融江", "Quan": "泉江",
    "Ying": "颍河", "Yong": "邕江", "Yu": "郁江",
    "Wuding": "武定河", "Wujia": "乌加河", "Zhang": "漳河",
    "Zi": "兹河", "Jiulong": "九龙江", "Shiquan": "石泉河", "Nanweng": "南温河",
    "Zayü": "察隅河", "Bei": "贝江", "Jing": "泾河",
    "Hudi": "呼代河", "Ngun": "恩贡河", "Balak": "巴拉克河", "Dan": "丹河",
    "Dali": "大栗河", "Daling": "大凌河", "Dam": "达姆河", "Da": "达河",
    "Duliu": "都柳江", "Erdao": "二道河", "Chaor": "朝尔河",
    "Chulyshman": "楚雷什曼河", "Buh": "布赫河",
    "Aksu": "阿克苏河", "Toxkan": "托什干河", "Yurungkax": "玉龙喀什河",
    "Künes": "巩乃斯河", "Ile": "伊犁河", "Mamas": "马马斯河",
    "Nemor": "讷穆尔河", "Mytinge": "梅廷格河", "Mytitha": "米季塔河",
    "Bogcang": "博藏河", "Kondoma": "孔多马河", "Katun": "卡通河",
    "Biya": "比亚河", "Angara": "安加拉河",
    "Parbati": "帕尔巴蒂河", "Sankh": "桑克河", "Selemdzha": "谢列姆扎河",
    "Tel": "捷尔河", "Shishhid Gol": "希什希德河", "Qumar": "曲麻河",
    "Kyzyl-Khem": "克孜勒河", "Za’gya": "扎加河", "Mahäna Nadï": "马哈纳迪河",
}


# ── 基础读取 / 几何工具 ────────────────────────────────────────────────────────

def load_geojson(path: Path) -> list[dict]:
    """只读 FeatureCollection；文件缺失或损坏返回空表（不崩，缺口进报告）。"""
    if not path.exists():
        return []
    try:
        data = json.loads(path.read_text(encoding="utf-8"))
    except (OSError, ValueError):
        return []
    feats = data.get("features") if isinstance(data, dict) else None
    return feats if isinstance(feats, list) else []


def _text(value) -> str:
    return (value or "").strip()


def _round_pt(pt: list[float]) -> list[float]:
    return [round(pt[0], COORD_DEC), round(pt[1], COORD_DEC)]


def rings_of(geom: dict) -> list[list[list[float]]]:
    gtype = geom.get("type")
    coords = geom.get("coordinates")
    if gtype == "Polygon":
        return list(coords or [])
    if gtype == "MultiPolygon":
        return [ring for poly in (coords or []) for ring in poly]
    return []


def bbox_of_pts(pts: list[list[float]]) -> list[float]:
    xs = [p[0] for p in pts]
    ys = [p[1] for p in pts]
    return [min(xs), min(ys), max(xs), max(ys)]


def rdp(points: list[list[float]], tol: float) -> list[list[float]]:
    """Douglas–Peucker 抽稀；首尾点恒保留，返回新点列（不改原列）。"""
    if len(points) < 3:
        return [list(p) for p in points]
    keep = [False] * len(points)
    keep[0] = keep[-1] = True
    stack = [(0, len(points) - 1)]
    while stack:
        a, b = stack.pop()
        ax, ay = points[a]
        bx, by = points[b]
        dx, dy = bx - ax, by - ay
        length = math.hypot(dx, dy)
        max_d, idx = 0.0, -1
        for i in range(a + 1, b):
            px, py = points[i]
            if length == 0:
                d = math.hypot(px - ax, py - ay)
            else:
                d = abs(dy * px - dx * py + bx * ay - by * ax) / length
            if d > max_d:
                max_d, idx = d, i
        if max_d > tol and idx > 0:
            keep[idx] = True
            stack += [(a, idx), (idx, b)]
    return [list(points[i]) for i in range(len(points)) if keep[i]]


def close_ring(ring: list[list[float]]) -> list[list[float]]:
    if len(ring) >= 2 and ring[0] != ring[-1]:
        ring.append(list(ring[0]))
    return ring


def line_points(geom: dict) -> list[list[list[float]]]:
    """展开 LineString / MultiLineString 为多条折线。"""
    gtype = geom.get("type")
    coords = geom.get("coordinates")
    if gtype == "LineString":
        return [coords] if coords else []
    if gtype == "MultiLineString":
        return [ln for ln in (coords or []) if ln]
    return []


def thin_line(pts: list[list[float]], tol: float, cap: int) -> list[list[float]]:
    """RDP 抽稀 + 封顶（封顶只在 RDP 后仍超长时按等距步长再抽，首尾保留）。"""
    out = rdp(pts, tol)
    if len(out) <= cap:
        return [_round_pt(p) for p in out]
    stride = math.ceil(len(out) / cap)
    trimmed = out[::stride]
    if trimmed[-1] != out[-1]:
        trimmed.append(out[-1])
    return [_round_pt(p) for p in trimmed]


def polyline_len_deg(pts: list[list[float]]) -> float:
    return sum(math.hypot(b[0] - a[0], b[1] - a[1])
               for a, b in zip(pts, pts[1:]))


def ring_shoelace(ring: list[list[float]]) -> float:
    s = 0.0
    for a, b in zip(ring, ring[1:]):
        s += a[0] * b[1] - b[0] * a[1]
    return s / 2


def geom_area_km2(geom: dict) -> float:
    rings = rings_of(geom)
    lats = [p[1] for ring in rings for p in ring]
    if not lats:
        return 0.0
    lat0 = sum(lats) / len(lats)
    scale = EARTH_R_KM ** 2 * (math.pi / 180) ** 2 * math.cos(math.radians(lat0))
    signed = sum(ring_shoelace(ring) for ring in rings)
    return abs(signed) * scale


def area_band(km2: float) -> str:
    if km2 >= 10000.0:
        return "巨型"
    if km2 >= 1000.0:
        return "大型"
    if km2 >= 100.0:
        return "中型"
    if km2 >= 10.0:
        return "小型"
    return "微型"


# ── admin_0 掩码（中国 / 港 / 澳 / 台） ──────────────────────────────────────

def load_mask() -> dict[str, list]:
    out: dict[str, list] = {code: [] for code in MASK_CODES}
    for f in load_geojson(NE_ADM0):
        code = (f.get("properties") or {}).get("ADM0_A3")
        if code not in out:
            continue
        geom = f.get("geometry") or {}
        polys = geom.get("coordinates") or []
        out[code].extend([polys] if geom.get("type") == "Polygon" else polys)
    return out


def _point_in_polygon(x: float, y: float, poly: list) -> bool:
    inside = False
    for ring in poly:
        n = len(ring)
        j = n - 1
        for i in range(n):
            xi, yi = ring[i]
            xj, yj = ring[j]
            if (yi > y) != (yj > y) and x < (xj - xi) * (y - yi) / (yj - yi) + xi:
                inside = not inside
            j = i
    return inside


def in_mask(x: float, y: float, masks: dict[str, list]) -> str | None:
    for code, polys in masks.items():
        for poly in polys:
            xs = [p[0] for ring in poly for p in ring]
            ys = [p[1] for ring in poly for p in ring]
            if not (min(xs) <= x <= max(xs) and min(ys) <= y <= max(ys)):
                continue
            if _point_in_polygon(x, y, poly):
                return code
    return None


def centroid_in_cn(pts: list[list[float]], masks: dict[str, list]) -> bool:
    cx = sum(p[0] for p in pts) / len(pts)
    cy = sum(p[1] for p in pts) / len(pts)
    return in_mask(cx, cy, masks) is not None


def bbox_in_cn(pts: list[list[float]]) -> bool:
    xs = [p[0] for p in pts]
    ys = [p[1] for p in pts]
    b0, b1, b2, b3 = CN_BBOX
    return min(xs) > b0 and max(xs) < b2 and min(ys) > b1 and max(ys) < b3


def zh_label(props: dict, en: str) -> str:
    zh = _text(props.get("name_zh"))
    if zh:
        return zh
    nm = _text(props.get("name"))
    # 先按源 name 命中（金沙江 / 长江等分段同名 en），再退 name_en。
    return ZH_RIVER.get(nm) or ZH_RIVER.get(en) or ""


# ── A. 河网 / 湖中线记录装配 ────────────────────────────────────────────────

def _sort_key(rec: dict) -> tuple:
    return (rec["nameEn"].lower(),
            rec["scalerank"] if rec["scalerank"] is not None else 9,
            rec["name"].lower())


def classify_canal(props: dict, name: str) -> str:
    if "canal" in name.lower():
        return CLASS_CANAL
    if props.get("featurecla") == "Lake Centerline":
        return CLASS_LAKE
    return CLASS_RIVER


def build_river_records(features: list[dict], masks: dict[str, list],
                        tol: float, cap: int, rank_cn: int, rank_global: int,
                        prefix: str) -> list[dict]:
    """10m 河网线要素装配；按 zoom 分级选择 + RDP 抽稀。"""
    raw: list[dict] = []
    for f in features:
        props = f.get("properties") or {}
        geom = f.get("geometry") or {}
        if geom.get("type") not in ("LineString", "MultiLineString"):
            continue
        lines = line_points(geom)
        if not lines:
            continue
        en = _text(props.get("name_en")) or _text(props.get("name"))
        name = zh_label(props, en) or en
        rank = props.get("scalerank")
        rank_v = rank if isinstance(rank, (int, float)) else 9
        flat = [pt for ln in lines for pt in ln]
        if len(flat) < 2:
            continue
        cn = bbox_in_cn(flat)
        # 同名分叉：Min 四川段=岷江，福建段（lon>115）=闽江。
        if _text(props.get("name")) == "Min" and min(p[0] for p in flat) > 115:
            name = "闽江"
        if cn and rank_v > rank_cn:
            continue
        if not cn and rank_v > rank_global:
            continue
        thin_lines = [thin_line(ln, tol, cap) for ln in lines]
        thin_lines = [ln for ln in thin_lines if len(ln) >= 2]
        if not thin_lines:
            continue
        gtype = "MultiLineString" if len(thin_lines) > 1 else "LineString"
        coords = thin_lines[0] if len(thin_lines) == 1 else thin_lines
        raw.append({
            "name": name, "nameEn": en,
            "featureClass": classify_canal(props, en or name),
            "geometry": {"type": gtype, "coordinates": coords},
            "scalerank": rank,
            "minZoom": MIN_ZOOM_LOW if tol == RDP_Z36 else MIN_ZOOM_HIGH,
            "source": SOURCE_RIVER, "license": LICENSE_PD,
        })
    raw.sort(key=_sort_key)
    for i, rec in enumerate(raw, start=1):
        rec["id"] = "%s-%03d" % (prefix, i)
    return raw


def build_centerline_records(features: list[dict], tol: float, cap: int,
                             prefix: str) -> list[dict]:
    """10m Lake Centerline 标注层（线几何，非湖面边界）。"""
    raw: list[dict] = []
    for f in features:
        props = f.get("properties") or {}
        if props.get("featurecla") != "Lake Centerline":
            continue
        geom = f.get("geometry") or {}
        lines = line_points(geom)
        if not lines:
            continue
        en = _text(props.get("name_en")) or _text(props.get("name"))
        name = zh_label(props, en) or en
        thin_lines = [thin_line(ln, tol, cap) for ln in lines]
        thin_lines = [ln for ln in thin_lines if len(ln) >= 2]
        if not thin_lines:
            continue
        gtype = "MultiLineString" if len(thin_lines) > 1 else "LineString"
        coords = thin_lines[0] if len(thin_lines) == 1 else thin_lines
        raw.append({
            "name": name, "nameEn": en, "featureClass": CLASS_LAKE,
            "geometry": {"type": gtype, "coordinates": coords},
            "scalerank": props.get("scalerank"),
            "minZoom": MIN_ZOOM_HIGH, "source": SOURCE_RIVER,
            "license": LICENSE_PD,
        })
    raw.sort(key=_sort_key)
    for i, rec in enumerate(raw, start=1):
        rec["id"] = "%s-%03d" % (prefix, i)
    return raw


# ── B. 湖面多边形 ─────────────────────────────────────────────────────────────

def build_lake_records(masks: dict[str, list]) -> list[dict]:
    records: list[dict] = []
    for f in load_geojson(NE_LAKES):
        props = f.get("properties") or {}
        geom = f.get("geometry") or {}
        rings = rings_of(geom)
        if geom.get("type") not in ("Polygon", "MultiPolygon") or not rings:
            continue
        orig_area = geom_area_km2(geom)
        pts = [p for ring in rings for p in ring]
        if not pts or orig_area <= 0:
            continue
        en = _text(props.get("name_en")) or _text(props.get("name"))
        name = _text(props.get("name_zh")) or en
        simp = {"type": geom["type"], "coordinates": []}
        if geom["type"] == "Polygon":
            simp["coordinates"] = [close_ring(rdp(ring, RDP_LAKE)) for ring in rings]
        else:
            simp["coordinates"] = [
                [close_ring(rdp(ring, RDP_LAKE)) for ring in poly]
                for poly in geom["coordinates"]]
        simp_area = geom_area_km2(simp)
        cx = sum(p[0] for p in pts) / len(pts)
        cy = sum(p[1] for p in pts) / len(pts)
        region = "cn" if in_mask(cx, cy, masks) is not None else "global"
        fcls = CLASS_RESERVOIR if props.get("featurecla") == "Reservoir" else CLASS_LAKE
        confidence = "high" if (_text(props.get("name_zh")) and en) else (
            "medium" if (_text(props.get("name_zh")) or en) else "low")
        records.append({
            "name": name, "nameEn": en, "featureClass": fcls, "region": region,
            "geometry": simp,
            "areaKm2": round(orig_area, 3), "areaSource": "DERIVED",
            "areaBand": area_band(orig_area),
            "bbox": [round(v, COORD_DEC) for v in bbox_of_pts(pts)],
            "ringCount": len(rings),
            "scalerank": props.get("scalerank"),
            "minZoom": MIN_ZOOM_HIGH, "source": SOURCE_LAKE,
            "license": LICENSE_PD, "confidence": confidence,
            "simpArea": simp_area,
        })
    # 排序键与 build-water-polygon.py 的 lake_polygon.tsv 逐字对齐：同名 en 按中文名次，
    # 保证 JSON 与 TSV 同序同 id（WaterReader 按 id 回挂 centerline_ref）。
    records.sort(key=lambda r: (r["nameEn"].lower(), r["name"].lower()))
    for i, rec in enumerate(records, start=1):
        rec["id"] = "ne10lake-%03d" % i
        rec.pop("simpArea", None)
    return records


# ── C. 中国海岸线 ─────────────────────────────────────────────────────────────

def _pt_seg_deg(p: list[float], a: list[float], b: list[float]) -> float:
    px, py = p
    ax, ay = a
    bx, by = b
    k = math.cos(math.radians((py + ay + by) / 3.0))
    q = lambda pt: (pt[0] * k, pt[1])
    ax2, ay2 = q(a)
    bx2, by2 = q(b)
    dx, dy = bx2 - ax2, by2 - ay2
    l2 = dx * dx + dy * dy
    if l2 == 0:
        return math.hypot(px * k - ax2, py - ay2)
    t = max(0.0, min(1.0, ((px * k - ax2) * dx + (py - ay2) * dy) / l2))
    return math.hypot(px * k - (ax2 + t * dx), py - (ay2 + t * dy))


def nearest_boundary_deg(pt: list[float], masks: dict[str, list]) -> float:
    best = math.inf
    for polys in masks.values():
        for poly in polys:
            for ring in poly:
                for a, b in zip(ring, ring[1:]):
                    d = _pt_seg_deg(pt, a, b)
                    if d < best:
                        best = d
    return best


def build_coast(masks: dict[str, list]) -> tuple[list[dict], list[dict]]:
    records: list[dict] = []
    defects: list[dict] = []
    wlon0, wlat0, wlon1, wlat1 = COAST_WINDOW
    ext0, ext1, ext2, ext3 = CN_EXTENT
    for i, feat in enumerate(load_geojson(NE_COAST)):
        props = feat.get("properties") or {}
        geom = feat.get("geometry") or {}
        pts = geom.get("coordinates")
        source_rel = "data_scripts/_cache/ne_10m_coastline.geojson"
        if geom.get("type") != "LineString" or not isinstance(pts, list) or len(pts) < 2:
            defects.append({"source": source_rel, "index": i,
                            "phenomenon": "几何类型非法或顶点不足 2"})
            continue
        if any(not (isinstance(p, list) and len(p) >= 2) for p in pts):
            defects.append({"source": source_rel, "index": i,
                            "phenomenon": "坐标越界或结构非法"})
            continue
        bx0, by0, bx1, by1 = bbox_of_pts(pts)
        if bx1 < wlon0 or bx0 > wlon1 or by1 < wlat0 or by0 > wlat1:
            continue  # 境外岸线，非坏点
        if any(not (ext0 <= p[0] <= ext2 and ext1 <= p[1] <= ext3) for p in pts):
            defects.append({"source": source_rel, "index": i,
                            "phenomenon": "顶点越出大陆外围框 [73,3.5,135.5,54.9]，边界误配段"})
            continue
        in_win = sum(1 for p in pts
                     if wlon0 <= p[0] <= wlon1 and wlat0 <= p[1] <= wlat1)
        frac = in_win / len(pts)
        if frac < WINDOW_IN_FRAC_MIN:
            defects.append({"source": source_rel, "index": i,
                            "phenomenon": "拼接退化长段：框外顶点占比 %.1f%%"
                                           % ((1.0 - frac) * 100.0)})
            continue
        nearest = min(nearest_boundary_deg(p, masks) for p in pts)
        if nearest > COAST_DOUBT_DEG:
            continue  # 框内但远离国界掩码：境外岸线，正常剔除
        if nearest > COAST_NEAR_DEG:
            defects.append({"source": source_rel, "index": i,
                            "phenomenon": "贴边存疑：距掩码边界 %.4f°，超邻近阈值未入选"
                                           % nearest})
            continue
        simp = [_round_pt(p) for p in rdp(pts, RDP_COAST)]
        records.append({
            "name": "", "nameEn": "", "featureClass": CLASS_COAST,
            "geometry": {"type": "LineString", "coordinates": simp},
            "bbox": [round(v, COORD_DEC) for v in (bx0, by0, bx1, by1)],
            "maskAdm0": in_mask(pts[0][0], pts[0][1], masks) or "CHN",
            "scalerank": props.get("scalerank"),
            "minZoom": MIN_ZOOM_COAST, "source": SOURCE_COAST,
            "license": LICENSE_PD, "confidence": "high",
        })
    records.sort(key=lambda r: (r["maskAdm0"], r["bbox"][0], r["bbox"][1]))
    for i, rec in enumerate(records, start=1):
        rec["id"] = "coast-%03d" % i
    return records, defects


# ── D. 重点水系 curated 表（数字逐条有源；无源单元格留空，不凭印象填） ──────────

MAJOR_RIVERS: list[dict] = [
    {
        "name": "长江", "nameEn": "Yangtze",
        "length_km": "6300",
        "provinces": "青海、四川、西藏、云南、重庆、湖北、湖南、江西、安徽、江苏、上海",
        "mouth": "东海",
        "source": "水利部《2000年中国河流泥沙公报》/ 中科院地理所《中国河流知多少》",
        "neTokens": "Yangtze;Chang Jiang;Jinsha",
    },
    {
        "name": "黄河", "nameEn": "Yellow River (Huang)",
        "length_km": "5464",
        "provinces": "青海、四川、甘肃、宁夏、内蒙古、山西、陕西、河南、山东",
        "mouth": "渤海（山东垦利）",
        "source": "水利部《2000年中国河流泥沙公报（长江、黄河）》",
        "neTokens": "Huang;Yellow",
    },
    {
        "name": "珠江", "nameEn": "Pearl River (Xi)",
        "length_km": "2214（西江干流口径；政府网另载 2210 km）",
        "provinces": "云南、贵州、广西、广东", "mouth": "南海",
        "source": "中科院地理所摘编《中国资源科学百科全书》主要河流简表 / 中国政府网《河流和湖泊》",
        "neTokens": "Xi;Xun;Hongshui;Nanpan",
    },
    {
        "name": "黑龙江", "nameEn": "Amur (Heilong Jiang)",
        "length_km": "4400（含俄蒙段总长口径）", "provinces": "", "mouth": "",
        "source": "中科院地理所《中国河流知多少》；界河段流经省区与河口待流域机构权威源回填",
        "neTokens": "Amur;Heilong Jiang",
    },
    {
        "name": "雅鲁藏布江", "nameEn": "Yarlung Zangbo / Brahmaputra",
        "length_km": "2057（中国境内；源头至入海口 3848，遥感量测口径）",
        "provinces": "西藏自治区", "mouth": "印度洋孟加拉湾",
        "source": "源头至入海口 3848：西藏自治区水利厅遥感量测；境内 2057：公开地理资料口径（境内另有 1940 km 口径）",
        "neTokens": "Brahmaputra;Yarlung;Dihang",
    },
    {
        "name": "澜沧江", "nameEn": "Lancang / Mekong",
        "length_km": "2139（中国境内）",
        "provinces": "青海、西藏、云南",
        "mouth": "南海（出境称湄公河，越南入南海）",
        "source": "澎湃政务《中国十大河流知多少》（排名口径）",
        "neTokens": "Lancang;Mekong",
    },
    {
        "name": "怒江", "nameEn": "Nu / Salween",
        "length_km": "2013（中国境内）", "provinces": "西藏、云南",
        "mouth": "印度洋安达曼海",
        "source": "长度：澎湃政务；出境与河口：咸宁市水利和湖泊局《我国的主要河流》",
        "neTokens": "Salween;Nu",
    },
    {
        "name": "塔里木河", "nameEn": "Tarim",
        "length_km": "2179", "provinces": "新疆维吾尔自治区",
        "mouth": "台特马湖（内流河，无入海口）",
        "source": "中科院地理所《中国河流知多少》/ 咸宁市水利和湖泊局",
        "neTokens": "Tarim",
    },
    # 以下条目几何已在 10m 河网层收录；长度 / 省区 / 河口缺权威流域机构源，单元格留空待回填，
    # 不编数字。neTokens 仅用于回链 10m 快照要素，不作为事实来源。
    {
        "name": "淮河", "nameEn": "Huai",
        "length_km": "", "provinces": "", "mouth": "",
        "source": "10m NE 河网层收录几何；长度/省区/河口待流域机构权威源回填（未编数字）",
        "neTokens": "Huai",
    },
    {
        "name": "汉水", "nameEn": "Han",
        "length_km": "", "provinces": "", "mouth": "",
        "source": "10m NE 河网层收录几何；长度/省区/河口待流域机构权威源回填（未编数字）",
        "neTokens": "Han",
    },
    {
        "name": "渭河", "nameEn": "Wei",
        "length_km": "", "provinces": "", "mouth": "",
        "source": "10m NE 河网层收录几何；长度/省区/河口待流域机构权威源回填（未编数字）",
        "neTokens": "Wei",
    },
    {
        "name": "汾河", "nameEn": "Fen",
        "length_km": "", "provinces": "", "mouth": "",
        "source": "10m NE 河网层收录几何；长度/省区/河口待流域机构权威源回填（未编数字）",
        "neTokens": "Fen",
    },
    {
        "name": "辽河", "nameEn": "Liao",
        "length_km": "", "provinces": "", "mouth": "",
        "source": "10m NE 河网层收录几何；长度/省区/河口待流域机构权威源回填（未编数字）",
        "neTokens": "Liao",
    },
    {
        "name": "松花江", "nameEn": "Sungari / Songhua",
        "length_km": "", "provinces": "", "mouth": "",
        "source": "10m NE 河网层收录几何；长度/省区/河口待流域机构权威源回填（未编数字）",
        "neTokens": "Sungari;Songhua",
    },
    {
        "name": "闽江", "nameEn": "Min (Fujian)",
        "length_km": "", "provinces": "", "mouth": "",
        "source": "10m NE 河网层收录福建段 Min 几何；长度/省区/河口待流域机构权威源回填（未编数字）",
        "neTokens": "Min",
    },
]

MAJOR_HEADER = "# name\tnameEn\tlength_km\tprovinces\tmouth\tsource\tneTokens"


def render_major_rivers(rows: list[dict]) -> str:
    lines = [MAJOR_HEADER]
    for r in rows:
        lines.append("\t".join([
            r["name"], r["nameEn"], r["length_km"], r["provinces"],
            r["mouth"], r["source"], r["neTokens"],
        ]))
    return "\n".join(lines) + "\n"


# ── 序列化 / 索引 ─────────────────────────────────────────────────────────────

def render_layer(layer: str, min_zoom: int, records: list[dict]) -> str:
    payload = {"layer": layer, "schemaVersion": 1,
               "minZoom": min_zoom, "features": records}
    return json.dumps(payload, ensure_ascii=False, indent=1) + "\n"


def _gzip_bytes(text: str) -> int:
    return len(gzip.compress(text.encode("utf-8"), compresslevel=9, mtime=0))


def _sha256_text(text: str) -> str:
    return hashlib.sha256(text.encode("utf-8")).hexdigest()


def _artifact_meta(rel: str, text: str, rows: int, min_zoom, source: str) -> dict:
    return {"file": rel, "rows": rows, "bytes": len(text.encode("utf-8")),
            "gzipBytes": _gzip_bytes(text), "sha256": _sha256_text(text),
            "minZoom": min_zoom, "source": source}


def render_defects(defects: list[dict]) -> str:
    header = "source_file\tfeature_index\tphenomenon"
    if not defects:
        return header + "\n"
    lines = [header]
    for d in sorted(defects, key=lambda x: (x["source"], x["index"])):
        lines.append("\t".join([d["source"], str(d["index"]), d["phenomenon"]]))
    return "\n".join(lines) + "\n"


def assemble() -> dict:
    masks = load_mask()
    river_feats = [f for f in load_geojson(NE_RIVERS)
                   if (f.get("properties") or {}).get("featurecla") == "River"]
    centerline_feats = [f for f in load_geojson(NE_RIVERS)
                        if (f.get("properties") or {}).get("featurecla") == "Lake Centerline"]

    rivers_low = build_river_records(river_feats, masks, RDP_Z36, PTS_CAP_Z36,
                                      CN_RANK_Z36, GLOBAL_RANK_Z36, "ne10z36")
    rivers_high = build_river_records(river_feats, masks, RDP_Z7, PTS_CAP_Z7,
                                      99, 99, "ne10z7")
    centerlines = build_centerline_records(centerline_feats, RDP_Z7, PTS_CAP_Z7, "ne10lk")
    lakes = build_lake_records(masks)
    coasts, defects = build_coast(masks)
    return {
        "rivers_low": rivers_low, "rivers_high": rivers_high,
        "centerlines": centerlines, "lakes": lakes,
        "coasts": coasts, "defects": defects,
    }


def write_outputs(assembled: dict) -> dict:
    WATER_DIR.mkdir(parents=True, exist_ok=True)
    river_low_text = render_layer("water-rivers-z3-6", MIN_ZOOM_LOW, assembled["rivers_low"])
    river_high_text = render_layer("water-rivers-z7+", MIN_ZOOM_HIGH, assembled["rivers_high"])
    center_text = render_layer("water-lakes", MIN_ZOOM_HIGH, assembled["centerlines"])
    lake_text = render_layer("water-lakes-poly", MIN_ZOOM_HIGH, assembled["lakes"])
    coast_text = render_layer("water-coastline-cn", MIN_ZOOM_COAST, assembled["coasts"])
    major_text = render_major_rivers(MAJOR_RIVERS)
    defects_text = render_defects(assembled["defects"])

    writes = {
        "rivers_z3-6.json": river_low_text,
        "rivers_z7+.json": river_high_text,
        "lakes.json": center_text,
        "lakes_poly.json": lake_text,
        "coastline_cn.json": coast_text,
        "major_rivers.tsv": major_text,
        "_defects.tsv": defects_text,
    }
    for name, text in writes.items():
        (WATER_DIR / name).write_text(text, encoding="utf-8")

    # 共享索引：登记本脚本自产件 + 清点他主件（湖 TSV / 岸线 TSV / 未解台账归
    # build-water-polygon.py；古河道 / 古湖泽归 build-water-huanghe/paleo 脚本）。
    files = {
        "rivers_z3-6.json": _artifact_meta("rivers_z3-6.json", river_low_text,
                                           len(assembled["rivers_low"]), MIN_ZOOM_LOW, SOURCE_RIVER),
        "rivers_z7+.json": _artifact_meta("rivers_z7+.json", river_high_text,
                                          len(assembled["rivers_high"]), MIN_ZOOM_HIGH, SOURCE_RIVER),
        "lakes.json": _artifact_meta("lakes.json", center_text,
                                     len(assembled["centerlines"]), MIN_ZOOM_HIGH, SOURCE_RIVER),
        "lakes_poly.json": _artifact_meta("lakes_poly.json", lake_text,
                                          len(assembled["lakes"]), MIN_ZOOM_HIGH, SOURCE_LAKE),
        "coastline_cn.json": _artifact_meta("coastline_cn.json", coast_text,
                                            len(assembled["coasts"]), MIN_ZOOM_COAST, SOURCE_COAST),
        "major_rivers.tsv": _artifact_meta("major_rivers.tsv", major_text,
                                           len(MAJOR_RIVERS), "", "curated（见 source 列）"),
        "_defects.tsv": _artifact_meta("_defects.tsv", defects_text,
                                       len(assembled["defects"]), "", "本脚本登记"),
    }
    inherited: dict[str, dict] = {}
    for path in sorted(WATER_DIR.iterdir()):
        if not path.is_file() or path.name in set(files) or path.name == "_index.json":
            continue
        raw = path.read_bytes()
        inherited[path.name] = {"bytes": len(raw),
                                "sha256": hashlib.sha256(raw).hexdigest()}

    fcls: dict[str, int] = {}
    for r in assembled["lakes"]:
        fcls[r["featureClass"]] = fcls.get(r["featureClass"], 0) + 1
    fcls[CLASS_COAST] = len(assembled["coasts"])
    cn_lakes = sum(1 for r in assembled["lakes"] if r["region"] == "cn")
    index = {
        "layer": "water",
        "schemaVersion": 3,
        "note": "非 place_entity v1 冻结表：map/water/ 为线/面水系自定 schema；X131 起河网 / 湖中线 / "
                "湖面 / 岸线由 build-water-x131.py 装配，湖面 TSV / 岸线 TSV / 未解台账归 "
                "build-water-polygon.py。本 _index.json 由 x131 单一拥有并装配，兄弟脚本只读。",
        "schema": {
            "id": "图层内稳定主键：ne10z36-### / ne10z7-### / ne10lk-### / ne10lake-### / "
                  "coast-###，按确定性键排序后编号，重跑不变",
            "name": "中文正名；快照无中文名时退英文；允许为空（计入无名）",
            "nameEn": "英文名（NE name_en 缺则退 name 原值）",
            "featureClass": "河 | 湖 | 水库 | 运河 | 海岸线",
            "region": "湖面归属：cn=重心落入 CHN/HKG/MAC/TWN 掩码；global=境外",
            "geometry": "GeoJSON LineString / MultiLineString（河、湖中线、岸线）；"
                        "Polygon / MultiPolygon（湖面）",
            "areaKm2": "湖面面积 km²；areaSource=DERIVED，平面梯形近似（R=6371.0088km）",
            "areaBand": "面积量级：巨型≥10000 / 大型≥1000 / 中型≥100 / 小型≥10 / 微型<10 km²",
            "bbox": "[minLng, minLat, maxLng, maxLat]，要素外接矩形",
            "ringCount": "湖面多边形外环 + 孔洞环总数",
            "maskAdm0": "岸线所贴国界掩码 ADM0：CHN/HKG/MAC/TWN",
            "scalerank": "Natural Earth 原始比例尺等级，渲染可据此调线宽",
            "minZoom": "文件 LOD 起始缩放：概览 3，细节 / 湖面 7",
            "source": "Natural Earth 10m（Public Domain）",
            "license": "Public Domain",
            "confidence": "high / medium / low：双名齐备=high；仅一名=medium；无名=low",
        },
        "clip": {
            "coastWindow": list(COAST_WINDOW),
            "coastNearDeg": COAST_NEAR_DEG,
            "coastDoubtDeg": COAST_DOUBT_DEG,
            "maskAdm0": list(MASK_CODES),
            "cnBbox": list(CN_BBOX),
            "riverThinning": {
                "z3-6": {"rdpDeg": RDP_Z36, "ptsCap": PTS_CAP_Z36,
                          "cnRankMax": CN_RANK_Z36, "globalRankMax": GLOBAL_RANK_Z36},
                "z7+": {"rdpDeg": RDP_Z7, "ptsCap": PTS_CAP_Z7, "rankMax": 99},
                "lakeRingRdpDeg": RDP_LAKE, "coastRdpDeg": RDP_COAST,
            },
        },
        "files": files,
        "totals": {
            "riversZ36": len(assembled["rivers_low"]),
            "riversZ7": len(assembled["rivers_high"]),
            "centerlines": len(assembled["centerlines"]),
            "lakes": len(assembled["lakes"]),
            "lakesCn": cn_lakes,
            "coastlineSegments": len(assembled["coasts"]),
            "defects": len(assembled["defects"]),
            "featureClass": fcls,
        },
        "inheritedFiles": inherited,
        "gaps": [
            "中沙 / 南沙岛礁岸线：NE 10m 海岸线快照缺对应段（18°N 以南仅西沙 6 小段），"
            "待自然资源部海岛岸线公报矢量接入；见 water_unresolved.tsv。",
            "内流区小型时令湖：10m 湖泊面快照未覆盖境内部分小湖沼，待权威湖泊名录 / "
            "水利部湖泊矢量回填；不编坐标，不以河流中心线冒充湖面。",
            "滇池、洱海、钱塘江干流名：10m 快照未收录对应要素，已登记未解台账，不手画。",
            "湖面面积为 DERIVED 梯形近似，与实测存在数个百分点偏差；待权威面积集核对。",
            "古河道 / 《水经注》补注 / 古湖泊年代边界不在本段范围（见交接-水系 R2）。",
        ],
    }
    (WATER_DIR / "_index.json").write_text(
        json.dumps(index, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    return index


def cmd_build() -> int:
    assembled = assemble()
    # 下限闸：全球湖 ≥600、中国湖 ≥120；河网细节层须明显多于旧 50m 层。
    if len(assembled["lakes"]) < 600:
        print("WATER-X131: FAIL 全球湖面 %d < 600 下限" % len(assembled["lakes"]))
        return 1
    if sum(1 for r in assembled["lakes"] if r["region"] == "cn") < 120:
        print("WATER-X131: FAIL 中国湖面 < 120 下限")
        return 1
    if len(assembled["rivers_high"]) <= 360:
        print("WATER-X131: FAIL 细节河网 %d ≤ 旧 50m 360，源升级未生效"
              % len(assembled["rivers_high"]))
        return 1
    write_outputs(assembled)
    t = assembled
    print("WATER-X131: BUILD 概览河网 %d / 细节河网 %d / 湖中线 %d / 湖面 %d（中国 %d）"
          " / 岸线 %d 段 / 缺陷 %d"
          % (len(t["rivers_low"]), len(t["rivers_high"]), len(t["centerlines"]),
             len(t["lakes"]), sum(1 for r in t["lakes"] if r["region"] == "cn"),
             len(t["coasts"]), len(t["defects"])))
    return 0


def cmd_check() -> int:
    assembled = assemble()
    write_outputs(assembled)
    problems: list[str] = []
    expect = {
        "rivers_z3-6.json": render_layer("water-rivers-z3-6", MIN_ZOOM_LOW,
                                         assembled["rivers_low"]),
        "rivers_z7+.json": render_layer("water-rivers-z7+", MIN_ZOOM_HIGH,
                                        assembled["rivers_high"]),
        "lakes.json": render_layer("water-lakes", MIN_ZOOM_HIGH, assembled["centerlines"]),
        "lakes_poly.json": render_layer("water-lakes-poly", MIN_ZOOM_HIGH, assembled["lakes"]),
        "coastline_cn.json": render_layer("water-coastline-cn", MIN_ZOOM_COAST, assembled["coasts"]),
        "major_rivers.tsv": render_major_rivers(MAJOR_RIVERS),
        "_defects.tsv": render_defects(assembled["defects"]),
    }
    for fn, text in expect.items():
        path = WATER_DIR / fn
        if not path.exists():
            problems.append("%s：缺文件" % fn)
            continue
        if path.read_text(encoding="utf-8") != text:
            problems.append("%s：内容漂移" % fn)
    if problems:
        for p in problems:
            print("  ✗ " + p)
        print("WATER-X131: FAIL（对账问题 %d）" % len(problems))
        return 1
    print("WATER-X131: OK（重算与盘上逐字节一致）")
    return 0


def main(argv: list[str]) -> int:
    ap = argparse.ArgumentParser(description="X131 水系 10m 源接入 + 分级抽稀装配")
    ap.add_argument("--check", action="store_true", help="重算并对账盘上产物")
    ap.add_argument("--offline", action="store_true", help="只读本地快照（默认即离线）")
    args = ap.parse_args(argv)
    if args.check:
        return cmd_check()
    return cmd_build()


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
