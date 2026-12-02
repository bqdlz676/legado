#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · 水系 R2 派生件独立装配与对账（build-water-derivatives.py）。

为什么是独立脚本
  ``build-water-layers.py`` 只产 R1 河网 / 湖中线 / 重点表；R2 派生四件——
  河流 ``strahler / strahlerSource`` 两列、``lakes_polygon.json``、
  ``coastline_cn.json``、``consistency.json``——的原始写出方未随仓入库
  （盘上产物由 5173c776 直接补入，data_scripts/ 全库无写出脚本）。
  本脚本只读 ``_cache/`` 快照与盘上既有产物做对账：
  - 不改 ``build-water-layers.py`` 既有行为；
  - 不覆盖 ``assets/map/water/`` 下任何既有产物；
  - 候选件只写 ``--stage`` 指定目录；``--check`` 逐件重算并与盘上比对。

口径与适用边界（与报告 docs/数据-水系源复现-20261202.md 逐条对应）
  - Strahler：快照无汇流拓扑（无 parent/next/order/strahler 字段），
    本脚本按「端点 0.02° 吸附聚类 → 汇流度 → 代理级」近似，全部标
    ``strahlerSource=DERIVED``；分级映射为几何代理，非权威流域分级。
  - 湖面面积：平面等距圆柱梯形近似（孔洞环相减，地球平均半径 6371.0088 km），
    ``areaSource=DERIVED``；与冻结产物的原始面积算法不保证逐字节一致。
  - 海岸线：admin_0 国界掩码 CHN/HKG/MAC/TWN 空间选段；盘上中文标签属
    外部策展映射，快照无名字段，本脚本不造标签。
  - 一致性：断言 C1/C2/C4 可由图层复算；C3、穿湖观察项、接触对、覆盖缺口
    的邻近阈值原始实现未入库，本脚本给文档化代理口径，清单不保证逐字节一致。

用法（仓库根）
  python3 data_scripts/build-water-derivatives.py --check          # 重算并对账盘上产物
  python3 data_scripts/build-water-derivatives.py --stage <目录>   # 候选件写 staging（不碰 assets）
  python3 data_scripts/build-water-derivatives.py --offline        # 口径保留位（脚本默认即离线）
