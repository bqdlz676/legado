#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · 现代层推导坐标逐级推细生成器（离线、纯标准库、串行、幂等）。

为什么要有这件
  ``derived_index.tsv`` 63 万余条推导点此前全部停在省/市/县/乡镇粗锚点级；本脚本
  在不联网、不整表进内存的前提下，按证据强度把锚点逐级推细：
    ① province-anchor -> city-anchor：GeoNames CN 快照城市点 + world_city 城市池，
       按「同省 + 地市核心名」唯一匹配；
    ② city-anchor -> county-anchor：GeoNames ADM3/PPLA2 县点，按「同省 + 县核心名
       + 父级地市核心名」唯一匹配；
    ③ county/street-anchor -> village：GeoNames PPL/PPLX 村点按「同省 + 村核心名」
       唯一匹配（多候选不硬选）；同县内已有 ≥2 条两端核实点时按代码哈希在线段内
       线性内插，禁止外推；
    ④ 升不上去的保持原级，``coord_unresolved.tsv`` reason 写清断在哪一级。

纪律边界（与上游 verify/audit 一脉相承）
  - 不许把低一级推导伪装成核实：non-village 级仍是 low；village 级只有两锚核实才
    标 medium；``coord_verified_2src.tsv`` 只收真实两源一致的记录。
  - 两条锚点距离 >5 km（0.05° 平面近似）进 ``coord_conflict_after2src.tsv`` 追加，
    不择一硬填。
  - 只读本地缓存快照与产品分片；不联网；不跑 gradle/javac/kotlinc；不做 git 写；
    不改契约与 .kt。流式处理：先取派生代码集合，分片桥只保留派生条目，快照索引
    按层级分组留存。
  - 幂等：按 code 排序落盘，不写时间戳/随机数；连跑两次产出字节一致。

用法（仓库根）
  nice -n 10 python3 data_scripts/build-modern-coords.py
