#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · 战役/路线「地形与今地」旁表生成器（纯标准库、离线、幂等）。

为什么有这一件
  地图上每个战役中心 / 路线折点都要说清两件事：脚下海拔与起伏坡度（地形层），
  今天落在哪个省 / 市 / 县（今地层）。本生成器只读既有战役 JSON、routes.tsv、
  center_evidence.tsv、heightmaps 已部署片与 modern 行政区底表，产出四张旁表：

    map/campaigns/terrain_profile.tsv            地形取样主表（154 战役 + 462 折点）
    map/campaigns/terrain_profile_unresolved.tsv 地形未解（具体成因，不留「待人工」）
    map/campaigns/modern_locate.tsv             今地绑定主表
    map/campaigns/modern_locate_unresolved.tsv 今地未解（具体成因）

口径
  地形：
    - 战役点取样链：战役 z10 片 → 战役 z9 母片 → 世界 z8 → z7 → z6；
      路线折点取样链：世界 z8 → z7 → z6 → 所属战役 z10 → z9 母片。
    - 解码沿用 terrain_common 的 Terrarium 公式，不另立高程公式。
    - elev_m 中心双线性采样；relief_m = 中心与四邻可用样本的最大最小差；
      slope_pct = 中心与四邻平均高差 / 片内像元间距（米/像元）×100。
    - 置信度：high=中心片内四邻全采到；medium=跨片拼接或有邻点缺失；
      low=全链无片，主表留空值但保留行。
  今地：
    - center_evidence.tsv 在册的 101 场战役直接复用其今地基准点，不重算成另一个答案；
      其余点在 CN 分片 / world_shards / world_adm / world_adm1 / 合并世界地名 /
      GeoNames CN 快照里按经纬最近邻绑定。
    - source 枚举：existing-evidence / geonames / nearest-shard。

