#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · D-05 R2 古湖泊年代边界：云梦泽汉代 / 唐代两版多边形（文献推定版）。

为什么是这段
  规格备案 :935：Natural Earth 全球湖泊 + CHGIS 中国古湖泊矢量；云梦泽要唐代、
  汉代两版边界，古湖泊跟 18 朝代滑条联动。本轮 CHGIS 独立快照未取到（授权另询、
  离线不可达），按纪律只引公版学术口径并在索引与报告中明写「未取 CHGIS 快照，
  本版为文献推定」，不伪造实测边界矢量。

口径
  - 目录：``app/src/main/assets/map/water/paleo_lakes/``，文件
    ``yunmeng_han.geojson`` / ``yunmeng_tang.geojson`` + ``_index.json``。
  - 自定 schema：Feature 字段 ``id, name, featureClass, geometry, vertices,
    source, license, coordSource, areaEstimateKm2, areaSource``；``vertices``
    与外环坐标一一平行，每项 ``{name, lon, lat, srcNote, confidence}``。
  - 几何纪律：Polygon 外环必须闭合（首点 == 末点）；边界节点只取文献可定位者，
    节点间边线为推定连线；面积为文献围圈粗估（``areaSource=DERIVED``），非实测。
  - 纯标准库；幂等（表内固定、无时间戳、无随机序）；不联网、不本地编译、不写 git。

用法（仓库根）
  python3 data_scripts/build-water-paleo.py --update
  python3 data_scripts/build-water-paleo.py --check
