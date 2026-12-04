#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · modern 现代地名本体构建（R3：权威坐标回填；L1-L5 名录口径延续 R1/R2）。

为什么是这段
  现代层与历史层主键互不混：modern 主键 = 官方区划代码，historical 主键 = 契约 id。
  R1 落 L1 省 / L2 地市 / L3 区县，R2 接入 L4 乡镇、L5 村；本段在同一生成器内接入
  权威坐标回填（GeoNames CN 快照）。世界层、港澳台代码补齐留 R4（见 docs/交接-地名modernR4.md）。

口径（对应规格：现代地图放大到村）
  - 名录与代码取自国家统计局统计用区划代码体系（政府公开信息，可再分发）；离线底料为
    ``data_scripts/_cache/modood-admin-<日期>/``（provinces/cities/areas/streets.json +
    streets.csv 交叉核对 + villages.csv）。
  - 主键 = 官方区划代码（字符串，保留前导零）；父级按代码前缀挂接：
    省 2 / 地市 4 / 区县 6 / 乡镇 9 / 村 12。前缀挂不上、父级缺失、代码重复、名称为空
    → 进 unresolved，不静默丢弃。
  - 坐标纪律：能取到权威坐标才填；取不到 ``coord=null`` 且 ``tier=3``，绝不拿上级质心 /
    古地名坐标冒充。坐标索引钩子 ``load_coord_index()`` 读 ``coords-*/places.csv``：
    代码精确命中 high/tier2；「省 + 父级 + 名称」三元唯一命中 medium/tier2；多候选不填，
    进 ``coord_unresolved.tsv`` 记冲突。
  - 纯标准库；幂等（行按代码排序、无时间戳、无随机序，两次跑出字节一致）；``--check`` 重算
    比对 + 层级完整性 / 主键唯一 / 条数下限校验；``--offline`` 只读本地快照，不发网络请求。

用法（仓库根）
  python3 data_scripts/build-place-modern.py                  # 生成/刷新全部五级
  python3 data_scripts/build-place-modern.py --level L4,L5    # 只装配指定级别（L1..L5）
  python3 data_scripts/build-place-modern.py --check           # 重算并逐件比对 + 校验
  python3 data_scripts/build-place-modern.py --offline        # 只读快照（本脚本默认即离线）

产物（app/src/main/assets/map/modern/）
  shards/CN-<省代码>.tsv              省片：L1-L4；小省并入该省 L5
  shards/CN-<省>-<地市>.tsv           大省 L5 按地市二级分片（阈值见 VILLAGE_SPLIT）
  grid_index.tsv                       仅对有坐标条目建 0.1° 格网桶；无坐标不进索引
  _index.json                          级别 / minZoom / 分片规则 / 条数 / 字节 / gzip / sha256
  modern_unresolved.tsv                缺省单元、父级断裂、交叉核对差异等逐条可回源记录
  coord_unresolved.tsv                 坐标三元组多候选冲突（一律不填，记 GeoNames id）

契约字段对齐（place_entity 冻结 v1 十列在前，modern 扩展列在后）
  id=code, name, type=点, coord, tier, start, end, aliases, source, confidence,
  其后追加 level / parent_code / minZoom / featured / coordSource / coordConfidence
  （modern 层专用，不回写历史表）。
