#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""人物官历表回源 / 契约校验（只读、纯标准库、可复跑）。

校验口径：
  ① 主表 person_office.tsv：8 列齐全；act ∈ 十三值；confidence ∈ high/medium/low；
     book 底本存在、line 落在文件行数内；excerpt 为原行逐字子串且 ≤60 字；
     person 可归一到 person.txt / person_alias.txt；office 命中 entity/office.tsv；
     year 留空或为整数（公元前为负）。
  ② 聚合表 office_holders.tsv：4 列；holder_count 与去重持有人数一致；
     holders 去重排序前 20；book_samples ≤3。
  ③ 未解账 person_office_unresolved.tsv：reason ∈ 五类细分；禁止「待人工」；
     锚点可解析（book 存在且 line 不越界）；锚点不可解析时 line 必须为 0；
     excerpt 仍须为可回源行的逐字子串。

只读约束：不回写任何数据文件；不联网；不跑编译。

用法（仓库根）：
  python3 data_scripts/verify-person-office.py
"""
from __future__ import annotations

import os
import re
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)

REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(REPO, "app", "src", "main", "assets")
BOOKS_DIR = os.path.join(ASSETS, "books")
PEOPLE = os.path.join(ASSETS, "people")

MAIN_TSV = os.path.join(PEOPLE, "person_office.tsv")
HOLDER_TSV = os.path.join(PEOPLE, "office_holders.tsv")
UNRES_TSV = os.path.join(ASSETS, "_unresolved", "_person_office_unresolved.tsv")

import importlib.util  # noqa: E402

_spec = importlib.util.spec_from_file_location(
    "build_person_office", os.path.join(HERE, "build-person-office.py"))
_build = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(_build)
ACTS = _build.ACTS
ACT_ZUGUAN = _build.ACT_ZUGUAN
load_office = _build.load_office
load_person = _build.load_person

ACTS_ALL = set(ACTS) | {ACT_ZUGUAN}
CONFIDENCE = {"high", "medium", "low"}
REASONS = set(_build.UNRES_REASONS)  # 五类：官名不可判/人名无归属/迁转语歧义/时间缺失/锚缺失

_LINE_CACHE: dict[str, list[str] | None] = {}


def load_lines(book: str) -> list[str] | None:
    if book in _LINE_CACHE:
        return _LINE_CACHE[book]
    path = os.path.join(BOOKS_DIR, book)
    if not os.path.isfile(path):
        _LINE_CACHE[book] = None
        return None
    # 口径与生成器一致：只按 \n 切分；splitlines 会把 \v/\f/  等也算换行，造成行号错位。
    with open(path, encoding="utf-8", errors="ignore") as f:
        _LINE_CACHE[book] = f.read().split("\n")
    return _LINE_CACHE[book]


def read_rows(path: str) -> list[list[str]]:
    rows: list[list[str]] = []
    if not os.path.isfile(path):
        return rows
    with open(path, encoding="utf-8") as f:
        for raw in f:
            line = raw.rstrip("\n")
            if not line.strip() or line.lstrip().startswith("#"):
                continue
            rows.append(line.split("\t"))
    return rows


def main() -> int:
    person_surf = load_person()
    office_names = load_office()
    person_owners = set(person_surf.values()) | set(person_surf.keys())

    failures: list[str] = []
    main_rows = read_rows(MAIN_TSV)
    holder_rows = read_rows(HOLDER_TSV)
    # 未解账兼容分片：优先读 part-* 拼接，无分片再读单体占位表。
    unres_prefix = _build.OUT_UNRES[:-4]
    unres_text = _build.read_sharded(unres_prefix, _build.UNRES_HEADER)
    if not unres_text and os.path.exists(UNRES_TSV):
        unres_text = open(UNRES_TSV, encoding="utf-8").read()
    unres_rows = [ln.split("\t") for ln in unres_text.splitlines()
                  if ln.strip() and not ln.lstrip().startswith("#")]

    main_offices: set[str] = set()
    main_persons: set[str] = set()
    main_holders: dict[str, set[str]] = {}

    for ln, parts in enumerate(main_rows, start=2):
        tag = "主表行%d" % ln
        if len(parts) != 8:
            failures.append("%s：列数不为 8（%d）" % (tag, len(parts)))
            continue
        person, office, act, year, book, line_s, excerpt, conf = parts
        if not person.strip() or not act.strip():
            failures.append("%s：人/动作必填为空" % tag)
        # 卒官句式可无具体官名，office 留空不判缺；其余动作官名必填。
        if not office.strip() and act != ACT_ZUGUAN:
            failures.append("%s：官名必填为空" % tag)
        if act not in ACTS_ALL:
            failures.append("%s：act 非法「%s」" % (tag, act))
        if conf not in CONFIDENCE:
            failures.append("%s：confidence 非法「%s」" % (tag, conf))
        if year.strip():
            try:
                int(year)
            except ValueError:
                failures.append("%s：year 非整数「%s」" % (tag, year))
        if len(excerpt) > 60:
            failures.append("%s：excerpt 超 60 字（%d）" % (tag, len(excerpt)))
        if person.strip() and person.strip() not in person_owners:
            failures.append("%s：人名未对上注册表「%s」" % (tag, person))
        if office.strip() and office.strip() not in office_names:
            failures.append("%s：官职未命中 office.tsv「%s」" % (tag, office))
        # 锚点 + 摘录回源。
        try:
            line_no = int(line_s)
        except ValueError:
            failures.append("%s：line 非整数「%s」" % (tag, line_s))
            continue
        lines = load_lines(book)
        if lines is None:
            failures.append("%s：底本不存在「%s」" % (tag, book))
            continue
        if not (1 <= line_no <= len(lines)):
            failures.append("%s：行号越界 %d/%d" % (tag, line_no, len(lines)))
            continue
        if excerpt and re.sub(r"\s", "", excerpt) not in re.sub(r"\s", "", lines[line_no - 1]):
            failures.append("%s：excerpt 非该行子串「%s」" % (tag, excerpt[:30]))
        main_offices.add(office.strip())
        main_persons.add(person.strip())
        main_holders.setdefault(office.strip(), set()).add(person.strip())

    # ---- 聚合表 ----
    holder_by_office: dict[str, list[str]] = {}
    for ln, parts in enumerate(holder_rows, start=2):
        tag = "聚合行%d" % ln
        if len(parts) != 4:
            failures.append("%s：列数不为 4（%d）" % (tag, len(parts)))
            continue
        office, count_s, holders, books = parts
        if office not in main_offices:
            failures.append("%s：聚合官职不在主表「%s」" % (tag, office))
        holders_list = [h for h in holders.split("；") if h]
        expected = main_holders.get(office, set())
        try:
            count = int(count_s)
        except ValueError:
            failures.append("%s：holder_count 非整数「%s」" % (tag, count_s))
            continue
        if count != len(expected):
            failures.append("%s：holder_count %d 与主表去重人数 %d 不一致"
                            % (tag, count, len(expected)))
        if holders_list != sorted(expected)[:20]:
            failures.append("%s：holders 与主表前 20 人不一致" % tag)
        if len(holders_list) > 20:
            failures.append("%s：holders 超 20 人" % tag)
        if len([b for b in books.split("；") if b]) > 3:
            failures.append("%s：book_samples 超三处" % tag)
        holder_by_office.setdefault(office, holders_list)

    # 聚合覆盖度核对：主表每个官职都应有聚合行。
    for off in main_offices:
        if off not in holder_by_office:
            failures.append("聚合表缺官职「%s」" % off)

    # ---- 未解账 ----
    for ln, parts in enumerate(unres_rows, start=2):
        tag = "未解行%d" % ln
        if len(parts) != 8:
            failures.append("%s：列数不为 8（%d）" % (tag, len(parts)))
            continue
        person, office, act, year, book, line_s, reason, excerpt = parts
        if reason not in REASONS:
            failures.append("%s：reason 非法「%s」" % (tag, reason))
        if any("待人工" in c for c in parts):
            failures.append("%s：出现禁用标记「待人工」" % tag)
        try:
            line_no = int(line_s)
        except ValueError:
            failures.append("%s：line 非整数「%s」" % (tag, line_s))
            continue
        lines = load_lines(book)
        if lines is None or not (1 <= line_no <= len(lines)):
            # 锚点不可解析：line 必须为 0。
            if line_no != 0:
                failures.append("%s：锚点不可解析但 line≠0（%d）" % (tag, line_no))
            continue
        if excerpt and re.sub(r"\s", "", excerpt) not in re.sub(r"\s", "", lines[line_no - 1]):
            failures.append("%s：excerpt 非该行子串「%s」" % (tag, excerpt[:30]))

    print("== 人物官历表回源校验 ==")
    print("主表条数：%d；覆盖官职：%d；聚合行：%d；未解账：%d"
          % (len(main_rows), len(main_offices), len(holder_rows), len(unres_rows)))

    if failures:
        print("\n失败清单（%d 条）:" % len(failures))
        for fmsg in failures[:30]:
            print("  - " + fmsg)
        print("\n结果: 失败")
        print("PERSON-OFFICE-VERIFY: FAIL（失败 %d）" % len(failures))
        return 1

    print("\n结果: 全部回源成功，失败 0 条")
    print("PERSON-OFFICE-VERIFY: PASS（主表 %d / 官职 %d / 聚合 %d / 未解 %d / 回源失败 0）"
          % (len(main_rows), len(main_offices), len(holder_rows), len(unres_rows)))
    return 0


if __name__ == "__main__":
    sys.exit(main())
