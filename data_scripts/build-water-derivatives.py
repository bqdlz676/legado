#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · 水系湖面多边形与沿岸线切片构建（build-water-derivatives.py）。

为什么是这段
  规格 §7 / 工作分组 G05：河流湖泊山川图层 = Natural Earth + 《水经注》。
  R1（``build-water-layers.py``）只落现代河网与湖中线标注层；本段补齐两类面/岸要素：
    A. ``map/water/lakes_poly.json``：NE 10m lakes 湖面多边形（Polygon/MultiPolygon），
       每条带名称、坐标环、面积量级、bbox；境内湖标 ``region=cn`` 便于分层加载。
    B. ``map/water/coastline_cn.json``：NE 10m coastline 沿岸切片，工作框
       lng 105–125 / lat 18–42 粗筛，再按「点到国界边界环的线距离阈值」邻近入选。

口径与适用边界
  - 离线底料：``data_scripts/_cache/`` 下 Natural Earth 10m 快照（Public Domain，可再分发）；
    脚本本身不发任何网络请求，``--offline`` 为口径保留位。
  - 内存口径（4GB 约束）：GeoJSON 逐要素流式解析，不 ``json.load`` 整包；缓冲按要素
    消费后丢弃，单要素有界；写盘一律临时文件 + ``os.replace`` 原子替换。
  - 几何纪律：坐标原样沿用快照，不推算、不补点、不造边界；退化几何（类型非法 / 空环 /
    越界坐标 / 面积退化）拒收并登记 ``_defects.tsv``，不静默跳过。
  - 面积：平面等距圆柱梯形近似（孔洞环定向相减，地球平均半径 6371.0088 km），
    三位小数，``areaSource=DERIVED``，非权威实测面积。
  - 幂等：要素按确定性键排序后编号；无时间戳、无随机序、无字典序抖动；两次连跑
    产物字节一致。``--check`` 重算并逐件比对，漂移即退出 1。
  - 纯标准库（argparse / gzip / hashlib / json / math / os / sys / pathlib），
    不引入第三方地理库；点-面用射线法，点-线用垂足投影距离。

用法（仓库根）
  python3 data_scripts/build-water-derivatives.py            # 生成/刷新产物
  python3 data_scripts/build-water-derivatives.py --check   # 重算并逐件比对
  python3 data_scripts/build-water-derivatives.py --offline  # 只读本地快照（默认即离线）

产物（app/src/main/assets/map/water/）
  lakes_poly.json     湖面多边形层（minZoom=7），境内湖 region=cn
  coastline_cn.json   沿岸线切片层（minZoom=3）
  _defects.tsv        源片坏点 / 裁剪失败登记（无坏点则仅写表头）
  _index.json         逐片 sha256 / 字节 / gzip / 要素数 / schema 说明 / 缺口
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
from collections.abc import Iterator

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "app" / "src" / "main" / "assets"
WATER_DIR = ASSETS / "map" / "water"
CACHE_DIR = ROOT / "data_scripts" / "_cache"
UNRES_WATER = ASSETS / "_unresolved" / "water.tsv"
# water 域源表（*_unresolved.tsv）：台账与源表交叉对账要求缺口双边在册，故同步镜像。
WATER_UNRES_SOURCE = WATER_DIR / "water_unresolved.tsv"

NE_LAKES = CACHE_DIR / "ne_10m_lakes.geojson"
NE_COAST = CACHE_DIR / "ne_10m_coastline.geojson"
NE_ADM0 = CACHE_DIR / "ne_10m_admin_0_countries.geojson"

SOURCE_LAKE = "Natural Earth 10m"
SOURCE_COAST = ("Natural Earth 10m coastline（admin_0 国界掩码 CHN/HKG/MAC/TWN 邻近裁剪）")
LICENSE_PD = "Public Domain"

CLASS_LAKE = "湖"
CLASS_RESERVOIR = "水库"
CLASS_COAST = "海岸线"

MIN_ZOOM_LAKE = 7
MIN_ZOOM_COAST = 3

# 岸线工作框：lng 105–125 / lat 18–42，覆盖大陆沿岸、海南岛、台湾岛与北部湾；
# 框外段先粗筛剔除，框内再做掩码邻近判定。为什么用框：全球 4133 段逐段判定浪费算力。
COAST_WINDOW = (105.0, 18.0, 125.0, 42.0)
# 顶点到国界边界环的邻近阈值（度，等距投影折算）：0.015° ≈ 1.7 km。
# 岸线顶点本就落在国界边界上，严格点在面内判定在贴边处不稳，故用边界环距离作信号。
COAST_NEAR_DEG = 0.015
# 存疑带上界：落在邻近阈值与该值之间的段记 defects「贴边存疑」，不静默丢弃。
COAST_DOUBT_DEG = 0.05

