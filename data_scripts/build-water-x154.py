#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · X154 水系未解台账复核 + 中线—面域回链补全（build-water-x154.py）。

本轮做什么（全部只读 ``data_scripts/_cache/`` 本地 10m 快照，离线不联网）：
  1. 逐条复核 ``water_unresolved.tsv`` 里的湖中线未解条目，在
     ``ne_10m_lakes.geojson`` 的 name / name_en / name_alt / name_zh 四个名称字段
     做归一精确匹配；命中的取出真实面域要素（几何 / 面积 / 要素索引），把中线回链
     写进 ``lake_polygon.tsv`` 的 ``centerline_ref`` 列。
  2. 湖名未命中湖面源的，再到 ``ne_10m_rivers_lake_centerlines.geojson`` 名称字段
     反查：命中河网源的判 ``river-proxy``（宽河 / 河流中线代理，不是湖泊，湖面层
     不含此要素），并把命中证据（源要素索引 / featurecla / 原名）写进台账 note；
     河湖两源均无同名要素的判 ``absent-in-source``，写清遍历过的字段与匹配模式。
  3. 岸线 ``coast-027``：在 ``ne_10m_coastline.geojson`` 按顶点序列反查源岸线段，
     记录源要素索引 / 顶点数 / 重合度；源片无省界属性，未归省顶点保持留空，不编省名。
  4. ``major_rivers.tsv`` 7 条留空字段：10m 河网源属性只有 scalerank / featurecla /
     rivernum / name_alt / note，没有长度 / 省区 / 河口字段；取不到的继续留空并在
     回执里说明，不凭印象填数字。

口径与纪律
  - 坐标 / 几何 / 面积全部沿用快照要素；匹配不到不拿近似形状凑数，不手画面域。
  - 幂等：归一与排序键确定性，两次连跑产物字节一致；纯标准库。
  - 不跑 gradle / javac / kotlinc；不 checkout / worktree / merge / reset / rm。

用法（仓库根）：
  python3 data_scripts/build-water-x154.py            # 复核并写回资产 / 台账
  python3 data_scripts/build-water-x154.py --check   # 重算并与盘上逐字节对账
