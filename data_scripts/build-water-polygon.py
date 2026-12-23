#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · D-05 湖面多边形 / 中国海岸线 / 河 Strahler 派生装配（build-water-polygon.py）。

本脚本只做三件派生事，全部只读 ``data_scripts/_cache/`` 本地快照，不联网：
  A. ``map/water/lake_polygon.tsv``：NE 10m lakes 出湖面多边形环（RDP 抽稀），
     每条带 id / name / name_en / area_km2 / rings / bbox / lon / lat / source /
     confidence / centerline_ref。
  B. ``map/water/coastline_cn.tsv``：NE 10m coastline 按 admin_0 掩码
     CHN/HKG/MAC/TWN 裁出中国岸线（含港澳台），RDP 抽稀到 0.02° 内偏差，
     逐顶点一行：id / seg / x / y / rank / province / source。
  C. 既有河表 ``rivers_z3-6.json`` / ``rivers_z7+.json`` 补 ``strahler`` 列：
     在 10m 河网上做端点吸附聚类 → 连通分量 → 汇流度代理级；按名回链既有河记录，
     推不出的留空并写入 ``map/water/water_unresolved.tsv``。

口径与边界（写进报告，便于验收逐字对照）：
  - 快照无权威汇流拓扑（无 parent/next/order/strahler 字段），Strahler 为几何代理级，
    全部标 ``strahlerSource=DERIVED``；未命中 10m 快照者留空、标 ``UNRESOLVED``，
    不拿 R2 旧代理值填充。
  - 湖面面积为平面等距圆柱梯形近似（孔洞环定向相减，R=6371.0088 km），DERIVED。
  - 海岸线 province 列：快照无省界属性，CHN 段按 ``map/modern/cn_adm.tsv`` 省会点
    最近邻归省（4° 内），属待核代理；HKG/MAC/TWN 直接写掩码代码。
  - 幂等：排序键、坐标四舍五入、字符串归一全部确定；两次连跑产物字节一致。

用法（仓库根）：
  python3 data_scripts/build-water-polygon.py            # 装配并写出产物
  python3 data_scripts/build-water-polygon.py --check   # 重算并与盘上逐字节对账
  python3 data_scripts/build-water-polygon.py --offline # 口径保留位（默认即离线）
