#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · O-05「山川湖泽」名物表回源自证脚本。

为什么是这段
  landscape.tsv 每条记录必须有 book + line 原文锚：脚本按 book 打开
  books/ 下对应 txt，取第 line 行（1-based），校验 gloss 逐字为该行
  子串；不成立即计入回源失败清单。另校验 kind 十字白名单、confidence
  取值、表头与列数。

口径
  - 主表：entity/landscape.tsv；分流：entity/landscape_unresolved.tsv（不回源）。
  - 十子类英文键：mountain/hill/plain/marsh/lake/river/spring/ferry/pass/gorge。
  - 纯标准库；不联网；不做本地编译；失败清单非空则 exit 1。

用法（仓库根）
  python3 data_scripts/verify-entity-landscape.py
"""
from __future__ import annotations

import os
import sys
from collections import Counter

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
BOOKS_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "books")
ENTITY_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "entity")
MAIN_TSV = os.path.join(ENTITY_DIR, "landscape.tsv")
UNRES_TSV = os.path.join(ENTITY_DIR, "landscape_unresolved.tsv")

MAIN_HEADER = ["name", "alias", "kind", "gloss", "book", "line", "region", "confidence"]
UNRES_HEADER = ["name", "kind", "reason", "books_seen"]

VALID_KINDS = [
    "mountain", "hill", "plain", "marsh", "lake",
    "river", "spring", "ferry", "pass", "gorge",
]
VALID_CONF = {"high", "medium", "low"}


def load_lines(path: str) -> list[str]:
    with open(path, encoding="utf-8") as f:
        return f.read().splitlines()


def check_main() -> tuple[list[dict], list[str], Counter]:
    rows: list[dict] = []
    failures: list[str] = []
    kind_counter: Counter = Counter()
    lines = load_lines(MAIN_TSV)
    if not lines:
        failures.append("主表为空")
        return rows, failures, kind_counter

    header = [c.strip() for c in lines[0].lstrip("#").split("\t")]
    if header != MAIN_HEADER:
        failures.append(f"表头不符：{header} != {MAIN_HEADER}")

    cache: dict[str, list[str]] = {}
    for idx, raw in enumerate(lines[1:], start=2):
        if not raw.strip():
            continue
        cols = raw.split("\t")
        if len(cols) != len(MAIN_HEADER):
            failures.append(f"第{idx}行列数={len(cols)}（应{len(MAIN_HEADER)}）：{raw}")
            continue
        rec = dict(zip(MAIN_HEADER, cols))
        name, kind, gloss, book, line_s, confidence = (
            rec["name"], rec["kind"], rec["gloss"], rec["book"], rec["line"], rec["confidence"],
        )
        if kind not in VALID_KINDS:
            failures.append(f"第{idx}行 kind 非法：{kind}（{name}）")
        if confidence not in VALID_CONF:
            failures.append(f"第{idx}行 confidence 非法：{confidence}（{name}）")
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
        if gloss not in source_line:
            failures.append(
                f"第{idx}行回源失败：{book}:{line_no} 不含训释「{gloss}」（{name}）"
            )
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
        failures.append(f"分流表头不符：{header} != {UNRES_HEADER}")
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
    print("十类分布：")
    for kind in VALID_KINDS:
        print(f"  {kind}: {kind_counter.get(kind, 0)}")
    extra = sorted(set(kind_counter) - set(VALID_KINDS))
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
