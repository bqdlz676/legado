#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · 战役数据 R2 构建与校验脚本（纯标准库、幂等、默认只写本包产物）。

为什么:
  规格备案：中国战役 30 场、路线 120 条；R1 落根目录 12 场，R2（W319）回收
  cn/ 种子 12 场 + 新补中国 6 场 + 世界 6 场。契约 §一 campaign 字段冻结 v1，
  字段名不自造；R2 增补 phases 回放结构：每段 start/end 时刻、参战方 states、
  地图动作 action；未载兵力置 null 并在 srcNote/_notes 写明卷次。

适用:
  python3 data_scripts/build-campaigns.py            --update：按定义表重写 R1/R2 战役 JSON
  python3 data_scripts/build-campaigns.py --check   只校验，不写文件（门禁口径）
  python3 data_scripts/build-campaigns.py --only <id> --update   单场重写
  python3 data_scripts/build-campaigns.py --check --routes       连带校验路线折线

校验项（任务书硬要求）:
  - 字段齐：契约 required + sources/phases/events/diplomacy。
  - phases ≥2 段；段序连续（首段 start=0、末段 end=duration、后段 start=前段 end）；
    每段 phase/note/source/start/end/states/action 非空；states 侧别在 sides 内；
    action ∈ advance|hold|flank|ambush|siege|rout|retreat|annihilate。
  - armies[].type ∈ elite|regular|militia|cavalry；strength 整数或 null。
  - victory.type / victory.side 非空。
  - 坐标合法（中国包围盒 73—135 / 18—54）或显式 null；null 时须有 centerName；
    center 为 null 时各军 initialPos 一并置 null（不拿邻县坐标冒充）。
  - sources[] 非空，每条 book+chapter 非空。
  - 路线：折线 ≥2 点；跨海条目带 seaCrossing 与 ports 端点港口；四类类型枚举。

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
WORLD_DIR = os.path.join(CAMPAIGN_DIR, "world")
ROUTES_FILE = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "map", "routes", "routes.json")
BATTLE_UNRESOLVED = os.path.join(CAMPAIGN_DIR, "battle_unresolved.tsv")
SRC_DIR = os.path.join(REPO_ROOT, "data_scripts", "_cache", "campaigns-src")
SRC_FILES = [os.path.join(SRC_DIR, "r1.json"), os.path.join(SRC_DIR, "r2.json")]

ARMY_TYPES = {"elite", "regular", "militia", "cavalry"}
PHASE_ACTIONS = {"advance", "hold", "flank", "ambush", "siege",
                 "rout", "retreat", "annihilate"}
MORALE = {"high", "steady", "wavering", "broken"}
ROUTE_TYPES = {"行军", "迁都", "商路", "征伐"}
# 中国境内粗略包围盒（与 check-data-contract 口径一致）。
LNG_MIN, LNG_MAX = 73.0, 135.0
LAT_MIN, LAT_MAX = 18.0, 54.0

R1_IDS = ["chibi", "guandu", "julu", "kunyang", "muye", "yanling", "poyang", "saerhu"]

# 契约 required（check-data-contract.py campaign 表）+ R1/R2 增补必填。
REQUIRED_TOP = [
    "id", "title", "era", "context", "terrainFocus", "victory",
    "sides", "diplomacy", "armies", "events", "phases",
    "source", "confidence", "sources",
]
CONFIDENCE = {"high", "medium", "low"}


def _load_src() -> list[dict]:
    """读取 R1/R2 定义表；r2 条目带 dir(cn/world)，r1 一律落根目录。"""
    out: list[dict] = []
    for path in SRC_FILES:
        with open(path, encoding="utf-8") as fh:
            doc = json.load(fh)
        for c in doc["campaigns"]:
            c.setdefault("dir", "cn")
            out.append(c)
    return out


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