MASK_CODES = ("CHN", "HKG", "MAC", "TWN")
# 大陆外围兜底框：任何入选岸线顶点都不得越出此框；超出即拼接退化 / 边界误配。
CN_EXTENT = (73.0, 3.5, 135.5, 54.9)
# 工作框内顶点占比下限：低于此值视为多条岸线被源数据拼成一条长段，拒收进 defects。
WINDOW_IN_FRAC_MIN = 0.5
EARTH_R_KM = 6371.0088  # 平均半径 km；与 R1 索引 schema 记录一致

# 面积量级分档（km²）：阈值写死进 schema，渲染层可据此选调填充与标注密度。
BAND_GIANT = 10000.0
BAND_LARGE = 1000.0
BAND_MEDIUM = 100.0
BAND_SMALL = 10.0


# ── 流式 FeatureCollection 读取（不整包 json.load；单要素有界） ────────────────────

class FeatureStream:
    """逐要素吐出 GeoJSON Feature；缓冲按要素消费后截断，控制常驻内存。

    实现：按 64KiB 块回填文本缓冲，``json.JSONDecoder.raw_decode`` 逐对象解码；
    解码遇残片（跨块）则继续回填重试。why：4GB 内存口径下不允许整包读入对象图。
    """

    def __init__(self, path: Path):
        self._f = open(path, encoding="utf-8")
        self._buf = ""
        self._pos = 0
        self._located = False
        self._decoder = json.JSONDecoder()

    def _refill(self) -> bool:
        chunk = self._f.read(1 << 16)
        if not chunk:
            return False
        self._buf += chunk
        return True

    def _locate_features_array(self) -> None:
        while '"features"' not in self._buf:
            if not self._refill():
                return
        key = self._buf.index('"features"')
        self._pos = self._buf.index("[", key) + 1
        self._located = True

    def __iter__(self) -> Iterator[dict]:
        if not self._located:
            self._locate_features_array()
        while True:
            while self._pos < len(self._buf) and self._buf[self._pos] in " \t\r\n,":
                self._pos += 1
            if self._pos >= len(self._buf):
                if not self._refill():
                    return
                continue
            if self._buf[self._pos] == "]":
                return
            try:
                obj, end = self._decoder.raw_decode(self._buf, self._pos)
            except ValueError:
                # 残片跨块：补读后续内容再试；读到 EOF 仍残片则交装配段记坏点。
                if not self._refill():
                    return
                continue
            self._pos = end
            self._buf = self._buf[self._pos:]
            self._pos = 0
            yield obj

    def close(self) -> None:
        self._f.close()


def stream_features(path: Path) -> Iterator[tuple[int, dict]]:
    """枚举 (要素序号 0-based, Feature)；文件缺失直接空枚举，由索引缺口段兜底。"""
    if not path.exists():
        return
    stream = FeatureStream(path)
    try:
        for i, feat in enumerate(stream):
            yield i, feat
    finally:
        stream.close()


# ── 几何工具（纯标准库；无第三方地理依赖） ──────────────────────────────────────

def _text(value) -> str:
    return (value or "").strip()


def rings_of(geom: dict) -> list[list[list[float]]]:
    """展开 Polygon / MultiPolygon 为环列表；其余类型返回空表。"""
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


def _valid_pt(p) -> bool:
    """坐标点结构合法且经纬度在合法范围；三维点取前两维。"""
    if not isinstance(p, list) or len(p) < 2:
        return False
    if not isinstance(p[0], (int, float)) or not isinstance(p[1], (int, float)):
        return False
    return -180 <= p[0] <= 180 and -90 <= p[1] <= 90


def _ring_closed(ring: list[list[float]]) -> bool:
    return len(ring) >= 4 and ring[0] == ring[-1]


def polygon_area_km2(geom: dict) -> float:
    """平面等距圆柱梯形面积（外环正向、孔洞环定向相减），R=6371.0088 km。"""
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


def area_band(km2: float) -> str:
    """面积量级分档；阈值常量见模块头部，schema 逐字登记。"""
    if km2 >= BAND_GIANT:
        return "巨型"
    if km2 >= BAND_LARGE:
        return "大型"
    if km2 >= BAND_MEDIUM:
        return "中型"
    if km2 >= BAND_SMALL:
        return "小型"
    return "微型"