"""
from __future__ import annotations

import argparse
import json
import os
import sys
from typing import Any

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PALE0_DIR = os.path.join(
    REPO_ROOT, "app", "src", "main", "assets", "map", "water", "paleo_lakes"
)

VALID_CONFIDENCE = {"high", "medium", "low"}

# 顶点级回源表（与本目录 geojson 同目录；消费侧按 properties.vertexTable 定位逐点出处）
VERTEX_TABLE = "yunmeng_vertices.tsv"
TSV_HEADER = ["version", "序号", "lon", "lat", "name", "srcNote", "confidence"]

# 云梦泽汉代边界节点（西汉—魏晋；泽域横跨江汉平原南部）
HAN_NODES: list[tuple[str, float, float, str, str]] = [
    ("华容", 112.55, 30.28, "《汉书·地理志》南郡华容县：「云梦泽在南」", "high"),
    ("监利", 112.90, 29.83, "《水经注·夏水》：云梦泽南缘临夏水", "medium"),
    ("洪湖", 113.45, 29.80, "《水经注·江水》：大江迳云梦泽东南，界节点推定", "low"),
    ("沔阳", 113.33, 30.36, "《元和郡县志》复州沔阳郡界古云梦", "medium"),
    ("汉川", 113.83, 30.63, "《水经注·涢水》：泽域东北界推定节点", "low"),
    ("应城南", 113.15, 30.93, "《元和郡县志》安州应城县南梦泽", "medium"),
    ("江陵东", 112.28, 30.33, "司马相如《子虚赋》：「云梦者，方九百里」，泽南临大江", "low"),
]

# 云梦泽唐代边界节点（唐—北宋；泽体萎缩为梦泽、巴丘等散湖群）
TANG_NODES: list[tuple[str, float, float, str, str]] = [
    ("应城南", 113.15, 30.93, "《元和郡县志》安州应城县南梦泽", "medium"),
    ("云梦", 113.37, 31.02, "《太平寰宇记》安州云梦县泽薮", "low"),
    ("华容", 112.55, 30.28, "《元和郡县志》江陵府华容县界云梦泽", "medium"),
    ("公安", 112.15, 29.95, "《元和郡县志》江陵府公安县界右云梦泽", "medium"),
    ("监利北", 112.75, 30.05, "《水经注·夏水》：泽域西界推定节点", "low"),
]

VERSIONS: dict[str, dict[str, Any]] = {
    "yunmeng_han": {
        "file": "yunmeng_han.geojson",
        "lake": "云梦泽",
        "eraLabel": "汉代（西汉—魏晋）",
        "startYear": -206,
        "endYear": 420,
        "areaEstimateKm2": "约 6000—8000（《子虚赋》方九百里围圈粗估）",
        "basis": [
            "《周礼·职方》荆州：「其泽薮曰云瞢」",
            "《尔雅·释地》：「楚有云梦」",
            "《汉书·地理志》南郡华容县：「云梦泽在南」",
            "司马相如《子虚赋》：「云梦者，方九百里」",
        ],
        "nodes": HAN_NODES,
    },
    "yunmeng_tang": {
        "file": "yunmeng_tang.geojson",
        "lake": "云梦泽（梦泽散湖群）",
        "eraLabel": "唐代（唐—北宋）",
        "startYear": 618,
        "endYear": 1127,
        "areaEstimateKm2": "约 1200—1800（残泽散湖围圈粗估）",
        "basis": [
            "《元和郡县志》安州应城县南梦泽、江陵府公安县界云梦泽",
            "《太平寰宇记》安州云梦县泽薮",
            "唐宋之际泽体淤积萎缩，分化为若干小湖，本圈为残泽范围推定",
        ],
        "nodes": TANG_NODES,
    },
}

CHGIS_NOTE = "未取 CHGIS 快照，本版为文献推定；未引 OSM（ODbL）。"


def _feature(version_key: str, meta: dict[str, Any]) -> dict[str, Any]:
    nodes = meta["nodes"]
    ring = [[lon, lat] for _, lon, lat, _, _ in nodes]
    ring.append(ring[0])  # 外环闭合
    vertices = [
        {"name": name, "lon": lon, "lat": lat, "srcNote": note, "confidence": conf}
        for name, lon, lat, note, conf in nodes
    ]
    return {
        "id": f"anc-lake-{version_key}-001",
        "name": meta["lake"],
        "featureClass": "古湖泊",
        "properties": {"vertexTable": VERTEX_TABLE},
        "geometry": {"type": "Polygon", "coordinates": [ring]},
        "vertices": vertices,
        "source": "文献推定（《周礼·职方》《尔雅·释地》《汉书·地理志》《水经注》《元和郡县志》《太平寰宇记》《子虚赋》）；" + CHGIS_NOTE,
        "license": "Public Domain / 文献推定装配",
        "coordSource": "DERIVED（边界节点为今县治级近似定位，非遥感实测）",
        "areaEstimateKm2": meta["areaEstimateKm2"],
        "areaSource": "DERIVED（文献围圈粗估，非面积量算）",
    }


def build_document(version_key: str) -> dict[str, Any]:
    meta = VERSIONS[version_key]
    return {
        "layer": "water.ancient.paleo_lakes",
        "schemaVersion": 1,
        "lake": meta["lake"],
        "eraLabel": meta["eraLabel"],
        "startYear": meta["startYear"],
        "endYear": meta["endYear"],
        "features": [_feature(version_key, meta)],
    }


def build_index() -> dict[str, Any]:
    lakes = {}
    for key, meta in VERSIONS.items():
        lakes[key] = {
            "file": meta["file"],
            "lake": meta["lake"],
            "eraLabel": meta["eraLabel"],
            "startYear": meta["startYear"],
            "endYear": meta["endYear"],
            "vertexCount": len(meta["nodes"]),
            "areaEstimateKm2": meta["areaEstimateKm2"],
            "boundaryBasis": meta["basis"],
            "chgisSnapshot": "未取 CHGIS 快照，本版为文献推定",
        }
    return {
        "layer": "water.ancient.paleo_lakes",
        "schemaVersion": 1,
        "note": "古湖泊年代边界，与朝代滑条联动；边界为文献推定，面积为围圈粗估。" + CHGIS_NOTE,
        "chgisSnapshot": "未取 CHGIS 快照，本版为文献推定",
        "lakes": lakes,
    }


def _serialize(doc: dict[str, Any]) -> str:
    return json.dumps(doc, ensure_ascii=False, indent=2, sort_keys=False) + "\n"


def validate_document(version_key: str, doc: dict[str, Any]) -> list[str]:
    failures: list[str] = []
    features = doc.get("features", [])
    if len(features) != 1:
        failures.append(f"{version_key}: feature 条数={len(features)}（应 1）")
        return failures
    feat = features[0]
    geom = feat.get("geometry", {})
    rings = geom.get("coordinates", [])
    vertices = feat.get("vertices", [])
    if geom.get("type") != "Polygon":
        failures.append(f"{version_key}: 几何类型={geom.get('type')}（应 Polygon）")
    if not rings:
        failures.append(f"{version_key}: 缺外环")
        return failures
    ring = rings[0]
    if len(ring) != len(vertices) + 1:
        failures.append(
            f"{version_key}: 外环点 {len(ring)} 与顶点元数据 {len(vertices)} 不匹配（外环应闭合多一点）"
        )
    # 闭合校验：首点必须等于末点
    if ring[0] != ring[-1]:
        failures.append(f"{version_key}: 外环未闭合（首点 != 末点）")
    for idx, ((lon, lat), vertex) in enumerate(zip(ring[:-1], vertices)):
        if abs(vertex["lon"] - lon) > 1e-9 or abs(vertex["lat"] - lat) > 1e-9:
            failures.append(f"{version_key}: 边界节点 {idx} 元数据坐标与几何不一致")
        if not vertex.get("name"):
            failures.append(f"{version_key}: 边界节点 {idx} 缺 name")
        note = vertex.get("srcNote", "")
        if "《" not in note or "》" not in note:
            failures.append(f"{version_key}: 边界节点 {idx} srcNote 缺书名号锚：{note}")
        if not note.strip():
            failures.append(f"{version_key}: 边界节点 {idx} srcNote 为空")
        if vertex.get("confidence") not in VALID_CONFIDENCE:
            failures.append(f"{version_key}: 边界节点 {idx} confidence 非法")
        if not (73.0 <= lon <= 136.0 and 18.0 <= lat <= 54.0):
            failures.append(f"{version_key}: 边界节点 {idx} 坐标越界：{lon},{lat}")
    return failures


def validate_index(index: dict[str, Any]) -> list[str]:
    failures: list[str] = []
    for key, meta in VERSIONS.items():
        entry = index.get("lakes", {}).get(key)
        if entry is None:
            failures.append(f"_index: 缺湖泊 {key}")
            continue
        if entry["vertexCount"] != len(meta["nodes"]):
            failures.append(f"_index: {key} 顶点数登记 {entry['vertexCount']} 与表内 {len(meta['nodes'])} 不符")
    if "未取 CHGIS 快照" not in index.get("chgisSnapshot", ""):
        failures.append("_index: 缺 CHGIS 未取快照声明")
    return failures


def _read_vertex_table() -> list[dict[str, str]]:
    """读顶点回源 TSV；表头不符直接抛错，由 check 记为失败。"""
    path = os.path.join(PALE0_DIR, VERTEX_TABLE)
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
    """逐点核对 TSV 与外环：行数相等（含闭合点）、序号无缺、srcNote 非空、
    confidence 在白名单、lon/lat 与 geojson 外环对应下标逐位相等（容差 0）；
    并核对 properties.vertexTable 指向。"""
    failures: list[str] = []
    feat = doc.get("features", [{}])[0]
    rings = feat.get("geometry", {}).get("coordinates", [])
    ring = rings[0] if rings else []
    vrows = [r for r in rows if r["version"] == version_key]
    if len(vrows) != len(ring):
        failures.append(f"{version_key}: 顶点表 {len(vrows)} 行与外环点 {len(ring)} 不等")
        return failures
    indices: list[int] = []
    for i, row in enumerate(vrows):
        try:
            idx = int(row["序号"])
        except ValueError:
            failures.append(f"{version_key}: 边界节点 {i} 序号非整数：{row['序号']}")
            continue
        indices.append(idx)
        if idx != i:
            failures.append(f"{version_key}: 序号缺/乱：第 {i} 行序号={idx}")
        if not row["srcNote"].strip():
            failures.append(f"{version_key}: 边界节点 {idx} srcNote 为空")
        if row["confidence"] not in VALID_CONFIDENCE:
            failures.append(f"{version_key}: 边界节点 {idx} confidence 非法：{row['confidence']}")
        lon, lat = ring[i]
        if float(row["lon"]) != lon or float(row["lat"]) != lat:
            failures.append(f"{version_key}: 边界节点 {idx} 表内坐标与几何不一致（容差 0）")
    if sorted(indices) != list(range(len(ring))):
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
    for key, meta in VERSIONS.items():
        path = os.path.join(PALE0_DIR, meta["file"])
        if not os.path.isfile(path):
            failures.append(f"缺文件：{path}")
            continue
        on_disk = json.loads(open(path, encoding="utf-8").read())
        failures.extend(validate_document(key, on_disk))
        failures.extend(validate_vertex_table(key, on_disk, tsv_rows))
        if _serialize(on_disk) != _serialize(build_document(key)):
            failures.append(f"{key}: 盘上产物与 canonical 表不一致（幂等失败）")
    index_path = os.path.join(PALE0_DIR, "_index.json")
    if not os.path.isfile(index_path):
        failures.append(f"缺文件：{index_path}")
    else:
        index = json.loads(open(index_path, encoding="utf-8").read())
        failures.extend(validate_index(index))
        if _serialize(index) != _serialize(build_index()):
            failures.append("_index.json: 盘上产物与 canonical 表不一致（幂等失败）")

    for key, meta in VERSIONS.items():
        print(f"  {key}: {len(meta['nodes'])} 边界节点，面积粗估 {meta['areaEstimateKm2']}")
    print(f"  CHGIS：{CHGIS_NOTE}")

    if failures:
        print("\n结论：未通过（失败清单）：")
        for item in failures:
            print(f"  - {item}")
        return 1
    print("\n结论：古湖泊两版 --check 全部通过，失败 0。")
    return 0


def update() -> int:
    os.makedirs(PALE0_DIR, exist_ok=True)
    for key, meta in VERSIONS.items():
        path = os.path.join(PALE0_DIR, meta["file"])
        with open(path, "w", encoding="utf-8") as f:
            f.write(_serialize(build_document(key)))
        print(f"  写入 {meta['file']}（{len(meta['nodes'])} 边界节点）")
    with open(os.path.join(PALE0_DIR, "_index.json"), "w", encoding="utf-8") as f:
        f.write(_serialize(build_index()))
    print("  写入 _index.json")
    return 0


def main() -> int:
    parser = argparse.ArgumentParser(description="古湖泊云梦泽汉唐两版边界装配/校验")
    group = parser.add_mutually_exclusive_group(required=True)
    group.add_argument("--update", action="store_true", help="由 canonical 表落盘")
    group.add_argument("--check", action="store_true", help="校验盘上产物")
    args = parser.parse_args()
    if args.update:
        return update()
    return check()


if __name__ == "__main__":
    sys.exit(main())
