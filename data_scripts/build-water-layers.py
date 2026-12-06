#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · 水系图层第一轮 R1：现代河流 / 湖泊中线底图（Natural Earth PD 快照）。

为什么是这段
  规格 §7 / 工作分组 G05：河流湖泊山川图层 = Natural Earth + 《水经注》。
  R1 只落现代底图：现代河流按 LOD 分两级切片，湖泊只收录快照同源的湖中线代理；
  古河道（黄河汉唐清三版）、《水经注》补注、古湖泊年代边界、landscape 十子类
  全部留 R2（见 ``docs/交接-水系R2.md``），本段不留半成品古要素。

口径
  - 离线底料：``data_scripts/_cache/ne_110m_rivers.geojson``（低缩放兜底，z3-6）、
    ``ne_50m_rivers.geojson``（高缩放，z7+）。Natural Earth 为 Public Domain，可再分发。
  - 自定 schema（非 place_entity v1 冻结表；线/面水系另立图层，字段见 ``_index.json``
    的 ``schema`` 块与本段报告）：
    ``{id, name, nameEn, featureClass, geometry, scalerank, minZoom, source, license}``。
  - featureClass 取值：河 | 湖 | 水库 | 运河。快照无水库要素，枚举位保留给 R2；
    名称含 ``Canal`` 判运河；``Lake Centerline`` 判湖（线几何，见 lakeNote）。
  - 坐标纪律：几何原样沿用 NE 快照，不推算、不补点、不造边界；坐标越界在 --check 拒收。
  - 纯标准库；幂等（要素按英文名/等级排序后编号，无时间戳、无随机序，两次跑出字节一致）；
    ``--check`` 重算并逐件比对；``--offline`` 为口径保留位（脚本本身不发任何网络请求）。

用法（仓库根）
  python3 data_scripts/build-water-layers.py            # --update 生成/刷新产物
  python3 data_scripts/build-water-layers.py --check    # 重算并逐件比对，漂移则退出 1
  python3 data_scripts/build-water-layers.py --offline  # 只读本地快照（本脚本默认即离线）

产物（app/src/main/assets/map/water/）
  rivers_z3-6.json   110m 河流（低缩放兜底），minZoom=3
  rivers_z7+.json    50m 河流 / 运河，minZoom=7
  lakes.json         50m Lake Centerline 湖中线代理，minZoom=7（非湖泊面）
  major_rivers.tsv   重点水系 curated 表：名称 / 长度 / 流经省区 / 入海口，数字逐条有源
  _index.json        要素数 / 字节 / gzip 字节 / minZoom / schema 字段说明 / 缺口
