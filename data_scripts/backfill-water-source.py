#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""水系 D-05 未解回源（正史地理志 / 河渠志 / 《水经注》站内公版语料）。

背景：``_unresolved/water.tsv`` 共 112 条未解——湖面名称对齐 88、河 Strahler 推级 18、
边界 / 岛礁岸线 / 权威面积 / 岸线归省 4 条缺口。本轮只读仓内公版语料与既有水系产物，
对 NE 50m 残留要素做「中文名 / 所属流域 / 源流归属」回查；能与站内已有产物或公版
书证唯一对应的，登记进候选台账，**不直接晋升主表**（major_rivers 长度/省区/河口
或缺，Strahler 属拓扑分级，正史地理志不载）。

门禁口径（与既有回源脚本一致）：
- 主表回链：NE 英文 token 必须在 ``major_rivers.tsv`` 的 neTokens 中命中，中文名一致。
- 水经注对照：古称必须在 ``shuijingzhu.tsv`` ancientName 列命中，今名在 modernName 列相符。
- 正史书证：关键词必须在对应书文件中逐字命中；取不到行号/引文不补，不据印象定名。
- 境外河湖、无名河、拓扑分级、边界/面积缺口一律留待，不造数、不拿邻域冒充。

落地范围（红线）：
- 只写本脚本与候选台账 ``map/water/_source-candidates-20261207.tsv``；
- 不改 committed 水系 JSON/TSV、不改 books 正文、不改 data_manifest.json；
- 不联网、纯标准库、幂等；不执行 git add/commit/push；不本地编译。

用法（仓库根）：
    python3 data_scripts/backfill-water-source.py            # dry-run，只校验分类不写
    python3 data_scripts/backfill-water-source.py --apply   # 幂等落候选台账
