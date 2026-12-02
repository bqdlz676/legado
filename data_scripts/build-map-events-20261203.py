#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · 旧 web 事件层迁入器（2026-12-03 地图欠账单 A）。

为什么是这段
  旧项目归档里的 web 事件表 ``app/src/main/assets/map/events.json``（32 条，
  字段 name/year/lat/lng/note/tag）是平铺 Web 壳数据；本器把它迁入新图层
  ``app/src/main/assets/map/events/events.tssv`` + 同目录 ``_index.json``。

口径
  - 五要素：事件名 / 年代 / 坐标 / 类别 / 简述；坐标统一 WGS-84 五位小数。
  - 类别枚举：war / natural / political / cultural / construction。
  - 战役去重：与 ``map/campaigns/`` 既有战役同题者，本条只写 battle slug
    引用，不重复建战役条目；无对应战役者 battle 留空。
  - 回源：逐条到 ``books/`` 公版典籍里找可对应原句；命中则记 book + line
    （1-based 物理行号），锚点行必须逐字含检索词；找不到 book/line 留空，
    confidence 降档 low。回源失败（锚点书目不存在 / 行号越界 / 检索词不在
    行内）计数必须为 0。
  - 幂等：每轮从旧 json 与典籍底本确定性重算，不读上一轮产物；连跑两次
    tssv 与 index 字节不变。

红线
  - 只读旧 ``map/events.json``，不改它；不写 ``map/campaigns/``；不联网、
    不跑编译、纯标准库。

用法（仓库根）
  python3 data_scripts/build-map-events-20261203.py          # 写盘
  python3 data_scripts/build-map-events-20261203.py --check  # 只校验不写盘