def _normalize_armies(c: dict) -> list[dict]:
    """未载兵力不许无声留白：strength=null 的军必须在 srcNote 写明「原文未载」与卷次。"""
    armies: list[dict] = []
    for a in c["armies"]:
        row = dict(a)
        if row.get("strength") is None:
            note = (row.get("srcNote") or "").strip()
            if "原文未载" not in note:
                note = (note.rstrip("。；") + "；原文未载实数整数。") if note else "原文未载实数整数。"
            row["srcNote"] = note
        armies.append(row)
    return armies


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
        "armies": _normalize_armies(c),
        "events": c["events"],
        "phases": c["phases"],
        "terrain": _procedural_terrain(),
        "source": _source_string(c["sources"]),
        "confidence": c["confidence"],
        "sources": c["sources"],
        "_notes": c["_notes"],
    }
    return doc


def _out_path(c: dict) -> str:
    # 契约 §四 要求战役平铺在 map/campaigns/，地域只作 dir 字段；
    # 为什么改：旧版按 dir 分写 cn/world 子目录，与 build_geo 争同一 id 造成同 id 两份、字节不同。
    os.makedirs(CAMPAIGN_DIR, exist_ok=True)
    return os.path.join(CAMPAIGN_DIR, f"{c['id']}.json")


def write_updates(only: str | None) -> list[str]:
    src = _load_src()
    written: list[str] = []
    unresolved: list[dict] = []
    for c in src:
        if only and c["id"] != only:
            continue
        doc = build_doc(c)
        with open(_out_path(c), "w", encoding="utf-8") as fh:
            json.dump(doc, fh, ensure_ascii=False, indent=1)
            fh.write("\n")
        written.append(doc["id"])
        row = _unresolved_row(c)
        if row:
            unresolved.append(row)
    _write_battle_unresolved(unresolved)
    return written


def _unresolved_row(c: dict) -> dict | None:
    """坐标未命中/概位待复核的战役，登记未解台账源行；命中地名表则不登记。"""
    focus = c.get("terrainFocus") or {}
    center = focus.get("center")
    cid = c["id"]
    if center is not None and c.get("dir") != "world":
        return None
    subject = (focus.get("centerName") or cid).split("（")[0]
    if center is None:
        missing = "坐标：center 未命中 place_entity.txt 与地名快照，置 null + centerName，待 D3 地名层补录校位"
    else:
        missing = "坐标：公开地理事实概位，待世界地名层（CHGIS 域外/GeoNames 对照）复核"
    return {
        "id": f"campaign-{cid}",
        "subject": subject, "missing": missing,
        "tried": "place-entity-table|-|未命中;geonames-cn-snapshot|-|今址候选待校;local-derived|-|条目由 build-campaigns.py 登记",
        "next": "chgis-dataset|-|pending;wikisource-zh|https://zh.wikisource.org/|pending",
        "policy": "weekly: 周更 CI 自动重试；连续三轮仍缺转人工核源",
        "note": f"{c['title']} 坐标待校",
    }


def _write_battle_unresolved(rows: list[dict]) -> None:
    """写战役域未解源表（collect-unresolved.py 适配器读取，与台账 campaign.tsv 对账）。"""
    os.makedirs(os.path.dirname(BATTLE_UNRESOLVED), exist_ok=True)
    lines = ["# 战役域未解源表（build-campaigns.py 生成；schema 见 _unresolved/README.md）",
             "# " + "\t".join(["id", "subject", "missingFields", "triedSources",
                        "nextSources", "retryPolicy", "note"])]
    for r in rows:
        lines.append("\t".join([r["id"], r["subject"], r["missing"], r["tried"],
                                r["next"], r["policy"], r["note"]]))
    with open(BATTLE_UNRESOLVED, "w", encoding="utf-8") as fh:
        fh.write("\n".join(lines) + "\n")