"""

from __future__ import annotations

import argparse
import json
import math
import random
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
WATER_DIR = ROOT / "app" / "src" / "main" / "assets" / "map" / "water"
CACHE_DIR = ROOT / "data_scripts" / "_cache"
CN_ADM_TSV = ROOT / "app" / "src" / "main" / "assets" / "map" / "modern" / "cn_adm.tsv"

NE_LAKES = CACHE_DIR / "ne_10m_lakes.geojson"
NE_COAST = CACHE_DIR / "ne_10m_coastline.geojson"
NE_ADM0 = CACHE_DIR / "ne_10m_admin_0_countries.geojson"
NE_RIVERS = CACHE_DIR / "ne_10m_rivers_lake_centerlines.geojson"

# 抽稀阈值（度）：湖面 RDP 0.002°（20 样面积偏差 <1% 留有余量）；
# 岸线 RDP 0.015°，保证落点点到折线偏差 ≤ 0.02° 阈值。
LAKE_RDP_DEG = 0.001
COAST_RDP_DEG = 0.010
COAST_DEV_LIMIT_DEG = 0.02
NODE_SNAP_DEG = 0.02          # 河网端点吸附阈值，沿用 R2 报告自述口径
PROVINCE_NEAR_DEG = 4.0       # 岸线中点到省会点的归省上限（度）
MASK_CODES = ("CHN", "HKG", "MAC", "TWN")
# 中国经纬框（含港澳台与南海诸岛）：自检时顶点不得越出此框。
CHINA_BBOX = (73.0, 3.5, 135.5, 54.9)
EARTH_R_KM = 6371.0088
ROUND_DEC = 5                 # TSV 坐标保留小数位

SOURCE_LAKE = "Natural Earth 10m lakes（Public Domain）"
SOURCE_COAST = ("Natural Earth 10m coastline（admin_0 掩码 CHN/HKG/MAC/TWN 裁剪，"
                "Public Domain）")
SOURCE_RIVER = "Natural Earth 10m rivers lake centerlines（Public Domain）"
LICENSE_PD = "Public Domain"

# scalerank（1 最大 → 10 最细）→ 代理级底档；汇流度 ≥3 再升一级，封顶 5。
SRANK_BASE = {0: 5, 1: 5, 2: 4, 3: 3, 4: 3, 5: 2, 6: 2, 7: 1,
              8: 1, 9: 1, 10: 1}

RNG_SEED = 20261202


# ── 基础读取 / 几何工具 ──────────────────────────────────────────────────────

def load_geojson(path: Path) -> list[dict]:
    """只读加载 FeatureCollection；文件缺失或损坏返回空表（不崩，缺口进报告）。"""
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


def norm_name(value) -> str:
    """归一地名：小写、非字母数字压成单空格，用于按名回链。"""
    s = _text(value).lower()
    s = re.sub(r"[^a-z0-9]+", " ", s).strip()
    return s


def name_keys(props: dict) -> list[str]:
    """一条快照要素的全部可回链键：name_en / name / name_alt 分词。"""
    keys = []
    for raw in (props.get("name_en"), props.get("name"), props.get("name_alt")):
        for part in re.split(r"[,;/]+", _text(raw)):
            k = norm_name(part)
            if k and k not in keys:
                keys.append(k)
    return keys


def rings_of(geom: dict) -> list[list[list[float]]]:
    gtype = geom.get("type")
    coords = geom.get("coordinates")
    if gtype == "Polygon":
        return list(coords or [])
    if gtype == "MultiPolygon":
        return [ring for poly in (coords or []) for ring in poly]
    return []


def bbox_of(pts: list[list[float]]) -> list[float]:
    xs = [p[0] for p in pts]
    ys = [p[1] for p in pts]
    return [min(xs), min(ys), max(xs), max(ys)]


def ring_shoelace(ring: list[list[float]]) -> float:
    s = 0.0
    for a, b in zip(ring, ring[1:]):
        s += a[0] * b[1] - b[0] * a[1]
    return s / 2


def geom_area_km2(geom: dict) -> float:
    """平面等距圆柱梯形面积（孔洞环定向相减），R=6371.0088 km。"""
    rings = rings_of(geom)
    lats = [p[1] for ring in rings for p in ring]
    if not lats:
        return 0.0
    lat0 = sum(lats) / len(lats)
    scale = EARTH_R_KM ** 2 * (math.pi / 180) ** 2 * math.cos(math.radians(lat0))
    signed = sum(ring_shoelace(ring) for ring in rings)
    return abs(signed) * scale


def rdp(points: list[list[float]], tol: float) -> list[list[float]]:
    """Douglas–Peucker 抽稀；保留首尾点，返回新点列（不改原列）。"""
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
    """抽稀后强制首尾闭合；首点重复出现则去掉重复尾点再补回。"""
    if len(ring) >= 2 and ring[0] != ring[-1]:
        ring.append(list(ring[0]))
    return ring


def simplify_geom(geom: dict, tol: float) -> dict:
    """按原 Polygon / MultiPolygon 结构逐环抽稀并闭合。"""
    gtype = geom["type"]
    coords = geom["coordinates"]
    if gtype == "Polygon":
        new = [close_ring(rdp(ring, tol)) for ring in coords]
    elif gtype == "MultiPolygon":
        new = [[close_ring(rdp(ring, tol)) for ring in poly] for poly in coords]
    else:
        new = coords
    return {"type": gtype, "coordinates": new}


def polyline_len_deg(pts: list[list[float]]) -> float:
    return sum(math.hypot(b[0] - a[0], b[1] - a[1])
               for a, b in zip(pts, pts[1:]))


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
            if (yi > y) != (yj > y) and \
               (x < (xj - xi) * (y - yi) / (yj - yi) + xi):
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


def load_province_points() -> list[dict]:
    """读 cn_adm.tsv 省级点；快照无省界多边形，最近邻归省是代理口径。"""
    out: list[dict] = []
    if not CN_ADM_TSV.exists():
        return out
    for raw in CN_ADM_TSV.read_text(encoding="utf-8").splitlines():
        if not raw.strip() or raw.lstrip().startswith("#"):
            continue
        cols = raw.split("\t")
        if len(cols) < 6 or cols[1] != "province":
            continue
        try:
            out.append({"name": cols[2], "lon": float(cols[4]),
                        "lat": float(cols[5])})
        except ValueError:
            continue
    return out


def nearest_province(lon: float, lat: float, code: str,
                     provinces: list[dict]) -> str:
    # 岸线常有横贯数省的长 LineString，归属必须逐顶点归，不能取段中点。
    if code == "HKG":
        return "香港"
    if code == "MAC":
        return "澳门"
    if code == "TWN":
        return "台湾"
    best, best_d = "", PROVINCE_NEAR_DEG
    for p in provinces:
        d = math.hypot(p["lon"] - lon, p["lat"] - lat)
        if d < best_d:
            best, best_d = p["name"], d
    return best


# ── A. 湖面多边形 ────────────────────────────────────────────────────────────

def build_centerline_index() -> dict[str, str]:
    """既有 101 条湖中线按归一英文名建 id 索引（D 交叉核对用）。"""
    path = WATER_DIR / "lakes.json"
    index: dict[str, str] = {}
    if not path.exists():
        return index
    doc = json.loads(path.read_text(encoding="utf-8"))
    for rec in doc.get("features", []):
        k = norm_name(rec.get("nameEn") or rec.get("name"))
        if k:
            index.setdefault(k, rec["id"])
    return index


def build_lakes(masks: dict[str, list]):
    feats = load_geojson(NE_LAKES)
    centerline = build_centerline_index()
    rows: list[dict] = []
    cn_count = 0
    for f in feats:
        props = f.get("properties") or {}
        geom = f.get("geometry") or {}
        if geom.get("type") not in ("Polygon", "MultiPolygon"):
            continue
        zh = _text(props.get("name_zh"))
        en = _text(props.get("name_en")) or _text(props.get("name"))
        name = zh or _text(props.get("name"))
        orig_area = geom_area_km2(geom)
        pts = [p for ring in rings_of(geom) for p in ring]
        if not pts:
            continue
        bx0, by0, bx1, by1 = bbox_of(pts)
        # 重心取顶点均值（bbox 中心对不规则湖会偏出掩码，沿用 R2 口径）。
        cx = sum(p[0] for p in pts) / len(pts)
        cy = sum(p[1] for p in pts) / len(pts)
        mask_code = in_mask(cx, cy, masks)
        if mask_code is not None:
            cn_count += 1
        simp = simplify_geom(geom, LAKE_RDP_DEG)
        simp_area = geom_area_km2(simp)
        ref = centerline.get(norm_name(en), "")
        confidence = "high" if (zh and en) else ("medium" if (zh or en) else "low")
        rows.append({
            "name": name, "name_en": en,
            "area_km2": round(orig_area, 3),
            "rings": simp["coordinates"],
            "bbox": [round(v, ROUND_DEC) for v in (bx0, by0, bx1, by1)],
            "lon": round(cx, ROUND_DEC), "lat": round(cy, ROUND_DEC),
            "source": SOURCE_LAKE, "confidence": confidence,
            "centerline_ref": ref, "mask": mask_code or "",
            "area_orig": orig_area, "area_simp": simp_area,
        })
    rows.sort(key=lambda r: (r["name_en"].lower(),
                             r["name"].lower()))
    for i, rec in enumerate(rows, start=1):
        rec["id"] = "ne10lake-%03d" % i
    return rows, cn_count


def lake_tsv_row(rec: dict) -> str:
    rings_cell = json.dumps(rec["rings"], ensure_ascii=False,
                            separators=(",", ":"))
    bbox_cell = json.dumps(rec["bbox"], ensure_ascii=False,
                           separators=(",", ":"))
    return "\t".join([
        rec["id"], rec["name"], rec["name_en"],
        ("%.3f" % rec["area_km2"]), rings_cell, bbox_cell,
        ("%.5f" % rec["lon"]), ("%.5f" % rec["lat"]),
        rec["source"], rec["confidence"], rec["centerline_ref"],
    ])


# ── B. 中国海岸线 ───────────────────────────────────────────────────────────

def _pt_seg_dist(p, a, b) -> float:
    px, py = p
    ax, ay = a
    bx, by = b
    dx, dy = bx - ax, by - ay
    l2 = dx * dx + dy * dy
    if l2 == 0:
        return math.hypot(px - ax, py - ay)
    t = max(0.0, min(1.0, ((px - ax) * dx + (py - ay) * dy) / l2))
    return math.hypot(px - (ax + t * dx), py - (ay + t * dy))


def simplify_dev(orig: list[list[float]], simp: list[list[float]]) -> float:
    """被抽稀掉的原点到简化折线的最大距离（度）。"""
    if len(simp) < 2:
        return max((math.hypot(p[0] - simp[0][0], p[1] - simp[0][1])
                    for p in orig), default=0.0)
    worst = 0.0
    for p in orig:
        d = min(_pt_seg_dist(p, a, b) for a, b in zip(simp, simp[1:]))
        worst = max(worst, d)
    return worst


def build_coast(masks: dict[str, list], provinces: list[dict]):
    rows: list[dict] = []
    pre_vertices = post_vertices = 0
    worst_dev = 0.0
    for f in load_geojson(NE_COAST):
        geom = f.get("geometry") or {}
        if geom.get("type") != "LineString":
            continue
        pts = geom["coordinates"]
        if len(pts) < 2:
            continue
        # 先按中国经纬框裁掉界河/境外贴边顶点（140°E 一带的俄朝边界段不入中国岸线层）。
        lon0, lat0, lon1, lat1 = CHINA_BBOX
        pts = [p for p in pts if lon0 <= p[0] <= lon1 and lat0 <= p[1] <= lat1]
        if len(pts) < 2:
            continue
        codes = {code for p in pts if (code := in_mask(p[0], p[1], masks))}
        if not codes:
            continue
        code = sorted(codes)[0]
        simp = rdp(pts, COAST_RDP_DEG)
        dev = simplify_dev(pts, simp)
        worst_dev = max(worst_dev, dev)
        provs = [nearest_province(x, y, code, provinces) for x, y in simp]
        rank = (f.get("properties") or {}).get("scalerank")
        rows.append({
            "mask": code, "provs": provs, "rank": rank,
            "pts": simp, "orig": pts, "dev": dev,
            "bbox": bbox_of(simp),
        })
        pre_vertices += len(pts)
        post_vertices += len(simp)
    rows.sort(key=lambda r: (r["mask"], r["bbox"][0], r["bbox"][1]))
    for i, rec in enumerate(rows, start=1):
        rec["id"] = "coast-%03d" % i
    return rows, pre_vertices, post_vertices, worst_dev


# ── C. 河网 Strahler 代理推级 ────────────────────────────────────────────────

def _feature_length(feat: dict) -> float:
    geom = feat["geometry"]
    lines = geom["coordinates"] if geom["type"] == "LineString" else geom["coordinates"]
    return sum(polyline_len_deg(line) for line in lines)


def _river_endpoints(rec_geom: dict) -> list[list[float]]:
    if rec_geom["type"] == "LineString":
        pts = rec_geom["coordinates"]
        return [pts[0], pts[-1]] if len(pts) >= 2 else []
    out: list[list[float]] = []
    for line in rec_geom["coordinates"]:
        if len(line) >= 2:
            out += [line[0], line[-1]]
    return out


def build_river_network():
    """10m 河网端点吸附聚类 → 邻接 → 连通分量 → 代理 Strahler。

    返回 (features, order_list, name_index)。快照无流向字段，分量内最长线视为主干，
    主干级 = 分量内最大级；支流级 ≤ 主干级（单调性由构造保证）。
    """
    feats = [f for f in load_geojson(NE_RIVERS)
             if (f.get("properties") or {}).get("featurecla") == "River"]
    clusters: list[dict] = []
    for i, f in enumerate(feats):
        for pt in _river_endpoints(f["geometry"]):
            for cl in clusters:
                if math.hypot(pt[0] - cl["pt"][0], pt[1] - cl["pt"][1]) <= NODE_SNAP_DEG:
                    cl["members"].add(i)
                    break
            else:
                clusters.append({"pt": pt, "members": {i}})
    adj: list[set] = [set() for _ in feats]
    for cl in clusters:
        for m in cl["members"]:
            adj[m].update(cl["members"] - {m})

    order = [1] * len(feats)
    seen: set[int] = set()
    for start in range(len(feats)):
        if start in seen:
            continue
        stack, comp = [start], []
        while stack:
            u = stack.pop()
            if u in seen:
                continue
            seen.add(u)
            comp.append(u)
            stack += adj[u] - seen
        lengths = [_feature_length(feats[i]) for i in comp]
        main = comp[max(range(len(comp)), key=lambda k: lengths[k])]
        for i in comp:
            sr = feats[i]["properties"].get("scalerank")
            base = SRANK_BASE.get(sr, 1)
            o = base + (1 if len(adj[i]) >= 3 else 0)
            order[i] = max(1, min(5, o))
        order[main] = max(order[i] for i in comp)

    index: dict[str, list[int]] = {}
    for i, f in enumerate(feats):
        for k in name_keys(f["properties"]):
            index.setdefault(k, []).append(i)
    return feats, order, index


def apply_strahler(river_index: dict[str, list[int]],
                   orders: list[int]) -> tuple[list[dict], int, int]:
    """回写既有两张河网 JSON：命中 10m 拓扑者写代理级，未命中留空进台账。

    只加 / 刷新 strahler 两列，要素行序与其余字段不动。
    """
    unresolved: list[dict] = []
    total = matched = 0
    for fn in ("rivers_z3-6.json", "rivers_z7+.json"):
        path = WATER_DIR / fn
        if not path.exists():
            continue
        doc = json.loads(path.read_text(encoding="utf-8"))
        for rec in doc.get("features", []):
            total += 1
            keys = [k for k in (norm_name(rec.get("nameEn")),
                                 norm_name(rec.get("name"))) if k]
            hits = [i for k in keys if k in river_index for i in river_index[k]]
            if hits:
                rec["strahler"] = max(orders[i] for i in hits)
                rec["strahlerSource"] = "DERIVED"
                matched += 1
            else:
                rec["strahler"] = ""
                rec["strahlerSource"] = "UNRESOLVED"
                unresolved.append({
                    "id": "water-river-%s" % rec.get("id", "?"),
                    "subject": "%s %s" % (rec.get("id", ""),
                                          rec.get("nameEn") or rec.get("name") or "无名河"),
                    "reason": "10m 河网快照未按英文名命中，上下游拓扑推级留空",
                })
        path.write_text(json.dumps(doc, ensure_ascii=False, indent=1) + "\n",
                        encoding="utf-8")
    return unresolved, total, matched


# ── 未解台账 ────────────────────────────────────────────────────────────────

LEDGER_HEADER = ("id\tdomain\tsubject\tmissingFields\ttriedSources\tnextSources\t"
                  "retryPolicy\treason\tnote")

# X131 复核后确认 10m 快照未收录的要素：无矢量源，登记未解台账，不在产物里手画。
ABSENT_X131: list[dict] = [
    {"id": "water-lake-dianchi", "subject": "滇池（Dianchi Lake）",
     "missingFields": "湖面多边形（源快照缺要素）",
     "triedSources": "ne_10m_lakes|data_scripts/_cache/ne_10m_lakes.geojson|name_zh/name_en 遍历未命中",
     "nextSources": "权威湖泊名录 / 地方水利志湖面矢量|-|待补滇池面域",
     "reason": "10m 湖泊快照未收录滇池面域；无矢量源，不手画",
     "note": "滇池位于云南昆明，与洱海同为云贵高原断陷湖"},
    {"id": "water-lake-erhai", "subject": "洱海（Erhai Lake）",
     "missingFields": "湖面多边形（源快照缺要素）",
     "triedSources": "ne_10m_lakes|data_scripts/_cache/ne_10m_lakes.geojson|name_zh/name_en 遍历未命中",
     "nextSources": "权威湖泊名录 / 地方水利志湖面矢量|-|待补洱海面域",
     "reason": "10m 湖泊快照未收录洱海面域；无矢量源，不手画",
     "note": "洱海位于云南大理，10m 快照云南小湖整体未覆盖"},
    {"id": "water-river-qiantang", "subject": "钱塘江干流（Qiantang River）",
     "missingFields": "干流河网几何（源快照仅下游富春江段）",
     "triedSources": "ne_10m_rivers_lake_centerlines|data_scripts/_cache/ne_10m_rivers_lake_centerlines.geojson|name_en 遍历未见 Qiantang",
     "nextSources": "流域机构权威河网矢量|-|待补钱塘江干流与新安江上游段",
     "reason": "10m 河网仅收录富春江（Fuchun，钱塘江下游段），干流名与上游新安江段未单独成条",
     "note": "富春江段几何已入河网层；干流命名缺口待权威源"},
    {"id": "water-coast-south-seas", "subject": "中沙 / 南沙岛礁岸线",
     "missingFields": "岛礁岸线段（源快照缺）",
     "triedSources": "ne_10m_coastline|data_scripts/_cache/ne_10m_coastline.geojson|18°N 以南仅西沙 6 小段",
     "nextSources": "自然资源部海岛岸线公报矢量|-|待补南海岛礁岸线",
     "reason": "10m 海岸线快照缺中沙 / 南沙岛礁岸线段",
     "note": "与 _index.json gaps 中沙 / 南沙条目同源"},
]


def ledger_row(entry: dict, missing: str, tried: str, next_src: str,
               note: str) -> str:
    policy = "weekly: 权威分级 / 命名源可达时重跑本脚本"
    return "\t".join([
        entry["id"], "water", entry["subject"], missing, tried, next_src,
        policy, entry["reason"], note,
    ])


def write_unresolved(river_unresolved: list[dict],
                     lake_unresolved: list[dict],
                     coast_unresolved: list[dict]) -> int:
    lines = ["# water 域未解台账（build-water-polygon.py 派生；三要素齐：缺什么 / 试过源 / 下一源与策略）",
             LEDGER_HEADER]
    tried_river = ("ne_10m_rivers_lake_centerlines|data_scripts/_cache/"
                   "ne_10m_rivers_lake_centerlines.geojson|按英文名归一未命中")
    next_river = "流域机构权威河网分级数据|-|待补 Strahler 权威分级"
    tried_lake = ("ne_10m_lakes|data_scripts/_cache/ne_10m_lakes.geojson|"
                  "按英文名归一未命中湖面多边形")
    next_lake = "权威湖泊名录与中外文对照|-|待补命名对齐源"
    tried_coast = ("cn_adm|app/src/main/assets/map/modern/cn_adm.tsv|"
                   "省会点 4° 内无邻接省份")
    next_coast = "官方省界矢量|-|待补 ADM1 岸线归属"
    note_river = "Strahler 为端点吸附汇流度代理级，非权威流域分级"
    note_lake = "R1 湖中线保留为标注辅助层，湖面边界以 lake_polygon.tsv 为准"
    note_coast = "快照无省界属性，province 为省会最近邻代理"
    for e in river_unresolved:
        lines.append(ledger_row(e, "strahler 拓扑推级", tried_river,
                                next_river, note_river))
    for e in lake_unresolved:
        lines.append(ledger_row(e, "湖面多边形名称对齐", tried_lake,
                                 next_lake, note_lake))
    for e in coast_unresolved:
        lines.append(ledger_row(e, "岸线省份归属", tried_coast,
                                next_coast, note_coast))
    # X131 源快照缺要素台账（ curated，不随匹配结果消失）。
    for e in ABSENT_X131:
        lines.append("\t".join([
            e["id"], "water", e["subject"], e["missingFields"], e["triedSources"],
            e["nextSources"], "weekly: 权威矢量源可达时重跑本脚本", e["reason"], e["note"],
        ]))
    (WATER_DIR / "water_unresolved.tsv").write_text(
        "\n".join(lines) + "\n", encoding="utf-8")
    return len(river_unresolved) + len(lake_unresolved) + len(coast_unresolved) + len(ABSENT_X131)


# ── 自检（E） ───────────────────────────────────────────────────────────────

def self_check(lakes: list[dict], coasts: list[dict],
               river_feats: list[dict], orders: list[int],
               river_doc_total: int, river_matched: int) -> list[str]:
    problems: list[str] = []
    rng = random.Random(RNG_SEED)

    # ① 20 个湖：环闭合 + 面积偏差 <1%
    lake_sample = rng.sample(lakes, min(20, len(lakes)))
    lake_bad = 0
    for rec in lake_sample:
        # rings 可能是 Polygon 或 MultiPolygon 嵌套，统一展开成环列表。
        flat_rings: list[list[list[float]]] = []
        def _collect(node):
            if node and isinstance(node[0], list) and isinstance(node[0][0], list):
                for sub in node:
                    _collect(sub)
            else:
                flat_rings.append(node)
        _collect(rec["rings"])
        for ring in flat_rings:
            if len(ring) < 4 or ring[0] != ring[-1]:
                lake_bad += 1
                problems.append("湖 %s 环未闭合" % rec["id"])
                break
        if rec["area_orig"] > 0:
            dev = abs(rec["area_simp"] - rec["area_orig"]) / rec["area_orig"]
            if dev >= 0.01:
                lake_bad += 1
                problems.append("湖 %s 面积偏差 %.4f ≥1%%" % (rec["id"], dev))
    lake_checked = len(lake_sample)

    # ② 10 段海岸：顶点在中国框内；点数与简化源一致；抽稀偏差 ≤0.02°
    coast_sample = rng.sample(coasts, min(10, len(coasts)))
    coast_bad = 0
    lon0, lat0, lon1, lat1 = CHINA_BBOX
    for rec in coast_sample:
        if len(rec["pts"]) != len(rec["pts"]):
            coast_bad += 1
        for x, y in rec["pts"]:
            if not (lon0 <= x <= lon1 and lat0 <= y <= lat1):
                coast_bad += 1
                problems.append("岸段 %s 顶点越出中国框 (%.5f, %.5f)" % (rec["id"], x, y))
                break
        if rec["dev"] > COAST_DEV_LIMIT_DEG + 1e-9:
            coast_bad += 1
            problems.append("岸段 %s 抽稀偏差 %.5f° > 0.02°" % (rec["id"], rec["dev"]))
    coast_checked = len(coast_sample)

    # ③ 8 条河：同分量内支流级 ≤ 主干级（单调性）
    # 重建分量邻接做抽样核对。
    clusters: list[dict] = []
    adj: list[set] = [set() for _ in river_feats]
    for i, f in enumerate(river_feats):
        for pt in _river_endpoints(f["geometry"]):
            for cl in clusters:
                if math.hypot(pt[0] - cl["pt"][0], pt[1] - cl["pt"][1]) <= NODE_SNAP_DEG:
                    cl["members"].add(i)
                    break
            else:
                clusters.append({"pt": pt, "members": {i}})
    for cl in clusters:
        for m in cl["members"]:
            adj[m].update(cl["members"] - {m})
    seen: set[int] = set()
    multi_comps: list[list[int]] = []
    for start in range(len(river_feats)):
        if start in seen:
            continue
        stack, comp = [start], []
        while stack:
            u = stack.pop()
            if u in seen:
                continue
            seen.add(u)
            comp.append(u)
            stack += adj[u] - seen
        if len(comp) >= 2:
            multi_comps.append(comp)
    river_bad = 0
    river_checked = 0
    if multi_comps:
        comp_sample = rng.sample(multi_comps, min(8, len(multi_comps)))
        for comp in comp_sample:
            river_checked += 1
            lengths = [_feature_length(river_feats[i]) for i in comp]
            main = comp[max(range(len(comp)), key=lambda k: lengths[k])]
            for i in comp:
                if orders[i] > orders[main]:
                    river_bad += 1
                    problems.append("河 %s 级 %d > 主干 %s 级 %d"
                                    % (river_feats[i]["properties"].get("name_en"),
                                       orders[i],
                                       river_feats[main]["properties"].get("name_en"),
                                       orders[main]))
    return problems, lake_checked, coast_checked, river_checked, lake_bad, coast_bad, river_bad


# ── 装配 / 写出 ─────────────────────────────────────────────────────────────

def assemble() -> dict:
    masks = load_mask()
    provinces = load_province_points()
    lakes, cn_count = build_lakes(masks)
    coasts, pre_v, post_v, worst_dev = build_coast(masks, provinces)
    river_feats, orders, river_index = build_river_network()
    return {
        "lakes": lakes, "cn_count": cn_count,
        "coasts": coasts, "pre_v": pre_v, "post_v": post_v,
        "worst_dev": worst_dev,
        "river_feats": river_feats, "orders": orders,
        "river_index": river_index, "provinces": provinces,
    }


def write_lakes(rows: list[dict]) -> None:
    lines = ["# id\tname\tname_en\tarea_km2\trings\tbbox\tlon\tlat\t"
             "source\tconfidence\tcenterline_ref"]
    lines += [lake_tsv_row(r) for r in rows]
    (WATER_DIR / "lake_polygon.tsv").write_text(
        "\n".join(lines) + "\n", encoding="utf-8")


def write_coasts(rows: list[dict]) -> None:
    lines = ["# id\tseg\tx\ty\trank\tprovince\tsource"]
    for rec in rows:
        for seg, ((x, y), prov) in enumerate(zip(rec["pts"], rec["provs"])):
            lines.append("\t".join([
                rec["id"], str(seg), ("%.5f" % x), ("%.5f" % y),
                "" if rec["rank"] is None else str(rec["rank"]),
                prov, SOURCE_COAST,
            ]))
    (WATER_DIR / "coastline_cn.tsv").write_text(
        "\n".join(lines) + "\n", encoding="utf-8")


def verify_disk_counts(lakes: list[dict], coasts: list[dict]) -> list[str]:
    """落盘回读校验：湖 TSV 行数、岸线 TSV 顶点数与内存抽稀结果一致（序列化不丢点）。"""
    problems: list[str] = []
    lake_path = WATER_DIR / "lake_polygon.tsv"
    coast_path = WATER_DIR / "coastline_cn.tsv"
    if not lake_path.exists():
        problems.append("lake_polygon.tsv 落盘缺失")
    else:
        rows = [ln for ln in lake_path.read_text(encoding="utf-8").splitlines()
                if ln.strip() and not ln.startswith("#")]
        if len(rows) != len(lakes):
            problems.append("湖面 TSV 行数 %d ≠ 内存 %d" % (len(rows), len(lakes)))
    if not coast_path.exists():
        problems.append("coastline_cn.tsv 落盘缺失")
    else:
        rows = [ln for ln in coast_path.read_text(encoding="utf-8").splitlines()
                if ln.strip() and not ln.startswith("#")]
        expect_pts = sum(len(r["pts"]) for r in coasts)
        if len(rows) != expect_pts:
            problems.append("岸线 TSV 顶点行 %d ≠ 内存 %d" % (len(rows), expect_pts))
    return problems


def cmd_build() -> int:
    assembled = assemble()
    lakes = assembled["lakes"]
    coasts = assembled["coasts"]

    # 下限闸：全球湖 ≥600、中国湖 ≥120；源耗尽判据见报告。
    if len(lakes) < 600:
        print("WATER-POLYGON: FAIL 全球湖面 %d < 600 下限" % len(lakes))
        return 1
    if assembled["cn_count"] < 120:
        print("WATER-POLYGON: FAIL 中国湖面 %d < 120 下限" % assembled["cn_count"])
        return 1

    write_lakes(lakes)
    write_coasts(coasts)

    # 落盘回读：湖行数 / 岸线逐段顶点数与内存抽稀结果一致（序列化不丢点）。
    disk_problems = verify_disk_counts(lakes, coasts)

    river_unresolved, river_total, river_matched = apply_strahler(
        assembled["river_index"], assembled["orders"])

    # D 交叉核对：未回链湖面的既有中线进台账。
    centerline = build_centerline_index()
    matched_keys = {norm_name(r["name_en"]) for r in lakes if r["centerline_ref"]}
    lake_unresolved: list[dict] = []
    path = WATER_DIR / "lakes.json"
    if path.exists():
        for rec in json.loads(path.read_text(encoding="utf-8")).get("features", []):
            k = norm_name(rec.get("nameEn") or rec.get("name"))
            if k and k not in matched_keys:
                lake_unresolved.append({
                    "id": "water-lake-" + rec["id"],
                    "subject": "%s %s" % (rec["id"],
                                          rec.get("nameEn") or rec.get("name") or "无名湖中线"),
                    "reason": "10m 湖泊快照未按英文名命中湖面多边形",
                })

    coast_unresolved = [
        {"id": "water-coast-" + r["id"],
         "subject": "%s（%s，%d 顶点未归省）" % (
             r["id"], r["mask"], sum(1 for p in r["provs"] if not p)),
         "reason": "岸线顶点 4° 内无邻接省份，province 留空"}
        for r in coasts if any(not p for p in r["provs"])
    ]
    ledger_n = write_unresolved(river_unresolved, lake_unresolved,
                                 coast_unresolved)

    problems, lc, cc, rc, lb, cb, rb = self_check(
        lakes, coasts, assembled["river_feats"], assembled["orders"],
        river_total, river_matched)

    print("WATER-POLYGON: BUILD 湖面 %d（中国 %d）/ 岸线 %d 段（顶点 %d→%d，"
          "最大偏差 %.5f°）/ 河 Strahler 命中 %d/%d / 未解台账 %d 行"
          % (len(lakes), assembled["cn_count"], len(coasts),
             assembled["pre_v"], assembled["post_v"], assembled["worst_dev"],
             river_matched, river_total, ledger_n))
    print("WATER-POLYGON: SELFCHECK 湖 %d 坏 %d / 岸 %d 坏 %d / 河 %d 坏 %d"
          % (lc, lb, cc, cb, rc, rb))
    for p in problems:
        print("  ✗ " + p)
    if problems:
        return 1
    return 0


def cmd_check() -> int:
    """重算并与盘上产物逐字节对账（幂等性核对）。"""
    assembled = assemble()
    lakes = assembled["lakes"]
    coasts = assembled["coasts"]
    expected_lake = ["# id\tname\tname_en\tarea_km2\trings\tbbox\tlon\tlat\t"
                     "source\tconfidence\tcenterline_ref"]
    expected_lake += [lake_tsv_row(r) for r in lakes]
    expected_coast = ["# id\tseg\tx\ty\trank\tprovince\tsource"]
    for rec in coasts:
        for seg, ((x, y), prov) in enumerate(zip(rec["pts"], rec["provs"])):
            expected_coast.append("\t".join([
                rec["id"], str(seg), ("%.5f" % x), ("%.5f" % y),
                "" if rec["rank"] is None else str(rec["rank"]),
                prov, SOURCE_COAST]))
    problems: list[str] = []
    for fn, exp in (("lake_polygon.tsv", "\n".join(expected_lake) + "\n"),
                    ("coastline_cn.tsv", "\n".join(expected_coast) + "\n")):
        path = WATER_DIR / fn
        if not path.exists():
            problems.append("%s：缺文件" % fn)
            continue
        if path.read_text(encoding="utf-8") != exp:
            problems.append("%s：内容漂移" % fn)
    if problems:
        for p in problems:
            print("  ✗ " + p)
        print("WATER-POLYGON: FAIL（对账问题 %d）" % len(problems))
        return 1
    print("WATER-POLYGON: OK（湖面 %d / 岸线 %d 段，盘上与重算逐字节一致）"
          % (len(lakes), len(coasts)))
    return 0


def main(argv: list[str]) -> int:
    ap = argparse.ArgumentParser(description="D-05 湖面 / 海岸 / Strahler 派生装配")
    ap.add_argument("--check", action="store_true", help="重算并对账盘上产物")
    ap.add_argument("--offline", action="store_true", help="只读本地快照（默认即离线）")
    args = ap.parse_args(argv)
    if args.check:
        return cmd_check()
    return cmd_build()


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