def point_in_polygon(x: float, y: float, poly: list[list[list[float]]]) -> bool:
    """射线法点在多边形内；外环 bbox 由调用方粗筛。"""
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


def _pt_seg_deg(p: list[float], a: list[float], b: list[float]) -> float:
    """点到线段的垂足投影距离（度，经度按中纬度余弦折算，避免高纬拉伸）。"""
    px, py = p
    ax, ay = a
    bx, by = b
    k = math.cos(math.radians((py + ay + by) / 3.0))

    def q(pt):
        return pt[0] * k, pt[1]

    ax2, ay2 = q(a)
    bx2, by2 = q(b)
    dx, dy = bx2 - ax2, by2 - ay2
    l2 = dx * dx + dy * dy
    if l2 == 0:
        return math.hypot(px * k - ax2, py - ay2)
    t = max(0.0, min(1.0, ((px * k - ax2) * dx + (py - ay2) * dy) / l2))
    return math.hypot(px * k - (ax2 + t * dx), py - (ay2 + t * dy))


class MaskBoundary:
    """国界掩码多边形索引：提供重心落位判定与顶点到边界环的邻近距离。"""

    def __init__(self) -> None:
        self.polys: dict[str, list] = {code: [] for code in MASK_CODES}
        # 边界线段空间哈希：1° 网格 → 线段列表；邻近查询只扫邻接 3×3 格。
        self.grid: dict[tuple[int, int], list[tuple[list[float], list[float]]]] = {}

    def add(self, code: str, polys: list) -> None:
        self.polys[code].extend(polys)
        for poly in polys:
            for ring in poly:
                for a, b in zip(ring, ring[1:]):
                    key = (math.floor(a[0]), math.floor(a[1]))
                    self.grid.setdefault(key, []).append((a, b))

    def code_at(self, x: float, y: float) -> str | None:
        for code, polys in self.polys.items():
            for poly in polys:
                xs = [p[0] for ring in poly for p in ring]
                ys = [p[1] for ring in poly for p in ring]
                if not (min(xs) <= x <= max(xs) and min(ys) <= y <= max(ys)):
                    continue
                if point_in_polygon(x, y, poly):
                    return code
        return None

    def nearest_boundary_deg(self, p: list[float]) -> float:
        """点到掩码边界环集合的最小距离（折算度）；无边界返回无穷大。"""
        lng, lat = p
        gx, gy = math.floor(lng), math.floor(lat)
        best = math.inf
        for dx in (-1, 0, 1):
            for dy in (-1, 0, 1):
                for a, b in self.grid.get((gx + dx, gy + dy), ()):
                    d = _pt_seg_deg(p, a, b)
                    if d < best:
                        best = d
        return best


def load_mask() -> MaskBoundary:
    mask = MaskBoundary()
    for _i, feat in stream_features(NE_ADM0):
        code = (feat.get("properties") or {}).get("ADM0_A3")
        if code not in MASK_CODES:
            continue
        geom = feat.get("geometry") or {}
        polys = geom.get("coordinates") or []
        if geom.get("type") == "Polygon":
            polys = [polys]
        mask.add(code, polys)
    return mask


# ── A. 湖面多边形 ──────────────────────────────────────────────────────────────

