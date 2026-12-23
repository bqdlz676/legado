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
import math
import os
import re
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CAMPAIGN_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "map", "campaigns")
WORLD_DIR = os.path.join(CAMPAIGN_DIR, "world")
ROUTES_FILE = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "map", "routes", "routes.json")
BATTLE_UNRESOLVED = os.path.join(CAMPAIGN_DIR, "battle_unresolved.tsv")
SRC_DIR = os.path.join(REPO_ROOT, "data_scripts", "_cache", "campaigns-src")
SRC_FILES = [os.path.join(SRC_DIR, "r1.json"), os.path.join(SRC_DIR, "r2.json"),
             os.path.join(SRC_DIR, "r3.json")]
R3_UNRES = os.path.join(SRC_DIR, "r3_unresolved.json")
BOOKS_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "books")
# 史料书名 → 语料文件（与 r3_build.BOOK_FILE 同口径；左传底本为春秋左传.txt）。
BOOK_FILE = {
    "史记": "史记.txt", "汉书": "汉书.txt", "后汉书": "后汉书.txt",
    "三国志": "三国志.txt", "晋书": "晋书.txt", "宋书": "宋书.txt",
    "南齐书": "南齐书.txt", "梁书": "梁书.txt", "陈书": "陈书.txt",
    "北齐书": "北齐书.txt", "周书": "周书.txt", "魏书": "魏书.txt",
    "南史": "南史.txt", "北史": "北史.txt", "隋书": "隋书.txt",
    "旧唐书": "旧唐书.txt", "新唐书": "新唐书.txt",
    "旧五代史": "旧五代史.txt", "新五代史": "新五代史.txt",
    "宋史": "宋史.txt", "辽史": "辽史.txt", "金史": "金史.txt",
    "元史": "元史.txt", "明史": "明史.txt", "清史稿": "清史稿.txt",
    "资治通鉴": "资治通鉴.txt", "左传": "春秋左传.txt",
    "战国策": "战国策.txt", "国语": "国语.txt",
    "元和郡县图志": "元和郡县图志.txt",
}

ARMY_TYPES = {"elite", "regular", "militia", "cavalry"}
PHASE_ACTIONS = {"advance", "hold", "flank", "ambush", "siege",
                 "rout", "retreat", "annihilate",
                 # capture 沿用既有手写档决胜标签（克城/俘帅），与 victory.type capture 对应。
                 "capture"}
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


_ANCHOR_CACHE: dict[str, list[str]] = {}


def _book_lines(book: str | None) -> list[str] | None:
    """按书名取语料行（1 起行号对应 splitlines 下标+1）；文件缺失返回 None。"""
    fn = BOOK_FILE.get(book or "")
    if not fn:
        return None
    path = os.path.join(BOOKS_DIR, fn)
    if not os.path.exists(path):
        return None
    if fn not in _ANCHOR_CACHE:
        with open(path, encoding="utf-8") as fh:
            _ANCHOR_CACHE[fn] = fh.read().splitlines()
    return _ANCHOR_CACHE[fn]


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
        # 地域字段随定义表落盘；契约 §四 地域只作 dir，不再分子目录。
        "dir": c.get("dir", "cn"),
    }
    return doc


def _out_path(c: dict) -> str:
    # 契约 §四 要求战役平铺在 map/campaigns/，地域只作 dir 字段；
    # 为什么改：旧版按 dir 分写 cn/world 子目录，与 build_geo 争同一 id 造成同 id 两份、字节不同。
    os.makedirs(CAMPAIGN_DIR, exist_ok=True)
    return os.path.join(CAMPAIGN_DIR, f"{c['id']}.json")


def _r3_unresolved_rows() -> list[dict]:
    """R3 探针未命中、未进主表的战役，登记回源未解台账（与坐标未解同表）。"""
    if not os.path.exists(R3_UNRES):
        return []
    with open(R3_UNRES, encoding="utf-8") as fh:
        doc = json.load(fh)
    rows: list[dict] = []
    for u in doc.get("campaigns", []):
        anchor = u.get("anchor") or {}
        if anchor:
            # 20261205 二轮重攻：本地语料已命中文末行锚，仅剩坐标基准点复核与主表入表。
            tried = (f"{anchor['book']}|-|已命中《{anchor['chapter']}》"
                     f"第 {anchor['line']} 行，引文「{anchor['quote']}」逐字命中")
            nxt = ("chgis-dataset|-|遗址点 pending;modern-shard|-|县治概位 pending;"
                   "wikisource-zh|https://zh.wikisource.org/|pending")
            note = f"{u['subject']} 源锚已恢复；坐标待校、待主表入表"
        else:
            tried = f"{u['book']}|-|探针 {u['probes']} 未命中原文行"
            nxt = "other-book|-|换别本/校字复核;crosscheck|-|pending"
            note = f"{u['subject']} 回源待补别本或校字"
        rows.append({
            "id": u["id"], "subject": u["subject"], "missing": u["missing"],
            "tried": tried, "next": nxt,
            "policy": "weekly: 周更 CI 自动重试；连续三轮仍缺转人工核源",
            "note": note,
        })
    return rows