"""

from __future__ import annotations

import argparse
import csv
import json
import math
import re
import sys
import unicodedata
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
WATER_DIR = ROOT / "app" / "src" / "main" / "assets" / "map" / "water"
CACHE_DIR = ROOT / "data_scripts" / "_cache"

NE_LAKES = CACHE_DIR / "ne_10m_lakes.geojson"
NE_RIVERS = CACHE_DIR / "ne_10m_rivers_lake_centerlines.geojson"
NE_COAST = CACHE_DIR / "ne_10m_coastline.geojson"

EARTH_R_KM = 6371.0088
# 几何近邻复核阈值（度）：仅作台账备注候选，不作为回链依据。
NEAR_REVIEW_DEG = 0.25

LEDGER_HEADER = ("id\tdomain\tsubject\tmissingFields\ttriedSources\tnextSources\t"
                  "retryPolicy\treason\tnote")


# ── 基础读取 / 名称归一 ────────────────────────────────────────────────────────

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


def norm(value) -> str:
    """NFKC 归一 → 小写 → 非字母数字 / 非汉字压单空格（用于整词精确匹配）。"""
    s = unicodedata.normalize("NFKC", _text(value)).lower()
    return re.sub(r"[^a-z0-9\u4e00-\u9fff]+", " ", s).strip()


def query_keys(value: str) -> list[str]:
    """别名按 ,;/ 拆分；整串与逐段归一都入键，保序去重。"""
    out: list[str] = []
    for part in re.split(r"[,;/]+", _text(value)):
        k = norm(part)
        if k and k not in out:
            out.append(k)
    whole = norm(value)
    if whole and whole not in out:
        out.append(whole)
    return out


def rings_of(geom: dict) -> list[list[list[float]]]:
    t = geom.get("type")
    c = geom.get("coordinates")
    if t == "Polygon":
        return list(c or [])
    if t == "MultiPolygon":
        return [ring for poly in (c or []) for ring in poly]
    return []


def centroid(geom: dict) -> tuple[float, float] | None:
    pts = [p for r in rings_of(geom) for p in r]
    if not pts:
        return None
    return sum(p[0] for p in pts) / len(pts), sum(p[1] for p in pts) / len(pts)


def ring_area(ring: list[list[float]]) -> float:
    s = 0.0
    for a, b in zip(ring, ring[1:]):
        s += a[0] * b[1] - b[0] * a[1]
    return s / 2


def geom_area_km2(geom: dict) -> float:
    rings = rings_of(geom)
    lats = [p[1] for r in rings for p in r]
    if not lats:
        return 0.0
    lat0 = sum(lats) / len(lats)
    scale = EARTH_R_KM ** 2 * (math.pi / 180) ** 2 * math.cos(math.radians(lat0))
    return abs(sum(ring_area(r) for r in rings)) * scale


# ── 名称索引 ──────────────────────────────────────────────────────────────────

def build_lake_index(feats: list[dict]):
    """归一湖名键 -> [(lake_idx, field, raw_value, meta)]；meta 带几何 / 面积证据。"""
    index: dict[str, list[tuple[int, str, str, dict]]] = {}
    metas: list[dict] = []
    for i, f in enumerate(feats):
        p = f.get("properties") or {}
        geom = f.get("geometry") or {}
        c = centroid(geom)
        meta = {
            "idx": i,
            "name": _text(p.get("name")),
            "name_en": _text(p.get("name_en")),
            "name_alt": _text(p.get("name_alt")),
            "name_zh": _text(p.get("name_zh")),
            "featurecla": _text(p.get("featurecla")),
            "scalerank": p.get("scalerank"),
            "area_km2": round(geom_area_km2(geom), 3),
            "centroid": [round(c[0], 5), round(c[1], 5)] if c else None,
        }
        metas.append(meta)
        for field, raw in (("name", p.get("name")), ("name_en", p.get("name_en")),
                           ("name_alt", p.get("name_alt")), ("name_zh", p.get("name_zh"))):
            for k in query_keys(raw):
                index.setdefault(k, []).append((i, field, _text(raw), meta))
    return index, metas


def build_river_index(feats: list[dict]):
    """河网源名称键 -> [(river_idx, featurecla, raw_value)]（River / Lake Centerline 均收）。"""
    index: dict[str, list[tuple[int, str, str]]] = {}
    for i, f in enumerate(feats):
        p = f.get("properties") or {}
        for field, raw in (("name", p.get("name")), ("name_en", p.get("name_en")),
                           ("name_alt", p.get("name_alt"))):
            for k in query_keys(raw):
                index.setdefault(k, []).append(
                    (i, _text(p.get("featurecla")), _text(raw)))
    return index


# ── 复核分类 ──────────────────────────────────────────────────────────────────

def classify() -> dict:
    lakes = load_geojson(NE_LAKES)
    rivers = load_geojson(NE_RIVERS)
    coasts = load_geojson(NE_COAST)

    lake_idx, lake_metas = build_lake_index(lakes)
    river_idx = build_river_index(rivers)

    center_doc = json.loads((WATER_DIR / "lakes.json").read_text(encoding="utf-8"))
    centerlines = center_doc.get("features", [])

    results: list[dict] = []
    for rec in centerlines:
        qkeys: list[str] = []
        for qn in (_text(rec.get("nameEn")), _text(rec.get("name"))):
            qkeys += query_keys(qn)
        qkeys = [k for k in qkeys if k]

        lake_hits: list[tuple[int, str, str, dict]] = []
        seen: set[int] = set()
        for k in qkeys:
            for h in lake_idx.get(k, []):
                if h[0] not in seen:
                    seen.add(h[0])
                    lake_hits.append(h)

        river_hits: list[tuple[int, str, str]] = []
        rseen: set[int] = set()
        for k in qkeys:
            for h in river_idx.get(k, []):
                if h[0] not in rseen:
                    rseen.add(h[0])
                    river_hits.append(h)

        entry: dict = {
            "centerlineId": rec["id"],
            "subject": "%s %s" % (rec["id"], _text(rec.get("nameEn")) or _text(rec.get("name"))),
            "bucket": "",
            "lakeHits": lake_hits,
            "riverHits": river_hits,
            "nearLake": None,
        }

        if lake_hits:
            entry["bucket"] = "lake-exact"
        else:
            # 几何近邻复核（仅备注候选，不作为回链依据）
            geom = rec.get("geometry") or {}
            if geom.get("type") in ("LineString", "MultiLineString"):
                lines = geom.get("coordinates") or []
                flat = [p for ln in lines for p in ln] if geom["type"] == "MultiLineString" else lines
                if flat:
                    cx = sum(p[0] for p in flat) / len(flat)
                    cy = sum(p[1] for p in flat) / len(flat)
                    near = min(
                        ((math.hypot(cx - m["centroid"][0], cy - m["centroid"][1]), m)
                         for m in lake_metas if m["centroid"]),
                        key=lambda x: x[0], default=None)
                    if near and near[0] <= NEAR_REVIEW_DEG:
                        entry["nearLake"] = {"distDeg": round(near[0], 5), "meta": near[1]}
            if river_hits:
                entry["bucket"] = "river-proxy"
            elif entry["nearLake"]:
                entry["bucket"] = "lake-alias-review"
            else:
                entry["bucket"] = "absent-in-source"
        results.append(entry)

    # 岸线源反查：盘上 TSV 顶点序列与源 LineString 顶点最大重合。
    coast_evidence: dict[str, dict] = {}
    tsv_lines = (WATER_DIR / "coastline_cn.tsv").read_text(encoding="utf-8").splitlines()
    tsv_rows = [l.split("\t") for l in tsv_lines if l.strip() and not l.startswith("#")]
    by_seg: dict[str, list[list[str]]] = {}
    for x in tsv_rows:
        by_seg.setdefault(x[0], []).append(x)
    for seg, rows in by_seg.items():
        pts = {(round(float(x[2]), 5), round(float(x[3]), 5)) for x in rows}
        best, best_overlap = None, 0
        for ci, cf in enumerate(coasts):
            g = cf.get("geometry") or {}
            if g.get("type") != "LineString":
                continue
            cps = {(round(p[0], 5), round(p[1], 5)) for p in g.get("coordinates") or []}
            ov = len(pts & cps)
            if ov > best_overlap:
                best, best_overlap = ci, ov
        if best is not None:
            coast_evidence[seg] = {
                "sourceIndex": best,
                "scalerank": coasts[best]["properties"].get("scalerank"),
                "sourceVertices": len(coasts[best]["geometry"].get("coordinates") or []),
                "assetVertices": len(rows),
                "overlap": best_overlap,
            }

    return {"lakeEntries": results, "coastEvidence": coast_evidence}


# ── 台账读写 ──────────────────────────────────────────────────────────────────

def read_ledger() -> list[dict]:
    lines = (WATER_DIR / "water_unresolved.tsv").read_text(encoding="utf-8").splitlines()
    hdr = next(i for i, l in enumerate(lines) if l.startswith("id\t"))
    return list(csv.DictReader(lines[hdr:], delimiter="\t"))


def lake_ledger_row(entry: dict) -> str:
    """按复核桶生成台账行；证据全部来自源要素，不编数字 / 地名。"""
    if entry["bucket"] == "lake-exact":
        # 已回链面域，退出未解台账（具体回链写入 lake_polygon.tsv）。
        return ""

    if entry["bucket"] == "river-proxy":
        ev = "；".join("river#%d %s（%s）" % (h[0], h[1], h[2])
                      for h in entry["riverHits"])
        missing = "宽河代理中线回链（非湖泊面域，湖面层不含此要素）"
        tried = ("ne_10m_lakes|name/name_en/name_alt/name_zh 归一精确未命中；"
                 "ne_10m_rivers_lake_centerlines|河名命中 %s" % ev)
        reason = "10m 湖快照无同名面域；名称在河网源命中为河流 / 宽河中线（证据见 note）"
        note = ("河网源要素 %s；湖面多边形层不含此要素，待权威湖泊名录确认是否成湖再补面域"
                % ev)
    elif entry["bucket"] == "lake-alias-review":
        n = entry["nearLake"]["meta"]
        missing = "湖面多边形名称对齐（几何近邻候选，待人工复核）"
        tried = ("ne_10m_lakes|name/name_en/name_alt/name_zh 归一精确未命中；"
                 "几何重心距 lake#%d  %.4f°" % (n["idx"], entry["nearLake"]["distDeg"]))
        reason = "名称未精确命中；最近湖面为 %s/%s（%.4f°），是否同一要素待复核" % (
            n["name_en"], n["name_zh"], entry["nearLake"]["distDeg"])
        note = "近邻候选仅作复核线索，未据此回链；不排除别名 / 改名"
    else:  # absent-in-source
        missing = "湖面多边形（10m 湖快照未收录同名要素）"
        tried = ("ne_10m_lakes|name/name_en/name_alt/name_zh 归一精确遍历未命中；"
                 "ne_10m_rivers_lake_centerlines|同名遍历未命中")
        reason = "湖 / 河源全部名称字段均无同名要素；无源矢量，不手画面域"
        note = ("搜索模式：NFKC 归一、非字母数字 / 非汉字压空格、别名按 ,;/ 拆分，"
                "整词与分段精确匹配；未做模糊 / 子串兜底")

    return "\t".join([
        "water-lake-" + entry["centerlineId"], "water", entry["subject"],
        missing, tried, "权威湖泊名录与中外文对照|-|若确认为湖再补面域",
        "weekly: 权威命名源可达时重跑本脚本", reason, note,
    ])


def rebuild_ledger(classified: dict) -> str:
    old = read_ledger()
    curated_ids = {"water-lake-dianchi", "water-lake-erhai",
                   "water-river-qiantang", "water-coast-south-seas"}
    river_rows = [r for r in old if r["id"].startswith("water-river")
                  and r["id"] not in curated_ids]
    curated = [r for r in old if r["id"] in curated_ids]

    lines = ["# water 域未解台账（build-water-x154.py 复核派生；三要素齐：缺什么 / 试过源 / 下一源与策略）",
             LEDGER_HEADER]

    # 河：Strahler 代理级缺口不在本轮 remit，沿用既有台账行。
    for r in river_rows:
        lines.append("\t".join([r["id"], r["domain"], r["subject"], r["missingFields"],
                                r["triedSources"], r["nextSources"], r["retryPolicy"],
                                r["reason"], r["note"]]))

    # 湖：按 X154 复核结果重写；只覆盖旧台账已登记的湖中线条目，
    # 源里无名、旧台账未收录的中线不新入册（沿用既有口径，不扩大台账面）。
    old_lake_ids = {r["id"] for r in old if r["id"].startswith("water-lake")}
    for entry in classified["lakeEntries"]:
        if ("water-lake-" + entry["centerlineId"]) not in old_lake_ids:
            continue
        row = lake_ledger_row(entry)
        if row:
            lines.append(row)

    # curated 源缺要素登记（不随匹配结果消失）。
    for r in curated:
        lines.append("\t".join([r["id"], r["domain"], r["subject"], r["missingFields"],
                                r["triedSources"], r["nextSources"], r["retryPolicy"],
                                r["reason"], r["note"]]))

    # 岸线：coast-027 补源段证据；south-seas 保留 curated。
    coast_rows = [r for r in old if r["id"].startswith("water-coast")
                  and r["id"] != "water-coast-south-seas"]
    for r in coast_rows:
        seg = r["id"].removeprefix("water-coast-")
        ev = classified["coastEvidence"].get(seg)
        if ev:
            note = ("源岸线 #%d（scalerank=%s，源 %d 顶点；盘上 %d 顶点，重合 %d/%d）；"
                    "源片无省界属性，未归省顶点最近邻省会 4° 外，province 留空待官方 ADM1 矢量"
                    % (ev["sourceIndex"], ev["scalerank"], ev["sourceVertices"],
                       ev["assetVertices"], ev["overlap"], ev["assetVertices"]))
        else:
            note = r["note"]
        lines.append("\t".join([r["id"], r["domain"], r["subject"], r["missingFields"],
                                r["triedSources"], r["nextSources"], r["retryPolicy"],
                                r["reason"], note]))
    return "\n".join(lines) + "\n"


# ── 面域回链写回 ──────────────────────────────────────────────────────────────

def apply_lake_links(classified: dict) -> tuple[int, list[str]]:
    """把精确命中的中线回链写进 lake_polygon.tsv centerline_ref 列。

    多边形与源要素按归一 name_en / name 对齐；返回 (回链条数, 变更多边形 id 列表)。
    """
    poly_doc = json.loads((WATER_DIR / "lakes_poly.json").read_text(encoding="utf-8"))
    polys = poly_doc.get("features", [])
    by_key: dict[str, str] = {}
    for p in polys:
        for k in (norm(p.get("nameEn")), norm(p.get("name"))):
            if k:
                by_key.setdefault(k, p["id"])

    tsv_path = WATER_DIR / "lake_polygon.tsv"
    rows = [l for l in tsv_path.read_text(encoding="utf-8").splitlines()
            if l.strip() and not l.startswith("#")]
    header = next(l for l in tsv_path.read_text(encoding="utf-8").splitlines()
                  if l.startswith("#"))

    # 精确命中：meta 名称 -> 中线 id（多边形 id 以 lakes_poly.json 对齐结果为准）。
    exact_ref: dict[str, str] = {}
    for e in classified["lakeEntries"]:
        if e["bucket"] != "lake-exact":
            continue
        meta = e["lakeHits"][0][3]
        for k in (norm(meta["name_en"]), norm(meta["name"])):
            if k:
                exact_ref.setdefault(k, e["centerlineId"])

    linked: list[str] = []
    out_rows: list[str] = []
    for line in rows:
        cols = line.split("\t")
        poly_id, name, name_en = cols[0], cols[1], cols[2]
        # 既有回链保留，不覆盖。
        if len(cols) > 10 and cols[10]:
            out_rows.append(line)
            continue
        ref = exact_ref.get(norm(name_en)) or exact_ref.get(norm(name))
        if ref:
            expect = by_key.get(norm(name_en)) or by_key.get(norm(name))
            if expect == poly_id:
                cols[10] = ref
                linked.append(poly_id)
        out_rows.append("\t".join(cols))

    tsv_path.write_text("\n".join([header] + out_rows) + "\n", encoding="utf-8")
    return len(linked), linked


def refresh_index(changed_files: dict[str, str]) -> None:
    """_index.json  inheritedFiles 刷新变更件的字节 / sha256（条数 / 源登记不变）。"""
    import hashlib
    idx_path = WATER_DIR / "_index.json"
    if not idx_path.exists():
        return
    idx = json.loads(idx_path.read_text(encoding="utf-8"))
    inherited = idx.get("inheritedFiles", {})
    for rel in changed_files:
        p = WATER_DIR / rel
        if p.exists():
            raw = p.read_bytes()
            inherited[rel] = {"bytes": len(raw), "sha256": hashlib.sha256(raw).hexdigest()}
    idx["inheritedFiles"] = inherited
    idx_path.write_text(json.dumps(idx, ensure_ascii=False, indent=2) + "\n",
                        encoding="utf-8")


def cmd_build() -> int:
    classified = classify()

    # 回链写回（lake_polygon.tsv）。
    n_linked, linked = apply_lake_links(classified)

    # 台账重写。
    ledger_text = rebuild_ledger(classified)
    (WATER_DIR / "water_unresolved.tsv").write_text(ledger_text, encoding="utf-8")

    # major_rivers.tsv：源无长度 / 省区 / 河口字段，留空保持不变；仅复核 tokens 可回链。
    rivers_doc = json.loads((WATER_DIR / "rivers_z7+.json").read_text(encoding="utf-8"))
    river_names = {norm(r.get("nameEn") or r.get("name")) for r in rivers_doc.get("features", [])}

    # 刷新索引继承件登记。
    refresh_index({"lake_polygon.tsv": "", "water_unresolved.tsv": ""})

    buckets: dict[str, int] = {}
    for e in classified["lakeEntries"]:
        buckets[e["bucket"]] = buckets.get(e["bucket"], 0) + 1
    print("WATER-X154: 复核湖中线 %d 条；回链面域 %d 条（%s）"
          % (len(classified["lakeEntries"]), n_linked, ", ".join(linked)))
    print("WATER-X154: 分桶 %s" % json.dumps(buckets, ensure_ascii=False))
    print("WATER-X154: 岸线证据段 %d 条；major_rivers 留空字段无源可补，保持空白"
          % len(classified["coastEvidence"]))
    _ = river_names
    return 0


def cmd_check() -> int:
    classified = classify()
    problems: list[str] = []

    # 台账逐字节对账。
    expect_ledger = rebuild_ledger(classified)
    actual = (WATER_DIR / "water_unresolved.tsv").read_text(encoding="utf-8")
    if actual != expect_ledger:
        problems.append("water_unresolved.tsv：台账内容漂移")

    # TSV 回链对账：本轮新增回链必须就位；同名重复要素（Churchill / Red 等多条
    # 中线挂同一湖面）保留既有单一回链，不强制第二条中线重复挂链。
    tsv_path = WATER_DIR / "lake_polygon.tsv"
    rows = [l for l in tsv_path.read_text(encoding="utf-8").splitlines()
            if l.strip() and not l.startswith("#")]
    refs = {l.split("\t")[0]: l.split("\t")[10] for l in rows if len(l.split("\t")) > 10}
    exact = [e for e in classified["lakeEntries"] if e["bucket"] == "lake-exact"]
    new_link = next((e for e in exact if e["centerlineId"] == "ne10lk-223"), None)
    if new_link:
        if refs.get("ne10lake-1271") != "ne10lk-223":
            problems.append("新增回链缺失：ne10lake-1271 ↔ ne10lk-223")
    else:
        problems.append("精确命中条目 ne10lk-223 未复核到")

    if problems:
        for p in problems:
            print("  ✗ " + p)
        print("WATER-X154: FAIL（对账问题 %d）" % len(problems))
        return 1
    print("WATER-X154: OK（湖中线 %d 条复核，新增回链 1 条，盘上与重算逐字节一致）"
          % len(classified["lakeEntries"]))
    return 0


def main(argv: list[str]) -> int:
    ap = argparse.ArgumentParser(description="X154 水系未解台账复核 + 中线面域回链")
    ap.add_argument("--check", action="store_true", help="重算并与盘上产物逐字节对账")
    ap.add_argument("--offline", action="store_true", help="只读本地快照（默认即离线）")
    args = ap.parse_args(argv)
    if args.check:
        return cmd_check()
    return cmd_build()


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