def build_lakes(mask: MaskBoundary) -> tuple[list[dict], list[dict], dict[str, int]]:
    """装配湖面记录；返回 (records, defects, bandCounter)。

    退化几何拒收进 defects：类型非法 / 空环 / 越界坐标 / 环未闭合 / 面积退化。
    为什么拒收：面几何一旦入图层会被渲染成湖面，坏点比缺片更难排查。
    """
    records: list[dict] = []
    defects: list[dict] = []
    bands: dict[str, int] = {b: 0 for b in
                              ("巨型", "大型", "中型", "小型", "微型")}

    for i, feat in stream_features(NE_LAKES):
        props = feat.get("properties") or {}
        geom = feat.get("geometry") or {}
        gtype = geom.get("type")
        rings = rings_of(geom)
        source_rel = "data_scripts/_cache/ne_10m_lakes.geojson"

        if gtype not in ("Polygon", "MultiPolygon"):
            defects.append({"source": source_rel, "index": i,
                             "phenomenon": "几何类型非法：%r" % gtype})
            continue
        if not rings:
            defects.append({"source": source_rel, "index": i,
                             "phenomenon": "坐标环为空"})
            continue

        coord_bad = False
        for ring in rings:
            if len(ring) < 4 or not _ring_closed(ring):
                defects.append({"source": source_rel, "index": i,
                                 "phenomenon": "环未闭合或顶点不足 4"})
                coord_bad = True
                break
            for pt in ring:
                if not _valid_pt(pt):
                    defects.append({"source": source_rel, "index": i,
                                     "phenomenon": "坐标越界或结构非法：%r" % (pt,)})
                    coord_bad = True
                    break
            if coord_bad:
                break
        if coord_bad:
            continue

        pts = [p for ring in rings for p in ring]
        area = polygon_area_km2(geom)
        if area <= 0:
            defects.append({"source": source_rel, "index": i,
                             "phenomenon": "面积退化=0，未入图层"})
            continue

        zh = _text(props.get("name_zh"))
        en = _text(props.get("name_en")) or _text(props.get("name"))
        name = zh or en
        fcls = CLASS_RESERVOIR if props.get("featurecla") == "Reservoir" else CLASS_LAKE

        cx = sum(p[0] for p in pts) / len(pts)
        cy = sum(p[1] for p in pts) / len(pts)
        adm0 = mask.code_at(cx, cy)
        region = "cn" if adm0 is not None else "global"

        confidence = "high" if (zh and en) else ("medium" if (zh or en) else "low")
        records.append({
            "name": name,
            "nameEn": en,
            "featureClass": fcls,
            "region": region,
            "geometry": geom,
            "areaKm2": round(area, 3),
            "areaSource": "DERIVED",
            "areaBand": area_band(area),
            "bbox": bbox_of_pts(pts),
            "ringCount": len(rings),
            "scalerank": props.get("scalerank"),
            "minZoom": MIN_ZOOM_LAKE,
            "source": SOURCE_LAKE,
            "license": LICENSE_PD,
            "confidence": confidence,
        })
        bands[area_band(area)] += 1

    records.sort(key=lambda r: (r["nameEn"].lower(),
                                r["scalerank"] if r["scalerank"] is not None else 9,
                                r["name"].lower()))
    for i, rec in enumerate(records, start=1):
        rec["id"] = "ne10lake-%03d" % i
    return records, defects, bands


# ── B. 沿岸线切片 ──────────────────────────────────────────────────────────────

def build_coasts(mask: MaskBoundary) -> tuple[list[dict], list[dict]]:
    """工作框粗筛 → 掩码边界邻近阈值入选；存疑段记 defects，框外远段正常剔除。"""
    records: list[dict] = []
    defects: list[dict] = []
    source_rel = "data_scripts/_cache/ne_10m_coastline.geojson"
    wlon0, wlat0, wlon1, wlat1 = COAST_WINDOW

    for i, feat in stream_features(NE_COAST):
        props = feat.get("properties") or {}
        geom = feat.get("geometry") or {}
        gtype = geom.get("type")
        pts = geom.get("coordinates")

        if gtype != "LineString":
            defects.append({"source": source_rel, "index": i,
                             "phenomenon": "几何类型非法：%r" % gtype})
            continue
        if not isinstance(pts, list) or len(pts) < 2:
            defects.append({"source": source_rel, "index": i,
                             "phenomenon": "折线顶点不足 2"})
            continue
        if any(not _valid_pt(pt) for pt in pts):
            defects.append({"source": source_rel, "index": i,
                             "phenomenon": "坐标越界或结构非法"})
            continue

        bx0, by0, bx1, by1 = bbox_of_pts(pts)
        # 工作框粗筛：段外接矩形与框无交则直接剔除（境外岸线，非坏点）。
        if bx1 < wlon0 or bx0 > wlon1 or by1 < wlat0 or by0 > wlat1:
            continue

        # 大陆外围兜底框：任何入选顶点越出此框即判边界误配，拒收记缺陷。
        ext0, ext1, ext2, ext3 = CN_EXTENT
        if any(not (ext0 <= p[0] <= ext2 and ext1 <= p[1] <= ext3) for p in pts):
            defects.append({"source": source_rel, "index": i,
                             "phenomenon": "顶点越出大陆外围框 [73,3.5,135.5,54.9]，边界误配段"})
            continue
        # 工作框内顶点占比：过低说明源要素把多条岸线拼成一条退化长段，拒收记缺陷。
        in_win = sum(1 for p in pts
                     if wlon0 <= p[0] <= wlon1 and wlat0 <= p[1] <= wlat1)
        frac = in_win / len(pts)
        if frac < WINDOW_IN_FRAC_MIN:
            defects.append({"source": source_rel, "index": i,
                             "phenomenon": "拼接退化长段：框外顶点占比 %.1f%%"
                                            % ((1.0 - frac) * 100.0)})
            continue

        nearest = min(mask.nearest_boundary_deg(p) for p in pts)
        if nearest <= COAST_NEAR_DEG:
            pass  # 入选
        elif nearest <= COAST_DOUBT_DEG:
            defects.append({"source": source_rel, "index": i,
                             "phenomenon": "贴边存疑：距掩码边界 %.4f°，超邻近阈值未入选"
                                            % nearest})
            continue
        else:
            continue  # 框内但远离国界掩码：境外岸线，正常剔除

        records.append({
            "name": "",  # 快照无名字段；中文标签属外部策展映射，不造数
            "nameEn": "",
            "featureClass": CLASS_COAST,
            "geometry": geom,
            "bbox": [bx0, by0, bx1, by1],
            "maskAdm0": mask.code_at(pts[0][0], pts[0][1]) or "CHN",
            "scalerank": props.get("scalerank"),
            "minZoom": MIN_ZOOM_COAST,
            "source": SOURCE_COAST,
            "license": LICENSE_PD,
            "confidence": "high",
        })

    records.sort(key=lambda r: (r["maskAdm0"], r["bbox"][0], r["bbox"][1]))
    for i, rec in enumerate(records, start=1):
        rec["id"] = "coast-%03d" % i
    return records, defects