"""
from __future__ import annotations

import argparse
import hashlib
import json
import os
import sys

REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(REPO, "app", "src", "main", "assets")
BOOKS = os.path.join(ASSETS, "books")
SOURCE_JSON = os.path.join(ASSETS, "map", "events.json")
EVENTS_DIR = os.path.join(ASSETS, "map", "events")
TSSV_PATH = os.path.join(EVENTS_DIR, "events.tssv")
INDEX_PATH = os.path.join(EVENTS_DIR, "_index.json")

# 旧 tag → 新类别枚举（natural / construction 本批无命中，枚举保留合法）。
CATEGORY = {
    "战役": "war",
    "起义": "war",
    "内乱": "political",
    "会盟": "political",
    "政变": "political",
    "改革": "political",
    "统一": "political",
    "文化": "cultural",
    "事件": "political",
}
VALID_CATEGORY = {"war", "natural", "political", "cultural", "construction"}

# 与 map/campaigns/ 既有战役同题：引用 slug，不重复建条目。
# slug 已逐条对照 campaigns/*.json 的 title 核定（2026-12-03）。
BATTLE_SLUG = {
    "牧野之战": "muye",
    "繻葛之战": "xuge",
    "长勺之战": "changshao",
    "泓水之战": "hongshui",
    "城濮之战": "chengpu",
    "殽之战": "xiao",
    "邲之战": "bi",
    "鄢陵之战": "yanling",
    "柏举之战": "boju",
    "三家分晋": "sanjia",
    "桂陵之战": "guiling",
    "马陵之战": "mling",
    "长平之战": "changping",
    "邯郸之围": "handan",
    "巨鹿之战": "julu",
    "垓下之围": "gaixia",
}

# 回源锚点：事件名 → 候选 (书目, 检索词)，按序取第一个命中行。
# 检索词必须逐字出现在锚点行内；命中不了就留空降档，不硬凑。
ANCHOR_SPECS: dict[str, list[tuple[str, str]]] = {
    "牧野之战": [("史记.txt", "距之牧野")],
    "周公东征": [("史记.txt", "伐诛武庚")],
    "国人暴动": [("史记.txt", "国人谤王")],
    "犬戎破镐京": [("史记.txt", "西夷犬戎")],
    "郑庄公克段于鄢": [("春秋左传.txt", "克段于鄢")],
    "繻葛之战": [("春秋左传.txt", "王以诸侯伐郑")],
    "长勺之战": [("春秋左传.txt", "败齐师于长勺")],
    "葵丘之会": [("史记.txt", "会诸侯於葵丘")],
    "泓水之战": [("春秋左传.txt", "战于泓")],
    "城濮之战": [("春秋左传.txt", "战于城濮")],
    "殽之战": [("春秋左传.txt", "败秦师于殽")],
    "邲之战": [("春秋左传.txt", "战于邲")],
    "鄢陵之战": [("春秋左传.txt", "遇于鄢陵")],
    "弭兵之会": [("春秋左传.txt", "弭兵")],
    "专诸刺王僚": [("史记.txt", "专诸袭刺")],
    "柏举之战": [("春秋左传.txt", "战于柏举")],
    "勾践灭吴": [],
    "三家分晋": [("资治通鉴.txt", "初命晋大夫")],
    "商鞅变法": [("史记.txt", "秦用商鞅")],
    "桂陵之战": [],
    "马陵之战": [("史记.txt", "败魏马陵")],
    "徐州相王": [],
    "五国伐齐": [("史记.txt", "乐毅为上将军")],
    "长平之战": [("史记.txt", "败赵於长平")],
    "邯郸之围": [("史记.txt", "攻赵邯郸")],
    "荆轲刺秦": [("史记.txt", "荆轲")],
    "秦灭六国": [("史记.txt", "初并天下")],
    "焚书坑儒": [("史记.txt", "秦焚书")],
    "陈胜吴广起义": [("史记.txt", "戍卒陈胜")],
    "巨鹿之战": [("史记.txt", "往救钜鹿")],
    "鸿门宴": [("史记.txt", "至鸿门")],
    "垓下之围": [("史记.txt", "军壁垓下")],
}

HEADER = ["id", "name", "year", "lat", "lng", "category", "battle",
          "book", "line", "note", "confidence"]

_LINE_CACHE: dict[str, list[str] | None] = {}


def load_book_lines(book: str) -> list[str] | None:
    if book in _LINE_CACHE:
        return _LINE_CACHE[book]
    path = os.path.join(BOOKS, book)
    if not os.path.isfile(path):
        _LINE_CACHE[book] = None
        return None
    with open(path, encoding="utf-8") as f:
        _LINE_CACHE[book] = f.read().splitlines()
    return _LINE_CACHE[book]


def resolve_anchor(name: str) -> tuple[str, int, str]:
    """返回 (book, line, keyword)；无可靠锚点返回 ("", 0, "")。"""
    for book, kw in ANCHOR_SPECS.get(name, []):
        lines = load_book_lines(book)
        if lines is None:
            continue
        for idx, text in enumerate(lines, start=1):
            if kw in text:
                return book, idx, kw
    return "", 0, ""


def sanitize(text: str) -> str:
    """单元格内禁止制表符/换行，避免撑破 TSV。"""
    return (text or "").replace("\t", " ").replace("\r", " ").replace("\n", " ").strip()


def build_rows() -> tuple[list[dict], dict]:
    with open(SOURCE_JSON, encoding="utf-8") as f:
        legacy = json.load(f)

    rows: list[dict] = []
    stats = {"total": 0, "battle_refs": 0, "anchored": 0, "unanchored": 0,
             "coord_filled": 0, "anchor_failures": 0}

    for n, rec in enumerate(legacy, start=1):
        name = sanitize(rec["name"])
        year = int(rec["year"])
        lat = float(rec["lat"])
        lng = float(rec["lng"])
        note = sanitize(rec["note"])
        category = CATEGORY[rec["tag"]]
        if category not in VALID_CATEGORY:
            raise ValueError(f"类别枚举非法：{category}（{name}）")

        battle = BATTLE_SLUG.get(name, "")
        if battle:
            stats["battle_refs"] += 1

        book, line, _kw = resolve_anchor(name)
        anchor_text = ""
        if book:
            # 锚点自证：书目存在、行号在界内、检索词在行内（解析期已验，双保险）。
            lines = load_book_lines(book)
            if lines is None or line < 1 or line > len(lines):
                stats["anchor_failures"] += 1
                book, line = "", 0
            else:
                anchor_text = lines[line - 1]
                stats["anchored"] += 1
        else:
            stats["unanchored"] += 1

        confidence = "low" if not book else "medium"
        # 事件专名核心词（去战役后缀）直出现在锚点行内，升 high。
        core = name.replace("之战", "").replace("之围", "").replace("之会", "")
        if book and len(core) >= 2 and core in anchor_text:
            confidence = "high"

        rows.append({
            "id": f"event-{n:03d}",
            "name": name,
            "year": year,
            "lat": f"{lat:.5f}",
            "lng": f"{lng:.5f}",
            "category": category,
            "battle": battle,
            "book": book,
            "line": line,
            "note": note,
            "confidence": confidence,
        })
        stats["total"] += 1

    return rows, stats


def render_tssv(rows: list[dict]) -> str:
    out = ["# " + "\t".join(HEADER)]
    for r in rows:
        out.append("\t".join(str(r[c]) for c in HEADER))
    return "\n".join(out) + "\n"


def render_index(rows: list[dict], stats: dict, tssv_bytes: bytes) -> str:
    index = {
        "layer": "events",
        "schemaVersion": 1,
        "note": "旧 web 事件层迁入；五要素为名称/年代/坐标/类别/简述，坐标 WGS-84 五位小数；"
                "同题战役只引用 battle slug，不重复建条目；book+line 为典籍回源锚点，"
                "留空者 confidence=low。",
        "schema": {
            "id": "图层内稳定主键 event-###，按旧 events.json 顺序编号",
            "name": "事件名（正名）",
            "year": "纪年，公元前为负整数",
            "lat": "WGS-84 纬度，五位小数",
            "lng": "WGS-84 经度，五位小数",
            "category": "war | natural | political | cultural | construction",
            "battle": "同题战役在 map/campaigns/ 的 slug；无则留空",
            "book": "回源典籍文件名（books/ 下）；无锚点留空",
            "line": "回源锚点物理行号（1 起）；无锚点为 0",
            "note": "事件简述（旧 web 层 note 原文清洗）",
            "confidence": "high | medium | low；无回源锚点一律 low",
        },
        "sources": {
            "legacy": "map/events.json（旧 web 事件层，只读迁入）",
            "classics": "史记.txt / 春秋左传.txt / 资治通鉴.txt 等 books/ 公版典籍",
        },
        "files": {
            "events.tssv": {
                "file": "events.tssv",
                "rows": stats["total"],
                "bytes": len(tssv_bytes),
                "sha256": hashlib.sha256(tssv_bytes).hexdigest(),
                "source": "旧 web events.json 迁入，典籍回源锚点见 book/line 列",
            }
        },
        "totals": {
            "events": stats["total"],
            "battleRefs": stats["battle_refs"],
            "anchored": stats["anchored"],
            "unanchored": stats["unanchored"],
            "coordFilled": stats["coord_filled"],
            "anchorFailures": stats["anchor_failures"],
        },
    }
    return json.dumps(index, ensure_ascii=False, indent=2) + "\n"


def main(argv: list[str]) -> int:
    ap = argparse.ArgumentParser(description="旧 web 事件层迁入器")
    ap.add_argument("--check", action="store_true", help="只校验，不写盘")
    args = ap.parse_args(argv)

    rows, stats = build_rows()
    tssv = render_tssv(rows)
    tssv_bytes = tssv.encode("utf-8")
    index = render_index(rows, stats, tssv_bytes)

    print(f"事件 {stats['total']} 条；战役引用 {stats['battle_refs']}；"
          f"回源锚定 {stats['anchored']}；未锚定 {stats['unanchored']}；"
          f"坐标补齐 {stats['coord_filled']}；回源失败 {stats['anchor_failures']}")

    if stats["anchor_failures"] != 0:
        print("结论：未通过——存在回源失败锚点", file=sys.stderr)
        return 1

    if not args.check:
        os.makedirs(EVENTS_DIR, exist_ok=True)
        with open(TSSV_PATH, "wb") as f:
            f.write(tssv_bytes)
        with open(INDEX_PATH, "w", encoding="utf-8") as f:
            f.write(index)
        print(f"已写盘：{os.path.relpath(TSSV_PATH, REPO)} / {os.path.relpath(INDEX_PATH, REPO)}")
    else:
        print("--check：未写盘")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
