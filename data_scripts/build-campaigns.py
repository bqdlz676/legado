#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · 战役数据 R1 构建与校验脚本（纯标准库、幂等、默认只写本包产物）。

为什么:
  规格备案：中国战役 30 场、路线 120 条（60 中国 + 60 世界）；R1 把现有 4 场
  扩到 12 场，补赤壁/官渡/巨鹿/昆阳/牧野/鄢陵/鄱阳湖/萨尔浒 8 场。
  契约 §一 campaign 字段冻结 v1，字段名不自造；R1 增补顶层 sources[] 与逐条
  srcNote（任务书硬要求），既有 source/confidence 标签保留兼容壳层读取。

适用:
  python3 data_scripts/build-campaigns.py            --update：按定义表重写 8 场 JSON
  python3 data_scripts/build-campaigns.py --check     只校验，不写文件（门禁口径）
  python3 data_scripts/build-campaigns.py --only chibi --update   单场重写
  python3 data_scripts/build-campaigns.py --only chibi --check   单场校验

校验项（任务书硬要求）:
  - R1 八场齐：chibi/guandu/julu/kunyang/muye/yanling/poyang/saerhu。
  - 字段齐：契约 required + R1 增补 sources/phases/events/diplomacy。
  - phases ≥3 段，段序按列表顺序连续；每段 phase/note/source 非空。
  - armies[].type ∈ elite|regular|militia|cavalry；strength 整数或 null。
  - victory.type / victory.side 非空。
  - 坐标合法（中国包围盒 73—135 / 18—54）或显式 null；null 时须有 centerName。
  - sources[] 非空，每条 book+chapter 非空。
  - 末行：CAMPAIGNS: OK（战役 N / phase P / armies A / 未载兵力 U）。

红线:
  纯标准库；不联网；不碰 Kotlin；不本地编译；不做 git 写；不填估算兵力/伤亡/日期。
  取不到的兵力保持 null，脚本不补相对值；坐标未命中地名表保持 null，不拿邻县坐标冒充。