def _valid_coord(center, world: bool) -> bool:
    if center is None:
        return True
    if not isinstance(center, list) or len(center) != 2:
        return False
    lng, lat = center
    if not isinstance(lng, (int, float)) or isinstance(lng, bool):
        return False
    if not isinstance(lat, (int, float)) or isinstance(lat, bool):
        return False
    if world:
        return -180.0 <= lng <= 180.0 and -90.0 <= lat <= 90.0
    return LNG_MIN <= lng <= LNG_MAX and LAT_MIN <= lat <= LAT_MAX


def _check_doc(doc: dict, errs: list[str], world: bool) -> dict:
    """单场校验；返回统计 {phases, armies, null_strength}。"""
    cid = doc.get("id", "?")
    for key in REQUIRED_TOP:
        if key not in doc or doc[key] is None or doc[key] == "":
            errs.append(f"{cid}: 缺字段 {key}")

    focus = doc.get("terrainFocus") or {}
    center = focus.get("center")
    if not _valid_coord(center, world):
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
        if center is None and pos is not None:
            errs.append(f"{cid}: center 为 null 时 army {a.get('id')} initialPos 须为 null")
        if pos is not None and not (isinstance(pos, list) and len(pos) == 2):
            errs.append(f"{cid}: army {a.get('id')} initialPos 格式非法")

    duration = doc.get("duration")
    phases = doc.get("phases", [])
    if len(phases) < 2:
        errs.append(f"{cid}: phases 至少 2 段，现 {len(phases)}")
    prev_end = 0
    for i, ph in enumerate(phases, start=1):
        if not ph.get("phase") or not ph.get("note") or not ph.get("source"):
            errs.append(f"{cid}: phase {i} 缺 phase/note/source")
        start, end = ph.get("start"), ph.get("end")
        if not isinstance(start, int) or isinstance(start, bool):
            errs.append(f"{cid}: phase {i} start 须为整数")
        if not isinstance(end, int) or isinstance(end, bool):
            errs.append(f"{cid}: phase {i} end 须为整数")
        if isinstance(start, int) and isinstance(end, int):
            if not (0 <= start < end):
                errs.append(f"{cid}: phase {i} 时刻区间非法 [{start},{end}]")
            if isinstance(duration, int) and end > duration:
                errs.append(f"{cid}: phase {i} end {end} 超出 duration {duration}")
            if start != prev_end:
                errs.append(f"{cid}: phase {i} start {start} 未接上段 end {prev_end}")
            prev_end = end
        states = ph.get("states") or []
        if not states:
            errs.append(f"{cid}: phase {i} states 非空")
        for st in states:
            if st.get("side") not in side_ids:
                errs.append(f"{cid}: phase {i} state side 不在 sides：{st.get('side')}")
            if st.get("morale") not in MORALE:
                errs.append(f"{cid}: phase {i} morale 非法 {st.get('morale')}")
        if ph.get("action") not in PHASE_ACTIONS:
            errs.append(f"{cid}: phase {i} action 非法 {ph.get('action')}")
    if isinstance(duration, int) and phases and prev_end != duration:
        errs.append(f"{cid}: 末段 end {prev_end} 未收束到 duration {duration}")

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


def _scan_dir(directory: str, errs: list[str],
              totals: dict, seen: set[str]) -> None:
    # world 判定改由文件内 dir 字段决定：平铺后目录不再承载地域，按目录传参会让世界战役拿到
    # 中国坐标校验口径（经度范围、村界裁切），把合法世界坐标误判越界。
    if not os.path.isdir(directory):
        errs.append(f"战役目录不存在：{directory}")
        return
    for name in sorted(os.listdir(directory)):
        if not name.endswith(".json"):
            continue
        cid = name[:-5]
        with open(os.path.join(directory, name), encoding="utf-8") as fh:
            doc = json.load(fh)
        seen.add(cid)
        stat = _check_doc(doc, errs, doc.get("dir") == "world")
        totals["campaigns"] += 1
        totals["phases"] += stat["phases"]
        totals["armies"] += stat["armies"]
        totals["null_strength"] += stat["null_strength"]