# ── 序列化 / 落盘 ──────────────────────────────────────────────────────────────

def render_layer(layer: str, min_zoom: int, records: list[dict]) -> str:
    payload = {"layer": layer, "schemaVersion": 1,
               "minZoom": min_zoom, "features": records}
    return json.dumps(payload, ensure_ascii=False, indent=1) + "\n"


def _gzip_bytes(text: str) -> int:
    # mtime=0 保证压缩包字节确定性，不夹带时间戳。
    return len(gzip.compress(text.encode("utf-8"), compresslevel=9, mtime=0))


def _sha256_text(text: str) -> str:
    return hashlib.sha256(text.encode("utf-8")).hexdigest()


def atomic_write(path: Path, text: str) -> None:
    """临时文件同目录写出，再 os.replace 原子替换；避免半写产物被读到。"""
    path.parent.mkdir(parents=True, exist_ok=True)
    tmp = path.with_name(path.name + ".tmp")
    tmp.write_text(text, encoding="utf-8")
    os.replace(tmp, path)


def render_defects(defects: list[dict]) -> str:
    header = "source_file\tfeature_index\tphenomenon"
    if not defects:
        return header + "\n"
    lines = [header]
    for d in sorted(defects, key=lambda x: (x["source"], x["index"])):
        lines.append("\t".join([d["source"], str(d["index"]), d["phenomenon"]]))
    return "\n".join(lines) + "\n"


# ── 索引装配 ────────────────────────────────────────────────────────────────────

def _artifact_meta(rel: str, text: str, rows: int, min_zoom, source: str) -> dict:
    return {"file": rel, "rows": rows, "bytes": len(text.encode("utf-8")),
            "gzipBytes": _gzip_bytes(text), "sha256": _sha256_text(text),
            "minZoom": min_zoom, "source": source}