"""

from __future__ import annotations

import argparse
import gzip
import hashlib
import json
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "app" / "src" / "main" / "assets"
WATER_DIR = ASSETS / "map" / "water"
CACHE_DIR = ROOT / "data_scripts" / "_cache"

# 公开子集导出目录（与 legado 仓库平级的 luowen-data 数据集；NE 为 PD，可直接放）。
LUOWEN_WATER = ROOT.parent / "luowen-data" / "data" / "geo" / "water"

NE_110 = CACHE_DIR / "ne_110m_rivers.geojson"
NE_50 = CACHE_DIR / "ne_50m_rivers.geojson"

SOURCE_110 = "Natural Earth 110m"
SOURCE_50 = "Natural Earth 50m"
LICENSE_PD = "Public Domain"

# featureClass 枚举（schema 固定；水库本段无源，枚举位保留给 R2 回填）。
CLASS_RIVER = "河"
CLASS_LAKE = "湖"
CLASS_RESERVOIR = "水库"
CLASS_CANAL = "运河"
CLASS_ALLOWED = {CLASS_RIVER, CLASS_LAKE, CLASS_RESERVOIR, CLASS_CANAL}

# LOD 口径：110m 概括度高，用于 z3-6 概览；50m 细节足，用于 z7+ 下钻。
MIN_ZOOM_LOW = 3
MIN_ZOOM_HIGH = 7

ALLOWED_GEOM = {"LineString", "MultiLineString"}

# ── 字段归属契约（P1 解耦）─────────────────────────────────────────────────
# 基础记录字段（id/name/nameEn/featureClass/geometry/scalerank/minZoom/source/
# license）归本脚本拥有；``strahler`` / ``strahlerSource`` 是下游富集保留列，
# 由 build-water-polygon 在河网拓扑阶段回写同一对河表 JSON。本脚本闸只校验
# 基础字段归属，对账时剥离这两列；这两件文件的字节/gzip/sha 元数据归属下游，
# 不在本脚本闸内断言（由写入方 polygon 回写刷新）。
DOWNSTREAM_RESERVED_KEYS = ("strahler", "strahlerSource")
STRACHLER_FILES = ("rivers_z3-6.json", "rivers_z7+.json")
# 下游拥有、本脚本闸不参与断言的索引元数据键。
DOWNSTREAM_META_KEYS = ("bytes", "gzipBytes", "sha256")


def _strip_reserved(doc: dict) -> dict:
    """深拷贝并剥离下游富集保留列，返回仅含本脚本基础字段的记录视图。"""
    view = json.loads(json.dumps(doc))
    for rec in view.get("features", []):
        for k in DOWNSTREAM_RESERVED_KEYS:
            rec.pop(k, None)
    return view





# ── 快照读取（只读；缺失记缺口继续，不崩） ──────────────────────────────────────

def _load_geojson(path: Path) -> list[dict]:
    """读 FeatureCollection 的 features；文件缺失/损坏返回空表，由缺口表兜底。"""
    if not path.exists():
        return []
    try:
        data = json.loads(path.read_text(encoding="utf-8"))
    except (OSError, ValueError):
        return []
    feats = data.get("features") if isinstance(data, dict) else None
    return feats if isinstance(feats, list) else []


def _text(value) -> str:
    """统一去空白；None 归一为空串。"""
    return (value or "").strip()


def _classify(props: dict, name: str) -> str:
    """名称含 Canal 优先判运河；其次按 NE featurecla；其余归河。"""
    if "canal" in name.lower():
        return CLASS_CANAL
    if props.get("featurecla") == "Lake Centerline":
        return CLASS_LAKE
    return CLASS_RIVER


def _coord_pairs(coords, geom_type: str):
    """按几何类型展开成 (lng, lat) 叶子序列，供坐标范围校验。"""
    if geom_type == "LineString":
        return coords
    if geom_type == "MultiLineString":
        return [pt for line in coords for pt in line]
    return []


# ── 记录装配 ──────────────────────────────────────────────────────────────────

def _sort_key(rec: dict) -> tuple:
    """确定性排序键：英文名 → 等级 → 中文名；避免快照顺序抖动造成产物漂移。"""
    return (rec["nameEn"].lower(), rec["scalerank"] if rec["scalerank"] is not None else 9,
            rec["name"].lower())


def _geom_nonempty(geom: dict) -> bool:
    """几何坐标非空：LineString 至少一点；MultiLineString 至少一条非空线。"""
    gtype = geom.get("type")
    coords = geom.get("coordinates")
    if gtype == "LineString":
        return isinstance(coords, list) and len(coords) > 0
    if gtype == "MultiLineString":
        return isinstance(coords, list) and any(isinstance(ln, list) and ln for ln in coords)
    return False


def build_records(features: list[dict], prefix: str, source: str,
                  min_zoom: int) -> tuple[list[dict], list[dict]]:
    """把 NE 要素装配成 schema 记录；保留原始几何，不做简化或坐标推算。

    退化几何（坐标空 / 类型非法）拒收，记入 skipped 随索引登记，不静默丢弃。
    """
    raw: list[dict] = []
    skipped: list[dict] = []
    for f in features:
        props = f.get("properties") or {}
        geom = f.get("geometry") or {}
        zh = _text(props.get("name_zh"))
        en = _text(props.get("name_en")) or _text(props.get("name"))
        name = zh or _text(props.get("name"))
        if geom.get("type") not in ALLOWED_GEOM or not _geom_nonempty(geom):
            skipped.append({"name": name, "nameEn": en, "source": source,
                            "reason": "几何坐标为空或类型非法，快照退化记录，未入图层"})
            continue
        raw.append({
            "name": name,
            "nameEn": en,
            "featureClass": _classify(props, name or en),
            "geometry": geom,
            "scalerank": props.get("scalerank"),
            "minZoom": min_zoom,
            "source": source,
            "license": LICENSE_PD,
        })
    raw.sort(key=_sort_key)
    records: list[dict] = []
    for i, rec in enumerate(raw, start=1):
        rec["id"] = "%s-%03d" % (prefix, i)
        records.append(rec)
    return records, skipped


def split_layers(records: list[dict]) -> tuple[list[dict], list[dict]]:
    """湖中线与河/运河分库：lakes 单独成文件，河流进 z 文件。"""
    rivers = [r for r in records if r["featureClass"] != CLASS_LAKE]
    lakes = [r for r in records if r["featureClass"] == CLASS_LAKE]
    return rivers, lakes


# ── 重点水系 curated 表（数字逐条有源；无源单元格留空，不凭印象填） ──────────────
# source 列给短名，完整出处 URL 见报告第六节与 data_scripts/_cache/SOURCES.md。
# neTokens：在 NE 快照中可对应的名称 token（供 R2 接线核对，不作为事实来源）。
MAJOR_RIVERS: list[dict] = [
    {
        "name": "长江", "nameEn": "Yangtze",
        "length_km": "6300", "provinces": "青海、四川、西藏、云南、重庆、湖北、湖南、江西、安徽、江苏、上海",
        "mouth": "东海",
        "source": "水利部《2000年中国河流泥沙公报》/ 中科院地理所《中国河流知多少》",
        "neTokens": "Yangtze;Chang Jiang",
    },
    {
        "name": "黄河", "nameEn": "Yellow River (Huang)",
        "length_km": "5464", "provinces": "青海、四川、甘肃、宁夏、内蒙古、山西、陕西、河南、山东",
        "mouth": "渤海（山东垦利）",
        "source": "水利部《2000年中国河流泥沙公报（长江、黄河）》",
        "neTokens": "Huang;Yellow",
    },
    {
        "name": "珠江", "nameEn": "Pearl River (Xi)",
        "length_km": "2214（西江干流口径；政府网另载 2210 km）",
        "provinces": "云南、贵州、广西、广东", "mouth": "南海",
        "source": "中科院地理所摘编《中国资源科学百科全书》主要河流简表 / 中国政府网《河流和湖泊》",
        "neTokens": "Xi;Xun;Hongshui",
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
        "length_km": "2139（中国境内）", "provinces": "青海、西藏、云南",
        "mouth": "南海（出境称湄公河，越南入南海）",
        "source": "澎湃政务《中国十大河流知多少》（排名口径）",
        "neTokens": "Mekong;Lancang",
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


# ── 序列化 ────────────────────────────────────────────────────────────────────

def render_layer(layer: str, min_zoom: int, records: list[dict]) -> str:
    """图层 JSON：FeatureCollection 信封，features 为 schema 记录；确定性缩进。"""
    payload = {
        "layer": layer,
        "schemaVersion": 1,
        "minZoom": min_zoom,
        "features": records,
    }
    return json.dumps(payload, ensure_ascii=False, indent=1) + "\n"


def _gzip_bytes(text: str) -> int:
    """gzip 后字节；mtime=0 保证压缩包字节确定性，不夹带时间戳。"""
    return len(gzip.compress(text.encode("utf-8"), compresslevel=9, mtime=0))


def _sha256_text(text: str) -> str:
    return hashlib.sha256(text.encode("utf-8")).hexdigest()


def build_index(artifacts: dict[str, dict], rivers: list[dict], lakes: list[dict],
                major_rows: list[dict], skipped: list[dict]) -> dict:
    unnamed = sum(1 for r in rivers + lakes if not r["name"])
    by_class: dict[str, int] = {}
    for r in rivers + lakes:
        by_class[r["featureClass"]] = by_class.get(r["featureClass"], 0) + 1
    return {
        "layer": "water",
        "schemaVersion": 1,
        "note": "非 place_entity v1 冻结表：本段新建 map/water/ 自定 schema，面向线/面水系图层；"
                "place_entity 冻结十列（id/name/type/coord/...）不适用于本层。",
        "schema": {
            "id": "图层内稳定主键：ne110-### / ne50-###，按快照排序后顺序编号，重跑不变",
            "name": "中文正名；快照无中文名时退英文；允许为空（计入无名）",
            "nameEn": "英文名（NE name_en / name 原值）",
            "featureClass": "河 | 湖 | 水库 | 运河；水库本段无源，枚举位保留给 R2",
            "geometry": "GeoJSON LineString / MultiLineString；湖泊条目为湖中线代理（见 lakeNote）",
            "scalerank": "Natural Earth 原始比例尺等级（1 最大 → 6 最细），渲染可据此调线宽",
            "minZoom": "文件 LOD 起始缩放：110m=3，50m=7",
            "source": "Natural Earth 110m / Natural Earth 50m",
            "license": "Public Domain",
        },
        "files": artifacts,
        "totals": {
            "rivers": len(rivers),
            "lakes": len(lakes),
            "major": len(major_rows),
            "unnamed": unnamed,
            "skipped": len(skipped),
            "featureClass": {k: by_class.get(k, 0) for k in
                             (CLASS_RIVER, CLASS_LAKE, CLASS_RESERVOIR, CLASS_CANAL)},
        },
        "skipped": skipped,
        "lakeNote": "本地快照无湖泊面（Polygon）要素；lakes.json 收录 50m 河流数据集的 "
                    "Lake Centerline（湖中线，线几何），仅作占位与标注辅助，不是湖泊边界；"
                    "湖泊面边界、古湖泊年代边界留 R2。",
        "license": LICENSE_PD,
        "gaps": [
            "湖泊面要素缺：快照仅有河流与湖中线，无 Natural Earth lakes 多边形；待 R2 补 lakes 快照。",
            "古河道 / 《水经注》补注 / 古湖泊年代边界 / landscape 十子类不在 R1 范围（见交接-水系R2）。",
            "50m 快照无中文名；name 退英文。110m 中文名为 NE 原值（含繁体），简繁归一留后续段。",
            "黑龙江界河段流经省区、河口缺权威流域机构源，major_rivers.tsv 对应单元格留空。",
        ],
    }


# ── 校验（--check 复用同一装配结果，不读二次解析产物） ─────────────────────────

def _validate_geometry(geom: dict) -> list[str]:
    """几何合法性：type 在允许集合；coordinates 为嵌套数组；叶子坐标经纬度合法。"""
    problems: list[str] = []
    gtype = geom.get("type")
    if gtype not in ALLOWED_GEOM:
        problems.append("geometry.type 非法：%r" % gtype)
        return problems
    coords = geom.get("coordinates")
    if not isinstance(coords, list) or not coords:
        problems.append("coordinates 为空或非数组")
        return problems
    for pt in _coord_pairs(coords, gtype):
        # 兼容三维点（取前两维）；结构非法记问题，不抛栈冲掉整批校验。
        if not (isinstance(pt, list) and len(pt) >= 2
                and isinstance(pt[0], (int, float)) and isinstance(pt[1], (int, float))):
            problems.append("坐标点结构非法：%r" % (pt,))
            break
        lng, lat = pt[0], pt[1]
        if not (-180 <= lng <= 180 and -90 <= lat <= 90):
            problems.append("坐标越界：%.3f,%.3f" % (lng, lat))
            break
    return problems


def validate_records(records: list[dict], label: str) -> list[str]:
    problems: list[str] = []
    seen: set[str] = set()
    for r in records:
        rid = r.get("id", "")
        if rid in seen:
            problems.append("%s：id 重复 %s" % (label, rid))
        seen.add(rid)
        missing = [k for k in ("id", "name", "nameEn", "featureClass", "geometry",
                               "scalerank", "minZoom", "source", "license") if k not in r]
        if missing:
            problems.append("%s %s：缺字段 %s" % (label, rid, missing))
        if r.get("featureClass") not in CLASS_ALLOWED:
            problems.append("%s %s：featureClass 非法 %r" % (label, rid, r.get("featureClass")))
        problems += ["%s %s：%s" % (label, rid, p) for p in
                     _validate_geometry(r.get("geometry") or {})]
    return problems


# ── 落盘 / 导出 ───────────────────────────────────────────────────────────────

def _artifact_meta(rel: str, text: str, rows: int, min_zoom: int, source: str) -> dict:
    return {
        "file": rel, "rows": rows, "bytes": len(text.encode("utf-8")),
        "gzipBytes": _gzip_bytes(text), "sha256": _sha256_text(text),
        "minZoom": min_zoom, "source": source,
    }


def cmd_update(offline: bool) -> int:
    feats_110 = _load_geojson(NE_110)
    feats_50 = _load_geojson(NE_50)
    if not feats_110 and not feats_50:
        print("WATER-LAYERS: 快照缺失（110m / 50m 均未读到），未写产物")
        return 1

    rec_110, skip_110 = build_records(feats_110, "ne110", SOURCE_110, MIN_ZOOM_LOW)
    rec_50, skip_50 = build_records(feats_50, "ne50", SOURCE_50, MIN_ZOOM_HIGH)
    skipped = skip_110 + skip_50
    rivers_low, _ = split_layers(rec_110)
    rivers_high, lakes = split_layers(rec_50)

    text_low = render_layer("water-rivers-z3-6", MIN_ZOOM_LOW, rivers_low)
    text_high = render_layer("water-rivers-z7+", MIN_ZOOM_HIGH, rivers_high)
    text_lakes = render_layer("water-lakes", MIN_ZOOM_HIGH, lakes)
    text_major = render_major_rivers(MAJOR_RIVERS)

    WATER_DIR.mkdir(parents=True, exist_ok=True)
    (WATER_DIR / "rivers_z3-6.json").write_text(text_low, encoding="utf-8")
    (WATER_DIR / "rivers_z7+.json").write_text(text_high, encoding="utf-8")
    (WATER_DIR / "lakes.json").write_text(text_lakes, encoding="utf-8")
    (WATER_DIR / "major_rivers.tsv").write_text(text_major, encoding="utf-8")

    artifacts = {
        "rivers_z3-6.json": _artifact_meta("rivers_z3-6.json", text_low, len(rivers_low),
                                           MIN_ZOOM_LOW, SOURCE_110),
        "rivers_z7+.json": _artifact_meta("rivers_z7+.json", text_high, len(rivers_high),
                                          MIN_ZOOM_HIGH, SOURCE_50),
        "lakes.json": _artifact_meta("lakes.json", text_lakes, len(lakes),
                                     MIN_ZOOM_HIGH, SOURCE_50),
        "major_rivers.tsv": _artifact_meta("major_rivers.tsv", text_major, len(MAJOR_RIVERS),
                                          "", "curated（见 source 列）"),
    }
    index = build_index(artifacts, rivers_low + rivers_high, lakes, MAJOR_RIVERS, skipped)
    (WATER_DIR / "_index.json").write_text(
        json.dumps(index, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

    export_public(text_low, text_high, text_lakes, text_major, index)
    _print_summary(index)
    return 0


def export_public(text_low: str, text_high: str, text_lakes: str,
                  text_major: str, index: dict) -> None:
    """公开子集同步到 luowen-data/data/geo/water/；NE 为 PD，整理层同源 PD 标注。"""
    LUOWEN_WATER.mkdir(parents=True, exist_ok=True)
    (LUOWEN_WATER / "rivers_z3-6.json").write_text(text_low, encoding="utf-8")
    (LUOWEN_WATER / "rivers_z7+.json").write_text(text_high, encoding="utf-8")
    (LUOWEN_WATER / "lakes.json").write_text(text_lakes, encoding="utf-8")
    (LUOWEN_WATER / "major_rivers.tsv").write_text(text_major, encoding="utf-8")
    (LUOWEN_WATER / "_index.json").write_text(
        json.dumps(index, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    (LUOWEN_WATER / "LICENSE-water.txt").write_text(
        "water 图层数据底图：Natural Earth（naturalearthdata.com），Public Domain，可自由再分发。\n"
        "major_rivers.tsv 的长度/省区/河口为公开地理资料汇编，逐条出处见 "
        "docs/数据-水系现代底图-20261202.md 第六节；无权威源的单元格留空，未做推算。\n"
        "本目录不含古河道、古湖泊与《水经注》补注要素（R2）。\n",
        encoding="utf-8")


def _print_summary(index: dict) -> None:
    t = index["totals"]
    print("WATER-LAYERS: 河流 %d / 湖 %d / 重点 %d / 无名 %d" % (
        t["rivers"], t["lakes"], t["major"], t["unnamed"]))
    for fn, meta in index["files"].items():
        print("  %s: 行 %d / 字节 %d / gzip %d" % (
            fn, meta["rows"], meta["bytes"], meta["gzipBytes"]))


def cmd_check() -> int:
    feats_110 = _load_geojson(NE_110)
    feats_50 = _load_geojson(NE_50)
    rec_110, skip_110 = build_records(feats_110, "ne110", SOURCE_110, MIN_ZOOM_LOW)
    rec_50, skip_50 = build_records(feats_50, "ne50", SOURCE_50, MIN_ZOOM_HIGH)
    skipped = skip_110 + skip_50
    rivers_low, _ = split_layers(rec_110)
    rivers_high, lakes = split_layers(rec_50)

    expected = {
        "rivers_z3-6.json": render_layer("water-rivers-z3-6", MIN_ZOOM_LOW, rivers_low),
        "rivers_z7+.json": render_layer("water-rivers-z7+", MIN_ZOOM_HIGH, rivers_high),
        "lakes.json": render_layer("water-lakes", MIN_ZOOM_HIGH, lakes),
        "major_rivers.tsv": render_major_rivers(MAJOR_RIVERS),
    }
    problems: list[str] = []
    if not WATER_DIR.is_dir():
        print("CHECK: 产物目录不存在 %s" % WATER_DIR)
        return 1

    for fn, text in expected.items():
        path = WATER_DIR / fn
        if not path.exists():
            problems.append("%s：缺文件" % fn)
            continue
        if fn in STRACHLER_FILES:
            # 下游富集列已剥离：按基础记录解析后对账，不做整文相等比对。
            actual_doc = json.loads(path.read_text(encoding="utf-8"))
            expected_doc = json.loads(text)
            if _strip_reserved(actual_doc) != _strip_reserved(expected_doc):
                problems.append("%s：基础记录漂移（剥离 strahler 保留列后不一致）" % fn)
        else:
            actual = path.read_text(encoding="utf-8")
            if actual != text:
                problems.append("%s：内容漂移（行数/字节不一致）" % fn)

    # 几何 / 字段 / 坐标 / 主键校验（重算记录）。
    problems += validate_records(rivers_low, "z3-6")
    problems += validate_records(rivers_high, "z7+")
    problems += validate_records(lakes, "lakes")

    artifacts = {}
    for fn, text in expected.items():
        rows = MAJOR_RIVERS if fn.endswith(".tsv") else json.loads(text)["features"]
        zoom = "" if fn.endswith(".tsv") else json.loads(text)["minZoom"]
        src = "curated（见 source 列）" if fn.endswith(".tsv") else (
            SOURCE_110 if fn == "rivers_z3-6.json" else SOURCE_50)
        artifacts[fn] = _artifact_meta(fn, text, len(rows), zoom, src)
    expected_index = build_index(artifacts, rivers_low + rivers_high, lakes,
                                 MAJOR_RIVERS, skipped)

    # 共享 _index.json 归 build-water-derivatives.py 装配（schema v3）；本脚本不拥有其
    # 顶层 schema/totals，只核对本脚本自产四件已在共享索引登记（files ∪ inheritedFiles）。
    OWN_INDEX_FILES = ["rivers_z3-6.json", "rivers_z7+.json", "lakes.json",
                       "major_rivers.tsv"]
    index_path = WATER_DIR / "_index.json"
    if not index_path.exists():
        problems.append("_index.json：缺失")
    else:
        actual_index = json.loads(index_path.read_text(encoding="utf-8"))
        registered = (set(actual_index.get("files", {}))
                       | set(actual_index.get("inheritedFiles", {})))
        missing_reg = [f for f in OWN_INDEX_FILES if f not in registered]
        if missing_reg:
            problems.append("_index.json：本脚本产物未登记 %s（共享索引归 derivatives 拥有）"
                            % missing_reg)

    t = expected_index["totals"]
    if problems:
        for p in problems:
            print("  ✗ " + p)
        print("WATER-LAYERS: FAIL（河流 %d / 湖 %d / 重点 %d / 无名 %d，问题 %d）" % (
            t["rivers"], t["lakes"], t["major"], t["unnamed"], len(problems)))
        return 1
    print("WATER-LAYERS: OK（河流 %d / 湖 %d / 重点 %d / 无名 %d）" % (
        t["rivers"], t["lakes"], t["major"], t["unnamed"]))
    return 0


def main(argv: list[str]) -> int:
    ap = argparse.ArgumentParser(description="水系现代底图 R1 构建（河流 / 湖中线）")
    ap.add_argument("--update", action="store_true", help="生成/刷新产物（默认）")
    ap.add_argument("--check", action="store_true", help="重算并比对产物")
    ap.add_argument("--offline", action="store_true", help="只读本地快照，不联网")
    args = ap.parse_args(argv)
    if args.check:
        return cmd_check()
    return cmd_update(offline=args.offline)


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
