#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · D-05 R2 黄河汉唐清三版古河道图层（文献推定版）。

为什么是这段
  规格 D-05 原文：「黄河做汉唐清三版」；交接单《交接-水系R2.md》§3.1 要求古河道
  按西汉 / 唐 / 清三版分别成线要素，与朝代滑条联动。本脚本装配三版 LineString：
  顶点只取文献明载的经行地点；无文献支撑的弯曲不补点；缺环以 ``gapAfter`` 标记。

口径
  - 目录：``app/src/main/assets/map/water/huanghe/``，文件 ``han.geojson`` /
    ``tang.geojson`` / ``qing.geojson`` + ``_index.json``。
  - 自定 schema（非 place_entity v1 冻结表；沿用 R1 图层信封，古水系 id 前缀 ``anc-``）：
    Feature 字段 ``id, name, featureClass, geometry, vertices, gapAfter,
    source, license, coordSource``；``vertices`` 与 ``geometry.coordinates``
    一一平行，每项 ``{name, lon, lat, srcNote, confidence}``。
  - 坐标纪律：顶点为今县治级近似定位（``coordSource=DERIVED``）；顶点名称与经行
    关系必须有文献锚（``srcNote`` = 书名 + 篇名 + 原文短句）；章题/地名可考而
    细节待底本回填者 confidence 降 medium/low，不冒充实测。
  - 许可：未取 CHGIS 快照、未引 OSM；坐标为文献推定，公共领域口径，报告中注明。
  - 纯标准库；幂等（表内排序固定、无时间戳、无随机序）；不联网、不本地编译、不写 git。

用法（仓库根）
  python3 data_scripts/build-water-huanghe.py --update   # 由表内 canonical 表落盘
  python3 data_scripts/build-water-huanghe.py --check    # 校验盘上产物与表内一致