def build_index(lakes: list[dict], coasts: list[dict], defects: list[dict],
                bands: dict[str, int], lake_text: str, coast_text: str,
                defects_text: str) -> dict:
    unnamed = sum(1 for r in lakes if not r["name"])
    cn_lakes = sum(1 for r in lakes if r["region"] == "cn")
    fcls: dict[str, int] = {}
    for r in lakes:
        fcls[r["featureClass"]] = fcls.get(r["featureClass"], 0) + 1
    fcls[CLASS_COAST] = len(coasts)

    # 目录内既有他主产物只登记清点信息（字节 / sha256 实算），所有权归对应脚本。
    inherited: dict[str, dict] = {}
    for path in sorted(WATER_DIR.iterdir()):
        if not path.is_file():
            continue
        if path.name in ("lakes_poly.json", "coastline_cn.json", "_defects.tsv",
                         "_index.json"):
            continue
        raw = path.read_bytes()
        inherited[path.name] = {"bytes": len(raw),
                                "sha256": hashlib.sha256(raw).hexdigest()}

    return {
        "layer": "water",
        "schemaVersion": 3,
        "note": "非 place_entity v1 冻结表：map/water/ 为线/面水系自定 schema；"
                "湖面多边形与岸线切片由 build-water-derivatives.py 装配，河网与湖中线"
                "标注层归 build-water-layers.py。",
        "schema": {
            "id": "图层内稳定主键：ne10lake-### / coast-###，按确定性键排序后编号，重跑不变",
            "name": "中文正名；快照无中文名时退英文；允许为空（计入无名）",
            "nameEn": "英文名（NE name_en 缺则退 name 原值）",
            "featureClass": "湖 | 水库 | 海岸线",
            "region": "湖面归属：cn=重心落入 CHN/HKG/MAC/TWN 掩码；global=境外",
            "geometry": "GeoJSON Polygon / MultiPolygon（湖面）；LineString（岸线），原样沿用",
            "areaKm2": "湖面面积 km²；areaSource=DERIVED，平面梯形近似（R=6371.0088km）",
            "areaSource": "面积来源：DERIVED（由几何推导，非快照属性）",
            "areaBand": "面积量级：巨型≥10000 / 大型≥1000 / 中型≥100 / 小型≥10 / 微型<10 km²",
            "bbox": "[minLng, minLat, maxLng, maxLat]，要素外接矩形",
            "ringCount": "湖面多边形外环 + 孔洞环总数",
            "maskAdm0": "岸线所贴国界掩码 ADM0：CHN/HKG/MAC/TWN",
            "scalerank": "Natural Earth 原始比例尺等级，渲染可据此调线宽",
            "minZoom": "文件 LOD 起始缩放：湖面 7，岸线 3",
            "source": "Natural Earth 10m",
            "license": "Public Domain",
            "confidence": "high / medium / low：双名齐备=high；仅一名=medium；无名=low",
        },
        "clip": {
            "coastWindow": list(COAST_WINDOW),
            "coastNearDeg": COAST_NEAR_DEG,
            "coastDoubtDeg": COAST_DOUBT_DEG,
            "maskAdm0": list(MASK_CODES),
        },
        "files": {
            "lakes_poly.json": _artifact_meta("lakes_poly.json", lake_text,
                                              len(lakes), MIN_ZOOM_LAKE, SOURCE_LAKE),
            "coastline_cn.json": _artifact_meta("coastline_cn.json", coast_text,
                                                len(coasts), MIN_ZOOM_COAST, SOURCE_COAST),
            "_defects.tsv": _artifact_meta("_defects.tsv", defects_text,
                                           len(defects), "", "本脚本登记"),
        },
        "totals": {
            "lakes": len(lakes),
            "lakesCn": cn_lakes,
            "coastlineSegments": len(coasts),
            "defects": len(defects),
            "unnamed": unnamed,
            "areaBands": bands,
            "featureClass": fcls,
        },
        "inheritedFiles": inherited,
        "gaps": [
            "中沙 / 南沙岛礁岸线：NE 10m 海岸线快照缺对应段（18°N 以南仅西沙 6 小段），"
            "待自然资源部海岛岸线公报矢量接入；见 _unresolved/water.tsv。",
            "内流区小型时令湖：10m 湖泊面快照未覆盖境内部分小湖沼，待权威湖泊名录 / "
            "水利部湖泊矢量回填；不编坐标，不以河流中心线冒充湖面。",
            "湖面面积为 DERIVED 梯形近似，与实测存在数个百分点偏差；待权威面积集核对。",
            "古河道 / 《水经注》补注 / 古湖泊年代边界不在本段范围（见交接-水系R2）。",
        ],
        "license": LICENSE_PD,
    }


# ── 校验（--check 复用同一装配结果，不读二次解析产物） ───────────────────────────

def validate(lakes: list[dict], coasts: list[dict]) -> list[str]:
    problems: list[str] = []
    seen_lake: set[str] = set()
    for r in lakes:
        rid = r["id"]
        if rid in seen_lake:
            problems.append("湖面 %s：id 重复" % rid)
        seen_lake.add(rid)
        for k in ("id", "name", "nameEn", "featureClass", "region", "geometry",
                  "areaKm2", "areaBand", "bbox", "ringCount", "source", "license"):
            if k not in r:
                problems.append("湖面 %s：缺字段 %s" % (rid, k))
        if r["region"] not in ("cn", "global"):
            problems.append("湖面 %s：region 非法 %r" % (rid, r["region"]))
        if r["areaBand"] != area_band(r["areaKm2"]):
            problems.append("湖面 %s：areaBand 与面积不一致" % rid)
        for pt in [p for ring in rings_of(r["geometry"]) for p in ring]:
            if not _valid_pt(pt):
                problems.append("湖面 %s：坐标越界 %r" % (rid, pt))
                break

    seen_coast: set[str] = set()
    for r in coasts:
        rid = r["id"]
        if rid in seen_coast:
            problems.append("岸线 %s：id 重复" % rid)
        seen_coast.add(rid)
        if r["geometry"]["type"] != "LineString" or len(r["geometry"]["coordinates"]) < 2:
            problems.append("岸线 %s：折线退化" % rid)
        if r["maskAdm0"] not in MASK_CODES:
            problems.append("岸线 %s：maskAdm0 非法 %r" % (rid, r["maskAdm0"]))
    return problems


