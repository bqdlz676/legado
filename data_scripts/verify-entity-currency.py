#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""历代货币表校验闸（只读、纯标准库、可复跑、不联网）。

判据：
  ① 表头八列齐备；name / dynasty / material / unit / ratio_note / confidence
     非空；start_year / end_year 为整数纪年或 "-"；
  ② material / unit / confidence 取值在生成器白名单内；
  ③ 表内无重名；ratio_note 含钱重、当值或贯两换算说明；
  ④ 条数 ≥120（任务书目标）。

退出码：0=PASS | 1=FAIL。末行固定打印
``CURRENCY-VERIFY: PASS（N 条）``。

用法：
  python3 data_scripts/verify-entity-currency.py
"""
from __future__ import annotations

import csv
import importlib.util
import os
import sys

_HERE = os.path.dirname(os.path.abspath(__file__))
_spec = importlib.util.spec_from_file_location(
    "build_currency_table", os.path.join(_HERE, "build-currency-table.py"))
gen = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(gen)

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CURRENCY_TSV = os.path.join(ROOT, "app", "src", "main", "assets", "entity",
                           "currency.tsv")

MIN_ROWS = 120


def main() -> int:
    if not os.path.isfile(CURRENCY_TSV):
        print("CURRENCY-VERIFY: FAIL（currency.tsv 不存在）")
        return 1

    with open(CURRENCY_TSV, encoding="utf-8") as f:
        rows = list(csv.reader(f, delimiter="\t"))
    body = [r for r in rows[1:] if r and any(c.strip() for c in r)
            and not r[0].startswith("#")]

    problems: list[str] = []
    header = next((r for r in rows if r and r[0].startswith("#")), None)
    if header:
        hdr = [header[0].lstrip("# ").strip()] + [h.strip() for h in header[1:]]
        if hdr != gen.HEADER:
            problems.append(f"表头不符：{header}")

    seen: set[str] = set()
    for i, r in enumerate(body, start=2):
        if len(r) != 8:
            problems.append(f"行 {i} 列数={len(r)}（应为 8）")
            continue
        name, dynasty, start, end, material, unit, note, conf = (c.strip() for c in r)
        if not name or not dynasty or not material or not unit or not note or not conf:
            problems.append(f"行 {i} 必填列空：{name}")
        if material not in gen.MATERIALS:
            problems.append(f"行 {i} material 非法：{name} {material}")
        if unit not in gen.UNITS:
            problems.append(f"行 {i} unit 非法：{name} {unit}")
        if conf not in gen.CONFIDENCE:
            problems.append(f"行 {i} confidence 非法：{name} {conf}")
        for label, y in (("start", start), ("end", end)):
            if y != "-":
                try:
                    int(y)
                except ValueError:
                    problems.append(f"行 {i} {label} 纪年不可解析：{name} {y}")
        if name in seen:
            problems.append(f"行 {i} 重名：{name}")
        seen.add(name)
        if not any(k in note for k in ("当", "贯", "两", "铢", "重", "兑", "折",
                                       "枚", "计", "银", "钱")):
            problems.append(f"行 {i} ratio_note 缺换算说明：{name}")

    if len(body) < MIN_ROWS:
        problems.append(f"条数 {len(body)} < 目标 {MIN_ROWS}")

    for p in problems[:30]:
        print("  ✗ " + p)
    verdict = "FAIL" if problems else "PASS"
    print(f"CURRENCY-VERIFY: {verdict}（{len(body)} 条）")
    return 1 if problems else 0


if __name__ == "__main__":
    sys.exit(main())