def check_routes(errs: list[str]) -> dict:
    """路线结构校验：类型枚举、折线 ≥2 点、跨海标 seaCrossing + ports。"""
    stat = {"routes": 0, "sea": 0, "short": 0, "bad_type": 0, "bad_port": 0}
    with open(ROUTES_FILE, encoding="utf-8") as fh:
        doc = json.load(fh)
    for r in doc.get("routes", []):
        stat["routes"] += 1
        rtype = r.get("类型")
        if rtype not in ROUTE_TYPES:
            errs.append(f"route {r.get('id')}: 类型非法 {rtype}")
            stat["bad_type"] += 1
        pts = r.get("路径") or []
        if len(pts) < 2:
            errs.append(f"route {r.get('id')}: 折线不足 2 点（{len(pts)}）")
            stat["short"] += 1
            continue
        for p in pts:
            if not (isinstance(p, list) and len(p) == 2):
                errs.append(f"route {r.get('id')}: 路径点格式非法 {p}")
        if r.get("seaCrossing"):
            stat["sea"] += 1
            ports = r.get("ports") or []
            if len(ports) < 2 or not all(ports):
                errs.append(f"route {r.get('id')}: 跨海条目缺端点港口 ports")
                stat["bad_port"] += 1
    return stat


def run_check(only: str | None, with_routes: bool) -> int:
    errs: list[str] = []
    totals = {"campaigns": 0, "phases": 0, "armies": 0, "null_strength": 0}
    seen: set[str] = set()

    _scan_dir(CAMPAIGN_DIR, errs=errs, totals=totals, seen=seen)

    if not only:
        for rid in R1_IDS:
            if rid not in seen:
                errs.append(f"R1 缺场：{rid}")

    route_stat = None
    if with_routes:
        route_stat = check_routes(errs)

    if errs:
        for e in errs:
            print("FAIL " + e)
        print(f"CAMPAIGNS: FAIL（战役 {totals['campaigns']} / phase {totals['phases']} "
              f"/ armies {totals['armies']} / 未载兵力 {totals['null_strength']}）")
        if route_stat:
            print(f"ROUTES: FAIL（路线 {route_stat['routes']} / 跨海 {route_stat['sea']} "
                  f"/ 折点不足 {route_stat['short']} / 类型非法 {route_stat['bad_type']} "
                  f"/ 港口缺失 {route_stat['bad_port']}）")
        return 1

    print(f"CAMPAIGNS: OK（战役 {totals['campaigns']} / phase {totals['phases']} "
          f"/ armies {totals['armies']} / 未载兵力 {totals['null_strength']}）")
    if route_stat:
        print(f"ROUTES: OK（路线 {route_stat['routes']} / 跨海 {route_stat['sea']} "
              f"/ 折点不足 0 / 类型非法 0 / 港口缺失 0）")
    return 0


def main() -> int:
    ap = argparse.ArgumentParser(description="战役数据 R2 构建与校验")
    ap.add_argument("--update", action="store_true", help="按定义表重写 JSON")
    ap.add_argument("--check", action="store_true", help="只校验，不写文件")
    ap.add_argument("--only", metavar="<id>", help="只处理指定战役 id")
    ap.add_argument("--routes", action="store_true", help="连带校验路线结构")
    args = ap.parse_args()

    if not args.update and not args.check:
        args.update = True  # 默认动作：构建（与既有数据脚本口径一致）

    if args.update:
        written = write_updates(args.only)
        print(f"UPDATED: {', '.join(written) if written else '（无匹配）'}")
    if args.check or not args.update:
        return run_check(args.only, args.routes)
    # --update 后顺带跑一次校验，确保落盘件合规。
    return run_check(args.only, args.routes)


if __name__ == "__main__":
    sys.exit(main())