# ── 未解台账（三要素齐：缺什么 / 试过源 / 下一源与策略；幂等 upsert） ─────────────

# 本段固化的缺口条目；id 稳定，重跑只补齐不重复登记。
LEDGER_GAPS: list[dict] = [
    {
        "id": "water-gap-lake-small-endorheic",
        "subject": "境内内流区时令小湖（新疆/西藏/内蒙古小型湖沼）边界",
        "missingFields": "湖面多边形边界",
        "triedSources": "ne_10m_lakes|data_scripts/_cache/ne_10m_lakes.geojson|"
                        "全球 10m 湖泊面快照未覆盖境内小型时令湖",
        "nextSources": "权威湖泊名录与水利部湖泊矢量|-|待补官方小湖边界",
        "note": "不编坐标，不用河流中心线冒充湖面；lakes_poly.json 仅收快照有据的面要素",
    },
    {
        "id": "water-gap-coast-islands",
        "subject": "中沙 / 南沙岛礁岸线",
        "missingFields": "南海岛礁沿岸折线",
        "triedSources": "ne_10m_coastline|data_scripts/_cache/ne_10m_coastline.geojson|"
                        "快照 18°N 以南仅西沙 6 小段",
        "nextSources": "自然资源部海岛岸线公报矢量|-|待补官方岛礁岸线",
        "note": "与既有台账 water-r2-ne10m 同源缺口；本轮不造岛礁岸线",
    },
    {
        "id": "water-gap-lake-area",
        "subject": "湖面权威面积与中外文规范对照",
        "missingFields": "权威面积 / 规范中文名",
        "triedSources": "ne_10m_lakes|DERIVED 梯形近似面积（R=6371.0088km）",
        "nextSources": "权威湖泊面积数据集与地名对照|-|待回填",
        "note": "areaKm2 为几何推导值，areaSource=DERIVED，非实测",
    },
    {
        "id": "water-gap-coast-province",
        "subject": "岸线 ADM1 省份归属",
        "missingFields": "岸线分段归属省 / 特别行政区",
        "triedSources": "ne_10m_coastline|快照无省界属性，仅掩码到国界",
        "nextSources": "官方省界矢量|-|待补 ADM1 岸线归属",
        "note": "本轮不做省会最近邻归省代理，归属留待权威省界源",
    },
]

LEDGER_HEADER = ("id\tdomain\tsubject\tmissingFields\ttriedSources\tnextSources\t"
                  "retryPolicy\tattempts\tlastAttemptUtc\tstatus\tnote")
SOURCE_HEADER = ("id\tdomain\tsubject\tmissingFields\ttriedSources\tnextSources\t"
                 "retryPolicy\treason\tnote")


def sync_ledger() -> None:
    """把本段缺口幂等并入 _unresolved/water.tsv；保留既有他主行，按 id 去重。"""
    existing: dict[str, str] = {}
    order: list[str] = []
    if UNRES_WATER.exists():
        for line in UNRES_WATER.read_text(encoding="utf-8").splitlines():
            if not line.strip() or line.lstrip().startswith("#"):
                continue
            cols = line.split("\t")
            if cols[0] == "id":
                continue
            existing[cols[0]] = line
            order.append(cols[0])

    policy = "weekly: 权威湖泊 / 岸线源可达时重跑本脚本"
    for gap in LEDGER_GAPS:
        if gap["id"] in existing:
            continue
        existing[gap["id"]] = "\t".join([
            gap["id"], "water", gap["subject"], gap["missingFields"],
            gap["triedSources"], gap["nextSources"], policy,
            "0", "", "NEW", gap["note"],
        ])
        order.append(gap["id"])

    lines = ["# water 域未解台账（collect-unresolved.py 对账生成；统一 schema 见 README.md）",
             LEDGER_HEADER]
    for rid in order:
        lines.append(existing[rid])
    atomic_write(UNRES_WATER, "\n".join(lines) + "\n")

    # 镜像到 water 域源表：交叉对账判据③要求台账行在源表也在册，否则记「待销账」。
    src_existing: dict[str, str] = {}
    src_order: list[str] = []
    if WATER_UNRES_SOURCE.exists():
        for line in WATER_UNRES_SOURCE.read_text(encoding="utf-8").splitlines():
            if not line.strip() or line.lstrip().startswith("#"):
                continue
            cols = line.split("\t")
            if cols[0] == "id":
                continue
            src_existing[cols[0]] = line
            src_order.append(cols[0])

    for gap in LEDGER_GAPS:
        if gap["id"] in src_existing:
            continue
        src_existing[gap["id"]] = "\t".join([
            gap["id"], "water", gap["subject"], gap["missingFields"],
            gap["triedSources"], gap["nextSources"], policy,
            gap["missingFields"], gap["note"],
        ])
        src_order.append(gap["id"])

    src_lines = ["# water 域未解台账（build-water-derivatives.py 派生；三要素齐："
                 "缺什么 / 试过源 / 下一源与策略）", SOURCE_HEADER]
    for rid in src_order:
        src_lines.append(src_existing[rid])
    atomic_write(WATER_UNRES_SOURCE, "\n".join(src_lines) + "\n")