红线（与任务书硬约束一致）
  不改 map/campaigns/*.json、routes.tsv、center_evidence.tsv；不改 heightmaps 任何片；
  不改 entity/*、people/*、books/、.kt 与契约；不跑 data-manifest.py --update；
  不联网生成主表（--verify-sample 复核模式才按白名单回源）；不本地编译；不做 git 写。

用法（仓库根）
  python3 data_scripts/build-campaign-terrain-locate.py            生成四张旁表
  python3 data_scripts/build-campaign-terrain-locate.py --check    重算并逐字节比对
  python3 data_scripts/build-campaign-terrain-locate.py --verify-sample
      确定性抽 8 点（≥2 个战役 z10 片）联网回源复算高程，差 >1 m 记失败
"""
from __future__ import annotations

import argparse
import csv
import glob
import hashlib
import json
import math
import os
import sys
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parent.parent
ASSETS = REPO_ROOT / "app" / "src" / "main" / "assets" / "map"
CAMPAIGN_DIR = ASSETS / "campaigns"
ROUTES_TSV = CAMPAIGN_DIR / "routes.tsv"
EVIDENCE_TSV = CAMPAIGN_DIR / "center_evidence.tsv"
HEIGHT_ROOT = ASSETS / "heightmaps"
WORLD_ROOT = HEIGHT_ROOT / "world"
BATTLE_ROOT = HEIGHT_ROOT / "battle"
MODERN_DIR = ASSETS / "modern"

TERRAIN_TSV = CAMPAIGN_DIR / "terrain_profile.tsv"
TERRAIN_UNRES = CAMPAIGN_DIR / "terrain_profile_unresolved.tsv"
LOCATE_TSV = CAMPAIGN_DIR / "modern_locate.tsv"
LOCATE_UNRES = CAMPAIGN_DIR / "modern_locate_unresolved.tsv"

# 深海带下限（与 heightmaps 索引 bandMeters.min=-500 对齐）：低于此值视为片内深水。
DEEP_WATER_M = -500.0
# 今地绑定半径：最近候选超过该距离判远域 / 落海未解。
BIND_RADIUS_KM = 150.0
# 县界等距判定阈值：前两名候选距离差小于 2 km 且同级，记三向等距未解。
TIE_KM = 2.0
# Web Mercator 赤道周长（米），用于片内像元间距。
EQUATOR_M = 40075016.686

sys.path.insert(0, str(REPO_ROOT / "data_scripts"))
import terrain_common as tc  # noqa: E402  复用 Terrarium 解码与瓦片几何，口径不漂移


# ---------------------------------------------------------------------------
# 通用 TSV 读取（跳过 # 注释行；首条非注释行为表头）
# ---------------------------------------------------------------------------

def _read_tsv(path: Path) -> tuple[list[str], list[list[str]]]:
    """返回 (表头, 数据行)；文件缺失返回空表。

    表头行可能写成 ``# col_a\\tcol_b``（注释头）：含至少一个制表符的 # 行判为
    表头并剥掉前导 ``# ``；纯文字说明行（无制表符）跳过。若把表头当数据行，
    会静默丢掉首条记录——本仓 TSV 表头与首行同形，必须按制表符区分。
    """
    if not path.exists():
        return [], []
    header: list[str] = []
    rows: list[list[str]] = []
    with open(path, encoding="utf-8", errors="ignore") as fh:
        for raw in fh:
            line = raw.rstrip("\n").rstrip("\r")
            if not line.strip():
                continue
            if line.lstrip().startswith("#"):
                if not header and line.count("\t") >= 1:
                    header = [c.lstrip("# ").strip() for c in line.split("\t")]
                continue
            cols = line.split("\t")
            if not header:
                header = cols
            else:
                rows.append(cols)
    return header, rows


def _parse_coord(text: str) -> tuple[float, float] | None:
    """解析 `经度,纬度`；空串 / 非法返回 None。"""
    text = (text or "").strip()
    if not text or "," not in text:
        return None
    try:
        lon_s, lat_s = text.split(",", 1)
        return float(lon_s), float(lat_s)
    except ValueError:
        return None


# ---------------------------------------------------------------------------
# 取样点装载：154 战役中心 + 462 路线折点
# ---------------------------------------------------------------------------

def load_points() -> tuple[list[dict], list[dict]]:
    """返回 (battles, routes)；每个点带 kind/key/lon/lat/slug。"""
    battles: list[dict] = []
    for p in sorted(CAMPAIGN_DIR.glob("*.json")):
        doc = json.loads(p.read_text(encoding="utf-8"))
        center = (doc.get("terrainFocus") or {}).get("center")
        slug = doc["id"]
        if not center:
            battles.append({"kind": "battle", "key": slug, "lon": None,
                            "lat": None, "slug": slug})
            continue
        battles.append({"kind": "battle", "key": slug,
                        "lon": round(float(center[0]), 5),
                        "lat": round(float(center[1]), 5), "slug": slug})

    routes: list[dict] = []
    _header, rows = _read_tsv(ROUTES_TSV)
    for cols in rows:
        # 列序：route_id battle_slug side from to via seq coord method book line
        #       seg_order seg_date retreat ferry river_cross
        route_id = cols[0] if len(cols) > 0 else ""
        slug = cols[1] if len(cols) > 1 else ""
        seg_order = cols[10] if len(cols) > 10 else ""
        seq = cols[6] if len(cols) > 6 else ""
        coord = _parse_coord(cols[7] if len(cols) > 7 else "")
        # seg_order 同一路由内重复（实为著作出处行号），顶点序取 seq；
        # 主键三件套才唯一，否则同路由多折点互相覆盖。
        key = f"{route_id}#{seg_order}#{seq}"
        if coord is None:
            routes.append({"kind": "route", "key": key, "lon": None,
                           "lat": None, "slug": slug, "route_id": route_id,
                           "seg_order": seg_order})
        else:
            lon, lat = coord
            routes.append({"kind": "route", "key": key,
                           "lon": round(lon, 5), "lat": round(lat, 5),
                           "slug": slug, "route_id": route_id,
                           "seg_order": seg_order})
    routes.sort(key=lambda r: (r["route_id"], r["seg_order"]))
    battles.sort(key=lambda b: b["key"])
    return battles, routes


# ---------------------------------------------------------------------------
# 地形取样
# ---------------------------------------------------------------------------

# 四邻方向：正北 / 东 / 南 / 西。
NEIGHBORS = (("N", 0, -1), ("E", 1, 0), ("S", 0, 1), ("W", -1, 0))

# 瓦片缓存：路径 → (w, h, ch, px) 或 None（缺片）。
_TILE_CACHE: dict[Path, tuple | None] = {}


def _load_tile(path: Path) -> tuple | None:
    if path in _TILE_CACHE:
        return _TILE_CACHE[path]
    body = None
    if path.exists() and path.stat().st_size > 0:
        body = path.read_bytes()
    decoded = None
    if body is not None:
        try:
            decoded = tc.decode_png(body)
        except Exception:
            decoded = None
    _TILE_CACHE[path] = decoded
    return decoded


def _layer_dirs(kind: str, slug: str) -> list[tuple[str, int, Path]]:
    """取样链：(层级名, zoom, 目录)；战役点与路线折点顺序不同。"""
    battle_chain = [
        ("battle-z10", 10, BATTLE_ROOT / "z10" / slug),
        ("battle-z9", 9, BATTLE_ROOT / "z9" / slug),
        ("world-z8", 8, WORLD_ROOT / "z8"),
        ("world-z7", 7, WORLD_ROOT / "z7"),
        ("world-z6", 6, WORLD_ROOT / "z6"),
    ]
    route_chain = [
        ("world-z8", 8, WORLD_ROOT / "z8"),
        ("world-z7", 7, WORLD_ROOT / "z7"),
        ("world-z6", 6, WORLD_ROOT / "z6"),
        ("battle-z10", 10, BATTLE_ROOT / "z10" / slug),
        ("battle-z9", 9, BATTLE_ROOT / "z9" / slug),
    ]
    return battle_chain if kind == "battle" else route_chain


def _pixel_meters(z: int, lat: float) -> float:
    """片内像元边长（米）：Web Mercator 等距圆柱像元间距随纬度收缩。"""
    return EQUATOR_M / 256.0 / (2 ** z) * math.cos(math.radians(lat))


def _sample_at(z: int, x: int, y: int, layer_dir: Path,
               lon: float, lat: float) -> dict:
    """在指定层片内采样中心与四邻；返回取样结果字典。"""
    tile_path = layer_dir / f"{x}_{y}.png"
    decoded = _load_tile(tile_path)
    if decoded is None:
        return {"ok": False, "reason": "无片可取"}
    w, h, ch, px = decoded
    n = 2 ** z
    fx = (lon + 180.0) / 360.0 * n * 256.0 - x * 256.0
    fy = (1 - math.log(math.tan(math.radians(lat)) + 1 / math.cos(math.radians(lat)))
          / math.pi) / 2 * n * 256.0 - y * 256.0
    fx = max(0.0, min(w - 1.001, fx))
    fy = max(0.0, min(h - 1.001, fy))

    center = tc.bilinear_elev(px, ch, w, h, fx, fy)
    neighbors: dict[str, float] = {}
    cross_tile = False
    missing_dirs: list[str] = []

    for dir_name, dx, dy in NEIGHBORS:
        nx, ny = fx + dx, fy + dy
        if 0.0 <= nx <= w - 1.001 and 0.0 <= ny <= h - 1.001:
            neighbors[dir_name] = tc.bilinear_elev(px, ch, w, h, nx, ny)
            continue
        # 邻点越出本片：跨片取相邻瓦片的边缘像素。
        ax = x + (1 if nx >= w else (-1 if nx < 0 else 0))
        ay = y + (1 if ny >= h else (-1 if ny < 0 else 0))
        adj = _load_tile(layer_dir / f"{ax}_{ay}.png")
        if adj is None:
            missing_dirs.append(dir_name)
            continue
        aw, ah, ach, apx = adj
        local_x = nx - w if nx >= w else (nx + w if nx < 0 else nx)
        local_y = ny - h if ny >= h else (ny + h if ny < 0 else ny)
        local_x = max(0.0, min(aw - 1.001, local_x))
        local_y = max(0.0, min(ah - 1.001, local_y))
        neighbors[dir_name] = tc.bilinear_elev(apx, ach, aw, ah, local_x, local_y)
        cross_tile = True

    samples = [center] + list(neighbors.values())
    relief = max(samples) - min(samples) if len(samples) >= 2 else 0.0
    if neighbors:
        mean_diff = sum(abs(center - v) for v in neighbors.values()) / len(neighbors)
        slope_pct = mean_diff / _pixel_meters(z, lat) * 100.0
    else:
        slope_pct = None

    if not missing_dirs and not cross_tile:
        confidence = "high"
    else:
        confidence = "medium"
    return {
        "ok": True, "tile": tile_path, "pixel": f"{int(fx)}_{int(fy)}",
        "zoom": z, "layer": layer_dir.name, "center": center,
        "neighbors": neighbors, "relief": relief, "slope_pct": slope_pct,
        "cross_tile": cross_tile, "missing_dirs": missing_dirs,
        "confidence": confidence,
    }


def sample_terrain(point: dict) -> dict:
    """按取样链逐片尝试；返回主表行字段与未解成因。"""
    if point["lon"] is None:
        return {"elev_m": "", "relief_m": "", "slope_pct": "", "tile": "",
                "pixel": "", "confidence": "low", "unresolved": True,
                "reason": "无坐标：路线折点 coord 留空（route_unresolved.tsv 在册）",
                "note": ""}

    last_missing: list[str] = []
    for layer_name, z, layer_dir in _layer_dirs(point["kind"], point["slug"]):
        x, y = tc.lonlat_to_tile(point["lon"], point["lat"], z)
        res = _sample_at(z, x, y, layer_dir, point["lon"], point["lat"])
        if res["ok"]:
            reasons: list[str] = []
            note_bits = [f"layer={layer_name}", f"zoom=z{z}"]
            if res["center"] < DEEP_WATER_M:
                reasons.append(f"片内深水值：中心高程 {res['center']:.1f} m（低于 band 下限 -500）")
            if res["missing_dirs"]:
                reasons.append("跨片缺邻：" + "/".join(res["missing_dirs"]) + " 邻片缺失")
            rel_path = res["tile"].relative_to(REPO_ROOT).as_posix()
            return {
                "elev_m": f"{res['center']:.1f}",
                "relief_m": f"{res['relief']:.1f}",
                "slope_pct": "" if res["slope_pct"] is None
                else f"{res['slope_pct']:.1f}",
                "tile": rel_path, "pixel": res["pixel"],
                "confidence": res["confidence"],
                "unresolved": bool(reasons),
                "reason": "；".join(reasons),
                "note": ";".join(note_bits),
                "_sample": res,
            }
        last_missing.append(layer_name)

    outside_cn = not (73.0 <= point["lon"] <= 135.0 and 18.0 <= point["lat"] <= 54.0)
    if outside_cn:
        reason = ("境外无片：世界 z8/z7/z6 仅覆盖中国框，战役 z10 3×3 环与 z9 "
                  "母片均未含此折点")
    else:
        reason = "无片可取：" + "→".join(last_missing) + " 全链缺片"
    return {"elev_m": "", "relief_m": "", "slope_pct": "", "tile": "",
            "pixel": "", "confidence": "low", "unresolved": True,
            "reason": reason, "note": ""}


# ---------------------------------------------------------------------------
# 今地绑定
# ---------------------------------------------------------------------------

def load_evidence() -> dict[str, dict]:
    """center_evidence.tsv 在册战役：slug → 基准点 / 基准坐标 / 推算坐标 / 方法。"""
    ev: dict[str, dict] = {}
    _header, rows = _read_tsv(EVIDENCE_TSV)
    for cols in rows:
        if len(cols) < 11:
            continue
        slug = cols[0]
        ev[slug] = {
            "place": cols[1].strip(),
            "base": cols[2].strip(),
            "base_coord": _parse_coord(cols[3]),
            "coord": _parse_coord(cols[8]),
            "method": cols[9].strip(),
            "confidence": cols[10].strip(),
        }
    return ev


def _load_modern_index() -> dict[tuple[int, int], list[tuple]]:
    """把各现代底表收进 1° 经纬网格桶；只留省 / 市 / 县与聚落地名。"""
    grid: dict[tuple[int, int], list[tuple]] = {}

    def add(lon: float, lat: float, name: str, level: str,
            province: str, city: str, source: str) -> None:
        name = (name or "").strip()
        if not name or lon is None:
            return
        key = (int(math.floor(lon)), int(math.floor(lat)))
        grid.setdefault(key, []).append(
            (lon, lat, name, level, province, city, source))

    # CN 分片：省 / 市 / 县三级（乡镇级条目不进今地最近邻，避免压过治所）。
    for path in sorted(glob.glob(str(MODERN_DIR / "shards" / "CN-*.tsv"))):
        header, rows = _read_tsv(Path(path))
        idx = {c: i for i, c in enumerate(header)}
        name_i = idx.get("name", 1)
        coord_i = idx.get("coord", 3)
        level_i = idx.get("level", 10)
        parent_i = idx.get("parent_code", 11)
        code_i = idx.get("code", 0)
        # code → 名称 / 父级 留作省市挂接。
        code_map: dict[str, tuple[str, str]] = {}
        for cols in rows:
            if len(cols) <= max(name_i, coord_i, level_i, parent_i, code_i):
                continue
            code = cols[code_i].strip()
            code_map[code] = (cols[name_i].strip(), cols[parent_i].strip())
        for cols in rows:
            if len(cols) <= max(name_i, coord_i, level_i, parent_i, code_i):
                continue
            level = cols[level_i].strip()
            if level not in ("province", "city", "county"):
                continue
            coord = _parse_coord(cols[coord_i])
            if coord is None:
                continue
            code = cols[code_i].strip()
            parent = cols[parent_i].strip()
            city_name = code_map.get(parent, ("", ""))[0] if level == "county" else ""
            prov_code = code[:2]
            province_name = ""
            for c, (nm, _p) in code_map.items():
                if c == prov_code:
                    province_name = nm
                    break
            add(coord[0], coord[1], cols[name_i].strip(), level,
                province_name, city_name, "nearest-shard")

    # world_adm.tsv：ADM2 市 / ADM3 县，带 parentName / provinceName。
    adm_path = MODERN_DIR / "world_adm.tsv"
    if adm_path.exists():
        _h, rows = _read_tsv(adm_path)
        for cols in rows:
            if len(cols) < 9:
                continue
            try:
                lat, lng = float(cols[2]), float(cols[3])
            except ValueError:
                continue
            level = "city" if cols[4].strip() == "2" else "county"
            add(lng, lat, cols[1].strip(), level,
                cols[7].strip(), cols[6].strip(), "geonames")

    # world_adm1.tsv：有坐标的省级条目兜底。
    adm1_path = MODERN_DIR / "world_adm1.tsv"
    if adm1_path.exists():
        _h, rows = _read_tsv(adm1_path)
        for cols in rows:
            if len(cols) < 5:
                continue
            coord = _parse_coord(cols[3])
            if coord is None:
                continue
            add(coord[0], coord[1], cols[1].strip(), "province",
                "", "", "geonames")

    # 合并世界地名（聚落）。
    merged = MODERN_DIR / "world_places_merged.tsv"
    if merged.exists():
        _h, rows = _read_tsv(merged)
        for cols in rows:
            if len(cols) < 4:
                continue
            coord = _parse_coord(f"{cols[2]},{cols[3]}")
            if coord is None:
                continue
            add(coord[0], coord[1], cols[1].strip() or cols[0].strip(),
                "settlement", "", "", "geonames")

    # world_shards 域外分片：聚落点。
    for path in sorted(glob.glob(str(MODERN_DIR / "world_shards" / "WW-*.tsv"))):
        header, rows = _read_tsv(Path(path))
        idx = {c: i for i, c in enumerate(header)}
        name_i = idx.get("name", 1)
        coord_i = idx.get("coord", 3)
        for cols in rows:
            if len(cols) <= max(name_i, coord_i):
                continue
            coord = _parse_coord(cols[coord_i])
            if coord is None:
                continue
            add(coord[0], coord[1], cols[name_i].strip(), "settlement",
                "", "", "nearest-shard")

    # GeoNames CN 快照：县 / 市两级（村乡镇不进最近邻）。
    snap = REPO_ROOT / "data_scripts" / "_cache" / "coords-geonames-cn-20261202" / "places.csv"
    if snap.exists():
        with open(snap, encoding="utf-8", errors="ignore") as fh:
            reader = csv.DictReader(fh)
            for row in reader:
                level = (row.get("level") or "").strip()
                if level not in ("county", "city"):
                    continue
                try:
                    lat, lng = float(row["lat"]), float(row["lng"])
                except (ValueError, KeyError):
                    continue
                add(lng, lat, (row.get("name") or "").strip(), level,
                    (row.get("provinceName") or "").strip(),
                    (row.get("parentName") or "").strip(), "geonames")
    return grid


def _haversine(lon1: float, lat1: float, lon2: float, lat2: float) -> float:
    """球面距离（公里）。"""
    r = 6371.0
    p1, p2 = math.radians(lat1), math.radians(lat2)
    dphi = math.radians(lat2 - lat1)
    dlmb = math.radians(lon2 - lon1)
    a = (math.sin(dphi / 2) ** 2
         + math.cos(p1) * math.cos(p2) * math.sin(dlmb / 2) ** 2)
    return 2 * r * math.asin(math.sqrt(a))


def _nearest(grid: dict[tuple[int, int], list[tuple]],
             lon: float, lat: float) -> list[tuple[float, tuple]]:
    """网格桶内取最近候选；先扫 ±3° 方框，空则回退全表扫描。

    同名同址候选（CN 分片与 GeoNames 快照重复收录同一治所）先按
    「名称 + 坐标三位小数」去重，否则两个重复名会被误判成县界等距。
    """
    bucket: list[tuple] = []
    for dx in range(-3, 4):
        for dy in range(-3, 4):
            bucket.extend(grid.get((int(math.floor(lon)) + dx,
                                    int(math.floor(lat)) + dy), []))
    if not bucket:
        bucket = [c for vals in grid.values() for c in vals]
    dedup: dict[tuple, tuple] = {}
    for cand in bucket:
        key = (cand[2], round(cand[0], 3), round(cand[1], 3))
        if key not in dedup:
            dedup[key] = cand
    scored = [(_haversine(lon, lat, c[0], c[1]), c) for c in dedup.values()]
    scored.sort(key=lambda t: t[0])
    return scored


def _split_parenthetical(text: str) -> tuple[str, str]:
    """拆 `基准点（注释）`：县名取主干，括号内省/市线索归注释列。"""
    base = text.strip()
    note = ""
    if "（" in base and "）" in base:
        head, rest = base.split("（", 1)
        note = rest.rstrip("）")
        base = head.strip()
    return base, note


def locate_point(point: dict, evidence: dict[str, dict],
                 grid: dict[tuple[int, int], list[tuple]]) -> dict:
    """今地绑定；返回主表行字段与未解成因。"""
    if point["lon"] is None:
        return {"province": "", "city": "", "county": "", "distance_km": "",
                "source": "", "unresolved": True,
                "reason": "无坐标：路线折点 coord 留空（route_unresolved.tsv 在册）",
                "note": ""}

    # 既有证据直接复用：不重算成另一个答案。
    if point["kind"] == "battle" and point["slug"] in evidence:
        ev = evidence[point["slug"]]
        county, note = _split_parenthetical(ev["base"] or ev["place"])
        anchor = ev["coord"] or ev["base_coord"]
        dist = ""
        if anchor is not None:
            dist = f"{_haversine(point['lon'], point['lat'], anchor[0], anchor[1]):.1f}"
        return {"province": "", "city": "", "county": county,
                "distance_km": dist, "source": "existing-evidence",
                "unresolved": False, "reason": "",
                "note": f"evidence-method={ev['method']};evidence-confidence={ev['confidence']};{note}".strip(";")}

    scored = _nearest(grid, point["lon"], point["lat"])
    if not scored:
        return {"province": "", "city": "", "county": "", "distance_km": "",
                "source": "", "unresolved": True,
                "reason": "无候选：行政区快照与域外分片均未收录该区域", "note": ""}

    # 县级优先：最近县级候选在全局最近 1.6 倍距离内则采用县级，否则用全局最近。
    county_hits = [s for s in scored if s[1][3] in ("county", "city")]
    chosen = scored[0]
    if county_hits and county_hits[0][0] <= scored[0][0] * 1.6:
        chosen = county_hits[0]
    dist, cand = chosen
    # 三向等距：前两名同为市县层级、名称不同且距离差小于阈值，不静默择一；
    # 聚落（settlement）不算治所竞合，最近聚落直接绑定。
    if len(scored) >= 2:
        d1, c1 = scored[0]
        d2, c2 = scored[1]
        admin_levels = ("county", "city")
        if (c1[3] in admin_levels and c2[3] in admin_levels
                and c1[3] == c2[3] and c1[2] != c2[2]
                and (d2 - d1) < TIE_KM):
            top3 = "/".join(c[1][2] for c in scored[:3])
            return {"province": "", "city": "", "county": "", "distance_km": "",
                    "source": "", "unresolved": True,
                    "reason": f"县界三向等距：{top3} 距 {d1:.1f}/{d2:.1f}/"
                              f"{scored[2][0]:.1f} km，同级候选不足区分度",
                    "note": ""}
    if dist > BIND_RADIUS_KM:
        return {"province": "", "city": "", "county": "", "distance_km": "",
                "source": "", "unresolved": True,
                "reason": f"落海/远域：最近候选 {cand[2]} 距 {dist:.1f} km，"
                          f"超出绑定半径 {BIND_RADIUS_KM:.0f} km",
                "note": ""}

    return {"province": cand[4], "city": cand[5], "county": cand[2],
            "distance_km": f"{dist:.1f}", "source": cand[6],
            "unresolved": False, "reason": "",
            "note": f"level={cand[3]}"}


# ---------------------------------------------------------------------------
# 产物落盘（确定性排序；无时间戳、无随机序）
# ---------------------------------------------------------------------------

TERRAIN_HEADER = ["kind", "key", "lon", "lat", "elev_m", "relief_m",
                  "slope_pct", "tile", "pixel", "confidence"]
LOCATE_HEADER = ["kind", "key", "lon", "lat", "province", "city", "county",
                 "distance_km", "source"]
UNRES_TERRAIN_HEADER = ["kind", "key", "lon", "lat", "reason", "note"]
UNRES_LOCATE_HEADER = ["kind", "key", "lon", "lat", "reason", "note"]


def _fmt_point(p: dict) -> str:
    lon = "" if p["lon"] is None else f"{p['lon']:.5f}"
    lat = "" if p["lat"] is None else f"{p['lat']:.5f}"
    return lon, lat


def build_tables() -> dict[str, str]:
    """重算四张表的文本内容；返回路径 → 文本。"""
    battles, routes = load_points()
    points = battles + routes
    evidence = load_evidence()
    grid = _load_modern_index()

    terrain_main: list[list[str]] = []
    terrain_unres: list[list[str]] = []
    locate_main: list[list[str]] = []
    locate_unres: list[list[str]] = []

    for p in points:
        lon_s, lat_s = _fmt_point(p)
        t = sample_terrain(p)
        terrain_main.append([p["kind"], p["key"], lon_s, lat_s, t["elev_m"],
                             t["relief_m"], t["slope_pct"], t["tile"],
                             t["pixel"], t["confidence"]])
        if t["unresolved"]:
            terrain_unres.append([p["kind"], p["key"], lon_s, lat_s,
                                  t["reason"], t["note"]])

        l = locate_point(p, evidence, grid)
        locate_main.append([p["kind"], p["key"], lon_s, lat_s, l["province"],
                            l["city"], l["county"], l["distance_km"], l["source"]])
        if l["unresolved"]:
            locate_unres.append([p["kind"], p["key"], lon_s, lat_s,
                                 l["reason"], l["note"]])

    def render(header: list[str], rows: list[list[str]], comment: str) -> str:
        out = [f"# {comment}", "# " + "\t".join(header)]
        for row in rows:
            out.append("\t".join(row))
        return "\n".join(out) + "\n"

    return {
        str(TERRAIN_TSV): render(TERRAIN_HEADER, terrain_main,
                                 "战役/路线地形取样旁表（build-campaign-terrain-locate.py 生成；"
                                 "高程 Terrarium 解码；坐标 WGS-84）"),
        str(TERRAIN_UNRES): render(UNRES_TERRAIN_HEADER, terrain_unres,
                                   "地形取样未解台账（成因具体；不留待人工）"),
        str(LOCATE_TSV): render(LOCATE_HEADER, locate_main,
                                "战役/路线今地绑定旁表（build-campaign-terrain-locate.py 生成；"
                                "证据行复用 center_evidence.tsv）"),
        str(LOCATE_UNRES): render(UNRES_LOCATE_HEADER, locate_unres,
                                  "今地绑定未解台账（成因具体；不留待人工）"),
    }


def _sha(text: str) -> str:
    return hashlib.sha256(text.encode("utf-8")).hexdigest()


def write_tables(tables: dict[str, str]) -> None:
    for path, text in tables.items():
        Path(path).write_text(text, encoding="utf-8")


def cmd_check() -> int:
    tables = build_tables()
    bad = 0
    for path, text in tables.items():
        on_disk = Path(path).read_text(encoding="utf-8") if Path(path).exists() else ""
        if on_disk != text:
            bad += 1
            print(f"  ✗ 漂移：{os.path.relpath(path, REPO_ROOT)}")
        else:
            print(f"  · 一致：{os.path.relpath(path, REPO_ROOT)} "
                  f"sha256={_sha(text)[:16]}")
    if bad:
        print("TERRAIN-LOCATE-CHECK: FAIL（%d 张表与磁盘不一致）" % bad)
        return 1
    print("TERRAIN-LOCATE-CHECK: PASS（四张旁表字节一致）")
    return 0


# ---------------------------------------------------------------------------
# 抽样复核：确定性抽 8 点（≥2 个战役 z10 片），联网回源复算高程
# ---------------------------------------------------------------------------

def _stable_pick(pool: list[dict], n: int) -> list[dict]:
    """按 key 的 sha256 哈希稳定排序取前 n（幂等，不用运行期随机数）。"""
    return sorted(pool, key=lambda p: hashlib.sha256(
        p["key"].encode("utf-8")).hexdigest())[:n]


def cmd_verify_sample() -> int:
    battles, routes = load_points()
    battle_pool = [b for b in battles if b["lon"] is not None]
    route_pool = [r for r in routes if r["lon"] is not None]
    # 4 个战役点（必走 z10 链）+ 4 个路线折点；战役侧保证 ≥2 个 z10 片。
    picks = _stable_pick(battle_pool, 4) + _stable_pick(route_pool, 4)

    # 读主表已落盘高程做比对；无片低置信行 tile 为空，不进复核池。
    _, terrain_rows = _read_tsv(TERRAIN_TSV)
    recorded: dict[str, dict] = {}
    for cols in terrain_rows:
        if len(cols) >= 10 and cols[7].strip() and cols[4].strip():
            parts = cols[7].split("/")
            zoom = next((p for p in parts if p.startswith("z") and p[1:].isdigit()), "z8")
            recorded[cols[1]] = {"elev": cols[4], "tile": cols[7],
                                 "pixel": cols[8], "zoom": zoom}

    fail = 0
    used_z10 = 0
    for p in picks:
        rec = recorded.get(p["key"])
        if rec is None or not rec["elev"]:
            print(f"  ✗ {p['kind']} {p['key']}：主表无记录，无法复核")
            fail += 1
            continue
        zoom = int(rec["zoom"].replace("z", "")) if rec["zoom"].startswith("z") else 8
        if "battle/z10" in rec["tile"]:
            used_z10 += 1
        # 与生成器同一套瓦片几何：经纬度 → 片号 → 片内双线性采样点；
        # 复核必须复算 fx/fy，不能拿存盘整数像素取最近邻，否则口径不一致。
        x, y = tc.lonlat_to_tile(p["lon"], p["lat"], zoom)
        n = 2 ** zoom
        fx = (p["lon"] + 180.0) / 360.0 * n * 256.0 - x * 256.0
        fy = (1 - math.log(math.tan(math.radians(p["lat"]))
                           + 1 / math.cos(math.radians(p["lat"])))
              / math.pi) / 2 * n * 256.0 - y * 256.0
        url = tc.URL_TEMPLATE.format(z=zoom, x=x, y=y)
        try:
            body = tc.http_get(url)
            w, h, ch, px = tc.decode_png(body)
            refetch = tc.bilinear_elev(px, ch, w, h, fx, fy)
        except Exception as exc:
            print(f"  ✗ {p['kind']} {p['key']}：回源失败 {type(exc).__name__}: {exc}")
            fail += 1
            continue
        old = float(rec["elev"])
        diff = abs(refetch - old)
        verdict = "PASS" if diff <= 1.0 else "FAIL"
        if verdict == "FAIL":
            fail += 1
        print(f"  · {verdict} {p['kind']} {p['key']} z{zoom} "
              f"表内={old:.1f} 回源={refetch:.1f} 差={diff:.2f} m")

    print(f"复核样本：{len(picks)} 点（战役 z10 片 {used_z10} 个）；"
          f"失败 {fail}")
    if used_z10 < 2:
        print("  ✗ 战役 z10 样本不足 2 个")
        fail += 1
    return 1 if fail else 0


def main(argv: list[str]) -> int:
    ap = argparse.ArgumentParser(description="战役/路线地形与今地旁表生成器")
    ap.add_argument("--check", action="store_true", help="重算并逐字节比对既有产物")
    ap.add_argument("--verify-sample", action="store_true",
                    help="确定性抽 8 点联网回源复算高程")
    args = ap.parse_args(argv)

    if args.verify_sample:
        return cmd_verify_sample()
    if args.check:
        return cmd_check()

    tables = build_tables()
    write_tables(tables)
    for path, text in tables.items():
        print(f"  · 写出 {os.path.relpath(path, REPO_ROOT)} "
              f"（{len(text.splitlines())} 行，sha256={_sha(text)[:16]}）")
    print("TERRAIN-LOCATE: OK（四张旁表已生成，幂等可复跑）")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