"""
from __future__ import annotations

import argparse
import json
import os
import sys
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parent.parent
ASSETS = REPO_ROOT / "app" / "src" / "main" / "assets"
BOOKS_DIR = ASSETS / "books"
WATER_DIR = ASSETS / "map" / "water"
LEDGER = ASSETS / "_unresolved" / "water.tsv"
MAJOR_RIVERS = WATER_DIR / "major_rivers.tsv"
SHUIJINGZHU = WATER_DIR / "shuijingzhu.tsv"
LAKES_JSON = WATER_DIR / "lakes.json"
RIVERS_JSON = WATER_DIR / "rivers_z7+.json"
TRAIL_FILE = WATER_DIR / "_source-candidates-20261207.tsv"

# 中国轮廓框（含港澳台与南海诸岛），与 build-water-polygon.py 同口径；缓冲 3°。
CN_BBOX = (73.0, 3.5, 135.5, 54.9)
CN_PAD = 3.0

# ── 锚点表：每条带站内校验规则；校验不过则降回留待，不进候选台账 ──────────────
# check 类型：
#   ("major", token, nameZh)  → major_rivers.tsv neTokens 命中 token 且正名相符
#   ("sjz", ancient, modern) → shuijingzhu.tsv 古称命中、今名相符
#   ("book", [(file, kw), …])→ 每条书证在书文件内逐字命中
ANCHORS = [
    {
        "id": "water-lake-ne50-027",
        "en": "Amur",
        "nameZh": "黑龙江",
        "ancientName": "",
        "watershed": "黑龙江水系，入鄂霍次克海",
        "kind": "ANCHORED-MAIN",
        "confidence": "high",
        "check": ("major", "Amur", "黑龙江"),
        "basis": "major_rivers.tsv「黑龙江」neTokens: Amur;Heilong Jiang",
        "residualGap": "NE50 河名误归湖中线；名称已在主表锚定，几何属河网层，不补湖面多边形",
    },
    {
        "id": "water-lake-ne50-147",
        "en": "Huang",
        "nameZh": "黄河",
        "ancientName": "",
        "watershed": "黄河水系，入渤海",
        "kind": "ANCHORED-MAIN",
        "confidence": "high",
        "check": ("major", "Huang", "黄河"),
        "basis": "major_rivers.tsv「黄河」neTokens: Huang;Yellow",
        "residualGap": "NE50 河名误归湖中线；名称已在主表锚定，几何属河网层，不补湖面多边形",
    },
    {
        "id": "water-lake-ne50-127",
        "en": "Gan",
        "nameZh": "赣江",
        "ancientName": "赣水",
        "watershed": "长江水系，赣江汇鄱阳湖入长江",
        "kind": "CANDIDATE-SOURCE",
        "confidence": "medium",
        "check": ("sjz", "赣水", "赣江"),
        "basis": "shuijingzhu.tsv 赣水→赣江，《水经注》卷三十九·赣水",
        "residualGap": "长度/省区/河口待流域机构权威源回填；本轮不据此立 major_rivers 条目",
    },
    {
        "id": "water-lake-ne50-142",
        "en": "Han",
        "nameZh": "汉江（汉水）",
        "ancientName": "沔水",
        "watershed": "长江水系，汉口入长江",
        "kind": "CANDIDATE-SOURCE",
        "confidence": "medium",
        "check": ("sjz", "沔水", "汉江"),
        "basis": "shuijingzhu.tsv 沔水→汉江（汉水），《水经注》卷二十七~二十九·沔水",
        "residualGap": "长度/省区/河口待流域机构权威源回填；本轮不据此立 major_rivers 条目",
    },
    {
        "id": "water-lake-ne50-455",
        "en": "Yuan",
        "nameZh": "沅江",
        "ancientName": "沅水",
        "watershed": "洞庭湖水系，沅水汇洞庭湖入长江",
        "kind": "CANDIDATE-SOURCE",
        "confidence": "medium",
        "check": ("sjz", "沅水", "沅江"),
        "basis": "shuijingzhu.tsv 沅水→沅江，《水经注》卷三十七·沅水",
        "residualGap": "长度/省区/河口待流域机构权威源回填；本轮不据此立 major_rivers 条目",
    },
    {
        "id": "water-lake-ne50-118",
        "en": "Ertis",
        "nameZh": "额尔齐斯河",
        "ancientName": "也儿的石河（《元史》）",
        "watershed": "北冰洋水系，额尔齐斯河汇鄂毕河入北冰洋",
        "kind": "CANDIDATE-SOURCE",
        "confidence": "medium",
        "check": ("book", [("元史.txt", "也儿的石"),
                           ("水道提纲.txt", "额尔齐斯")]),
        "basis": "《元史》本纪「也儿的石河」；《水道提纲》喀喇额尔齐斯河；《清史稿》额尔齐斯台站",
        "residualGap": "长度/省区/河口待流域机构权威源回填；境外段源流归属以正史互证，不立主表条目",
    },
    {
        "id": "water-river-ne50-336",
        "en": "Selenge (Selenga)",
        "nameZh": "色楞格河",
        "ancientName": "薛灵哥河（《元史》）；一作仙娥河",
        "watershed": "北冰洋水系，色楞格河入贝加尔湖，汇叶尼塞河入北冰洋",
        "kind": "CANDIDATE-PARTIAL",
        "confidence": "low",
        "check": ("book", [("元史.txt", "薛灵哥"),
                           ("水道提纲.txt", "色楞格")]),
        "basis": "《元史》「和林山，二水出焉，曰秃忽剌，曰薛灵哥」；《水道提纲》色楞格河入北海",
        "residualGap": "Strahler 拓扑推级仍待权威河网分级；本条仅补名称/古称/源流归属",
    },
]

HEADER = ["# id", "domain", "subject", "nameZh", "ancientName", "watershed",
          "kind", "confidence", "basis", "residualGap"]

_book_cache: dict[str, list[str]] = {}


def _book_lines(fn: str) -> list[str] | None:
    path = BOOKS_DIR / fn
    if not path.exists():
        return None
    if fn not in _book_cache:
        _book_cache[fn] = path.read_text(encoding="utf-8").splitlines()
    return _book_cache[fn]


def _load_major() -> list[dict]:
    rows = []
    if not MAJOR_RIVERS.exists():
        return rows
    for line in MAJOR_RIVERS.read_text(encoding="utf-8").splitlines():
        if not line.strip() or line.startswith("#"):
            continue
        f = line.split("\t")
        if len(f) >= 7:
            rows.append({"name": f[0], "neTokens": [t.strip() for t in f[6].split(";") if t.strip()]})
    return rows


def _load_sjz() -> list[dict]:
    rows = []
    if not SHUIJINGZHU.exists():
        return rows
    for line in SHUIJINGZHU.read_text(encoding="utf-8").splitlines():
        if not line.strip() or line.startswith("#"):
            continue
        f = line.split("\t")
        if len(f) >= 9:
            rows.append({"river": f[0], "ancient": f[2], "modern": f[3],
                         "source": f[5], "line": f[8]})
    return rows


def _load_ledger() -> list[dict]:
    rows = []
    for line in LEDGER.read_text(encoding="utf-8").splitlines():
        if not line.strip() or line.startswith("#"):
            continue
        f = line.split("\t")
        if f[0] == "id":  # plain 表头行
            continue
        if len(f) >= 11:
            rows.append({"id": f[0], "domain": f[1], "subject": f[2],
                         "missingFields": f[3], "note": f[10]})
    return rows


def _load_retired() -> list[dict]:
    """已退役缺口（_retired/part-*.tsv）只读登记，不回活跃台账。"""
    rows = []
    retired_dir = ASSETS / "_unresolved" / "_retired"
    if not retired_dir.exists():
        return rows
    for path in sorted(retired_dir.glob("part-*.tsv")):
        for line in path.read_text(encoding="utf-8").splitlines():
            if not line.strip() or line.startswith("#"):
                continue
            f = line.split("\t")
            if len(f) >= 3 and f[1] == "water" and f[0].startswith("water-gap"):
                rows.append({"id": f[0], "subject": f[2], "note": f[-1]})
    return rows


def _geom_bbox(features: list[dict], fid: str) -> tuple[float, float, float, float] | None:
    for feat in features:
        if feat.get("id") == fid:
            xs, ys = [], []

            def walk(o):
                if isinstance(o, list):
                    if o and isinstance(o[0], (int, float)):
                        xs.append(o[0]); ys.append(o[1])
                    else:
                        for x in o:
                            walk(x)
            walk((feat.get("geometry") or {}).get("coordinates"))
            if xs:
                return min(xs), min(ys), max(xs), max(ys)
    return None


def _inside_cn(b: tuple[float, float, float, float] | None) -> bool:
    if b is None:
        return False
    x0, y0, x1, y1 = CN_BBOX
    return (b[0] >= x0 - CN_PAD and b[2] <= x1 + CN_PAD
            and b[1] >= y0 - CN_PAD and b[3] <= y1 + CN_PAD)


def validate_anchor(a: dict, major: list[dict], sjz: list[dict]) -> tuple[bool, str]:
    """返回 (是否通过, 说明)。任一校验不过即拒绝进候选台账。"""
    kind = a["check"][0]
    rule = a["check"][1:]
    if kind == "major":
        token, name_zh = rule
        hit = [m for m in major if token in m["neTokens"]]
        if not hit:
            return False, f"neTokens 未命中 {token}"
        if hit[0]["name"] != name_zh:
            return False, f"主表正名不符：{hit[0]['name']} ≠ {name_zh}"
        return True, f"major_rivers「{hit[0]['name']}」"
    if kind == "sjz":
        ancient, modern = rule
        hit = [s for s in sjz if s["ancient"] == ancient and modern in s["modern"]]
        if not hit:
            return False, f"水经注表未命中 {ancient}→{modern}"
        s = hit[0]
        return True, f"{s['source']} L{s['line']}"
    if kind == "book":
        for fn, kw in a["check"][1]:
            lines = _book_lines(fn)
            if lines is None:
                return False, f"语料文件缺失 {fn}"
            hit = next((i + 1 for i, t in enumerate(lines) if kw in t), None)
            if hit is None:
                return False, f"{fn} 未逐字命中「{kw}」"
        return True, "；".join(f"{fn}「{kw}」" for fn, kw in a["check"][1])
    return False, "未知校验类型"


def classify(ledger_row: dict, bbox: tuple | None) -> str:
    mf = ledger_row["missingFields"]
    if mf.startswith("strahler"):
        return "HOLD-TOPO"
    if "岸线" in mf or "岛礁" in mf:
        return "HOLD-BOUNDARY"
    if "面积" in mf:
        return "HOLD-AREA"
    if "湖面多边形边界" in mf:
        return "HOLD-BOUNDARY"
    if "名称对齐" in mf:
        return "HOLD-NAME-REVIEW" if _inside_cn(bbox) else "HOLD-FOREIGN"
    return "HOLD-MANUAL"


def main() -> int:
    ap = argparse.ArgumentParser(description="D-05 水系未解站内回源")
    ap.add_argument("--apply", action="store_true", help="幂等落候选台账（默认 dry-run）")
    args = ap.parse_args()

    major = _load_major()
    sjz = _load_sjz()
    ledger = _load_ledger()
    retired = _load_retired()
    ledger_ids = {r["id"] for r in ledger}

    lake_feats = json.loads(LAKES_JSON.read_text(encoding="utf-8")).get("features", []) \
        if LAKES_JSON.exists() else []
    river_feats = json.loads(RIVERS_JSON.read_text(encoding="utf-8")).get("features", []) \
        if RIVERS_JSON.exists() else []

    anchors_ok: list[dict] = []
    anchors_fail: list[dict] = []
    anchor_ids: set[str] = set()

    for a in ANCHORS:
        if a["id"] not in ledger_ids:
            anchors_fail.append({**a, "why": "台账无此 id"})
            continue
        ok, why = validate_anchor(a, major, sjz)
        if ok:
            anchor_ids.add(a["id"])
            anchors_ok.append({**a, "verify": why})
        else:
            anchors_fail.append({**a, "why": why})

    buckets: dict[str, list[dict]] = {}
    for row in ledger:
        if row["id"] in anchor_ids:
            continue
        fid = row["id"].replace("water-lake-", "").replace("water-river-", "")
        bbox = _geom_bbox(lake_feats, fid) or _geom_bbox(river_feats, fid)
        bucket = classify(row, bbox)
        buckets.setdefault(bucket, []).append(row)

    print(f"台账未解 {len(ledger)} 条；锚点候选 {len(anchors_ok)} / {len(ANCHORS)}，"
          f"校验失败 {len(anchors_fail)}")
    for a in anchors_ok:
        print(f"PASS {a['id']:28s} {a['kind']:18s} {a['nameZh']} ← {a['verify']}")
    for a in anchors_fail:
        print(f"FAIL {a['id']:28s} {a['why']}")

    hold_total = sum(len(v) for v in buckets.values())
    print("\n活跃台账留待分类：")
    for b in sorted(buckets):
        print(f"  {b:20s} {len(buckets[b])}")
    print(f"  合计留待 {hold_total}")
    print(f"\n已退役缺口（_retired/ + _index.json gaps，不回活跃台账）：{len(retired)} 条")
    for r in retired:
        print(f"  RETIRED {r['id']:32s} {r['subject']}")
    print(f"\ndry-run 可补规模：候选 {len(anchors_ok)} 条"
          f"（主表回链 {sum(1 for a in anchors_ok if a['kind']=='ANCHORED-MAIN')}，"
          f"书证候选 {sum(1 for a in anchors_ok if a['kind']=='CANDIDATE-SOURCE')}，"
          f"部分候选 {sum(1 for a in anchors_ok if a['kind']=='CANDIDATE-PARTIAL')}）；"
          f"活跃未解剩 {hold_total}；退役缺口 {len(retired)}")

    if anchors_fail:
        print("存在校验失败锚点，拒绝落候选台账。", file=sys.stderr)
        return 1

    if not args.apply:
        print("\ndry-run：未写任何产物。加 --apply 幂等落候选台账。")
        return 0

    lines = ["\t".join(HEADER)]
    for a in anchors_ok:
        src = next(r for r in ledger if r["id"] == a["id"])
        lines.append("\t".join([
            a["id"], "water", src["subject"], a["nameZh"], a["ancientName"],
            a["watershed"], a["kind"], a["confidence"], a["basis"],
            a["residualGap"]]))
    TRAIL_FILE.write_text("\n".join(lines) + "\n", encoding="utf-8")
    print(f"\n已写候选台账：{TRAIL_FILE.relative_to(REPO_ROOT)}（{len(anchors_ok)} 行）")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