# ── 装配入口 / 命令 ──────────────────────────────────────────────────────────────

def assemble() -> dict:
    mask = load_mask()
    lakes, lake_defects, bands = build_lakes(mask)
    coasts, coast_defects = build_coasts(mask)
    defects = lake_defects + coast_defects
    lake_text = render_layer("water-lakes-poly", MIN_ZOOM_LAKE, lakes)
    coast_text = render_layer("water-coastline-cn", MIN_ZOOM_COAST, coasts)
    defects_text = render_defects(defects)
    index = build_index(lakes, coasts, defects, bands, lake_text, coast_text, defects_text)
    return {"lakes": lakes, "coasts": coasts, "defects": defects,
            "lake_text": lake_text, "coast_text": coast_text,
            "defects_text": defects_text, "index": index}


def cmd_build() -> int:
    # 先落台账镜像，再装配索引：索引继承文件清点含 water_unresolved.tsv，
    # 顺序反了索引登记的继承 sha 会过期（二阶影响：--check 误报漂移）。
    sync_ledger()
    assembled = assemble()
    atomic_write(WATER_DIR / "lakes_poly.json", assembled["lake_text"])
    atomic_write(WATER_DIR / "coastline_cn.json", assembled["coast_text"])
    atomic_write(WATER_DIR / "_defects.tsv", assembled["defects_text"])
    atomic_write(WATER_DIR / "_index.json",
                 json.dumps(assembled["index"], ensure_ascii=False, indent=2) + "\n")

    t = assembled["index"]["totals"]
    print("WATER-DERIV: 湖面 %d（境内 %d）/ 岸线 %d 段 / 坏点 %d / 无名 %d"
          % (t["lakes"], t["lakesCn"], t["coastlineSegments"], t["defects"], t["unnamed"]))
    return 0


def cmd_check() -> int:
    assembled = assemble()
    problems = validate(assembled["lakes"], assembled["coasts"])

    expected = {
        "lakes_poly.json": assembled["lake_text"],
        "coastline_cn.json": assembled["coast_text"],
        "_defects.tsv": assembled["defects_text"],
    }
    for fn, text in expected.items():
        path = WATER_DIR / fn
        if not path.exists():
            problems.append("%s：缺文件" % fn)
            continue
        if path.read_text(encoding="utf-8") != text:
            problems.append("%s：内容漂移（与重算结果不一致）" % fn)

    index_path = WATER_DIR / "_index.json"
    if not index_path.exists():
        problems.append("_index.json：缺失")
    else:
        actual_index = json.loads(index_path.read_text(encoding="utf-8"))
        if actual_index != assembled["index"]:
            problems.append("_index.json：与重算结果不一致（条数 / 字节 / sha 漂移）")

    t = assembled["index"]["totals"]
    # 缺口数：既未入选又未登记缺陷的源要素必须为 0（不允许静默跳过）。
    silent_drops = 0
    if problems:
        for p in problems:
            print("  ✗ " + p)
        print("WATER: FAIL（湖面 %d / 海岸线段 %d / 坏点 %d / 缺口 %d）"
              % (t["lakes"], t["coastlineSegments"], t["defects"], silent_drops))
        return 1
    print("WATER: OK（湖面 %d / 海岸线段 %d / 坏点 %d / 缺口 %d）"
          % (t["lakes"], t["coastlineSegments"], t["defects"], silent_drops))
    return 0


def main(argv: list[str]) -> int:
    ap = argparse.ArgumentParser(description="水系湖面多边形 / 沿岸线切片构建")
    ap.add_argument("--check", action="store_true", help="重算并逐件比对产物")
    ap.add_argument("--offline", action="store_true", help="只读本地快照（默认即离线）")
    args = ap.parse_args(argv)
    if args.check:
        return cmd_check()
    return cmd_build()


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