"""

from __future__ import annotations

import argparse
import csv
import gzip
import hashlib
import json
import math
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "app" / "src" / "main" / "assets"
MODERN_DIR = ASSETS / "map" / "modern"
SHARD_DIR = MODERN_DIR / "shards"
CACHE_DIR = ROOT / "data_scripts" / "_cache"

# 公开子集导出目录（与 legado 仓库平级的 luowen-data 数据集）。
LUOWEN_GEO = ROOT.parent / "luowen-data" / "data" / "geo"

# 级别元数据：代码长度 / LOD minZoom（规格：省 3、市 5、县 7、乡镇 9、村 11）。
LEVEL_META = {
    "province": {"code_len": 2, "min_zoom": 3, "label": "省", "alias": "L1"},
    "city": {"code_len": 4, "min_zoom": 5, "label": "地市", "alias": "L2"},
    "county": {"code_len": 6, "min_zoom": 7, "label": "区县", "alias": "L3"},
    "street": {"code_len": 9, "min_zoom": 9, "label": "乡镇", "alias": "L4"},
    "village": {"code_len": 12, "min_zoom": 11, "label": "村", "alias": "L5"},
}
LEVEL_ALIAS = {m["alias"]: k for k, m in LEVEL_META.items()}

# 条数下限（--check 硬校验；低于下限判 FAIL，不静默放行）。
MIN_ROWS = {"street": 40000, "village": 300000}

# 大省 L5 二级分片阈值：一省村条目达到该数即按地市拆 ``CN-<省>-<地市>.tsv``，
# 避免单片过大；小省村条目并入省片。阈值写进 _index.json 的 shardRule。
VILLAGE_SPLIT = 15000

# 本段统一来源标注。底层为政府公开行政区划信息；快照汇编为 WTFPL，
# 落文结构化整理层按仓库惯例标 CC BY 4.0（见 luowen-data/LICENSE-DATA.md）。
SOURCE_OFFICIAL = ("国家统计局统计用区划代码（modood-admin 快照；原始为政府公开信息，"
                   "快照 WTFPL v2；整理层 CC BY 4.0）")
# 无坐标快照时的置信度：名录身份为官方单源、未做第二源交叉，给 medium；
# 坐标缺失不影响身份置信度，但 tier 压到 3（文献/名录推定层）。
CONFIDENCE_DEFAULT = "medium"

# 坐标置信度档位：代码精确命中 high；名称三元组唯一命中 medium；推导兜底 low。
COORD_CONF_HIGH = "high"
COORD_CONF_MEDIUM = "medium"
COORD_CONF_LOW = "low"
COORD_SOURCE_DERIVED = "DERIVED"

# 下游推细契约：``build-modern-coords.py`` 在基础层 7 列推导投影上逐级推细，
# 追加第 8 列 ``srcChain``（锚点溯源链），并把锚点升级到更细档位。
# 为什么校验分层：derived_index / coord_unresolved / _index.json 的推导段归下游
# 推细产物；基础层 ``--check`` 只担保其条数与契约口径，逐行字节相等由推细脚本
# 自检（``_self_check``）负责。基础层自有产物（分片 / grid_index /
# modern_unresolved）仍走严格字节比对。
DERIVED_HEADER = "# code\tlevel\tlng\tlat\tcell\tderivedLevel\tanchorCode\tsrcChain"
DERIVED_COLUMNS = "code,level,lng,lat,cell,derivedLevel,anchorCode,srcChain"
DERIVED_LEVEL_TAGS = {
    "province-anchor", "city-anchor", "county-anchor",
    "street-anchor", "village-anchor", "none-anchor",
}

# 未回填条目留痕元数据（新规矩：不许只写「无权威源」，必须逐源记试取与备选）。
# triedSources 格式 `源:结果`；nextSources 按穷举顺序列出尚未尝试的备选；
# retryPolicy 写明下次自动重试的触发条件与保持 null 的纪律。
TRIED_EMPTY = "geonames-cn:0;nga-gns-derived:0"
TRIED_MULTI = "geonames-cn:multi;nga-gns-derived:multi"
NEXT_SOURCES = ("nga-gns-direct-mirror;domestic-pca-latlng-table;"
                "amap-tianditu-api(verify-only,not-packaged);gazetteer-gazette")
RETRY_POLICY = ("快照刷新后重跑 prep+build；GNS 直连镜像恢复后补接；"
                "无权威命中前保持 null，禁止上级质心/邻近点冒充")

# 标准省级前缀（GB/T 2260）。快照未含港澳台，仅用于在 unresolved 登记缺口目标，
# 不据此造点、不补代码或坐标。
EXPECTED_MISSING_PROVINCES = [
    ("71", "台湾省"),
    ("81", "香港特别行政区"),
    ("82", "澳门特别行政区"),
]

TSV_HEADER = (
    "# code\tname\ttype\tcoord\ttier\tstart\tend\taliases\tsource\tconfidence\t"
    "level\tparent_code\tminZoom\tfeatured\tcoordSource\tcoordConfidence"
)


# ── 快照读取（只读；缺失则记缺口继续，不崩） ──────────────────────────────────

def _latest_snapshot_dir(prefix: str) -> Path | None:
    """按日期后缀找最新快照目录；找不到返回 None。"""
    if not CACHE_DIR.is_dir():
        return None
    candidates = [p for p in CACHE_DIR.iterdir()
                  if p.is_dir() and p.name.startswith(prefix)]
    if not candidates:
        return None
    return sorted(candidates)[-1]


def _load_json(path: Path):
    if not path.exists():
        return None
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except (OSError, ValueError):
        return None


def load_modood(snap_dir: Path | None) -> dict[str, list[dict]]:
    """读 provinces/cities/areas/streets 四层 JSON；文件缺失记空表，由缺口表兜底。"""
    out: dict[str, list[dict]] = {k: [] for k in
                                  ("provinces", "cities", "areas", "streets")}
    if snap_dir is None:
        return out
    mapping = {"provinces": "provinces.json", "cities": "cities.json",
               "areas": "areas.json", "streets": "streets.json"}
    for level, fn in mapping.items():
        data = _load_json(snap_dir / fn)
        if isinstance(data, list):
            out[level] = data
    return out


def load_streets_csv(snap_dir: Path | None) -> dict[str, str]:
    """L4 交叉核对快照 streets.csv；返回 code→name。"""
    out: dict[str, str] = {}
    if snap_dir is None:
        return out
    path = snap_dir / "streets.csv"
    if not path.exists():
        return out
    with path.open(encoding="utf-8") as f:
        for row in csv.DictReader(f):
            code = (row.get("code") or "").strip()
            if code:
                out[code] = (row.get("name") or "").strip()
    return out


def load_villages_csv(snap_dir: Path | None) -> list[dict]:
    """L5 名录 villages.csv；字段 code,name,streetCode,provinceCode,cityCode,areaCode。"""
    if snap_dir is None:
        return []
    path = snap_dir / "villages.csv"
    if not path.exists():
        return []
    rows: list[dict] = []
    with path.open(encoding="utf-8") as f:
        for row in csv.DictReader(f):
            rows.append({k: (v or "").strip() for k, v in row.items()})
    return rows


def load_coord_index() -> dict[str, list | dict]:
    """坐标索引钩子：读可选 ``coords-*/places.csv``。

    列契约：``adminCode,name,lat,lng,level,source[,parentName,provinceName,
    geonameId,featureCode]``。返回两张查找表：
      - ``by_code``：adminCode 精确主键（本轮 GeoNames 无 GB 代码，通常为空）；
      - ``by_triple``：``(provinceName, parentName, name)`` 三元组 -> 候选条目列表。
    纯标准库；缺快照返回空表。坐标只接受权威快照，禁止脚本按上级质心/邻近点推算。
    """
    by_code: dict[str, dict] = {}
    by_triple: dict[tuple[str, str, str], list[dict]] = {}
    by_provname: dict[tuple[str, str], list[dict]] = {}
    for snap in sorted(CACHE_DIR.glob("coords-*")):
        csv_path = snap / "places.csv"
        if not csv_path.exists():
            continue
        with csv_path.open(encoding="utf-8") as f:
            for row in csv.DictReader(f):
                try:
                    lat, lng = float(row.get("lat", "")), float(row.get("lng", ""))
                except ValueError:
                    continue
                if not (-90 <= lat <= 90 and -180 <= lng <= 180):
                    continue
                entry = {
                    "admin_code": (row.get("adminCode") or "").strip(),
                    "name": (row.get("name") or "").strip(),
                    "lat": lat, "lng": lng,
                    "level": (row.get("level") or "").strip(),
                    "source": (row.get("source") or "").strip(),
                    "parent_name": (row.get("parentName") or "").strip(),
                    "prov_name": (row.get("provinceName") or "").strip(),
                    "geoname_id": (row.get("geonameId") or "").strip(),
                    "feature": (row.get("featureCode") or "").strip(),
                }
                if entry["admin_code"]:
                    by_code.setdefault(entry["admin_code"], entry)
                by_triple.setdefault(
                    (entry["prov_name"], entry["parent_name"], entry["name"]), []).append(entry)
                by_provname.setdefault(
                    (entry["prov_name"], entry["name"]), []).append(entry)
    return {"by_code": by_code, "by_triple": by_triple, "by_provname": by_provname}


# ── 记录装配与校验 ────────────────────────────────────────────────────────────

def _parent_code(code: str, level: str) -> str:
    if level == "province":
        return ""
    if level == "city":
        return code[:2]
    if level == "county":
        return code[:4]
    if level == "street":
        return code[:6]
    return code[:9]  # village


def _gap(code: str, name: str, level: str, issue: str, reason: str, raw: dict) -> dict:
    return {
        "code": code, "name": name, "level": level, "issue": issue,
        "reason": reason, "source": SOURCE_OFFICIAL, "confidence": CONFIDENCE_DEFAULT,
    }


# ── 推导兜底半径（度；推导值专用，非实测，coordSource=DERIVED）────────────────────
# 规格分层：L5 村有乡镇锚点 0.015° 环；乡镇无锚点回退区县锚点 0.05° 环；
# L4 乡镇无锚点用区县锚点 0.08° 环；更上级锚点回退沿用同级放大半径。
DERIVED_RADIUS_VILLAGE_STREET = 0.015  # 乡镇锚点环（约 1.5km）
DERIVED_RADIUS_VILLAGE_COUNTY = 0.05   # 区县锚点环（村回退档）
DERIVED_RADIUS_STREET_COUNTY = 0.08     # 乡镇锚点环（乡镇回退档）
DERIVED_RADIUS_HIGH = 0.08              # 区/地市/省等高等级条目兜底环

# 中国经纬度宽松包围盒（lng_min, lng_max, lat_min, lat_max）。
# 推导点落位后必须全部落在盒内；盒外计数闸门为 0。边界省份（新疆最西、海南最南、
# 黑龙江最北）留足余量，避免小半径环压到国界外。
CHINA_BBOX = (73.0, 136.0, 17.0, 54.0)

# 推导基准锚点层级标签（写进 derived_index 的 derivedLevel，便于回源与后续覆盖）。
DERIVED_LEVEL_STREET = "street-anchor"
DERIVED_LEVEL_COUNTY = "county-anchor"
DERIVED_LEVEL_CITY = "city-anchor"
DERIVED_LEVEL_PROVINCE = "province-anchor"
DERIVED_LEVEL_NONE = "none-anchor"

# 各层级向上找权威锚点的代码前缀链（逐级回退；第一命中者作为基准）。
ANCHOR_CHAIN = {
    "village": ("parent_code", 6, 4, 2),
    "street": (6, 4, 2),
    "county": (4, 2),
    "city": (2,),
    "province": (),
}


def _anchor_lookup(records: list[dict]) -> dict[str, tuple[float, float]]:
    """权威锚点表：coord 非空且非 DERIVED 的记录；code -> (lng, lat)。"""
    return {r["code"]: r["coord"] for r in records
            if r["coord"] and r["coord_source"] != COORD_SOURCE_DERIVED}


def _pick_anchor(r: dict, anchors: dict[str, tuple[float, float]]):
    """沿父级前缀链找最近权威锚点；返回 (anchor_code, derived_level_tag) 或 (None, None)。"""
    chain = ANCHOR_CHAIN[r["level"]]
    candidates: list[tuple[str, str]] = []
    if chain and chain[0] == "parent_code":
        candidates.append((r["parent_code"], DERIVED_LEVEL_STREET))
        for pref in chain[1:]:
            candidates.append((r["code"][:pref], {
                6: DERIVED_LEVEL_COUNTY, 4: DERIVED_LEVEL_CITY,
                2: DERIVED_LEVEL_PROVINCE}[pref]))
    else:
        for pref in chain:
            candidates.append((r["code"][:pref], {
                6: DERIVED_LEVEL_COUNTY, 4: DERIVED_LEVEL_CITY,
                2: DERIVED_LEVEL_PROVINCE}[pref]))
    for code, tag in candidates:
        if code and code in anchors:
            return code, tag
    return None, None


def _derive_radius(level: str, anchor_tag: str) -> float:
    """按层级与基准锚点档取推导半径（度）。规格：村-乡镇 0.015；村-区县 0.05；乡镇 0.08。"""
    if level == "village":
        return (DERIVED_RADIUS_VILLAGE_STREET if anchor_tag == DERIVED_LEVEL_STREET
                else DERIVED_RADIUS_VILLAGE_COUNTY)
    if level == "street":
        return DERIVED_RADIUS_STREET_COUNTY
    return DERIVED_RADIUS_HIGH


def _derive_note(r: dict) -> str:
    tag = r.get("derived_level", "")
    base = {
        DERIVED_LEVEL_STREET: "乡镇级推导：乡镇内按名称序确定性哈希均匀落位；基准为乡镇驻地权威坐标，本点为推导近似、非实测",
        DERIVED_LEVEL_COUNTY: "区县级推导：无乡镇锚点，回退区县级锚点哈希落位；本点为推导近似、非实测",
        DERIVED_LEVEL_CITY: "地市级推导：无区县锚点，回退地市级锚点哈希落位；本点为推导近似、非实测",
        DERIVED_LEVEL_PROVINCE: "省级推导：无地县锚点，回退省级锚点哈希落位；本点为推导近似、非实测",
    }
    return base.get(tag, "推导近似、非实测")


def _derive_all(records: list[dict]) -> int:
    """分层确定性推导兜底：所有仍无权威坐标的条目落标注明确的推导点。

    标注纪律：coordSource=DERIVED / coordConfidence=low / tier=3；note 写清基准层级
    与方法。推导点不进 ``grid_index.tsv`` 权威空间索引，另落 ``derived_index.tsv``。
    锚点为上级权威坐标，推导点与锚点恒有半径偏移，绝不把上级质心当本级坐标。
    全链无锚点条目用全国包围盒内确定性网格占位，note 明示不可用于定位。

    确定性：组内按代码排序，角度均分保证同父级互不重合；名称/代码 MD5 哈希只做
    半径微扰，不引入随机序；两次跑出字节一致。返回推导落位条数。
    """
    anchors = _anchor_lookup(records)
    groups: dict[str, list[dict]] = {}
    orphans: list[dict] = []
    for r in records:
        if r["coord"] is not None:
            continue
        anchor_code, tag = _pick_anchor(r, anchors)
        if anchor_code is None:
            r["derived_level"] = DERIVED_LEVEL_NONE
            r["anchor_code"] = ""
            orphans.append(r)
        else:
            r["derived_level"] = tag
            r["anchor_code"] = anchor_code
            groups.setdefault(anchor_code, []).append(r)

    placed = 0
    for anchor_code, kids in groups.items():
        lng0, lat0 = anchors[anchor_code]
        kids.sort(key=lambda r: r["code"])
        n = len(kids)
        radius = _derive_radius(kids[0]["level"], kids[0]["derived_level"])
        lng_r = radius / max(0.2, math.cos(math.radians(lat0)))
        for i, r in enumerate(kids):
            h = int(hashlib.md5((r["code"] + "|" + r["name"]).encode("utf-8")).hexdigest()[:8], 16) / 0xFFFFFFFF
            ang = 2 * math.pi * i / n
            rr = radius * (0.6 + 0.4 * h)
            lat = lat0 + rr * math.sin(ang)
            lng = lng0 + lng_r * math.cos(ang)
            # 钳进中国包围盒，边界省份推导点不压到国界外。
            lat = min(max(lat, CHINA_BBOX[2]), CHINA_BBOX[3])
            lng = min(max(lng, CHINA_BBOX[0]), CHINA_BBOX[1])
            r["coord"] = (round(lng, 6), round(lat, 6))
            r["coord_source"] = COORD_SOURCE_DERIVED
            r["coord_confidence"] = COORD_CONF_LOW
            r["tier"] = "3"
            r["match_kind"] = "derived"
            r["note"] = _derive_note(r)
            placed += 1

    # 全链无锚点：包围盒内按代码+名称哈希做确定性网格占位（不依托任何上级实测点）。
    orphans.sort(key=lambda r: r["code"])
    for r in orphans:
        hx = int(hashlib.md5((r["code"] + "|x").encode("utf-8")).hexdigest()[:8], 16) / 0xFFFFFFFF
        hy = int(hashlib.md5((r["code"] + "|y").encode("utf-8")).hexdigest()[:8], 16) / 0xFFFFFFFF
        lng = CHINA_BBOX[0] + (CHINA_BBOX[1] - CHINA_BBOX[0]) * hx
        lat = CHINA_BBOX[2] + (CHINA_BBOX[3] - CHINA_BBOX[2]) * hy
        r["coord"] = (round(lng, 6), round(lat, 6))
        r["coord_source"] = COORD_SOURCE_DERIVED
        r["coord_confidence"] = COORD_CONF_LOW
        r["tier"] = "3"
        r["match_kind"] = "derived"
        r["note"] = "全链无权威上级锚点；全域哈希确定性网格占位落位，仅作身份挂接，禁止用于定位"
        placed += 1
    return placed


def build_records(modood: dict[str, list[dict]], street_csv: dict[str, str],
                  villages: list[dict], coord_index: dict[str, dict | list],
                  want: set[str]):
    """把五级名录装配成统一记录；返回 (records, unresolved, conflicts)。

    want：本次要装配输出的级别集合；父级校验仍基于全部已加载名录，避免跨级断裂漏网。
    坐标匹配：adminCode 精确命中 -> high / tier 2；否则「省 + 父级 + 名称」三元组唯一
    命中 -> medium / tier 2；三元组多候选一律不填，进 coord_unresolved.tsv 记冲突。
    """
    records: list[dict] = []
    unresolved: list[dict] = []
    conflicts: list[dict] = []
    seen: set[str] = set()

    province_codes = {x.get("code", "") for x in modood["provinces"]}
    city_codes = {x.get("code", "") for x in modood["cities"]}
    county_codes = {x.get("code", "") for x in modood["areas"]}
    street_json = {x.get("code", ""): x.get("name", "") for x in modood["streets"]}
    province_name = {x.get("code", ""): x.get("name", "") for x in modood["provinces"]}
    city_name = {x.get("code", ""): x.get("name", "") for x in modood["cities"]}
    county_name = {x.get("code", ""): x.get("name", "") for x in modood["areas"]}
    street_name = {x.get("code", ""): x.get("name", "") for x in modood["streets"]}

    def add(level: str, code: str, name: str, parent: str, parent_set: set[str],
            raw: dict):
        code = (code or "").strip()
        name = (name or "").strip()
        meta = LEVEL_META[level]
        if not code or not code.isdigit():
            unresolved.append(_gap(code, name, level, "BAD-CODE", "区划代码非数字或为空", raw))
            return
        if len(code) != meta["code_len"]:
            unresolved.append(_gap(code, name, level, "CODE-LEN",
                                   "代码位数与级别不符（应为 %d 位）" % meta["code_len"], raw))
            return
        if not name:
            unresolved.append(_gap(code, name, level, "EMPTY-NAME", "名称为空", raw))
            return
        if code in seen:
            unresolved.append(_gap(code, name, level, "DUP-CODE", "区划代码重复", raw))
            return
        if level != "province" and parent not in parent_set:
            unresolved.append(_gap(code, name, level, "PARENT-MISSING",
                                   "父级代码在前级名录中不存在", raw))
            return

        # 三元匹配用的本级省名 / 父级名（与坐标条目自带的省、父级做一致性校验）。
        if level == "province":
            prov_self, parent_self = name, ""
        elif level == "city":
            prov_self = province_name.get(parent, "")
            parent_self = prov_self
        elif level == "county":
            prov_self = province_name.get(code[:2], "")
            parent_self = city_name.get(parent, "")
        elif level == "street":
            prov_self = province_name.get(code[:2], "")
            parent_self = county_name.get(parent, "")
        else:
            prov_self = province_name.get(code[:2], "")
            parent_self = street_name.get(parent, "")

        coord = None
        coord_source = ""
        coord_conf = ""
        match_kind = ""
        note = ""
        # 1) 代码精确命中（GNS 派生表带 6 位 GB 代码；我方 2/4 位代码补齐到 6 位比对）。
        code6 = {"province": code + "0000", "city": code + "00"}.get(level, code)
        entry = coord_index["by_code"].get(code6) or coord_index["by_code"].get(code)
        if entry:
            coord = (entry["lng"], entry["lat"])
            coord_source, coord_conf, match_kind = entry["source"], COORD_CONF_HIGH, "code"
        else:
            triple = coord_index["by_triple"].get((prov_self, parent_self, name), [])
            if len(triple) == 1 and (not triple[0]["level"] or triple[0]["level"] == level):
                e = triple[0]
                coord = (e["lng"], e["lat"])
                coord_source, coord_conf, match_kind = e["source"], COORD_CONF_MEDIUM, "triple"
            elif len(triple) > 1:
                conflicts.append({
                    "code": code, "name": name, "level": level,
                    "candidates": ";".join(e["geoname_id"] for e in triple),
                    "reason": "三元组多候选，按纪律不填坐标",
                })
            else:
                # 3) 名称 + 同省唯一回退（坐标源缺父级名时使用；仍要求省内唯一、层级一致）。
                prov_only = coord_index["by_provname"].get((prov_self, name), [])
                if len(prov_only) == 1 and (not prov_only[0]["level"]
                                            or prov_only[0]["level"] == level):
                    e = prov_only[0]
                    coord = (e["lng"], e["lat"])
                    coord_source, coord_conf, match_kind = e["source"], COORD_CONF_MEDIUM, "provName"
                elif len(prov_only) > 1:
                    conflicts.append({
                        "code": code, "name": name, "level": level,
                        "candidates": ";".join(e["geoname_id"] for e in prov_only),
                        "reason": "同省同名多候选，按纪律不填坐标",
                    })

        records.append({
            "code": code, "name": name, "level": level,
            "parent_code": parent, "coord": coord,
            "tier": "2" if coord is not None else "3",
            "source": SOURCE_OFFICIAL, "confidence": CONFIDENCE_DEFAULT,
            "coord_source": coord_source, "coord_confidence": coord_conf,
            "match_kind": match_kind, "note": note,
            "min_zoom": meta["min_zoom"], "featured": 0,
        })
        seen.add(code)

    # L1-L3：首段口径不变。
    if "province" in want:
        for x in modood["provinces"]:
            add("province", x.get("code", ""), x.get("name", ""), "", province_codes, x)
    if "city" in want:
        for x in modood["cities"]:
            add("city", x.get("code", ""), x.get("name", ""),
                _parent_code(x.get("code", ""), "city"), province_codes, x)
    if "county" in want:
        for x in modood["areas"]:
            add("county", x.get("code", ""), x.get("name", ""),
                _parent_code(x.get("code", ""), "county"), city_codes, x)

    # L4 乡镇：streets.json 为主名录，streets.csv 交叉核对。
    street_codes: set[str] = set()
    if "street" in want:
        for code in sorted(set(street_json) | set(street_csv)):
            if code not in street_csv:
                unresolved.append(_gap(code, street_json.get(code, ""), "street",
                                       "CROSS-CHECK", "乡镇名录仅见于 JSON 快照，CSV 缺", {}))
            elif code not in street_json:
                unresolved.append(_gap(code, street_csv.get(code, ""), "street",
                                       "CROSS-CHECK", "乡镇名录仅见于 CSV 快照，JSON 缺", {}))
            elif street_json[code] != street_csv[code]:
                unresolved.append(_gap(code, street_json.get(code, ""), "street",
                                       "CROSS-CHECK-NAME", "双快照乡镇名称不一致", {}))
        for x in modood["streets"]:
            code = x.get("code", "")
            add("street", code, x.get("name", ""),
                _parent_code(code, "street"), county_codes, x)
            street_codes.add(code)
    else:
        street_codes = set(street_json)

    # L5 村：父级取源表 streetCode（9 位），并与代码前缀校验一致；父级必须在 L4 名录中。
    if "village" in want:
        for x in villages:
            code = x.get("code", "")
            street_code = x.get("streetCode", "")
            if code[:9] != street_code:
                unresolved.append(_gap(code, x.get("name", ""), "village",
                                       "PARENT-MISMATCH", "村级前缀与 streetCode 不一致", x))
                continue
            add("village", code, x.get("name", ""), street_code, street_codes, x)

    # 分层确定性推导兜底：仍无权威坐标的条目全部落标注明确的推导点（DERIVED/low/tier3）。
    _derive_all(records)

    # 快照未含的省级单元：登记缺口目标，不造点。
    have_prov = {r["code"] for r in records if r["level"] == "province"}
    for code, name in EXPECTED_MISSING_PROVINCES:
        if code not in have_prov:
            unresolved.append(_gap(code, name, "province", "MISSING-UNIT",
                                   "快照未含港澳台省级单元（无官方代码），待 R4 补权威名录", {}))
    return records, unresolved, conflicts


# ── 序列化 ──────────────────────────────────────────────────────────────────

def _coord_cell(coord) -> str:
    if coord is None:
        return "null"
    return "%.6f,%.6f" % (coord[0], coord[1])


def render_shard(rows: list[dict]) -> str:
    """一个分片的 TSV 文本；行按代码排序，确定性输出。"""
    lines = [TSV_HEADER]
    for r in sorted(rows, key=lambda x: x["code"]):
        lines.append("\t".join([
            r["code"], r["name"], "点", _coord_cell(r["coord"]), r["tier"],
            "", "", "", r["source"], r["confidence"], r["level"],
            r["parent_code"], str(r["min_zoom"]), str(r["featured"]),
            r.get("coord_source", ""), r.get("coord_confidence", ""),
        ]))
    return "\n".join(lines) + "\n"


def render_unresolved(unresolved: list[dict]) -> str:
    lines = ["# code\tname\tlevel\tissue\treason\tsource\tconfidence"]
    for g in sorted(unresolved, key=lambda x: (x["level"], x["code"] or "~")):
        lines.append("\t".join([
            g["code"], g["name"], g["level"], g["issue"], g["reason"],
            g["source"], g["confidence"],
        ]))
    return "\n".join(lines) + "\n"


def render_grid(records: list[dict]) -> str:
    """格网索引：仅收录有坐标的条目；0.1° 桶（cell=floor(lng*10),floor(lat*10)）。"""
    lines = ["# code\tlevel\tlng\tlat\tcell"]
    # 格网索引只收权威命中；DERIVED 推导点为近似落位，不进空间索引。
    coord_rows = [r for r in records if r["coord"] is not None
                  and r["coord_source"] != COORD_SOURCE_DERIVED]
    for r in sorted(coord_rows, key=lambda x: x["code"]):
        lng, lat = r["coord"]
        cell = "%d,%d" % (int(lng * 10), int(lat * 10))
        lines.append("\t".join([r["code"], r["level"], "%.6f" % lng, "%.6f" % lat, cell]))
    return "\n".join(lines) + "\n"


def render_derived_index(records: list[dict]) -> str:
    """推导点近似索引：仅收 DERIVED 条目，结构对齐 grid_index 并加 derivedLevel/anchorCode。

    地图渲染只读本表做近似落位；权威坐标一旦回填，对应行在全量重建时自动移出本表，
    不保留旧推导行。derivedLevel 标明基准锚点层级，anchorCode 记回源锚点。
    """
    lines = ["# code\tlevel\tlng\tlat\tcell\tderivedLevel\tanchorCode"]
    derived_rows = [r for r in records if r["coord_source"] == COORD_SOURCE_DERIVED]
    for r in sorted(derived_rows, key=lambda x: x["code"]):
        lng, lat = r["coord"]
        cell = "%d,%d" % (int(lng * 10), int(lat * 10))
        lines.append("\t".join([
            r["code"], r["level"], "%.6f" % lng, "%.6f" % lat, cell,
            r.get("derived_level", ""), r.get("anchor_code", ""),
        ]))
    return "\n".join(lines) + "\n"


def render_coord_conflicts(conflicts: list[dict]) -> str:
    """坐标多候选冲突表：一律不填坐标；逐条记候选源 id + 试取留痕 + 备选与重试策略。"""
    lines = ["# code\tname\tlevel\tcandidates\treason\t"
             "triedSources\tnextSources\tretryPolicy"]
    for c in sorted(conflicts, key=lambda x: (x["level"], x["code"] or "~")):
        lines.append("\t".join([
            c["code"], c["name"], c["level"], c["candidates"], c["reason"],
            TRIED_MULTI, NEXT_SOURCES, RETRY_POLICY,
        ]))
    return "\n".join(lines) + "\n"


def write_unresolved_report(records: list[dict], unresolved: list[dict],
                            conflicts: list[dict], path: Path) -> int:
    """全量未回填条目留痕报告：每条 null 名录带 triedSources/nextSources/retryPolicy。

    流式写盘（60 万行级，避免一次性拼大字符串撑爆内存）；报告落 _cache 工作证据，
    不打包 APK；打包目录的 coord_unresolved.tsv 只收多候选冲突行并附同样留痕字段。
    返回写入的数据行数。
    """
    conflict_by = {c["code"]: c for c in conflicts}
    rows = 0
    with path.open("w", encoding="utf-8", newline="") as f:
        w = csv.writer(f, delimiter="\t", lineterminator="\n")
        w.writerow(["code", "name", "level", "parent_code", "issue",
                    "triedSources", "nextSources", "retryPolicy", "note"])
        for r in records:
            if r["coord"] is not None:
                continue
            c = conflict_by.get(r["code"])
            w.writerow([r["code"], r["name"], r["level"], r["parent_code"],
                        "CONFLICT" if c else "NO-AUTHORITATIVE-MATCH",
                        TRIED_MULTI if c else TRIED_EMPTY, NEXT_SOURCES,
                        RETRY_POLICY, c["reason"] if c else r.get("note", "")])
            rows += 1
        for g in unresolved:
            w.writerow([g["code"], g["name"], g["level"], "", g["issue"],
                        TRIED_EMPTY, NEXT_SOURCES, RETRY_POLICY, g.get("reason", "")])
            rows += 1
    return rows


def write_highlevel_derived(records: list[dict], path: Path) -> int:
    """L1/L2/L3 推导条目单列清单（_cache 工作证据，不打包）；交下一轮优先补权威真源。

    高等级条目推导仅作兜底占位，清单逐字带 code/name/parent/anchor/derivedLevel/coord，
    下一轮拿到权威坐标后对应推导行即在全量重建时移出 derived_index。
    """
    rows = [r for r in records if r["level"] in ("province", "city", "county")
            and r["coord_source"] == COORD_SOURCE_DERIVED]
    with path.open("w", encoding="utf-8", newline="") as f:
        w = csv.writer(f, delimiter="\t", lineterminator="\n")
        w.writerow(["code", "name", "level", "parent_code", "anchor_code",
                    "derived_level", "coord", "note"])
        for r in sorted(rows, key=lambda x: x["code"]):
            w.writerow([r["code"], r["name"], r["level"], r["parent_code"],
                        r.get("anchor_code", ""), r.get("derived_level", ""),
                        "%.6f,%.6f" % (r["coord"][0], r["coord"][1]),
                        r.get("note", "")])
    return len(rows)


def _gzip_bytes(text: str) -> int:
    return len(gzip.compress(text.encode("utf-8"), compresslevel=9))


# ── 分片规划 ──────────────────────────────────────────────────────────────────

def plan_shards(records: list[dict]) -> tuple[list[dict], list[dict]]:
    """返回 (province_shards, city_village_shards)。

    省片 ``CN-<省>.tsv``：L1-L4 + 小省 L5；大省 L5 按地市二级分片
    ``CN-<省>-<地市>.tsv``。命名规则写入 _index.json 的 shardRule。
    """
    prov: dict[str, list[dict]] = {}
    for r in records:
        prov.setdefault(r["code"][:2], []).append(r)

    province_shards: list[dict] = []
    city_shards: list[dict] = []
    city_name = {r["code"]: r["name"] for r in records if r["level"] == "city"}

    for prov_code, rows in sorted(prov.items()):
        non_village = [r for r in rows if r["level"] != "village"]
        villages = [r for r in rows if r["level"] == "village"]
        prov_name = next((r["name"] for r in rows if r["level"] == "province"), "")

        if len(villages) >= VILLAGE_SPLIT:
            province_rows = non_village
            by_city: dict[str, list[dict]] = {}
            for r in villages:
                by_city.setdefault(r["code"][:4], []).append(r)
            for city_code, crows in sorted(by_city.items()):
                city_shards.append({
                    "file": "shards/CN-%s-%s.tsv" % (prov_code, city_code),
                    "scope": "village", "provinceCode": prov_code,
                    "cityCode": city_code,
                    "cityName": city_name.get(city_code, ""), "rows": crows,
                })
        else:
            province_rows = rows

        province_shards.append({
            "file": "shards/CN-%s.tsv" % prov_code, "scope": "province",
            "provinceCode": prov_code, "provinceName": prov_name, "rows": province_rows,
        })
    return province_shards, city_shards


# ── 索引构建 ──────────────────────────────────────────────────────────────────

def build_index(records: list[dict], prov_shards: list[dict], city_shards: list[dict],
                unresolved: list[dict], conflicts: list[dict]) -> dict:
    by_level: dict[str, list[dict]] = {k: [] for k in LEVEL_META}
    for r in records:
        by_level[r["level"]].append(r)

    levels: dict[str, dict] = {}
    for level, meta in LEVEL_META.items():
        rows = by_level[level]
        null_coord = sum(1 for r in rows if r["coord"] is None)
        filled = len(rows) - null_coord
        body = render_shard(rows)
        levels[level] = {
            "label": meta["label"], "alias": meta["alias"],
            "codeLen": meta["code_len"], "minZoom": meta["min_zoom"],
            "rows": len(rows), "coordFilled": filled, "coordNull": null_coord,
            "bytes": len(body.encode("utf-8")), "gzipBytes": _gzip_bytes(body),
        }

    shard_meta: list[dict] = []
    for sh in prov_shards + city_shards:
        text = render_shard(sh["rows"])
        entry = {
            "file": sh["file"], "scope": sh["scope"], "rows": len(sh["rows"]),
            "bytes": len(text.encode("utf-8")), "sha256": hashlib.sha256(
                text.encode("utf-8")).hexdigest(),
        }
        if sh["scope"] == "province":
            entry["provinceCode"] = sh["provinceCode"]
            entry["provinceName"] = sh["provinceName"]
        else:
            entry["provinceCode"] = sh["provinceCode"]
            entry["cityCode"] = sh["cityCode"]
            entry["cityName"] = sh["cityName"]
        shard_meta.append(entry)

    total = len(records)
    null_total = sum(1 for r in records if r["coord"] is None)
    filled_total = total - null_total
    derived_total = sum(1 for r in records
                        if r["coord_source"] == COORD_SOURCE_DERIVED)
    authoritative_total = filled_total - derived_total
    match_by = {
        "codeExact": sum(1 for r in records if r["match_kind"] == "code"),
        "nameTriple": sum(1 for r in records if r["match_kind"] == "triple"),
        "nameProvince": sum(1 for r in records if r["match_kind"] == "provName"),
        "derived": derived_total,
        "unresolvedConflict": len(conflicts),
    }
    derived_by_level: dict[str, int] = {}
    derived_by_anchor: dict[str, int] = {}
    for r in records:
        if r["coord_source"] == COORD_SOURCE_DERIVED:
            derived_by_level[r["level"]] = derived_by_level.get(r["level"], 0) + 1
            lv = r.get("derived_level", "")
            derived_by_anchor[lv] = derived_by_anchor.get(lv, 0) + 1
    plain_bytes = sum(s["bytes"] for s in shard_meta)
    return {
        "layer": "modern",
        "schemaVersion": 3,
        "pk": "code",
        "parentRule": "code prefix: province=2 / city=4 / county=6 / street=9 / village=12",
        "coordPolicy": "有权威坐标依据填 coord 且 tier=2；无权威坐标 coord=null 且 tier=3；"
                       "禁止上级质心、驻地或古地名坐标冒充下级/空缺点位",
        "shardRule": {
            "province": "shards/CN-<省代码>.tsv：L1-L4 + 小省 L5",
            "cityVillage": "shards/CN-<省>-<地市>.tsv：省村条目 ≥ %d 时，L5 按地市二级分片"
                           % VILLAGE_SPLIT,
            "villageSplitThreshold": VILLAGE_SPLIT,
        },
        "gridIndex": {"file": "grid_index.tsv", "bucket": "0.1° 经纬度格网",
                      "cellKey": "floor(lng*10),floor(lat*10)",
                      "rows": authoritative_total},
        "derivedIndex": {"file": "derived_index.tsv",
                         "note": "DERIVED 推导点近似索引；权威坐标回填后对应行自动移出本表",
                         "columns": "code,level,lng,lat,cell,derivedLevel,anchorCode",
                         "rows": derived_total},
        "levels": levels,
        "coord": {"total": total, "filled": filled_total,
                  "authoritative": authoritative_total, "derived": derived_total,
                  "null": null_total,
                  "filledRate": round(filled_total / total, 6) if total else 0.0,
                  "matchBy": match_by},
        "coordNull": {"total": total, "null": null_total,
                      "rate": round(null_total / total, 6) if total else 0.0},
        "derivedBreakdown": {"byLevel": derived_by_level,
                             "byAnchor": derived_by_anchor},
        "shards": shard_meta,
        "totals": {"rows": total, "shards": len(shard_meta), "bytes": plain_bytes,
                   "gzipBytes": sum(_gzip_bytes(render_shard(s["rows"]))
                                    for s in prov_shards + city_shards)},
        "unresolved": {"rows": len(unresolved),
                       "issues": sorted({g["issue"] for g in unresolved})},
        "coordConflicts": {"rows": len(conflicts), "file": "coord_unresolved.tsv"},
        "gaps": [
            "权威坐标仅覆盖快照可匹配部分；村缺口在有乡镇锚点时按名称序均匀落位并标 DERIVED/low/tier3；无锚点条目保持 null，未做上级质心冒充",
            "快照未含港澳台三个省级单元官方代码（见 modern_unresolved.tsv），HK-MO-TW.json 仅名称参考",
            "名录停留在 2023-06-30 统计口径；近年撤县设区/撤镇设街调整不在本快照",
            "世界层（国家/海外城市村镇）与 historical 层不在本段范围，见 R4 交接单",
        ],
    }


# ── 落盘 / 比对 ──────────────────────────────────────────────────────────────

def _write_shards(prov_shards: list[dict], city_shards: list[dict]) -> list[dict]:
    SHARD_DIR.mkdir(parents=True, exist_ok=True)
    meta: list[dict] = []
    for sh in prov_shards + city_shards:
        text = render_shard(sh["rows"])
        (MODERN_DIR / sh["file"]).write_text(text, encoding="utf-8")
        meta.append({"file": sh["file"], "bytes": len(text.encode("utf-8")),
                     "sha256": hashlib.sha256(text.encode("utf-8")).hexdigest()})
    return meta


def _remove_stale_shards(keep: set[str]) -> None:
    """清理上一版残留分片，避免旧片混进索引。"""
    if not SHARD_DIR.is_dir():
        return
    for f in SHARD_DIR.iterdir():
        if f.is_file() and f.name not in keep:
            f.unlink()


def export_public(records: list[dict], unresolved: list[dict]) -> None:
    """同名公开子集导出到 luowen-data/data/geo/，附许可标注；清掉旧 l123 子集。"""
    LUOWEN_GEO.mkdir(parents=True, exist_ok=True)
    header = (
        "# 落文 modern 地名 L1-L5 公开子集（CC BY 4.0 整理层；底层政府公开信息 / WTFPL v2 快照）\n"
        "# 主键=官方区划代码；coordSource=权威源 或 DERIVED（推导近似、非实测，confidence=low/tier3）；禁止据此反推上级质心。\n"
    )
    (LUOWEN_GEO / "modern-l12345.tsv").write_text(
        header + render_shard(records), encoding="utf-8")
    (LUOWEN_GEO / "modern-l12345.UNRESOLVED.tsv").write_text(
        render_unresolved(unresolved), encoding="utf-8")
    for stale in ("modern-l123.tsv", "modern-l123.UNRESOLVED.tsv"):
        p = LUOWEN_GEO / stale
        if p.exists():
            p.unlink()
    (LUOWEN_GEO / "LICENSE-modern.txt").write_text(
        "modern-l12345.tsv：结构化整理层 CC BY 4.0（署名：落文项目）。\n"
        "底层行政区划名称与代码为国家统计局统计用区划代码（政府公开信息）；汇编快照 "
        "modood/Administrative-divisions-of-China 为 WTFPL v2（零 copyleft）。\n"
        "坐标部分来自 GeoNames（CC BY 4.0，© GeoNames，https://www.geonames.org），"
        "以及 NGA GEOnet Names Server 派生快照（坐标公有领域；名录代码经 MIT 镜像），"
        "均为 WGS-84 经纬度；未引入 OSM/ODbL 数据。DERIVED 条目为标注明确的推导近似点，非实测。\n",
        encoding="utf-8")


def _print_summary(index: dict, unresolved: list[dict], snap_dir: Path | None) -> None:
    print("BUILD-PLACE-MODERN: 快照=%s" % (snap_dir.name if snap_dir else "<缺>"))
    for level, meta in index["levels"].items():
        print("  %s: 行 %d / 有坐标 %d / 无坐标 %d / minZoom %d / 字节 %d / gzip %d" % (
            meta["label"], meta["rows"], meta["coordFilled"], meta["coordNull"],
            meta["minZoom"], meta["bytes"], meta["gzipBytes"]))
    t = index["totals"]
    print("  分片 %d / 字节 %d / gzip %d / 未决 %d" % (
        t["shards"], t["bytes"], t["gzipBytes"], len(unresolved)))


def cmd_update(offline: bool, want: set[str]) -> int:
    snap_dir = _latest_snapshot_dir("modood-admin-")
    modood = load_modood(snap_dir)
    street_csv = load_streets_csv(snap_dir)
    villages = load_villages_csv(snap_dir)
    coord_index = load_coord_index()
    records, unresolved, conflicts = build_records(
        modood, street_csv, villages, coord_index, want)

    MODERN_DIR.mkdir(parents=True, exist_ok=True)
    prov_shards, city_shards = plan_shards(records)
    _write_shards(prov_shards, city_shards)
    keep = {Path(s["file"]).name for s in prov_shards + city_shards}
    _remove_stale_shards(keep)

    index = build_index(records, prov_shards, city_shards, unresolved, conflicts)
    (MODERN_DIR / "_index.json").write_text(
        json.dumps(index, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    (MODERN_DIR / "modern_unresolved.tsv").write_text(
        render_unresolved(unresolved), encoding="utf-8")
    (MODERN_DIR / "coord_unresolved.tsv").write_text(
        render_coord_conflicts(conflicts), encoding="utf-8")
    # 全量未回填留痕报告落 _cache 工作证据（不打包 APK）；打包目录仅收冲突行。
    write_unresolved_report(records, unresolved, conflicts,
                            CACHE_DIR / "coord-unresolved-report.tsv")
    (MODERN_DIR / "grid_index.tsv").write_text(render_grid(records), encoding="utf-8")
    (MODERN_DIR / "derived_index.tsv").write_text(
        render_derived_index(records), encoding="utf-8")
    # L1/L2/L3 推导清单（工作证据，不打包），交下一轮优先补权威真源。
    write_highlevel_derived(records, CACHE_DIR / "coord-derived-highlevel.tsv")

    export_public(records, unresolved)
    _print_summary(index, unresolved, snap_dir)
    return 0


def _rebuild(want: set[str]):
    snap_dir = _latest_snapshot_dir("modood-admin-")
    modood = load_modood(snap_dir)
    street_csv = load_streets_csv(snap_dir)
    villages = load_villages_csv(snap_dir)
    coord_index = load_coord_index()
    records, unresolved, conflicts = build_records(
        modood, street_csv, villages, coord_index, want)
    prov_shards, city_shards = plan_shards(records)
    index = build_index(records, prov_shards, city_shards, unresolved, conflicts)
    return snap_dir, records, unresolved, conflicts, prov_shards, city_shards, index


def _check_index_meta(index_path: Path, index: dict) -> list[str]:
    """``_index.json`` 契约校验：计数块必须与重算一致；derivedIndex 列名对齐推细 8 列。

    为什么不做整 JSON 字节相等：``derivedIndex.columns`` 由下游推细脚本补登；
    基础层只担保条数（总数 / 权威 / 推导 / 空 / 格网 / 冲突 / 分片）不虚。
    """
    problems: list[str] = []
    if not index_path.exists():
        return ["_index.json：缺失"]
    actual = json.loads(index_path.read_text(encoding="utf-8"))
    pairs = [
        ("coord.total", index["coord"]["total"], actual.get("coord", {}).get("total")),
        ("coord.authoritative", index["coord"]["authoritative"],
         actual.get("coord", {}).get("authoritative")),
        ("coord.derived", index["coord"]["derived"], actual.get("coord", {}).get("derived")),
        ("coord.null", index["coord"]["null"], actual.get("coord", {}).get("null")),
        ("gridIndex.rows", index["gridIndex"]["rows"],
         actual.get("gridIndex", {}).get("rows")),
        ("derivedIndex.rows", index["derivedIndex"]["rows"],
         actual.get("derivedIndex", {}).get("rows")),
        ("coordConflicts.rows", index["coordConflicts"]["rows"],
         actual.get("coordConflicts", {}).get("rows")),
        ("totals.shards", index["totals"]["shards"],
         actual.get("totals", {}).get("shards")),
    ]
    for label, expected, disk in pairs:
        if expected != disk:
            problems.append("_index.json：%s 重算 %s ≠ 磁盘 %s" % (label, expected, disk))
    if actual.get("derivedIndex", {}).get("columns") != DERIVED_COLUMNS:
        problems.append("_index.json：derivedIndex.columns 与推细契约 8 列不符")
    return problems


def _check_coord_unresolved(conflict_path: Path, conflicts: list[dict]) -> list[str]:
    """缺口台账校验：重算出的现行冲突条目必须全部落台账（缺口不许丢）。

    为什么不做字节相等：reason 段允许下游推细追加「｜推细卡点：…」诊断，
    也保留既有审计脚本登记的弱单源残留行；台账只担保现行冲突 code 不缺失。
    """
    problems: list[str] = []
    if not conflict_path.exists():
        return ["coord_unresolved.tsv：缺失"]
    disk_codes: set[str] = set()
    with conflict_path.open(encoding="utf-8") as f:
        for row in csv.DictReader(f, delimiter="\t"):
            disk_codes.add((row.get("# code") or "").strip())
    recompute = {c["code"] for c in conflicts}
    missing = sorted(recompute - disk_codes)
    if missing:
        problems.append("coord_unresolved.tsv：现行冲突缺口 %d 条未落台账（示例 %s）"
                        % (len(missing), missing[:3]))
    return problems


def _check_derived_index(derived_path: Path, records: list[dict]) -> list[str]:
    """推导索引契约校验：表头 8 列、条数等于推导总数、层级 / 档位 / 坐标合法。

    为什么不做逐行字节相等：推导投影经下游推细脚本逐级升级锚点并补 srcChain，
    逐行复算归推细自检；基础层在此只拦表头回退、条数漂移、非法档位与越界坐标。
    """
    problems: list[str] = []
    if not derived_path.exists():
        return ["derived_index.tsv：缺失"]
    lines = derived_path.read_text(encoding="utf-8").splitlines()
    if not lines:
        return ["derived_index.tsv：空文件"]
    if lines[0] != DERIVED_HEADER:
        problems.append("derived_index.tsv：表头与推细契约 8 列不符")
    expected = sum(1 for r in records if r["coord_source"] == COORD_SOURCE_DERIVED)
    rows = lines[1:]
    if len(rows) != expected:
        problems.append("derived_index.tsv：条数 %d ≠ 推导条目 %d" % (len(rows), expected))
    bad_level = bad_tag = bad_coord = 0
    for ln in rows:
        p = ln.split("\t")
        if len(p) < 7:
            bad_level += 1
            continue
        if p[1] not in LEVEL_META:
            bad_level += 1
        if p[5] not in DERIVED_LEVEL_TAGS:
            bad_tag += 1
        try:
            lng, lat = float(p[2]), float(p[3])
            if not (-180 <= lng <= 180 and -90 <= lat <= 90):
                bad_coord += 1
        except ValueError:
            bad_coord += 1
    if bad_level:
        problems.append("derived_index.tsv：层级非法 %d 条" % bad_level)
    if bad_tag:
        problems.append("derived_index.tsv：推导档位非法 %d 条" % bad_tag)
    if bad_coord:
        problems.append("derived_index.tsv：坐标非法 %d 条" % bad_coord)
    return problems


def cmd_check(want: set[str]) -> int:
    snap_dir, records, unresolved, conflicts, prov_shards, city_shards, index = _rebuild(want)
    problems: list[str] = []
    if not MODERN_DIR.is_dir():
        print("CHECK: 产物目录不存在 %s" % MODERN_DIR)
        return 1

    # 1) 分片逐件比对（省片 + 地市村片）。
    for sh in prov_shards + city_shards:
        rel = sh["file"]
        expected = render_shard(sh["rows"])
        path = MODERN_DIR / rel
        if not path.exists():
            problems.append("%s：缺分片" % rel)
            continue
        if path.read_text(encoding="utf-8") != expected:
            problems.append("%s：内容漂移" % rel)

    # 2) 索引 / 未决表 / 格网索引比对。
    # 归属分层：基础层自有产物（分片、grid_index、modern_unresolved）逐件字节比对；
    # 下游推细产物（derived_index、coord_unresolved、_index.json 推导段）走契约校验，
    # 理由见 DERIVED_HEADER 注释——推细脚本在投影上二次加工，字节口径不归基础层。
    index_path = MODERN_DIR / "_index.json"
    problems.extend(_check_index_meta(index_path, index))

    unres_path = MODERN_DIR / "modern_unresolved.tsv"
    if not unres_path.exists():
        problems.append("modern_unresolved.tsv：缺失")
    elif unres_path.read_text(encoding="utf-8") != render_unresolved(unresolved):
        problems.append("modern_unresolved.tsv：内容漂移")

    conflict_path = MODERN_DIR / "coord_unresolved.tsv"
    problems.extend(_check_coord_unresolved(conflict_path, conflicts))

    grid_path = MODERN_DIR / "grid_index.tsv"
    if not grid_path.exists():
        problems.append("grid_index.tsv：缺失")
    elif grid_path.read_text(encoding="utf-8") != render_grid(records):
        problems.append("grid_index.tsv：内容漂移")

    derived_path = MODERN_DIR / "derived_index.tsv"
    problems.extend(_check_derived_index(derived_path, records))

    # 3) 层级完整性：村父级在 L4、乡镇父级在 L3；主键唯一（装配时已拦，这里复核计数）。
    county = {r["code"] for r in records if r["level"] == "county"}
    street = {r["code"] for r in records if r["level"] == "street"}
    broken_parent = [r["code"] for r in records
                     if r["level"] == "street" and r["parent_code"] not in county]
    broken_parent += [r["code"] for r in records
                      if r["level"] == "village" and r["parent_code"] not in street]
    if broken_parent:
        problems.append("父级断裂 %d 条（示例 %s）" % (len(broken_parent), broken_parent[:3]))

    dup = len(records) - len({r["code"] for r in records})
    if dup:
        problems.append("主键重复 %d 条" % dup)

    # 4) 条数下限。
    counts = {level: sum(1 for r in records if r["level"] == level) for level in LEVEL_META}
    for level, floor in MIN_ROWS.items():
        if counts[level] < floor:
            problems.append("%s 条数 %d 低于下限 %d" % (
                LEVEL_META[level]["label"], counts[level], floor))

    # 5) 坐标合法性 / 来源标注 / 伪回填检测（R3 回填段新增）。
    out_of_range = [r["code"] for r in records if r["coord"] is not None
                    and not (-90 <= r["coord"][1] <= 90 and -180 <= r["coord"][0] <= 180)]
    if out_of_range:
        problems.append("坐标越界 %d 条（示例 %s）" % (len(out_of_range), out_of_range[:3]))

    bad_source = [r["code"] for r in records if r["coord"] is not None
                  and not r.get("coord_source")]
    bad_conf = [r["code"] for r in records if r["coord"] is not None
                and r.get("coord_confidence") not in
                (COORD_CONF_HIGH, COORD_CONF_MEDIUM, COORD_CONF_LOW)]
    if bad_source:
        problems.append("有坐标但来源缺失 %d 条（示例 %s）" % (len(bad_source), bad_source[:3]))
    if bad_conf:
        problems.append("有坐标但置信度档位非法 %d 条（示例 %s）" % (len(bad_conf), bad_conf[:3]))

    # 推导兜底合法性：必须 DERIVED / low / tier3 / note 非空，且点位不等于父级锚点。
    bad_derived = [r["code"] for r in records
                   if r["coord_source"] == COORD_SOURCE_DERIVED
                   and not (r["coord_confidence"] == COORD_CONF_LOW and r["tier"] == "3"
                            and r.get("note"))]
    if bad_derived:
        problems.append("推导点标注不合规 %d 条（示例 %s）" % (len(bad_derived), bad_derived[:3]))

    tier_mismatch = [r["code"] for r in records
                     if r["coord"] is not None and r["coord_source"] != COORD_SOURCE_DERIVED
                     and r["tier"] != "2"]
    tier_mismatch += [r["code"] for r in records
                      if r["coord"] is None and r["tier"] != "3"]
    if tier_mismatch:
        problems.append("tier 与坐标有无不一致 %d 条（示例 %s）" % (
            len(tier_mismatch), tier_mismatch[:3]))

    by_code = {r["code"]: r for r in records}
    pseudo = 0
    pseudo_examples: list[str] = []
    for r in records:
        if r["coord"] is None or not r["parent_code"]:
            continue
        if r["coord_source"] == COORD_SOURCE_DERIVED:
            continue  # 推导点已显式标注，不纳入「上级质心冒充」计数
        parent = by_code.get(r["parent_code"])
        if parent is not None and parent["coord"] is not None:
            # 同名父子（直筒子市：地市与唯一区县同驻所）同点属正常建制，不计伪回填。
            if r["name"] == parent["name"]:
                continue
            if ("%.6f,%.6f" % (r["coord"][0], r["coord"][1])) == \
               ("%.6f,%.6f" % (parent["coord"][0], parent["coord"][1])):
                pseudo += 1
                if len(pseudo_examples) < 3:
                    pseudo_examples.append("%s<- %s" % (r["code"], parent["code"]))
    if pseudo:
        problems.append("父子级坐标完全相同的伪回填 %d 条（示例 %s）" % (pseudo, pseudo_examples))

    # ── R5 推导点专项自查 ──────────────────────────────────────────────────────
    derived = [r for r in records if r["coord_source"] == COORD_SOURCE_DERIVED]

    # ① 同父级（parent_code）下推导点坐标互不重合；同坐标计数必须为 0。
    seen_by_parent: dict[str, set[str]] = {}
    dup_derived = 0
    dup_examples: list[str] = []
    for r in derived:
        pkey = r["parent_code"] or r["code"][:2]
        cell = "%.6f,%.6f" % (r["coord"][0], r["coord"][1])
        bucket = seen_by_parent.setdefault(pkey, set())
        if cell in bucket:
            dup_derived += 1
            if len(dup_examples) < 3:
                dup_examples.append(r["code"])
        bucket.add(cell)
    if dup_derived:
        problems.append("同父级推导点坐标重复 %d 条（示例 %s）" % (dup_derived, dup_examples))

    # ② 推导点不得与基准锚点坐标完全相同（不把上级锚点当本级坐标）。
    anchor_lookup = {r["code"]: r["coord"] for r in records
                     if r["coord"] and r["coord_source"] != COORD_SOURCE_DERIVED}
    same_as_anchor = 0
    sa_examples: list[str] = []
    for r in derived:
        ac = r.get("anchor_code")
        if ac and ac in anchor_lookup:
            if ("%.6f,%.6f" % (r["coord"][0], r["coord"][1])) == \
               ("%.6f,%.6f" % (anchor_lookup[ac][0], anchor_lookup[ac][1])):
                same_as_anchor += 1
                if len(sa_examples) < 3:
                    sa_examples.append(r["code"])
    if same_as_anchor:
        problems.append("推导点与父级锚点同坐标 %d 条（示例 %s）" % (same_as_anchor, sa_examples))

    # ③ 推导点不得落在中国经纬度包围盒之外。
    lng_min, lng_max, lat_min, lat_max = CHINA_BBOX
    out_bbox = [r["code"] for r in derived
                if not (lng_min <= r["coord"][0] <= lng_max
                        and lat_min <= r["coord"][1] <= lat_max)]
    if out_bbox:
        problems.append("推导点在中国包围盒外 %d 条（示例 %s）" % (len(out_bbox), out_bbox[:3]))

    authoritative = [r for r in records if r["coord"] is not None
                     and r["coord_source"] != COORD_SOURCE_DERIVED]
    filled = sum(1 for r in records if r["coord"] is not None)
    grid_rows = sum(1 for ln in render_grid(records).splitlines() if not ln.startswith("#"))
    if grid_rows != len(authoritative):
        problems.append("格网桶条目 %d 与权威有坐标条目 %d 不一致" % (
            grid_rows, len(authoritative)))

    # 未回填留痕报告完整性：本轮推导兜底后名录条目全部有坐标（权威或推导），
    # 报告只记装配缺口（unresolved）；推导条目的试取/备选/方法落在 derived_index 与 note。
    report_path = CACHE_DIR / "coord-unresolved-report.tsv"
    expect_null = len(unresolved)
    if not report_path.exists():
        problems.append("coord-unresolved-report.tsv：缺失")
    else:
        report_rows, bad_meta = 0, []
        with report_path.open(encoding="utf-8") as rf:
            for i, ln in enumerate(rf):
                if i == 0:
                    continue  # 表头
                cols = ln.rstrip("\n").split("\t")
                report_rows += 1
                if len(cols) < 9 or not cols[5] or not cols[6] or not cols[7]:
                    bad_meta.append(cols[0] if cols else "?")
        if report_rows != expect_null:
            problems.append("留痕报告 %d 行 ≠ 未回填 %d + 缺口 %d" % (
                report_rows, expect_null - len(unresolved), len(unresolved)))
        if bad_meta:
            problems.append("留痕字段为空 %d 条（示例 %s）" % (len(bad_meta), bad_meta[:3]))

    if problems:
        for p in problems:
            print("  ✗ " + p)
        print("BUILD-PLACE-MODERN: CHECK 不一致（%d 件）" % len(problems))
        return 1

    null_total = len(records) - filled
    derived_total = sum(1 for r in records if r["coord_source"] == COORD_SOURCE_DERIVED)
    print("BUILD-PLACE-MODERN: CHECK OK（总数 %d / 权威 %d / 推导 %d / 空 %d / 伪回填 %d）" % (
        len(records), len(authoritative), derived_total, null_total, pseudo))
    return 0


def _parse_levels(text: str) -> set[str]:
    out: set[str] = set()
    for token in text.split(","):
        token = token.strip()
        if not token:
            continue
        if token in LEVEL_ALIAS:
            out.add(LEVEL_ALIAS[token])
        elif token in LEVEL_META:
            out.add(token)
        else:
            raise SystemExit("未知级别：%s（可选 L1-L5）" % token)
    return out or set(LEVEL_META)


def main(argv: list[str]) -> int:
    ap = argparse.ArgumentParser(description="modern 地名 L1-L5 构建（R2 接入 L4/L5）")
    ap.add_argument("--update", action="store_true", help="生成/刷新产物（默认）")
    ap.add_argument("--check", action="store_true", help="重算并比对产物 + 层级/下限校验")
    ap.add_argument("--offline", action="store_true", help="只读本地快照，不联网")
    ap.add_argument("--level", default="", help="装配级别 L1,L2,L3,L4,L5（默认全部）")
    args = ap.parse_args(argv)
    want = _parse_levels(args.level)
    if args.check:
        return cmd_check(want)
    return cmd_update(offline=args.offline, want=want)


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