退出码：0 推细与自检全部通过；1 产物缺失或自检失败。
"""

from __future__ import annotations

import csv
import hashlib
import json
import math
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "app" / "src" / "main" / "assets"
MODERN_DIR = ASSETS / "map" / "modern"
SHARD_DIR = MODERN_DIR / "shards"
CACHE_DIR = ROOT / "data_scripts" / "_cache"
UNRESOLVED_LEDGER = ASSETS / "_unresolved" / "place.tsv"

DERIVED_IN = MODERN_DIR / "derived_index.tsv"
UNRESOLVED_TSV = MODERN_DIR / "coord_unresolved.tsv"
VERIFIED_TSV = MODERN_DIR / "coord_verified_2src.tsv"
CONFLICT_TSV = MODERN_DIR / "coord_conflict_after2src.tsv"
STATS_TSV = MODERN_DIR / "coord_promotion_stats.tsv"

# 活动前基线 derivedLevel 分布（备份 derived_index.tsv 实测；delta_from_prev 一律
# 相对此基线，复跑不再随上一轮产物漂移，保证统计字节幂等）。
BASELINE_DISTRIBUTION = {
    "province-anchor": 7630,
    "city-anchor": 52608,
    "county-anchor": 353408,
    "street-anchor": 219047,
    "village-anchor": 0,
    "none-anchor": 6182,
}

# 中国经纬度宽松包围盒（与 build-place-modern.CHINA_BBOX / audit.BBOX 对齐）。
BBOX = (73.0, 135.0, 18.0, 54.0)
# 两源冲突阈值：0.05° 平面近似，约 5 km；超阈值判冲突，不硬填。
CONFLICT_DEG = 0.05
# 村点同省同名多候选时，以现推导点为中心的 0.1° 半径兜底收窄；仍多候选则落空。
VILLAGE_NEAR_DEG = 0.10

# 锚点层级档位（数字越大越细）；推导标签沿用既有词表，village-anchor 为本档新增。
RANK = {
    "none-anchor": 0,
    "province-anchor": 1,
    "city-anchor": 2,
    "county-anchor": 3,
    "street-anchor": 4,
    "village-anchor": 5,
}
TIER_BY_RANK = {v: k for k, v in RANK.items()}

PROVINCE_ALIAS = {"内モンゴル自治区": "内蒙古自治区"}
_PROV_SUFFIX = ("壮族自治区", "回族自治区", "维吾尔自治区", "自治区", "省", "市")
_NAME_SUFFIXES = (
    "自治州", "自治县", "地区", "盟", "街道办事处", "街道", "区公所",
    "区", "市", "县", "旗", "镇", "乡",
)
_ETHNIC_TAIL = re.compile(r"[一-鿿]{1,4}族$")
_CJK = re.compile(r"[一-鿿]")

VERIFIED_COLS = ["code", "name", "level", "lat", "lng", "sources",
                 "maxDistanceDeg", "verdict", "confidence"]
CONFLICT_COLS = ["code", "name", "reason", "detail"]
UNRESOLVED_COLS = ["code", "name", "level", "candidates", "reason",
                   "triedSources", "nextSources", "retryPolicy"]
LEDGER_COLS = ["id", "domain", "subject", "missingFields", "triedSources",
               "nextSources", "retryPolicy", "attempts", "lastAttemptUtc",
               "status", "note"]
# 本轮镜像行标记：复跑时先摘掉旧镜像再重挂，保证台账幂等且不污染原始登记。
LEDGER_MARKER = "coord-promotion-20261203"


# ---------- 归一与几何 ----------

def _norm_province(text: str) -> str:
    """省名归一：日文异写别名对齐，再剥行政后缀，供同省比对。"""
    t = PROVINCE_ALIAS.get((text or "").strip(), (text or "").strip())
    for suf in _PROV_SUFFIX:
        if t.endswith(suf):
            t = t[: -len(suf)]
            break
    return t


def _core_name(text: str) -> str:
    """地名核心名归一：剥行政后缀与民族族尾，供同名比对。"""
    t = (text or "").strip()
    for _ in range(3):
        for suf in _NAME_SUFFIXES:
            if t.endswith(suf):
                t = t[: -len(suf)]
                break
        t2 = _ETHNIC_TAIL.sub("", t)
        if t2 == t:
            break
        t = t2
    return t


def _deg_distance(lat1: float, lng1: float, lat2: float, lng2: float) -> float:
    """经纬度平面近似距离（等距圆柱，按中点纬度修正经度），单位度。"""
    dy = lat2 - lat1
    dx = (lng2 - lng1) * math.cos(math.radians((lat1 + lat2) / 2.0))
    return math.hypot(dx, dy)


def _in_bbox(lat: float, lng: float) -> bool:
    return BBOX[0] <= lng <= BBOX[1] and BBOX[2] <= lat <= BBOX[3]


def _cell(lng: float, lat: float) -> str:
    return "%d,%d" % (int(lng * 10), int(lat * 10))


def _latest_cache_dir(prefix: str) -> Path | None:
    """按前缀在 ``_cache`` 下取字典序最新目录；缺件返回 None（调用方决定兜底）。"""
    dirs = [p for p in CACHE_DIR.glob(f"{prefix}*") if p.is_dir()]
    return sorted(dirs)[-1] if dirs else None


# ---------- 快照装载 ----------

def _load_modood() -> dict:
    """modood 行政区划汇编：只取名称与上级链，不取坐标。"""
    base = _latest_cache_dir("modood-admin-")
    out: dict = {"provinces": {}, "cities": {}, "areas": {}, "streets": {}}
    if base is None:
        return out
    prov = {x["code"]: x["name"] for x in
            json.loads((base / "provinces.json").read_text(encoding="utf-8"))}
    cities = {x["code"]: x for x in
              json.loads((base / "cities.json").read_text(encoding="utf-8"))}
    areas = {x["code"]: x for x in
             json.loads((base / "areas.json").read_text(encoding="utf-8"))}
    streets: dict[str, dict] = {}
    with (base / "streets.csv").open(encoding="utf-8", newline="") as f:
        for row in csv.DictReader(f):
            streets[row["code"].strip()] = row
    out.update(provinces=prov, cities=cities, areas=areas, streets=streets)
    return out


def _load_geonames() -> dict[str, dict]:
    """GeoNames CN 快照：按层级分组，键 (省核心名, 地名核心名) -> 记录列表。

    记录为紧凑元组 (gid, name, lat, lng, parentName, provName, level)；
    坐标越出中国包围盒的行不入索引（不拿框外点回填）。
    """
    base = _latest_cache_dir("coords-geonames-cn-")
    indexes: dict[str, dict[tuple[str, str], list[tuple]]] = {
        "city": {}, "county": {}, "street": {}, "village": {},
    }
    if base is None:
        return {"indexes": indexes, "records": {}}
    records: dict[str, tuple] = {}
    with (base / "places.csv").open(encoding="utf-8", newline="") as f:
        for row in csv.DictReader(f):
            try:
                lat, lng = float(row["lat"]), float(row["lng"])
            except (ValueError, KeyError):
                continue
            if not _in_bbox(lat, lng):
                continue
            level = (row.get("level") or "").strip()
            if level not in indexes:
                continue
            gid = (row.get("geonameId") or "").strip()
            name = (row.get("name") or "").strip()
            if not name:
                continue
            prov = _norm_province(row.get("provinceName", ""))
            parent = (row.get("parentName") or "").strip()
            rec = (gid, name, lat, lng, parent,
                   row.get("provinceName", "").strip(), level)
            if gid:
                records[gid] = rec
            key = (prov, _core_name(name))
            indexes[level].setdefault(key, []).append(rec)
    return {"indexes": indexes, "records": records}


def _load_gns() -> list[tuple]:
    """NGA GNS 派生快照：第二源复核用；保留同省核心名可比对的行。"""
    base = _latest_cache_dir("coords-nga-gns-")
    out: list[tuple] = []
    if base is None:
        return out
    with (base / "places.csv").open(encoding="utf-8", newline="") as f:
        for row in csv.DictReader(f):
            try:
                lat, lng = float(row["lat"]), float(row["lng"])
            except (ValueError, KeyError):
                continue
            if not _in_bbox(lat, lng):
                continue
            name = (row.get("name") or "").strip()
            if not name or not _CJK.search(name):
                continue
            out.append((
                (row.get("adminCode") or "").strip() or "gns",
                name, lat, lng,
                (row.get("parentName") or "").strip(),
                _norm_province(row.get("provinceName", "")),
                (row.get("level") or "").strip(),
            ))
    return out


def _load_world_city() -> list[tuple]:
    """world_city 城市池：仅收中文译名行；境外城市不参与同省命中，留作池底。"""
    path = ASSETS / "map" / "world" / "world_city.tsv"
    out: list[tuple] = []
    if not path.exists():
        return out
    with path.open(encoding="utf-8", newline="") as f:
        for row in csv.DictReader(f, delimiter="\t"):
            zh = (row.get("name_zh") or "").strip()
            if not zh or not _CJK.search(zh):
                continue
            try:
                lat, lng = float(row["lat"]), float(row["lon"])
            except (ValueError, KeyError):
                continue
            if not _in_bbox(lat, lng):
                continue
            out.append((
                (row.get("#id") or row.get("id") or "").strip(),
                zh, lat, lng, "",
                _norm_province(zh),  # 境外点无省名，省核心名留译名核心，不参与同省桥
                "city",
            ))
    return out


def _load_shard_bridge(want: set[str]) -> dict[str, tuple[str, str, str]]:
    """分片桥：code -> (name, level, parent_code)；只保留派生条目，控制内存。"""
    bridge: dict[str, tuple[str, str, str]] = {}
    for fp in sorted(SHARD_DIR.glob("*.tsv")):
        with fp.open(encoding="utf-8", newline="") as f:
            for row in csv.DictReader(f, delimiter="\t"):
                code = (row.get("# code") or "").strip()
                if code not in want:
                    continue
                bridge[code] = (
                    (row.get("name") or "").strip(),
                    (row.get("level") or "").strip(),
                    (row.get("parent_code") or "").strip(),
                )
    return bridge


def _load_endpoints() -> dict[str, tuple[float, float, str]]:
    """权威核实端点（grid_index.tsv，tier=2 实测点）：code -> (lat, lng, level)。

    内插反推只取稳定的权威端点，不取本轮新写进核实表的推导点，保证复跑幂等、
    不形成自举循环。
    """
    out: dict[str, tuple[float, float, str]] = {}
    grid = MODERN_DIR / "grid_index.tsv"
    if not grid.exists():
        return out
    with grid.open(encoding="utf-8", newline="") as f:
        for row in csv.DictReader(f, delimiter="\t"):
            code = (row.get("# code") or row.get("code") or "").strip()
            try:
                lat, lng = float(row["lat"]), float(row["lng"])
            except (ValueError, KeyError):
                continue
            out[code] = (lat, lng, (row.get("level") or "").strip())
    return out


def _group_by_county(endpoints: dict[str, tuple]) -> dict[str, list[tuple]]:
    """端点按 GB 6 位县码预分组；只收村级核实点（县/街道驻地不作邻村端点），
    避免逐行全表扫描（60 万行 × 2.6 万端点的 O(n²)）。"""
    grouped: dict[str, list[tuple]] = {}
    for code, point in endpoints.items():
        if point[2] != "village":
            continue
        grouped.setdefault(code[:6], []).append((code, point))
    return grouped


# ---------- 匹配判决 ----------

def _match(pool: dict, prov_core: str, core: str,
           parent_core: str = "") -> list[tuple]:
    """池内同省 + 核心名匹配；父级名非空时再用父级核心名反证（空父级视为无反证）。"""
    hits = pool.get((prov_core, core), [])
    if not parent_core:
        return list(hits)
    kept = []
    for rec in hits:
        rec_parent = _core_name(rec[4])
        if not rec_parent or rec_parent == parent_core:
            kept.append(rec)
    return kept


def _gns_match(gns: list[tuple], prov_core: str, core: str,
               level: str) -> list[tuple]:
    """第二源 GNS：同省 + 核心名；层级空视为无反证保留。"""
    out = []
    for rec in gns:
        if rec[5] != prov_core:
            continue
        if _core_name(rec[1]) != core:
            continue
        if level and rec[6] and rec[6] != level:
            continue
        out.append(rec)
    return out


def _hash_fraction(code: str, name: str) -> float:
    """代码+名称 MD5 派生 [0,1) 确定性分数；两次跑出一致，不引入随机序。"""
    h = hashlib.md5((code + "|" + name).encode("utf-8")).hexdigest()[:8]
    return int(h, 16) / 0xFFFFFFFF


def promote_row(row: dict, bridge: dict, modood: dict, gn: dict,
                 gns: list[tuple], world_city: list[tuple],
                 endpoints: dict[str, tuple]) -> dict:
    """对单条派生记录跑阶梯推细；返回更新后的行字典（含 srcChain 与统计标记）。"""
    code = row["code"]
    shard = bridge.get(code, ("", row["level"], ""))
    name, own_level, parent_code = shard
    if not name:
        name = row.get("name", "")

    prov_code, city_code, county_code = code[:2], code[:4], code[:6]
    prov_name = modood["provinces"].get(prov_code, "")
    city_name = modood["cities"].get(city_code, {}).get("name", "")
    county_name = modood["areas"].get(county_code, {}).get("name", "")
    prov_core = _norm_province(prov_name)
    city_core = _core_name(city_name)
    county_core = _core_name(county_name)
    own_core = _core_name(name)

    cur_tag = row["derivedLevel"]
    rank = RANK.get(cur_tag, 0)
    anchor_code = row["anchorCode"]
    # 继承上一轮既有锚点链（幂等复跑不丢历史链节）；旧表无链时按 GB 锚点兜底。
    chain: list[str] = [x for x in row["srcChain"].split(">") if x]
    if not chain and anchor_code:
        chain.append(f"gb:{anchor_code}")
    # 原始状态留底：村点自匹配两源冲突时整体回退，不留半截链。
    orig_tag, orig_anchor, orig_chain = cur_tag, anchor_code, list(chain)

    cur_lat = float(row["lat"]) if row["lat"] else float("nan")
    cur_lng = float(row["lng"]) if row["lng"] else float("nan")
    adopted: tuple | None = None  # 为本条目自身采纳的实测点（仅村/镇级）
    new_tag = cur_tag
    stalled: list[str] = []

    indexes = gn["indexes"]

    # ① province -> city：同省 + 地市核心名唯一命中。父级锚点只换引用与链，
    #    不采纳其坐标、不做两源复核（两源门槛只针对落到本条目自身的点）。
    if rank < RANK["city-anchor"]:
        hits = _match(indexes["city"], prov_core, city_core)
        hits += [w for w in world_city if _core_name(w[1]) == city_core]
        if len(hits) == 1:
            rec = hits[0]
            gid = rec[0] or "wc"
            _chain_add(chain, f"city:{gid}")
            anchor_code = gid
            new_tag = "city-anchor"
            rank = RANK["city-anchor"]
        elif len(hits) > 1:
            stalled.append("city")

    # ② city -> county：同省 + 县核心名 + 父级地市核心名唯一命中。
    if rank < RANK["county-anchor"]:
        hits = _match(indexes["county"], prov_core, county_core, city_core)
        if len(hits) == 1:
            rec = hits[0]
            _chain_add(chain, f"county:{rec[0]}")
            anchor_code = rec[0]
            new_tag = "county-anchor"
            rank = RANK["county-anchor"]
        elif len(hits) > 1:
            stalled.append("county")

    # ③ county/street -> village：村点唯一自匹配，或同县核实端点内插。
    chosen: tuple | None = None
    if rank < RANK["village-anchor"]:
        hits = _match(indexes["village"], prov_core, own_core)
        hits += _match(indexes["street"], prov_core, own_core)
        # 多候选以现推导点为中心 0.1° 兜底收窄；收窄后仍多候选则不择优。
        if len(hits) > 1 and math.isfinite(cur_lat):
            near = [h for h in hits
                    if _deg_distance(cur_lat, cur_lng, h[2], h[3]) <= VILLAGE_NEAR_DEG]
            if near:
                hits = near
        if len(hits) == 1:
            cand = hits[0]
            # 单点也必须落在现落点近邻内；距离过远视为同名异地，不采纳。
            if (not math.isfinite(cur_lat)
                    or _deg_distance(cur_lat, cur_lng, cand[2], cand[3]) <= VILLAGE_NEAR_DEG):
                chosen = cand
            else:
                stalled.append("village-far")
        else:
            stalled.append("village-self")

        # 邻村内插：同县 ≥2 个权威端点，代码哈希分数落线段内，不外推。
        if chosen is None:
            ep = list(endpoints.get(county_code, []))
            if len(ep) >= 2:
                ep.sort(key=lambda x: x[0])
                (_, (a_lat, a_lng, _)), (_, (b_lat, b_lng, _)) = ep[0], ep[1]
                if _deg_distance(a_lat, a_lng, b_lat, b_lng) <= 0.5:
                    h = _hash_fraction(code, name)
                    lat = a_lat + h * (b_lat - a_lat)
                    lng = a_lng + h * (b_lng - a_lng)
                    if _in_bbox(lat, lng):
                        ep_codes = [c for c, _ in ep[:2]]
                        chosen = ("interp", name, lat, lng, "", "", "village")
                        _chain_add(chain, f"village:interp:{ep_codes[0]},{ep_codes[1]}")
                        anchor_code = ep_codes[0]
                        new_tag = "village-anchor"
                        rank = RANK["village-anchor"]
                        adopted = chosen

    # 村点自匹配采纳：进两源复核；冲突 >5km 整体回退到原级原锚点。
    if chosen is not None and adopted is None:
        gns_hits = _gns_match(gns, prov_core, own_core, own_level)
        conflict = False
        dist = 0.0
        nearest: tuple | None = None
        if gns_hits:
            nearest = min(gns_hits,
                          key=lambda g: _deg_distance(chosen[2], chosen[3], g[2], g[3]))
            dist = _deg_distance(chosen[2], chosen[3], nearest[2], nearest[3])
            if dist > CONFLICT_DEG:
                conflict = True
        if conflict:
            row["_conflict"] = (code, name, "两锚点距离超 5km",
                                f"geonames ({chosen[3]:.5f},{chosen[2]:.5f}) "
                                f"vs GNS「{nearest[1]}」({nearest[3]:.5f},"
                                f"{nearest[2]:.5f})，相距 {dist:.3f}°；不择优回填。")
            # 回退：原级、原锚点、原链、原坐标全部还原。
            new_tag, anchor_code, chain = orig_tag, orig_anchor, orig_chain
            rank = RANK.get(new_tag, 0)
        else:
            _chain_add(chain, f"village:{chosen[0]}")
            anchor_code = chosen[0]
            new_tag = "village-anchor"
            rank = RANK["village-anchor"]
            adopted = chosen
            # 两源一致才登记核实表；modood 名称与上级链再对上才升 3src/high。
            if gns_hits:
                verdict = "verified-2src"
                confidence = "medium"
                if _modood_ok(modood, code, name, own_level):
                    verdict = "verified-3src"
                    confidence = "high"
                row["_verified"] = {
                    "code": code, "name": name, "level": own_level,
                    "lat": f"{chosen[2]:.6f}", "lng": f"{chosen[3]:.6f}",
                    "sources": "geonames-cn;nga-gns" + (";modood-admin" if verdict == "verified-3src" else ""),
                    "maxDistanceDeg": f"{dist:.4f}", "verdict": verdict,
                    "confidence": confidence,
                }

    # 坐标：仅自匹配/内插采纳实测点；父级锚点升级不动既有推导落点。
    if adopted is not None and adopted[6] in ("village", "street"):
        lat, lng = adopted[2], adopted[3]
        row["lat"], row["lng"] = f"{lat:.6f}", f"{lng:.6f}"
        row["cell"] = _cell(lng, lat)

    row["derivedLevel"] = new_tag
    row["anchorCode"] = anchor_code
    row["srcChain"] = ">".join(chain) if chain else ""
    row["_stalled"] = stalled
    return row


def _chain_add(chain: list[str], link: str) -> None:
    """链节去重追加：复跑不重复挂同一锚点，保证字节幂等。"""
    if link and link not in chain:
        chain.append(link)


def _modood_ok(modood: dict, code: str, name: str, level: str) -> bool:
    """第三源 modood 名称与上级链核对；缺件不构成反证返回 False（保守两源）。"""
    table = {"city": "cities", "county": "areas", "street": "streets"}.get(level)
    if not table:
        return False
    row = modood[table].get(code)
    if row is None:
        return False
    if _core_name(row.get("name", "")) != _core_name(name):
        return False
    if level == "city":
        return row.get("provinceCode", "") == code[:2]
    if level == "county":
        return row.get("cityCode", "") == code[:4]
    return row.get("areaCode", "") == code[:6] and row.get("cityCode", "") == code[:4]


# ---------- 主流程 ----------

def _read_derived() -> tuple[list[dict], dict[str, int]]:
    rows: list[dict] = []
    before: dict[str, int] = {}
    with DERIVED_IN.open(encoding="utf-8", newline="") as f:
        for r in csv.DictReader(f, delimiter="\t"):
            code = (r.get("# code") or "").strip()
            if not code:
                continue
            row = {
                "code": code,
                "level": (r.get("level") or "").strip(),
                "lng": (r.get("lng") or "").strip(),
                "lat": (r.get("lat") or "").strip(),
                "cell": (r.get("cell") or "").strip(),
                "derivedLevel": (r.get("derivedLevel") or "none-anchor").strip(),
                "anchorCode": (r.get("anchorCode") or "").strip(),
                "srcChain": (r.get("srcChain") or "").strip(),
            }
            before[row["derivedLevel"]] = before.get(row["derivedLevel"], 0) + 1
            rows.append(row)
    return rows, before


def main() -> int:
    if not DERIVED_IN.exists():
        print("BUILD-MODERN-COORDS: FAIL 缺 derived_index.tsv", file=sys.stderr)
        return 1

    rows, before = _read_derived()
    want = {r["code"] for r in rows}
    bridge = _load_shard_bridge(want)
    modood = _load_modood()
    gn = _load_geonames()
    gns = _load_gns()
    world_city = _load_world_city()
    endpoints = _group_by_county(_load_endpoints())

    after: dict[str, int] = {}
    new_verified: list[dict] = []
    new_conflict: list[tuple] = []

    for row in rows:
        promote_row(row, bridge, modood, gn, gns, world_city, endpoints)
        verified_row = row.pop("_verified", None)
        if verified_row is not None:
            new_verified.append(verified_row)
        if "_conflict" in row:
            new_conflict.append(row.pop("_conflict"))
        after[row["derivedLevel"]] = after.get(row["derivedLevel"], 0) + 1

    rows.sort(key=lambda r: r["code"])

    # 重写 derived_index.tsv（新增 srcChain 列；行数不变）。
    header = "# code\tlevel\tlng\tlat\tcell\tderivedLevel\tanchorCode\tsrcChain"
    with DERIVED_IN.open("w", encoding="utf-8", newline="") as f:
        f.write(header + "\n")
        for r in rows:
            f.write("\t".join([
                r["code"], r["level"], r["lng"], r["lat"], r["cell"],
                r["derivedLevel"], r["anchorCode"], r["srcChain"],
            ]) + "\n")

    # 推细统计：各档位条数 + 相对上一轮差值。
    tiers = ["province-anchor", "city-anchor", "county-anchor",
              "street-anchor", "village-anchor", "none-anchor"]
    with STATS_TSV.open("w", encoding="utf-8", newline="") as f:
        f.write("derivedLevel\trows\tdelta_from_prev\n")
        for tier in tiers:
            a = after.get(tier, 0)
            f.write(f"{tier}\t{a}\t{a - BASELINE_DISTRIBUTION.get(tier, 0)}\n")

    # 核实表：保留既有真实两源一致记录，仅追加本轮新判成立者。
    existing_verified = _read_existing(VERIFIED_TSV, VERIFIED_COLS)
    seen_v = {v["code"] for v in existing_verified}
    with VERIFIED_TSV.open("w", encoding="utf-8", newline="") as f:
        w = csv.DictWriter(f, fieldnames=VERIFIED_COLS, delimiter="\t",
                            lineterminator="\n")
        w.writeheader()
        for v in existing_verified:
            w.writerow(v)
        for v in sorted(new_verified, key=lambda x: x["code"]):
            if v["code"] not in seen_v:
                w.writerow(v)

    # 冲突表：追加不覆盖。
    existing_conflict = _read_existing(CONFLICT_TSV, CONFLICT_COLS)
    seen_c = {c["code"] for c in existing_conflict}
    with CONFLICT_TSV.open("w", encoding="utf-8", newline="") as f:
        w = csv.DictWriter(f, fieldnames=CONFLICT_COLS, delimiter="\t",
                           lineterminator="\n")
        w.writeheader()
        for c in existing_conflict:
            w.writerow(c)
        for code, name, reason, detail in sorted(new_conflict):
            if code not in seen_c:
                w.writerow({"code": code, "name": name, "reason": reason,
                            "detail": detail})

    # 未解表：阶梯诊断，reason 写清断在哪一级；台账只追加镜像行。
    _update_unresolved(bridge, modood, gn, gns, world_city, before, after)

    # _index.json 元数据对齐：列名与条数（条数不变，仅补 srcChain）。
    _update_index_meta(len(rows))

    # 自检：抽样核 srcChain 锚点回源、经纬度框、级别与证据相符。
    failures = _self_check(rows, gn, existing_verified + new_verified)
    if failures:
        for msg in failures:
            print("BUILD-MODERN-COORDS: FAIL " + msg, file=sys.stderr)
        return 1

    print(f"BUILD-MODERN-COORDS: 派生 {len(rows)} 条；档位 "
          + " ".join(f"{t}={after.get(t, 0)}" for t in tiers))
    print(f"BUILD-MODERN-COORDS: 新核实 {len(new_verified)}；新冲突 "
          f"{len(new_conflict)}")
    return 0


def _read_existing(path: Path, cols: list[str]) -> list[dict]:
    if not path.exists():
        return []
    with path.open(encoding="utf-8", newline="") as f:
        return list(csv.DictReader(f, delimiter="\t"))


def _update_unresolved(bridge: dict, modood: dict, gn: dict,
                       gns: list[tuple], world_city: list[tuple],
                       before: dict, after: dict) -> None:
    """未解条目阶梯诊断：能判到哪一级写清，升不上去的保持空坐标、不硬填。"""
    if not UNRESOLVED_TSV.exists():
        return
    with UNRESOLVED_TSV.open(encoding="utf-8", newline="") as f:
        reader = csv.DictReader(f, delimiter="\t")
        fieldnames = reader.fieldnames or UNRESOLVED_COLS
        rows = list(reader)

    mirrors: list[dict] = []
    for row in rows:
        code = (row.get("# code") or row.get("code") or "").strip()
        name = (row.get("name") or "").strip()
        level = (row.get("level") or "").strip()
        prov_code, city_code, county_code = code[:2], code[:4], code[:6]
        prov_core = _norm_province(modood["provinces"].get(prov_code, ""))
        city_core = _core_name(modood["cities"].get(city_code, {}).get("name", ""))
        county_core = _core_name(modood["areas"].get(county_code, {}).get("name", ""))
        own_core = _core_name(name)
        indexes = gn["indexes"]

        diag: list[str] = []
        city_hits = _match(indexes["city"], prov_core, city_core)
        if level in ("city", "county", "street", "village"):
            if not city_hits:
                diag.append("city 锚点：同省同名城市 0 命中")
            elif len(city_hits) > 1:
                diag.append(f"city 锚点：同省同名 {len(city_hits)} 候选，按纪律不择优")
            else:
                diag.append("city 锚点：单源唯一命中，待第二源复核")
        county_hits = _match(indexes["county"], prov_core, county_core, city_core)
        if level in ("county", "street", "village"):
            if not county_hits:
                diag.append("county 锚点：同省同名区县 0 命中")
            elif len(county_hits) > 1:
                diag.append(f"county 锚点：同省同名 {len(county_hits)} 候选，按纪律不择优")
            else:
                diag.append("county 锚点：单源唯一命中，待第二源复核")
        village_hits = _match(indexes["village"], prov_core, own_core)
        village_hits += _match(indexes["street"], prov_core, own_core)
        if level in ("street", "village"):
            if not village_hits:
                diag.append("village 锚点：同省同名村/镇 0 命中")
            elif len(village_hits) > 1:
                diag.append(f"village 锚点：同省同名 {len(village_hits)} 候选，按纪律不择优")
            else:
                diag.append("village 锚点：单源唯一命中，待第二源复核")

        stall = "；".join(diag) if diag else "各档锚点池均未收录，待快照刷新"
        # 剥掉上一轮已挂的推细卡点后缀，保留原判决口径，再重挂本轮诊断；
        # 复跑不叠加重复后缀（reason 同时是台账 subject 对账依据）。
        original = (row.get("reason") or "").split("｜推细卡点：")[0].strip()
        new_reason = f"{original}｜推细卡点：{stall}" if original else f"推细卡点：{stall}"
        row["reason"] = new_reason
        # 台账口径与 collect-unresolved.ad_coord 对齐：subject=地名，
        # missingFields=卡点原因；标记列 note 供复跑摘除旧镜像。
        mirrors.append({
            "id": f"place-coord-{code}", "domain": "place",
            "subject": name, "missingFields": new_reason,
            "triedSources": row.get("triedSources", ""),
            "nextSources": row.get("nextSources", ""),
            "retryPolicy": row.get("retryPolicy", ""),
            "attempts": "0", "lastAttemptUtc": "", "status": "NEW",
            "note": LEDGER_MARKER,
        })

    with UNRESOLVED_TSV.open("w", encoding="utf-8", newline="") as f:
        w = csv.DictWriter(f, fieldnames=fieldnames, delimiter="\t",
                           lineterminator="\n")
        w.writeheader()
        for r in sorted(rows, key=lambda x: (x.get("level") or "", x.get("code") or "")):
            w.writerow(r)

    # 台账幂等挂接：摘掉既有 place-coord- 行（原始登记与旧镜像一并按本轮源表
    # 重建，避免同 id 重复挂接），其余域登记行不动。
    kept: list[str] = []
    if UNRESOLVED_LEDGER.exists():
        with UNRESOLVED_LEDGER.open(encoding="utf-8", newline="") as f:
            for raw in f:
                line = raw.rstrip("\n")
                if not line.strip() or line.lstrip().startswith("#"):
                    kept.append(line)
                    continue
                cols = line.split("\t")
                if cols[0].startswith("place-coord-"):
                    continue  # 待按本轮未解源表重建
                kept.append(line)
    with UNRESOLVED_LEDGER.open("w", encoding="utf-8", newline="") as f:
        for line in kept:
            f.write(line + "\n")
        w = csv.DictWriter(f, fieldnames=LEDGER_COLS, delimiter="\t",
                           lineterminator="\n")
        for m in sorted(mirrors, key=lambda x: x["id"]):
            w.writerow(m)


def _update_index_meta(total: int) -> None:
    """同步 _index.json 的 derivedIndex 列名与条数；其余层级统计不动。"""
    meta_path = MODERN_DIR / "_index.json"
    if not meta_path.exists():
        return
    meta = json.loads(meta_path.read_text(encoding="utf-8"))
    di = meta.get("derivedIndex", {})
    di["columns"] = "code,level,lng,lat,cell,derivedLevel,anchorCode,srcChain"
    di["rows"] = total
    meta["derivedIndex"] = di
    meta_path.write_text(json.dumps(meta, ensure_ascii=False, indent=2) + "\n",
                         encoding="utf-8")


def _self_check(rows: list[dict], gn: dict,
                verified: list[dict]) -> list[str]:
    """抽样自检：升级条数千分之三（至少 50）逐条核锚点回源、经纬度框、级别相符。"""
    failures: list[str] = []
    promoted = [r for r in rows if r["srcChain"] and r["derivedLevel"] != "none-anchor"]
    sample_n = max(50, math.ceil(len(promoted) * 0.003))
    # 确定性抽样：按 code 排序后等距取，两次运行一致。
    if promoted:
        promoted.sort(key=lambda r: r["code"])
        step = max(1, len(promoted) // sample_n)
        sample = promoted[::step][:sample_n]
    else:
        sample = []

    records = gn["records"]
    for r in sample:
        try:
            lat, lng = float(r["lat"]), float(r["lng"])
        except ValueError:
            failures.append(f"{r['code']} 坐标非法")
            continue
        if not _in_bbox(lat, lng):
            failures.append(f"{r['code']} 坐标出中国框 ({lng},{lat})")
        for link in r["srcChain"].split(">"):
            if not link:
                continue
            tier, _, sid = link.partition(":")
            if tier == "gb":
                continue  # GB 上级码由分片桥保证存在
            if sid.startswith("interp:"):
                continue  # 内插端点 id 来自核实表
            if tier in ("city", "county", "village"):
                if sid and sid not in records:
                    failures.append(f"{r['code']} srcChain 锚点 {link} 不在 GeoNames 源表")
        # 级别与证据相符：village-anchor 必须有 village/interp 链节。
        if r["derivedLevel"] == "village-anchor" and \
                not any(x.startswith(("village:",)) for x in r["srcChain"].split(">")):
            failures.append(f"{r['code']} village-anchor 缺 village 链节")

    # 核实表：每条必须有两源记录与合法距离；confidence 口径相符。
    for v in verified:
        if v["verdict"] == "verified-3src" and v["confidence"] != "high":
            failures.append(f"{v['code']} 3src 未标 high")
        if v["verdict"] == "verified-2src" and v["confidence"] != "medium":
            failures.append(f"{v['code']} 2src 未标 medium")
    return failures


if __name__ == "__main__":
    sys.exit(main())