def _r3_ids() -> set[str]:
    """R3 新增战役 id 集合；既有 committed 成稿不在此列，--update 不回写覆盖。"""
    if not os.path.exists(os.path.join(SRC_DIR, "r3.json")):
        return set()
    with open(os.path.join(SRC_DIR, "r3.json"), encoding="utf-8") as fh:
        return {c["id"] for c in json.load(fh)["campaigns"]}


def write_updates(only: str | None) -> list[str]:
    src = _load_src()
    r3_ids = _r3_ids()
    written: list[str] = []
    unresolved: list[dict] = []
    for c in src:
        if only and c["id"] != only:
            continue
        # 为什么跳过：r1/r2 缓存与 committed 手写成稿存在阶段差，重写会回退既有 authored
        # phases/event srcNote；只对 R3 新增档落盘，既有档保持 committed 字节不变。
        if c["id"] not in r3_ids and os.path.exists(_out_path(c)):
            row = _unresolved_row(c)
            if row:
                unresolved.append(row)
            continue
        doc = build_doc(c)
        with open(_out_path(c), "w", encoding="utf-8") as fh:
            json.dump(doc, fh, ensure_ascii=False, indent=1)
            fh.write("\n")
        written.append(doc["id"])
        row = _unresolved_row(c)
        if row:
            unresolved.append(row)
    unresolved.extend(_r3_unresolved_rows())
    # 保留旁路脚本落盘的未解/已回填记录：快照派生行优先，未重算的既有行不丢。
    regenerated = {r["id"] for r in unresolved}
    for _rid, row in _existing_battle_rows().items():
        if _rid not in regenerated:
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


def _existing_battle_rows() -> dict[str, dict]:
    """读既有战役域源表行。

    为什么：坐标回填/势力归并等旁路脚本会直接落盘 RESOLVED-CENTER 记录；
    本脚本 --update 只重算快照派生行，若整表覆盖会把旁路记录冲掉，
    导致台账 campaign.tsv 对账判「台账有行，源表已无（待销账）」。
    """
    out: dict[str, dict] = {}
    if not os.path.exists(BATTLE_UNRESOLVED):
        return out
    with open(BATTLE_UNRESOLVED, encoding="utf-8") as fh:
        for line in fh:
            line = line.rstrip("\n")
            if not line or line.startswith("#"):
                continue
            cols = line.split("\t")
            if len(cols) >= 6:
                out[cols[0]] = {"id": cols[0], "subject": cols[1], "missing": cols[2],
                                "tried": cols[3], "next": cols[4], "policy": cols[5],
                                "note": cols[6] if len(cols) > 6 else ""}
    return out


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


def _anchor_status(doc: dict) -> tuple[bool, bool, bool]:
    """三锚判定（20261203 补量任务书）：
    时间锚 = era 含年份数字；地望锚 = center 合法且 centerName（今地名）非空；
    出处锚 = sources 非空且每条 book/chapter 非空。任一不满足即计入缺件。
    为什么单列：契约结构校验不覆盖「今地名」与「出处条目」语义，需独立计数进末行。
    """
    era = str(doc.get("era", ""))
    focus = doc.get("terrainFocus") or {}
    center = focus.get("center")
    time_ok = bool(re.search(r"\d", era))
    place_ok = isinstance(center, list) and len(center) == 2 and bool(focus.get("centerName"))
    srcs = doc.get("sources") or []
    source_ok = bool(srcs) and all(s.get("book") and s.get("chapter") for s in srcs)
    return time_ok, place_ok, source_ok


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
    if not (math.isfinite(lng) and math.isfinite(lat)):
        return False
    if world:
        return -180.0 <= lng <= 180.0 and -90.0 <= lat <= 90.0
    return LNG_MIN <= lng <= LNG_MAX and LAT_MIN <= lat <= LAT_MAX


