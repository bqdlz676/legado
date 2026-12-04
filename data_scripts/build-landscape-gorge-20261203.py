#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · landscape 补 gorge 子类生成器（2026-12-03 地图欠账单 B）。

为什么是这段
  ``entity/landscape.tsv`` 既有十子类中 gorge 为 0。本器从三部地理总志、
  读史方舆纪要、一统志与地方志语料（均在 ``books/`` 公版底本内）抽取
  「峡 / 峪 / 涧 / 坂 / 谷 / 岭」类隘谷条目，kind=gorge，逐条 name/gloss/
  book+line 逐字回源；水经注缓存（``_cache/shuijingzhu-20261202/``）作
  名物对照参照，主表锚点一律落 books/ 底本以过 landscape 回源闸。

口径
  - 只追加不重排：既有主表 / 未解表行原样保留，新条目追加到表尾。
  - 锚点自证：book 存在、line 在界内、name 与 gloss 均为该行原文子串；
    过不了证的候选进 ``landscape_unresolved.tsv``，不进主表。
  - 类别判定：gorge 白名单以 ``verify-entity-landscape.py`` 的 VALID_KINDS
    为准；本器只读调用 ``entity_kind_rules.normalize`` 做繁简归一核对，
    不改规则器口径（landscape 不在规则器 DOMAIN 内，classify 返回 other
    仅作审计记录，不回流）。
  - 幂等：候选顺序、书目优先级、锚点选取全部确定性；已在主表/未解表的
    同名条目跳过，连跑两次产物字节不变。

红线
  - 不改既有 300 行前缀；不改其它 entity 表；不改规则器；不联网、不编译。

用法（仓库根）
  python3 data_scripts/build-landscape-gorge-20261203.py          # 写盘
  python3 data_scripts/build-landscape-gorge-20261203.py --check  # 只统计不写盘
