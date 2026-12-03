#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · 名琴（琴瑟琵琶等）名物表回源自证脚本。

为什么是这段
  sword.tsv 每条记录：表头/列数/id 与正名重号/孤儿键为 0；带 book+line
  锚点的行按 book 打开 books/ 对应 txt，取第 line 行（1-based），校验 gloss
  与正名逐字为该行子串；不成立计入回源失败清单。另校验 kind 白名单、
  confidence 取值。纯标准库；不联网；不做本地编译；失败清单非空则 exit 1。

口径
  - 主表：entity/zither.tsv；分流：entity/zither_unresolved.tsv（不回源）。
  - 十二列：id name alias kind gloss place era book line confidence source verify。

用法（仓库根）
  python3 data_scripts/verify-entity-zither.py
"""
from __future__ import annotations

import os
import sys
from collections import Counter

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
BOOKS_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "books")
ENTITY_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "entity")
MAIN_TSV = os.path.join(ENTITY_DIR, "zither.tsv")
UNRES_TSV = os.path.join(ENTITY_DIR, "zither_unresolved.tsv")

HEADER = ["id", "name", "alias", "kind", "gloss", "place", "era", "book",
          "line", "confidence", "source", "verify"]
UNRES_HEADER = ["name", "alias", "kind", "missingFields", "triedSources",
                "nextSources", "reason"]
VALID_KINDS = {"琴", "瑟", "琵琶", "筝", "箜篌", "笳", "阮"}
VALID_CONF = {"high", "medium", "low"}
ID_PREFIX = "zither-"


def load_lines(path: str) -> list[str]:
    with open(path, encoding="utf-8") as f:
        return f.read().splitlines()


def check_main() -> tuple[list[dict], list[str], Counter]:
    rows: list[dict] = []
    failures: list[str] = []
    kind_counter: Counter = Counter()
    if not os.path.isfile(MAIN_TSV):
        return rows, [f"主表缺失：{MAIN_TSV}"], kind_counter
    lines = load_lines(MAIN_TSV)
    header = [c.strip() for c in lines[0].lstrip("#").split("\t")]
    if header != HEADER:
        failures.append(f"表头不符：{header} != {HEADER}")
    seen_id: set[str] = set()
    seen_name: set[str] = set()
    seen_alias: set[str] = set()
    cache: dict[str, list[str]] = {}
    for idx, raw in enumerate(lines[1:], start=2):
        if not raw.strip():
            continue
        cols = raw.split("\t")
        if len(cols) != len(HEADER):
            failures.append(f"第{idx}行列数={len(cols)}（应{len(HEADER)}）：{raw}")
            continue
        rec = dict(zip(HEADER, cols))
        rid, name, alias, kind, gloss, book, line_s, confidence = (
            rec["id"], rec["name"], rec["alias"], rec["kind"], rec["gloss"],
            rec["book"], rec["line"], rec["confidence"])
        if not name:
            failures.append(f"第{idx}行正名为空")
        if rid in seen_id:
            failures.append(f"重号 id：{rid}")
        if name in seen_name:
            failures.append(f"重号正名：{name}")
        for a in [x for x in alias.replace("、", "|").split("|") if x]:
            if a in seen_alias:
                failures.append(f"重号别名：{a}（{name}）")
            seen_alias.add(a)
        seen_id.add(rid)
        seen_name.add(name)
        if not rid.startswith(ID_PREFIX):
            failures.append(f"孤儿键 id：{rid}（{name}）")
        if kind not in VALID_KINDS:
            failures.append(f"第{idx}行 kind 非法：{kind}（{name}）")
        if confidence not in VALID_CONF:
            failures.append(f"第{idx}行 confidence 非法：{confidence}（{name}）")
        if book and line_s:
            try:
                line_no = int(line_s)
            except ValueError:
                failures.append(f"第{idx}行 line 非整数：{line_s}（{name}）")
                continue
            book_path = os.path.join(BOOKS_DIR, book)
            if book not in cache:
                if not os.path.isfile(book_path):
                    failures.append(f"第{idx}行书目不存在：{book}（{name}）")
                    cache[book] = []
                else:
                    cache[book] = load_lines(book_path)
            book_lines = cache[book]
            if line_no < 1 or line_no > len(book_lines):
                failures.append(f"第{idx}行行号越界：{book}:{line_no}（{name}）")
                continue
            source_line = book_lines[line_no - 1]
            if gloss and gloss not in source_line:
                failures.append(
                    f"第{idx}行回源失败 gloss：{book}:{line_no} 不含「{gloss}」（{name}）")
            alias_list = [x for x in alias.replace("、", "|").split("|") if x]
            if name not in source_line and not any(a in source_line for a in alias_list):
                failures.append(
                    f"第{idx}行回源失败正名：{book}:{line_no} 不含「{name}」/别名「{alias_list}」")
        rows.append(rec)
        kind_counter[kind] += 1
    return rows, failures, kind_counter


def check_unresolved() -> list[str]:
    failures: list[str] = []
    if not os.path.isfile(UNRES_TSV):
        return failures
    lines = load_lines(UNRES_TSV)
    if not lines:
        return failures
    header = [c.strip() for c in lines[0].lstrip("#").split("\t")]
    if header != UNRES_HEADER:
        failures.append(f"分流表头不符：{header}")
    for idx, raw in enumerate(lines[1:], start=2):
        if not raw.strip():
            continue
        cols = raw.split("\t")
        if len(cols) != len(UNRES_HEADER):
            failures.append(f"分流表第{idx}行列数={len(cols)}：{raw}")
    return failures


def main() -> int:
    rows, failures, kind_counter = check_main()
    failures.extend(check_unresolved())
    print(f"主表总条数：{len(rows)}")
    print("子类分布：")
    for kind in sorted(VALID_KINDS):
        print(f"  {kind}: {kind_counter.get(kind, 0)}")
    extra = sorted(set(kind_counter) - VALID_KINDS)
    if extra:
        print(f"  非法类：{extra}")
    if failures:
        print(f"\n回源/校验失败清单（{len(failures)}）：")
        for item in failures:
            print(f"  - {item}")
        print("\n结论：未通过（失败必须为 0）")
        return 1
    print("\n结论：全部回源通过，失败 0。")
    return 0


if __name__ == "__main__":
    sys.exit(main())