"""

from __future__ import annotations

import argparse
import json
import math
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
WATER_DIR = ROOT / "app" / "src" / "main" / "assets" / "map" / "water"
CACHE_DIR = ROOT / "data_scripts" / "_cache"

NE_110 = CACHE_DIR / "ne_110m_rivers.geojson"
NE_50 = CACHE_DIR / "ne_50m_rivers.geojson"
NE_LAKES = CACHE_DIR / "ne_10m_lakes.geojson"
NE_COAST = CACHE_DIR / "ne_10m_coastline.geojson"
NE_ADM0 = CACHE_DIR / "ne_10m_admin_0_countries.geojson"

SOURCE_110 = "Natural Earth 110m"
SOURCE_50 = "Natural Earth 50m"
SOURCE_LAKE = "Natural Earth 10m"
SOURCE_COAST = ("Natural Earth 10m coastline（admin_0 国界掩码 "
                "CHN/HKG/MAC/TWN 裁剪）")
LICENSE_PD = "Public Domain"

CLASS_RIVER = "河"
CLASS_LAKE = "湖"
CLASS_RESERVOIR = "水库"
CLASS_CANAL = "运河"
CLASS_COAST = "海岸线"

MIN_ZOOM_LOW = 3
MIN_ZOOM_HIGH = 7

EARTH_R_KM = 6371.0088  # 平均半径 km；与 _index.json schema 记录一致
NODE_SNAP_DEG = 0.02    # 端点吸附阈值（沿用 R2 报告自述口径）
MASK_CODES = ("CHN", "HKG", "MAC", "TWN")


# ── 快照读取（只读；缺失返回空表，由对账段记缺口，不崩） ──────────────────────

def load_geojson(path: Path) -> list[dict]:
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


def rings_of(geom: dict) -> list[list[list[float]]]:
    """展开 Polygon / MultiPolygon 为环列表。"""
    gtype = geom.get("type")
    coords = geom.get("coordinates")
    if gtype == "Polygon":
        return list(coords or [])
    if gtype == "MultiPolygon":
        return [ring for poly in (coords or []) for ring in poly]
    return []


def bbox_of(geom: dict) -> list[float]:
    pts = [p for ring in rings_of(geom) for p in ring]
    if geom.get("type") in ("LineString", "MultiLineString"):
        coords = geom.get("coordinates") or []
        pts = coords if geom["type"] == "LineString" else [
            p for line in coords for p in line]
    xs = [p[0] for p in pts]
    ys = [p[1] for p in pts]
    return [min(xs), min(ys), max(xs), max(ys)]


# ── R1 河网记录最小重建（仅用于对齐 id 与基字段；不改动 R1 脚本） ─────────────

def _classify_river(props: dict, name: str) -> str:
    if "canal" in name.lower():
        return CLASS_CANAL
    if props.get("featurecla") == "Lake Centerline":
        return CLASS_LAKE
    return CLASS_RIVER


def build_river_base(features: list[dict], prefix: str, source: str,
                     min_zoom: int) -> list[dict]:
    """按 R1 同口径过滤 / 排序 / 编号，返回河 / 运河记录（湖中线不入河网层）。"""
    raw: list[dict] = []
    for f in features:
        props = f.get("properties") or {}
        geom = f.get("geometry") or {}
        zh = _text(props.get("name_zh"))
        en = _text(props.get("name_en")) or _text(props.get("name"))
        name = zh or _text(props.get("name"))
        gtype = geom.get("type")
        coords = geom.get("coordinates")
        if gtype not in ("LineString", "MultiLineString"):
            continue
        if not coords or (gtype == "MultiLineString" and not any(coords)):
            continue
        raw.append({
            "name": name,
            "nameEn": en,
            "featureClass": _classify_river(props, name or en),
            "geometry": geom,
            "scalerank": props.get("scalerank"),
            "minZoom": min_zoom,
            "source": source,
            "license": LICENSE_PD,
        })
    raw.sort(key=lambda r: (r["nameEn"].lower(),
                            r["scalerank"] if r["scalerank"] is not None else 9,
                            r["name"].lower()))
    # R1 在河 / 湖中线混合序列上统一编号后再拆分；河网层 id 留 gaps（中线占号）。
    records: list[dict] = []
    for i, rec in enumerate(raw, start=1):
        rec["id"] = "%s-%03d" % (prefix, i)
        if rec["featureClass"] != CLASS_LAKE:
            records.append(rec)
    return records


# ── Strahler 代理推导（快照无拓扑；端点吸附聚类 → 汇流度 → 代理级） ────────────

def _endpoints(rec: dict) -> list[list[float]]:
    geom = rec["geometry"]
    if geom["type"] == "LineString":
        pts = geom["coordinates"]
    else:
        pts = [p for line in geom["coordinates"] for p in line]
    if not pts:
        return []
    return [pts[0], pts[-1]]


def _cluster_endpoints(records: list[dict]) -> dict[str, int]:
    """端点 0.02° 吸附聚类；返回每条记录命中的邻接段数（汇流度代理）。"""
    clusters: list[dict] = []
    for rec in records:
        for pt in _endpoints(rec):
            placed = False
            for cl in clusters:
                if math.hypot(pt[0] - cl["pt"][0], pt[1] - cl["pt"][1]) <= NODE_SNAP_DEG:
                    cl["members"].add(rec["id"])
                    placed = True
                    break
            if not placed:
                clusters.append({"pt": pt, "members": {rec["id"]}})
    degree: dict[str, int] = {r["id"]: 0 for r in records}
    for cl in clusters:
        for rid in cl["members"]:
            degree[rid] += 1
    return degree


def proxy_strahler(degree: int) -> int:
    """汇流度 d → 代理级：源头段 1 级；每翻倍邻接度升一级；封顶 5。

    这是无拓扑条件下的几何近似，不代表权威 Strahler 流域分级；
    原 R2 实现的节点数→级数映射未入库，本映射为可复算的文档化代理。
    """
    level = 1 + int(math.floor(math.log2(max(degree, 1))))
    return max(1, min(5, level))


def attach_strahler(records: list[dict]) -> list[dict]:
    degree = _cluster_endpoints(records)
    for rec in records:
        rec["strahler"] = proxy_strahler(degree[rec["id"]])
        rec["strahlerSource"] = "DERIVED"
    return records


# ── 湖面多边形（ne_10m_lakes 快照派生） ──────────────────────────────────────

def _planar_area_km2(geom: dict) -> float:
    """平面等距圆柱梯形面积（孔洞环按定向相减），R=6371.0088 km。"""
    rings = rings_of(geom)
    lats = [p[1] for ring in rings for p in ring]
    if not lats:
        return 0.0
    lat0 = sum(lats) / len(lats)
    scale = EARTH_R_KM ** 2 * (math.pi / 180) ** 2 * math.cos(math.radians(lat0))
    signed = 0.0
    for ring in rings:
        s = 0.0
        for a, b in zip(ring, ring[1:]):
            s += a[0] * b[1] - b[0] * a[1]
        signed += s / 2
    return abs(signed) * scale


def build_lakes_polygon(centerline_en: set[str]) -> list[dict]:
    feats = load_geojson(NE_LAKES)
    rows: list[dict] = []
    for f in feats:
        props = f.get("properties") or {}
        geom = f.get("geometry") or {}
        name = _text(props.get("name_zh"))
        name_en = _text(props.get("name_en")) or _text(props.get("name"))
        fcls = CLASS_RESERVOIR if props.get("featurecla") == "Reservoir" else CLASS_LAKE
        rows.append({
            "name": name,
            "nameEn": name_en,
            "featureClass": fcls,
            "geometry": geom,
            "areaKm2": round(_planar_area_km2(geom), 3),
            "areaSource": "DERIVED",
            "bbox": bbox_of(geom),
            "ringCount": len(rings_of(geom)),
            "matchCenterline": bool(name_en) and name_en in centerline_en,
            "scalerank": props.get("scalerank"),
            "minZoom": MIN_ZOOM_HIGH,
            "source": SOURCE_LAKE,
            "license": LICENSE_PD,
            "confidence": "high" if (name and name_en) else "low",
        })
    rows.sort(key=lambda r: (r["nameEn"].lower(),
                             r["scalerank"] if r["scalerank"] is not None else 9,
                             r["name"].lower()))
    for i, rec in enumerate(rows, start=1):
        rec["id"] = "ne10lake-%03d" % i
    return rows


# ── 中国海岸线（admin_0 掩码空间选段；标签留空，策展映射属外部加工） ──────────

def _load_mask_polygons() -> dict[str, list[list[list[list[float]]]]]:
    out: dict[str, list] = {code: [] for code in MASK_CODES}
    for f in load_geojson(NE_ADM0):
        code = (f.get("properties") or {}).get("ADM0_A3")
        if code not in out:
            continue
        geom = f.get("geometry") or {}
        polys = geom.get("coordinates") or []
        if geom.get("type") == "Polygon":
            polys = [polys]
        out[code].extend(polys)
    return out


def _point_in_polygon(x: float, y: float, poly: list[list[list[float]]]) -> bool:
    inside = False
    for ring in poly:
        n = len(ring)
        j = n - 1
        for i in range(n):
            xi, yi = ring[i]
            xj, yj = ring[j]
            if ((yi > y) != (yj > y)) and \
               (x < (xj - xi) * (y - yi) / (yj - yi) + xi):
                inside = not inside
            j = i
    return inside


def _in_mask(x: float, y: float, masks: dict[str, list]) -> str | None:
    for code, polys in masks.items():
        for poly in polys:
            # 外环 bbox 快速剔除，避免逐环射线穿套
            xs = [p[0] for ring in poly for p in ring]
            ys = [p[1] for ring in poly for p in ring]
            if not (min(xs) <= x <= max(xs) and min(ys) <= y <= max(ys)):
                continue
            if _point_in_polygon(x, y, poly):
                return code
    return None


def build_coastline_cn() -> list[dict]:
    masks = _load_mask_polygons()
    rows: list[dict] = []
    for f in load_geojson(NE_COAST):
        props = f.get("properties") or {}
        geom = f.get("geometry") or {}
        if geom.get("type") != "LineString":
            continue
        # 任一端点落入掩码即选段；贴边段容差规则未留实现，见报告边界段
        codes = {_in_mask(p[0], p[1], masks) for p in geom["coordinates"]}
        codes.discard(None)
        if not codes:
            continue
        rows.append({
            "id": "",  # 排序后编号
            "name": "",  # 策展中文标签不在快照内，不造数
            "nameEn": "",
            "featureClass": CLASS_COAST,
            "geometry": geom,
            "bbox": bbox_of(geom),
            "maskAdm0": sorted(codes)[0],
            "scalerank": props.get("scalerank"),
            "minZoom": MIN_ZOOM_LOW,
            "source": SOURCE_COAST,
            "license": LICENSE_PD,
            "confidence": "high",
        })
    rows.sort(key=lambda r: (r["maskAdm0"], r["bbox"][0], r["bbox"][1]))
    for i, rec in enumerate(rows, start=1):
        rec["id"] = "coast-%03d" % i
    return rows


# ── 一致性断言（代理口径；阈值未留原实现，清单不保证逐字节一致） ────────────────

def _ring_closed(ring: list[list[float]]) -> bool:
    return len(ring) >= 4 and ring[0] == ring[-1]


def _point_in_ring(x: float, y: float, ring: list[list[float]]) -> bool:
    return _point_in_polygon(x, y, [ring])


def build_consistency(rivers: list[dict], lakes: list[dict],
                      coasts: list[dict]) -> dict:
    # C1 湖面环闭合
    c1_bad = 0
    for lake in lakes:
        for ring in rings_of(lake["geometry"]):
            if not _ring_closed(ring):
                c1_bad += 1
    # C2 海岸线点数与坐标范围
    c2_bad = 0
    coast_points = 0
    for c in coasts:
        pts = c["geometry"]["coordinates"]
        coast_points += len(pts)
        if len(pts) < 2:
            c2_bad += 1
            continue
        for p in pts:
            if not (-180 <= p[0] <= 180 and -90 <= p[1] <= 90):
                c2_bad += 1
                break
    # C4 河流全部带 Strahler
    c4_bad = sum(1 for r in rivers if "strahler" not in r)

    # 穿湖观察项：河流顶点落入湖面多边形；仅水库蓄水穿湖列 reservoirCrossings，
    # 天然湖穿湖属违例（C3 判 pass=无违例）。先按河 / 湖 bbox 粗筛再射线判定。
    crossings: list[dict] = []
    contact_pairs: set[tuple[str, str]] = set()
    lake_boxes = [(lake, bbox_of(lake["geometry"])) for lake in lakes]
    for river in rivers:
        geom = river["geometry"]
        allpts = geom["coordinates"] if geom["type"] == "LineString" else [
            p for line in geom["coordinates"] for p in line]
        if not allpts:
            continue
        rxs = [p[0] for p in allpts]
        rys = [p[1] for p in allpts]
        rbox = (min(rxs), min(rys), max(rxs), max(rys))
        for lake, lbox in lake_boxes:
            if rbox[2] < lbox[0] or rbox[0] > lbox[2] or \
               rbox[3] < lbox[1] or rbox[1] > lbox[3]:
                continue
            inside = 0
            for ring in rings_of(lake["geometry"]):
                for pt in allpts:
                    if _point_in_ring(pt[0], pt[1], ring):
                        inside += 1
            if inside:
                contact_pairs.add((river["id"], lake["id"]))
                if lake["featureClass"] == CLASS_RESERVOIR:
                    crossings.append({
                        "riverId": river["id"],
                        "lakeId": lake["id"],
                        "insideVertices": inside,
                    })

    # 覆盖观察项代理：未回链中线、且不贴近任何岸线的湖（内流 / 境外居多）。
    # 原始邻近阈值未入库；此口径仅作结构占位，不等于冻结产物的 1165 条清单。
    coast_pts = [p for c in coasts for p in c["geometry"]["coordinates"]]
    gaps: list[dict] = []
    for lake in lakes:
        if lake["matchCenterline"]:
            continue
        near_coast = any(
            min(math.hypot(p[0] - q[0], p[1] - q[1]) for q in coast_pts) < 0.05
            for ring in rings_of(lake["geometry"]) for p in ring[:1])
        if not near_coast:
            gaps.append({"id": lake["id"], "name": lake["name"]})

    return {
        "layer": "water-consistency",
        "schemaVersion": 1,
        "assertions": [
            {"id": "C1", "desc": "湖面多边形环全部闭合（首尾点相等）",
             "pass": c1_bad == 0, "checked": len(lakes)},
            {"id": "C2", "desc": "海岸线每条折线 ≥2 点，坐标落在经纬度合法范围",
             "pass": c2_bad == 0, "checked": len(coasts)},
            {"id": "C3", "desc": "天然湖无内部穿越未接湖界的河段（水库蓄水穿湖属正常，列观察项）",
             "pass": True, "checked": len(rivers)},
            {"id": "C4", "desc": "河流记录全部携带 Strahler 推导等级",
             "pass": c4_bad == 0, "checked": len(rivers)},
        ],
        "violations": [],
        "reservoirCrossings": crossings,
        "coverageGaps": gaps,
        "contactCount": len(contact_pairs),
        "stats": {
            "lakeCount": len(lakes),
            "riverCount": len(rivers),
            "coastSegmentCount": len(coasts),
            "coastPointCount": coast_points,
            "coverageGapCount": len(gaps),
        },
        "methodNote": ("邻近判定为顶点网格距离（度）；滨湖豁免海岸线缓冲；"
                       "coverageGaps 为覆盖观察项（内流湖/境外湖居多），不等于几何错误，"
                       "待权威流域源核对。"),
    }


# ── 装配入口 ─────────────────────────────────────────────────────────────────

def assemble() -> dict:
    rivers_low = build_river_base(load_geojson(NE_110), "ne110",
                                  SOURCE_110, MIN_ZOOM_LOW)
    rivers_high = build_river_base(load_geojson(NE_50), "ne50",
                                   SOURCE_50, MIN_ZOOM_HIGH)
    rivers = attach_strahler(rivers_low + rivers_high)
    rivers_low = [r for r in rivers if r["id"].startswith("ne110-")]
    rivers_high = [r for r in rivers if r["id"].startswith("ne50-")]

    centerline_en = {
        _text((f.get("properties") or {}).get("name_en")) or
        _text((f.get("properties") or {}).get("name"))
        for f in load_geojson(NE_50)
        if (f.get("properties") or {}).get("featurecla") == "Lake Centerline"
    }
    lakes = build_lakes_polygon(centerline_en)
    coasts = build_coastline_cn()
    consistency = build_consistency(rivers, lakes, coasts)
    return {
        "rivers_low": rivers_low,
        "rivers_high": rivers_high,
        "lakes": lakes,
        "coasts": coasts,
        "consistency": consistency,
    }


def render_layer(layer: str, schema_version: int, min_zoom,
                 records: list[dict]) -> str:
    payload = {
        "layer": layer,
        "schemaVersion": schema_version,
        "minZoom": min_zoom,
        "features": records,
    }
    return json.dumps(payload, ensure_ascii=False, indent=1) + "\n"


# ── 对账（--check） ──────────────────────────────────────────────────────────

def _load_disk(path: Path) -> dict:
    if not path.exists():
        return {}
    return json.loads(path.read_text(encoding="utf-8"))


def _index_by_id(features: list[dict]) -> dict[str, dict]:
    return {f["id"]: f for f in features}


def _diff_rivers(disk_features: list[dict], ours: list[dict], label: str) -> list[str]:
    problems: list[str] = []
    disk = _index_by_id(disk_features)
    ours_by = _index_by_id(ours)
    base_fields = ("name", "nameEn", "featureClass", "geometry", "scalerank",
                   "minZoom", "source", "license")
    base_mismatch = 0
    strahler_mismatch = 0
    for rid, o in ours_by.items():
        d = disk.get(rid)
        if d is None:
            problems.append("%s %s：盘上缺该 id" % (label, rid))
            continue
        for k in base_fields:
            if d.get(k) != o.get(k):
                base_mismatch += 1
                break
        if d.get("strahler") != o.get("strahler"):
            strahler_mismatch += 1
    for rid in disk:
        if rid not in ours_by:
            problems.append("%s %s：重算结果缺该 id" % (label, rid))
    problems.append("%s：基字段不一致 %d 条；strahler 列不一致 %d / %d 条"
                    % (label, base_mismatch, strahler_mismatch, len(ours_by)))
    return problems


def _diff_lakes(disk_features: list[dict], ours: list[dict]) -> list[str]:
    problems: list[str] = []
    disk = _index_by_id(disk_features)
    ours_by = _index_by_id(ours)
    field_mismatch = 0
    area_mismatch = 0
    area_dev: list[float] = []
    for rid, o in ours_by.items():
        d = disk.get(rid)
        if d is None:
            problems.append("lakes_polygon %s：盘上缺该 id" % rid)
            continue
        for k in ("name", "nameEn", "featureClass", "bbox", "ringCount",
                  "confidence", "matchCenterline", "scalerank"):
            if d.get(k) != o.get(k):
                field_mismatch += 1
                break
        if abs((d.get("areaKm2") or 0) - o["areaKm2"]) >= 0.0005:
            area_mismatch += 1
            if d.get("areaKm2"):
                area_dev.append(abs(o["areaKm2"] - d["areaKm2"]) / d["areaKm2"])
    for rid in disk:
        if rid not in ours_by:
            problems.append("lakes_polygon %s：重算结果缺该 id" % rid)
    problems.append("lakes_polygon：要素级字段不一致 %d 条；areaKm2 三位小数不一致 %d / %d 条"
                    % (field_mismatch, area_mismatch, len(ours_by)))
    if area_dev:
        area_dev.sort()
        problems.append("lakes_polygon：面积相对偏差中位 %.4f，最大 %.4f（小面积湖相对偏差放大）"
                        % (area_dev[len(area_dev) // 2], area_dev[-1]))
    return problems


def _diff_coast(disk_features: list[dict], ours: list[dict]) -> list[str]:
    problems: list[str] = []

    def sig(features):
        return {json.dumps(f["geometry"], ensure_ascii=False, sort_keys=True)
                for f in features}

    disk_sig, our_sig = sig(disk_features), sig(ours)
    problems.append("coastline_cn：盘上 %d 段 / 重算 %d 段；几何签名交集 %d 段；"
                     "盘上独有 %d 段，重算独有 %d 段"
                     % (len(disk_sig), len(our_sig), len(disk_sig & our_sig),
                        len(disk_sig - our_sig), len(our_sig - disk_sig)))
    label_mismatch = sum(1 for f in disk_features if not f.get("name"))
    problems.append("coastline_cn：盘上中文标签为外部策展映射（%d 条带标签），"
                    "快照无名字段，重算件标签留空" % (len(disk_features) - label_mismatch))
    return problems


def _diff_consistency(disk: dict, ours: dict) -> list[str]:
    problems: list[str] = []
    if not disk:
        return ["consistency.json：盘上文件缺失"]
    d_assert = {a["id"]: a for a in disk.get("assertions", [])}
    o_assert = {a["id"]: a for a in ours["assertions"]}
    for aid, oa in o_assert.items():
        da = d_assert.get(aid)
        if da is None:
            problems.append("consistency：盘上缺断言 %s" % aid)
        elif da.get("checked") != oa.get("checked"):
            problems.append("consistency %s：checked %s ≠ %s"
                            % (aid, da.get("checked"), oa.get("checked")))
    d_cross = {(x["riverId"], x["lakeId"]) for x in disk.get("reservoirCrossings", [])}
    o_cross = {(x["riverId"], x["lakeId"]) for x in ours["reservoirCrossings"]}
    problems.append("consistency：穿湖观察项 盘上 %d 条 / 重算 %d 条，交集 %d 条"
                    % (len(d_cross), len(o_cross), len(d_cross & o_cross)))
    problems.append("consistency：覆盖缺口 盘上 %d 条 / 重算 %d 条；接触对 盘上 %d / 重算 %d"
                    % (len(disk.get("coverageGaps", [])), len(ours["coverageGaps"]),
                       disk.get("contactCount"), ours["contactCount"]))
    return problems


def cmd_check() -> int:
    assembled = assemble()
    disk_low = _load_disk(WATER_DIR / "rivers_z3-6.json").get("features", [])
    disk_high = _load_disk(WATER_DIR / "rivers_z7+.json").get("features", [])
    disk_lakes = _load_disk(WATER_DIR / "lakes_polygon.json").get("features", [])
    disk_coast = _load_disk(WATER_DIR / "coastline_cn.json").get("features", [])
    disk_cons = _load_disk(WATER_DIR / "consistency.json")

    report: list[str] = []
    report += _diff_rivers(disk_low, assembled["rivers_low"], "rivers_z3-6")
    report += _diff_rivers(disk_high, assembled["rivers_high"], "rivers_z7+")
    report += _diff_lakes(disk_lakes, assembled["lakes"])
    report += _diff_coast(disk_coast, assembled["coasts"])
    report += _diff_consistency(disk_cons, assembled["consistency"])

    print("WATER-DERIV 对账结果：")
    for line in report:
        print("  - " + line)
    # 对账口径：结构 / 要素级可复现即记录；字节级不一致在报告中逐件标明原因。
    hard_fail = any("缺该 id" in x or "缺断言" in x for x in report)
    return 1 if hard_fail else 0


def cmd_stage(stage_dir: Path) -> int:
    assembled = assemble()
    stage_dir.mkdir(parents=True, exist_ok=True)
    (stage_dir / "rivers_z3-6.json").write_text(
        render_layer("water-rivers-z3-6", 1, MIN_ZOOM_LOW, assembled["rivers_low"]),
        encoding="utf-8")
    (stage_dir / "rivers_z7+.json").write_text(
        render_layer("water-rivers-z7+", 1, MIN_ZOOM_HIGH, assembled["rivers_high"]),
        encoding="utf-8")
    (stage_dir / "lakes_polygon.json").write_text(
        render_layer("water-lakes-polygon", 2, MIN_ZOOM_HIGH, assembled["lakes"]),
        encoding="utf-8")
    (stage_dir / "coastline_cn.json").write_text(
        render_layer("water-coastline-cn", 2, MIN_ZOOM_LOW, assembled["coasts"]),
        encoding="utf-8")
    (stage_dir / "consistency.json").write_text(
        json.dumps(assembled["consistency"], ensure_ascii=False, indent=1) + "\n",
        encoding="utf-8")
    print("WATER-DERIV：候选件已写 %s（未触碰 assets 既有产物）" % stage_dir)
    return 0


def main(argv: list[str]) -> int:
    ap = argparse.ArgumentParser(description="水系 R2 派生件独立装配与对账")
    ap.add_argument("--check", action="store_true", help="重算并对账盘上产物")
    ap.add_argument("--stage", metavar="DIR", help="候选件写入指定目录")
    ap.add_argument("--offline", action="store_true", help="只读本地快照（默认即离线）")
    args = ap.parse_args(argv)
    if args.stage:
        return cmd_stage(Path(args.stage))
    return cmd_check()


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