def _check_sectors(doc: dict, errs: list[str], side_ids: set[str]) -> None:
    """sectors 成面闸门（P1）：阵营归属合法、点位有限、各阵营 ≥3 点成面、标注合规。

    口径（N1 §7/§8）：机扫候选未过闸门不得生成多边形；派生面标 geometryMethod，
    approx-force-envelope 派生面不得标 high；sectors 为可选层，缺省 [] 不判错。
    """
    cid = doc.get("id", "?")
    sectors = doc.get("sectors")
    if not sectors:
        return
    side_points: dict[str, int] = {}
    for i, sec in enumerate(sectors):
        side = sec.get("sideId")
        if side not in side_ids:
            errs.append(f"{cid}: sector {i} sideId {side!r} 不在 sides")
        pts = sec.get("pts") or []
        if not isinstance(pts, list) or len(pts) < 2:
            errs.append(f"{cid}: sector {i} 点位不足 2 点")
            continue
        for pt in pts:
            if not (isinstance(pt, list) and len(pt) == 2):
                errs.append(f"{cid}: sector {i} 点位格式非法 {pt}")
                continue
            lng, lat = pt
            if not (isinstance(lng, (int, float)) and isinstance(lat, (int, float))
                    and math.isfinite(lng) and math.isfinite(lat)):
                errs.append(f"{cid}: sector {i} 点位坐标非有限 {pt}")
        side_points[side] = side_points.get(side, 0) + len(pts)
        if not sec.get("geometryMethod"):
            errs.append(f"{cid}: sector {i} 缺 geometryMethod 标注")
        if sec.get("confidence") == "high" and sec.get("geometryMethod") == "approx-force-envelope":
            errs.append(f"{cid}: sector {i} 包络派生面不得标 high 置信")
    # 成面硬规则：各阵营 ≥3 个可回源点才成面。
    for side, n in side_points.items():
        if n < 3:
            errs.append(f"{cid}: 阵营 {side} 仅 {n} 点，未达 ≥3 点成面闸门")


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
        # R3 回源锚：带 line/quote 的条目必须落到真实语料行，引文为该行逐字子串。
        if "line" in s or "quote" in s:
            lines = _book_lines(s.get("book"))
            if lines is None:
                errs.append(f"{cid}: 回源语料文件缺失或未登记：{s.get('book')}")
            else:
                ln, q = s.get("line"), s.get("quote")
                if not isinstance(ln, int) or isinstance(ln, bool) or not (1 <= ln <= len(lines)):
                    errs.append(f"{cid}: 回源行号越界 {ln}（《{s.get('book')}》共 {len(lines)} 行）")
                elif not q or q not in lines[ln - 1]:
                    errs.append(f"{cid}: 引文非《{s.get('book')}》第 {ln} 行逐字子串：{q!r}")

    if doc.get("confidence") not in CONFIDENCE:
        errs.append(f"{cid}: confidence 非法 {doc.get('confidence')}")
    # P1 质量基线：low 置信须在 _notes 写明待复核事由，不得静默低置信。
    notes = doc.get("_notes")
    note_text = "；".join(notes) if isinstance(notes, list) else (notes or "")
    if doc.get("confidence") == "low" and not note_text.strip():
        errs.append(f"{cid}: low 置信须在 _notes 写明待复核事由")

    _check_sectors(doc, errs, side_ids)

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
        world = doc.get("dir") == "world"
        focus = doc.get("terrainFocus") or {}
        center = focus.get("center")
        # 旧手写世界档缺 dir 字段：坐标落在中国 bbox 之外时按世界档校验，避免合法境外坐标误判越界。
        if not world and isinstance(center, list) and len(center) == 2 \
                and not (LNG_MIN <= center[0] <= LNG_MAX and LAT_MIN <= center[1] <= LAT_MAX):
            world = True
        stat = _check_doc(doc, errs, world)
        totals["campaigns"] += 1
        totals["phases"] += stat["phases"]
        totals["armies"] += stat["armies"]
        totals["null_strength"] += stat["null_strength"]
        t_ok, p_ok, s_ok = _anchor_status(doc)
        if t_ok and p_ok and s_ok:
            totals["three"] += 1
        else:
            totals["missing"] += 1
        if not _valid_coord(center, world):
            totals["oob"] += 1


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
    totals = {"campaigns": 0, "phases": 0, "armies": 0, "null_strength": 0,
              "three": 0, "missing": 0, "oob": 0}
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
        print(f"CAMPAIGNS: FAIL（场数 {totals['campaigns']} / 三件齐 {totals['three']} / "
              f"缺件 {totals['missing']} / 坐标越界 {totals['oob']}）")
        if route_stat:
            print(f"ROUTES: FAIL（路线 {route_stat['routes']} / 跨海 {route_stat['sea']} "
                  f"/ 折点不足 {route_stat['short']} / 类型非法 {route_stat['bad_type']} "
                  f"/ 港口缺失 {route_stat['bad_port']}）")
        return 1

    print(f"CAMPAIGNS: OK（战役 {totals['campaigns']} / phase {totals['phases']} "
          f"/ armies {totals['armies']} / 未载兵力 {totals['null_strength']}）")
    print(f"CAMPAIGNS: OK（场数 {totals['campaigns']} / 三件齐 {totals['three']} / "
          f"缺件 {totals['missing']} / 坐标越界 {totals['oob']}）")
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