"""
from __future__ import annotations

import argparse
import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from entity_kind_rules import normalize  # noqa: E402 只读调用，不改规则器

REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(REPO, "app", "src", "main", "assets")
BOOKS = os.path.join(ASSETS, "books")
ENTITY = os.path.join(ASSETS, "entity")
MAIN_TSV = os.path.join(ENTITY, "landscape.tsv")
UNRES_TSV = os.path.join(ENTITY, "landscape_unresolved.tsv")

MAIN_HEADER = ["name", "alias", "kind", "gloss", "book", "line", "region", "confidence"]
UNRES_HEADER = ["name", "kind", "reason", "books_seen"]

# 回源书目优先级（books/ 公版地理语料）；水经注缓存仅作名物对照，不写锚点。
GEO_BOOKS = [
    "读史方舆纪要.txt", "大清一统志.txt", "明一统志.txt", "太平寰宇记.txt",
    "元和郡县图志.txt", "元丰九域志.txt", "华阳国志.txt", "大元一统志.txt",
]

# 候选隘谷名（自上述语料扫描所得的干净专名；生成器逐条回源核验，不硬凑）。
# 顺序固定，保证幂等与可复跑。
POOL: list[tuple[str, str]] = [
    # 峡
    ("西陵峡", "峡"), ("瞿塘峡", "峡"), ("明月峡", "峡"), ("黄牛峡", "峡"),
    ("龙门峡", "峡"), ("大藤峡", "峡"), ("弹筝峡", "峡"), ("熊耳峡", "峡"),
    ("红石峡", "峡"), ("青铜峡", "峡"), ("三门峡", "峡"),
    # 峪
    ("慕田峪", "峪"), ("马兰峪", "峪"), ("浮图峪", "峪"), ("白石峪", "峪"),
    ("鹁鸽峪", "峪"), ("吾儿峪", "峪"), ("大水峪", "峪"), ("田仙峪", "峪"),
    ("东水峪", "峪"), ("西水峪", "峪"), ("陈家峪", "峪"), ("吊马峪", "峪"),
    # 涧
    ("七里涧", "涧"), ("木瓜涧", "涧"), ("落马涧", "涧"), ("滑石涧", "涧"),
    ("慈涧", "涧"),
    # 坂
    ("羊肠坂", "坂"), ("九折坂", "坂"), ("鸿门坂", "坂"), ("长平坂", "坂"),
    ("黄卷坂", "坂"), ("车箱坂", "坂"), ("太行坂", "坂"), ("示衣坂", "坂"),
    # 谷
    ("子午谷", "谷"), ("斜谷", "谷"),
    # 岭
    ("陉岭", "岭"), ("洪池岭", "岭"),
]

PUNCT = "，。、：；“”（）《》·　 "
SIMILE_RE = re.compile(r"(宛如|有如|似如|一如|犹如)")
LOCATION_CUE = re.compile(r"(在|里|东|西|南|北|距|至|城|堡|口|关)")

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


def read_verbatim(path: str) -> tuple[list[str], list[str]]:
    """返回 (表头行, 数据行原文)；原样保留，不重排。"""
    if not os.path.isfile(path):
        return [], []
    with open(path, encoding="utf-8") as f:
        lines = f.read().splitlines()
    if not lines:
        return [], []
    header = lines[0]
    body = [ln for ln in lines[1:] if ln.strip()]
    return [header], body


def anchor(name: str) -> tuple[str, int, str] | None:
    """在 GEO_BOOKS 优先级内取首个含专名的行；返回 (book, line, gloss)。"""
    for book in GEO_BOOKS:
        lines = load_book_lines(book)
        if lines is None:
            continue
        for idx, text in enumerate(lines, start=1):
            pos = text.find(name)
            if pos < 0:
                continue
            # 比喻句护栏：“宛如巫峡”一类不落地主表。
            if SIMILE_RE.search(text[max(0, pos - 6):pos]):
                continue
            gloss = make_gloss(text, pos, len(name))
            if gloss and gloss in text:
                return book, idx, gloss
    return None


# 专名后可接续的短方位/建置字；其余行文一律不收进 gloss，保持训释简短。
GLOSS_NEXT = set("口堡城关道在县州府东西南北里水河谷坡")


def make_gloss(text: str, start: int, name_len: int) -> str:
    """默认 gloss 即专名；仅当紧邻短方位/建置字时向后收 ≤6 字。必须是行内子串。"""
    end = start + name_len
    j = end
    while j < len(text) and text[j] not in PUNCT and text[j] not in "【】" and j - start < 6:
        if text[j] not in GLOSS_NEXT:
            break
        j += 1
    return text[start:j].strip(PUNCT)


def main() -> int:
    ap = argparse.ArgumentParser(description="landscape gorge 补类生成器")
    ap.add_argument("--check", action="store_true", help="只统计，不写盘")
    args = ap.parse_args()

    main_header, main_body = read_verbatim(MAIN_TSV)
    unres_header, unres_body = read_verbatim(UNRES_TSV)

    existing_names: set[str] = set()
    existing_keys: set[tuple[str, str, int]] = set()
    for ln in main_body:
        cols = ln.split("\t")
        if len(cols) >= 6 and cols[0]:
            existing_names.add(cols[0])
            try:
                existing_keys.add((cols[0], cols[4], int(cols[5])))
            except ValueError:
                pass
    unres_keys: set[tuple[str, str]] = set()
    for ln in unres_body:
        cols = ln.split("\t")
        if len(cols) >= 2 and cols[0]:
            unres_keys.add((cols[0], cols[2] if len(cols) > 2 else ""))

    new_rows: list[dict] = []
    new_unres: list[dict] = []
    skipped_existing = 0
    failures = 0

    for name, cue in POOL:
        if name in existing_names:
            skipped_existing += 1
            continue
        hit = anchor(name)
        if hit is None:
            reason = "地理语料内未检得可逐字回源的隘谷句，待公版底本补证"
            key = (name, reason)
            if key not in unres_keys:
                new_unres.append({"name": name, "kind": "gorge", "reason": reason,
                                   "books_seen": "读史方舆纪要;大清一统志;明一统志;太平寰宇记;元和郡县图志;元丰九域志"})
            continue
        book, line, gloss = hit
        lines = load_book_lines(book)
        # 锚点自证：书名存在、行号界内、name/gloss 均为行内子串。
        if lines is None or line < 1 or line > len(lines) \
                or name not in lines[line - 1] or gloss not in lines[line - 1]:
            failures += 1
            continue
        # 繁简归一核对：归一后名仍应可回落到原行（规则器只读调用）。
        if normalize(name) and normalize(name) not in normalize(lines[line - 1]):
            failures += 1
            continue
        key = (name, book, line)
        if key in existing_keys:
            skipped_existing += 1
            continue
        confidence = "high" if LOCATION_CUE.search(gloss) else "medium"
        new_rows.append({
            "name": name, "alias": "", "kind": "gorge", "gloss": gloss,
            "book": book, "line": line, "region": "", "confidence": confidence,
        })
        existing_names.add(name)
        existing_keys.add(key)

    # 主表新行确定性排序：按书目优先级 → 行号 → 名（POOL 顺序已固定，此处兜底）。
    book_rank = {b: i for i, b in enumerate(GEO_BOOKS)}
    new_rows.sort(key=lambda r: (book_rank.get(r["book"], 99), r["line"], r["name"]))

    main_total = len(main_body) + len(new_rows)
    print(f"gorge 新增 {len(new_rows)} 条；未解表新增 {len(new_unres)} 条；"
          f"既有同名跳过 {skipped_existing}；回源失败 {failures}；主表总行数 {main_total}")

    if failures != 0:
        print("结论：未通过——存在回源失败条目", file=sys.stderr)
        return 1

    if not args.check:
        with open(MAIN_TSV, "w", encoding="utf-8") as f:
            f.write("\n".join(main_header + main_body) + "\n")
            for r in new_rows:
                f.write("\t".join(str(r[c]) for c in MAIN_HEADER) + "\n")
        with open(UNRES_TSV, "w", encoding="utf-8") as f:
            f.write("\n".join(unres_header + unres_body) + "\n")
            for u in new_unres:
                f.write("\t".join(u[c] for c in UNRES_HEADER) + "\n")
        print("已追加写盘：landscape.tsv / landscape_unresolved.tsv（既有行未改）")
    else:
        print("--check：未写盘")
    return 0


if __name__ == "__main__":
    sys.exit(main())