"""
from __future__ import annotations

import argparse
import json
import os
import sys
from typing import Any

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
WATER_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "map", "water")
HUANGHE_DIR = os.path.join(WATER_DIR, "huanghe")

VALID_CONFIDENCE = {"high", "medium", "low"}

# 顶点级回源表（与本目录 geojson 同目录；消费侧按 properties.vertexTable 定位逐点出处）
VERTEX_TABLE = "huanghe_vertices.tsv"
TSV_HEADER = ["version", "序号", "lon", "lat", "name", "srcNote", "confidence"]

# 三版 canonical 顶点表：每条 = (名称, 经度, 纬度, 文献锚 srcNote, 置信度)
# 坐标为今县治级近似定位；srcNote 必须含书名号书名与篇名，直引短句加引号。
HAN_NODES: list[tuple[str, float, float, str, str]] = [
    ("积石", 102.50, 35.50, "《尚书·禹贡》：「导河、积石，至于龙门」", "high"),
    ("龙门", 110.58, 35.60, "《尚书·禹贡》：「导河、积石，至于龙门」", "high"),
    ("华阴", 110.08, 34.57, "《尚书·禹贡》：「南至于华阴」", "high"),
    ("厎柱", 111.20, 34.76, "《尚书·禹贡》：「东至于厎柱」", "high"),
    ("孟津", 112.78, 34.82, "《尚书·禹贡》：「又东至于孟津」", "high"),
    ("洛汭", 113.03, 34.75, "《尚书·禹贡》：「东过洛汭，至于大伾」", "high"),
    ("大伾", 114.55, 35.66, "《尚书·禹贡》：「至于大伾」", "high"),
    ("内黄", 114.94, 36.05, "《尚书·禹贡》：「北过降水，至于大陆」", "medium"),
    ("大陆（巨鹿）", 115.03, 37.07, "《尚书·禹贡》：「至于大陆」；冀州「大陆既作」", "high"),
    ("馆陶", 115.28, 36.55, "《水经注·河水》：大河故渎径馆陶县", "medium"),
    ("广宗", 115.15, 37.08, "《汉书·地理志》广平郡广宗县界大河故渎", "low"),
    ("信都", 115.56, 37.52, "《水经注·浊漳水》：大河故渎东北径信都", "low"),
    ("章武入海", 117.65, 38.25, "《汉书·地理志》渤海郡章武县；《尚书·禹贡》：「同为逆河，入于海」", "medium"),
]

TANG_NODES: list[tuple[str, float, float, str, str]] = [
    ("龙门", 110.58, 35.60, "《尚书·禹贡》龙门；唐龙门关临大河", "high"),
    ("潼关", 110.25, 34.55, "《水经注·河水》：河水迳潼关；唐潼关", "medium"),
    ("陕州", 111.08, 34.77, "《元和郡县志》陕州；大河贯陕州城东北", "medium"),
    ("厎柱", 111.20, 34.76, "《尚书·禹贡》：「东至于厎柱」", "high"),
    ("河阴", 113.45, 34.78, "《旧唐书·地理志》河阴县；汴渠口临大河", "medium"),
    ("滑州", 114.51, 35.59, "《元和郡县志》滑州；大河经州境东北", "medium"),
    ("澶州", 115.02, 35.76, "《旧唐书·地理志》澶州；大河贯州", "medium"),
    ("大名", 115.15, 36.28, "《元和郡县志》魏州大名府；大河故渎北支", "medium"),
    ("沧州", 116.85, 38.30, "《元和郡县志》沧州；东流入海", "medium"),
    ("棣州入海", 118.02, 37.38, "《元和郡县志》棣州；唐大河入海处", "low"),
]

QING_NODES: list[tuple[str, float, float, str, str]] = [
    ("积石", 102.50, 35.50, "《尚书·禹贡》积石；清兰州上流大河", "medium"),
    ("兰州", 103.83, 36.06, "《清史稿·地理志》甘肃兰州府；大河过城北", "high"),
    ("中卫", 105.18, 37.50, "《清史稿·地理志》宁夏府中卫县；大河东北流", "medium"),
    ("银川", 106.28, 38.47, "《清史稿·地理志》宁夏府；河在城东北", "medium"),
    ("临河", 107.37, 40.75, "《清史稿·地理志》套西；大河北折", "low"),
    ("包头", 109.84, 40.58, "《清史稿·地理志》归化城土默特境；大河北流", "medium"),
    ("托克托", 111.18, 40.28, "《清史稿·地理志》河口镇；河折而南", "medium"),
    ("河曲", 111.12, 39.38, "《清史稿·地理志》保德州河曲县；大河南走峡谷", "medium"),
    ("龙门", 110.58, 35.60, "《尚书·禹贡》龙门", "high"),
    ("潼关", 110.25, 34.55, "《清史稿·地理志》潼关；河折东", "medium"),
    ("三门峡", 111.20, 34.76, "《清史稿·地理志》陕州三门；大河东出", "medium"),
    ("郑州", 113.62, 34.75, "《清史稿·地理志》郑州；河经城北", "medium"),
    ("开封", 114.31, 34.79, "《清史稿·地理志》开封府；河在城北", "high"),
    ("铜瓦厢", 114.82, 34.83, "《清史稿·河渠志》咸丰五年河决铜瓦厢改道", "high"),
    ("郓城", 115.94, 35.60, "《清史稿·地理志》兖州府寿张县界；大河东北", "low"),
    ("济南", 117.00, 36.65, "《清史稿·地理志》济南府；河过城北", "high"),
    ("利津入海", 118.53, 37.52, "《清史稿·地理志》武定府利津县；河入渤海", "high"),
]

VERSIONS: dict[str, dict[str, Any]] = {
    "han": {
        "file": "han.geojson",
        "era": "han",
        "dynasty": "西汉",
        "startYear": -206,
        "endYear": 11,
        "title": "黄河（西汉·大河故渎 / 禹河故道）",
        "nodes": HAN_NODES,
        "gapAfter": [0, 7],
    },
    "tang": {
        "file": "tang.geojson",
        "era": "tang",
        "dynasty": "唐",
        "startYear": 618,
        "endYear": 907,
        "title": "黄河（唐代大河）",
        "nodes": TANG_NODES,
        "gapAfter": [1, 7],
    },
    "qing": {
        "file": "qing.geojson",
        "era": "qing",
        "dynasty": "清晚期",
        "startYear": 1855,
        "endYear": 1911,
        "title": "黄河（清晚期·铜瓦厢改道后）",
        "nodes": QING_NODES,
        "gapAfter": [2, 7],
    },
}

DIVERGENCE_NOTE = (
    "三版分汊差异：西汉走漳卫平原至章武入海（禹河故渎）；唐代大河下游经魏州、"
    "沧州入渤海；清咸丰五年铜瓦厢决口改道后走山东利津入海，下游与今河道基本一致。"
)


def _feature(version_key: str, meta: dict[str, Any]) -> dict[str, Any]:
    nodes = meta["nodes"]
    coordinates = [[lon, lat] for _, lon, lat, _, _ in nodes]
    vertices = [
        {"name": name, "lon": lon, "lat": lat, "srcNote": note, "confidence": conf}
        for name, lon, lat, note, conf in nodes
    ]
    return {
        "id": f"anc-huanghe-{version_key}-001",
        "name": meta["title"],
        "featureClass": "古河道",
        "properties": {"vertexTable": VERTEX_TABLE},
        "geometry": {"type": "LineString", "coordinates": coordinates},
        "vertices": vertices,
        "gapAfter": meta["gapAfter"],
        "source": "文献推定（《尚书·禹贡》《汉书·地理志》《水经注》《元和郡县志》《旧唐书·地理志》《清史稿》）；未取 CHGIS 快照",
        "license": "Public Domain / 文献推定装配，未引 OSM（ODbL）",
        "coordSource": "DERIVED（今县治级近似定位，非遥感实测）",
    }


def build_document(version_key: str) -> dict[str, Any]:
    meta = VERSIONS[version_key]
    return {
        "layer": "water.ancient.huanghe",
        "schemaVersion": 1,
        "era": meta["era"],
        "dynasty": meta["dynasty"],
        "startYear": meta["startYear"],
        "endYear": meta["endYear"],
        "features": [_feature(version_key, meta)],
    }


def build_index() -> dict[str, Any]:
    versions = {}
    for key, meta in VERSIONS.items():
        versions[key] = {
            "file": meta["file"],
            "dynasty": meta["dynasty"],
            "startYear": meta["startYear"],
            "endYear": meta["endYear"],
            "vertexCount": len(meta["nodes"]),
            "sources": sorted({note.split("》")[0].lstrip("《") for _, _, _, note, _ in meta["nodes"]}),
            "gapAfter": meta["gapAfter"],
        }
    return {
        "layer": "water.ancient.huanghe",
        "schemaVersion": 1,
        "note": "黄河古河道三版；顶点为文献明载经行地点，缺环以 gapAfter 标记；坐标为文献推定，未取 CHGIS 快照。",
        "versions": versions,
        "divergenceNote": DIVERGENCE_NOTE,
    }


def _serialize(doc: dict[str, Any]) -> str:
    return json.dumps(doc, ensure_ascii=False, indent=2, sort_keys=False) + "\n"


def validate_document(version_key: str, doc: dict[str, Any]) -> list[str]:
    failures: list[str] = []
    meta = VERSIONS[version_key]
    features = doc.get("features", [])
    if len(features) != 1:
        failures.append(f"{version_key}: feature 条数={len(features)}（应 1）")
        return failures
    feat = features[0]
    geom = feat.get("geometry", {})
    coords = geom.get("coordinates", [])
    vertices = feat.get("vertices", [])
    if geom.get("type") != "LineString":
        failures.append(f"{version_key}: 几何类型={geom.get('type')}（应 LineString）")
    if len(coords) != len(vertices):
        failures.append(f"{version_key}: 坐标点 {len(coords)} 与顶点元数据 {len(vertices)} 不等")
    if len(coords) < 2:
        failures.append(f"{version_key}: 顶点数不足 2")
    for idx, ((lon, lat), vertex) in enumerate(zip(coords, vertices)):
        if abs(vertex["lon"] - lon) > 1e-9 or abs(vertex["lat"] - lat) > 1e-9:
            failures.append(f"{version_key}: 顶点 {idx} 元数据坐标与几何不一致")
        if not vertex.get("name"):
            failures.append(f"{version_key}: 顶点 {idx} 缺 name")
        note = vertex.get("srcNote", "")
        if "《" not in note or "》" not in note:
            failures.append(f"{version_key}: 顶点 {idx} srcNote 缺书名号锚：{note}")
        if not note.strip():
            failures.append(f"{version_key}: 顶点 {idx} srcNote 为空")
        if vertex.get("confidence") not in VALID_CONFIDENCE:
            failures.append(f"{version_key}: 顶点 {idx} confidence 非法：{vertex.get('confidence')}")
        if not (73.0 <= lon <= 136.0 and 18.0 <= lat <= 54.0):
            failures.append(f"{version_key}: 顶点 {idx} 坐标越界：{lon},{lat}")
    for gap in feat.get("gapAfter", []):
        if not (0 <= gap < len(coords) - 1):
            failures.append(f"{version_key}: gapAfter={gap} 越界")
    return failures


def validate_index(index: dict[str, Any]) -> list[str]:
    failures: list[str] = []
    for key, meta in VERSIONS.items():
        entry = index.get("versions", {}).get(key)
        if entry is None:
            failures.append(f"_index: 缺版本 {key}")
            continue
        if entry["vertexCount"] != len(meta["nodes"]):
            failures.append(f"_index: {key} 顶点数登记 {entry['vertexCount']} 与表内 {len(meta['nodes'])} 不符")
    if not index.get("divergenceNote"):
        failures.append("_index: 缺三版分汊差异说明")
    return failures


def _read_vertex_table() -> list[dict[str, str]]:
    """读顶点回源 TSV；表头不符直接抛错，由 check 记为失败。"""
    path = os.path.join(HUANGHE_DIR, VERTEX_TABLE)
    if not os.path.isfile(path):
        return []
    lines = open(path, encoding="utf-8").read().splitlines()
    if not lines:
        return []
    header = lines[0].split("\t")
    if header != TSV_HEADER:
        raise ValueError(f"顶点表表头不符：{header}")
    rows: list[dict[str, str]] = []
    for line in lines[1:]:
        if not line.strip():
            continue
        rows.append(dict(zip(TSV_HEADER, line.split("\t"))))
    return rows


def validate_vertex_table(
    version_key: str, doc: dict[str, Any], rows: list[dict[str, str]]
) -> list[str]:
    """逐点核对 TSV 与几何：行数相等、序号无缺、srcNote 非空、confidence 在白名单、
    lon/lat 与 geojson 对应下标逐位相等（容差 0）；并核对 properties.vertexTable 指向。"""
    failures: list[str] = []
    feat = doc.get("features", [{}])[0]
    coords = feat.get("geometry", {}).get("coordinates", [])
    vrows = [r for r in rows if r["version"] == version_key]
    if len(vrows) != len(coords):
        failures.append(f"{version_key}: 顶点表 {len(vrows)} 行与几何点 {len(coords)} 不等")
        return failures
    indices: list[int] = []
    for i, row in enumerate(vrows):
        try:
            idx = int(row["序号"])
        except ValueError:
            failures.append(f"{version_key}: 顶点 {i} 序号非整数：{row['序号']}")
            continue
        indices.append(idx)
        if idx != i:
            failures.append(f"{version_key}: 序号缺/乱：第 {i} 行序号={idx}")
        if not row["srcNote"].strip():
            failures.append(f"{version_key}: 顶点 {idx} srcNote 为空")
        if row["confidence"] not in VALID_CONFIDENCE:
            failures.append(f"{version_key}: 顶点 {idx} confidence 非法：{row['confidence']}")
        lon, lat = coords[i]
        if float(row["lon"]) != lon or float(row["lat"]) != lat:
            failures.append(f"{version_key}: 顶点 {idx} 表内坐标与几何不一致（容差 0）")
    if sorted(indices) != list(range(len(coords))):
        failures.append(f"{version_key}: 序号集合缺环/重复：{indices}")
    props = feat.get("properties") or {}
    if props.get("vertexTable") != VERTEX_TABLE:
        failures.append(f"{version_key}: properties.vertexTable 未指向 {VERTEX_TABLE}")
    return failures


def check() -> int:
    failures: list[str] = []
    try:
        tsv_rows = _read_vertex_table()
    except ValueError as exc:
        failures.append(str(exc))
        tsv_rows = []
    if not tsv_rows:
        failures.append(f"缺顶点表：{VERTEX_TABLE}")
    for key in VERSIONS:
        path = os.path.join(HUANGHE_DIR, VERSIONS[key]["file"])
        if not os.path.isfile(path):
            failures.append(f"缺文件：{path}")
            continue
        on_disk = json.loads(open(path, encoding="utf-8").read())
        failures.extend(validate_document(key, on_disk))
        failures.extend(validate_vertex_table(key, on_disk, tsv_rows))
        # 幂等：表内重算序列化结果必须与盘上字节一致
        if _serialize(on_disk) != _serialize(build_document(key)):
            failures.append(f"{key}: 盘上产物与 canonical 表不一致（幂等失败）")
    index_path = os.path.join(HUANGHE_DIR, "_index.json")
    if not os.path.isfile(index_path):
        failures.append(f"缺文件：{index_path}")
    else:
        index = json.loads(open(index_path, encoding="utf-8").read())
        failures.extend(validate_index(index))
        if _serialize(index) != _serialize(build_index()):
            failures.append("_index.json: 盘上产物与 canonical 表不一致（幂等失败）")

    for key, meta in VERSIONS.items():
        print(f"  {key}: {len(meta['nodes'])} 顶点，gapAfter={meta['gapAfter']}")
    print(f"  分汊差异：{DIVERGENCE_NOTE}")

    if failures:
        print("\n结论：未通过（失败清单）：")
        for item in failures:
            print(f"  - {item}")
        return 1
    print("\n结论：黄河三版 --check 全部通过，失败 0。")
    return 0


def update() -> int:
    os.makedirs(HUANGHE_DIR, exist_ok=True)
    for key, meta in VERSIONS.items():
        path = os.path.join(HUANGHE_DIR, meta["file"])
        with open(path, "w", encoding="utf-8") as f:
            f.write(_serialize(build_document(key)))
        print(f"  写入 {meta['file']}（{len(meta['nodes'])} 顶点）")
    with open(os.path.join(HUANGHE_DIR, "_index.json"), "w", encoding="utf-8") as f:
        f.write(_serialize(build_index()))
    print("  写入 _index.json")
    return 0


def main() -> int:
    parser = argparse.ArgumentParser(description="黄河汉唐清三版古河道装配/校验")
    group = parser.add_mutually_exclusive_group(required=True)
    group.add_argument("--update", action="store_true", help="由 canonical 表落盘")
    group.add_argument("--check", action="store_true", help="校验盘上产物")
    args = parser.parse_args()
    if args.update:
        return update()
    return check()


if __name__ == "__main__":
    sys.exit(main())