"""

from __future__ import annotations

import argparse
import json
import os
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CAMPAIGN_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "map", "campaigns")
SRC_FILE = os.path.join(REPO_ROOT, "data_scripts", "_cache", "campaigns-src", "r1.json")

ARMY_TYPES = {"elite", "regular", "militia", "cavalry"}
# 中国境内粗略包围盒（与 check-data-contract 口径一致）。
LNG_MIN, LNG_MAX = 73.0, 135.0
LAT_MIN, LAT_MAX = 18.0, 54.0

R1_IDS = ["chibi", "guandu", "julu", "kunyang", "muye", "yanling", "poyang", "saerhu"]

# 契约 required（check-data-contract.py campaign 表）+ R1 增补必填。
REQUIRED_TOP = [
    "id", "title", "era", "context", "terrainFocus", "victory",
    "sides", "diplomacy", "armies", "events", "phases",
    "source", "confidence", "sources",
]
CONFIDENCE = {"high", "medium", "low"}


def _load_src() -> dict:
    with open(SRC_FILE, encoding="utf-8") as fh:
        return json.load(fh)


def _source_string(sources: list[dict]) -> str:
    # 体例照 changping.json：每条《书·篇》，分号分隔。
    return "；".join(f"《{s['book']}·{s['chapter']}》" for s in sources)


def _procedural_terrain() -> dict:
    # 程序化地形占位：山脊 + 河谷折线；真高程图层留待 heightmaps 单补。
    return {
        "ridges": [{"x": 0.25, "y": 0.3, "h": 0.7, "w": 0.25}],
        "rivers": [{"pts": [[0.1, 0.55], [0.5, 0.6], [0.9, 0.58]]}],
        "procedural": True,
    }


def build_doc(c: dict) -> dict:
    """按 changping.json 键序组装输出文档；sources 派生 source 字符串。"""
    doc: dict = {
        "id": c["id"],
        "title": c["title"],
        "era": c["era"],
        "context": c["context"],
        "terrainFocus": c["terrainFocus"],
        "duration": c["duration"],
        "victory": c["victory"],
        "sides": c["sides"],
        "diplomacy": c["diplomacy"],
        "armies": c["armies"],
        "events": c["events"],
        "phases": c["phases"],
        "terrain": _procedural_terrain(),
        "source": _source_string(c["sources"]),
        "confidence": c["confidence"],
        "sources": c["sources"],
        "_notes": c["_notes"],
    }
    return doc


def write_updates(only: str | None) -> list[str]:
    src = _load_src()
    written: list[str] = []
    for c in src["campaigns"]:
        if only and c["id"] != only:
            continue
        doc = build_doc(c)
        os.makedirs(CAMPAIGN_DIR, exist_ok=True)
        out = os.path.join(CAMPAIGN_DIR, f"{doc['id']}.json")
        with open(out, "w", encoding="utf-8") as fh:
            json.dump(doc, fh, ensure_ascii=False, indent=1)
            fh.write("\n")
        written.append(doc["id"])
    return written


def _valid_coord(center) -> bool:
    if center is None:
        return True
    if not isinstance(center, list) or len(center) != 2:
        return False
    lng, lat = center
    return isinstance(lng, (int, float)) and isinstance(lat, (int, float)) \
        and LNG_MIN <= lng <= LNG_MAX and LAT_MIN <= lat <= LAT_MAX


def _check_doc(doc: dict, errs: list[str]) -> dict:
    """单场校验；返回统计 {phases, armies, null_strength}。"""
    cid = doc.get("id", "?")
    for key in REQUIRED_TOP:
        if key not in doc or doc[key] is None or doc[key] == "":
            errs.append(f"{cid}: 缺字段 {key}")

    focus = doc.get("terrainFocus") or {}
    center = focus.get("center")
    if not _valid_coord(center):
        errs.append(f"{cid}: center 坐标越界或格式非法：{center}")
    if center is None and not focus.get("centerName"):
        errs.append(f"{cid}: center 为 null 时须写 centerName")

    victory = doc.get("victory") or {}
    if not victory.get("type"):
        errs.append(f"{cid}: victory.type 非空")
    if not victory.get("side"):
        errs.append(f"{cid}: victory.side 非空")

    side_ids = {s.get("id") for s in doc.get("sides", [])}
    armies = doc.get("armies", [])
    null_strength = 0
    for a in armies:
        if a.get("type") not in ARMY_TYPES:
            errs.append(f"{cid}: army {a.get('id')} type 非法 {a.get('type')}")
        if a.get("side") not in side_ids:
            errs.append(f"{cid}: army {a.get('id')} side 不在 sides")
        strength = a.get("strength")
        if strength is None:
            null_strength += 1
        elif not isinstance(strength, int) or isinstance(strength, bool):
            errs.append(f"{cid}: army {a.get('id')} strength 须为整数或 null")
        pos = a.get("initialPos")
        if pos is not None and not (isinstance(pos, list) and len(pos) == 2):
            errs.append(f"{cid}: army {a.get('id')} initialPos 格式非法")

    phases = doc.get("phases", [])
    if len(phases) < 3:
        errs.append(f"{cid}: phases 至少 3 段，现 {len(phases)}")
    for i, ph in enumerate(phases, start=1):
        if not ph.get("phase") or not ph.get("note") or not ph.get("source"):
            errs.append(f"{cid}: phase {i} 缺 phase/note/source")

    for ev in doc.get("events", []):
        if "trigger" not in ev:
            errs.append(f"{cid}: event 缺 trigger")

    sources = doc.get("sources", [])
    if not sources:
        errs.append(f"{cid}: sources[] 非空")
    for s in sources:
        if not s.get("book") or not s.get("chapter"):
            errs.append(f"{cid}: source 缺 book/chapter")

    if doc.get("confidence") not in CONFIDENCE:
        errs.append(f"{cid}: confidence 非法 {doc.get('confidence')}")

    return {"phases": len(phases), "armies": len(armies), "null_strength": null_strength}


def run_check(only: str | None) -> int:
    errs: list[str] = []
    totals = {"campaigns": 0, "phases": 0, "armies": 0, "null_strength": 0}
    seen: set[str] = set()

    if not os.path.isdir(CAMPAIGN_DIR):
        errs.append(f"战役目录不存在：{CAMPAIGN_DIR}")
    else:
        for name in sorted(os.listdir(CAMPAIGN_DIR)):
            if not name.endswith(".json"):
                continue
            cid = name[:-5]
            if only and cid != only:
                continue
            with open(os.path.join(CAMPAIGN_DIR, name), encoding="utf-8") as fh:
                doc = json.load(fh)
            seen.add(cid)
            stat = _check_doc(doc, errs)
            totals["campaigns"] += 1
            totals["phases"] += stat["phases"]
            totals["armies"] += stat["armies"]
            totals["null_strength"] += stat["null_strength"]

    if not only:
        for rid in R1_IDS:
            if rid not in seen:
                errs.append(f"R1 缺场：{rid}")

    if errs:
        for e in errs:
            print("FAIL " + e)
        print(f"CAMPAIGNS: FAIL（战役 {totals['campaigns']} / phase {totals['phases']} "
              f"/ armies {totals['armies']} / 未载兵力 {totals['null_strength']}）")
        return 1

    print(f"CAMPAIGNS: OK（战役 {totals['campaigns']} / phase {totals['phases']} "
          f"/ armies {totals['armies']} / 未载兵力 {totals['null_strength']}）")
    return 0


def main() -> int:
    ap = argparse.ArgumentParser(description="战役数据 R1 构建与校验")
    ap.add_argument("--update", action="store_true", help="按定义表重写 JSON")
    ap.add_argument("--check", action="store_true", help="只校验，不写文件")
    ap.add_argument("--only", metavar="<id>", help="只处理指定战役 id")
    args = ap.parse_args()

    if not args.update and not args.check:
        args.update = True  # 默认动作：构建（与既有数据脚本口径一致）

    if args.update:
        written = write_updates(args.only)
        print(f"UPDATED: {', '.join(written) if written else '（无匹配）'}")
    if args.check or not args.update:
        return run_check(args.only)
    # --update 后顺带跑一次校验，确保落盘件合规。
    return run_check(args.only)


if __name__ == "__main__":
    sys.exit(main())
