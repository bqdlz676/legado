#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""度量衡表回算校验闸（只读、纯标准库、可复跑、不联网）。

判据：
  ① 表头七列齐备；name / value_in_base / base_unit / note / confidence 非空；
  ② kind ∈ length/area/volume/weight/time；base_unit 与 kind 对应（m/m²/L/g/s）；
  ③ confidence ∈ high/medium/low；value_in_base 为正数有限值；
  ④ 可复算：从生成器内置基准常量（出土实测/文献推定出处见 note）独立重算
     寸/丈/步/里、顷、斗/斛/石、铢/两/钧/石、特殊银衡、时间单位，
     与表内 value_in_base 比对，相对误差 >1e-6 即 FAIL；
  ⑤ note 必须写明进率或实测出处（非空且含数字或「推定」「实测」字样）。

退出码：0=PASS | 1=FAIL。末行固定打印
``MEASURE-VERIFY: PASS（N 条 / 复算一致 N）``。

用法：
  python3 data_scripts/verify-entity-measure.py
"""
from __future__ import annotations

import csv
import importlib.util
import math
import os
import sys

_HERE = os.path.dirname(os.path.abspath(__file__))
_spec = importlib.util.spec_from_file_location(
    "build_measure_table", os.path.join(_HERE, "build-measure-table.py"))
gen = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(gen)

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
MEASURE_TSV = os.path.join(ROOT, "app", "src", "main", "assets", "entity",
                           "measure.tsv")

BASE_UNIT = {"length": "m", "area": "m²", "volume": "L", "weight": "g",
             "time": "s"}
KINDS = set(BASE_UNIT) | {"currency"}
CONF = {"high", "medium", "low"}
TOL = 1e-6


def expected_rows() -> dict[tuple[str, str], float]:
    """从基准常量独立重算全表期望值，键=(kind, name)。"""
    exp: dict[tuple[str, str], float] = {}

    for dynasty, chi, _cite, _conf, step_chis, li_chis in gen.LENGTH_BASES:
        for unit, val in (
            ("寸", chi / 10), ("尺", chi), ("丈", 10 * chi),
            ("步", step_chis * chi), ("里", li_chis * chi),
        ):
            exp[("length", f"{unit}（{dynasty}）")] = val

    for dynasty, mu, _cite, _conf in gen.AREA_BASES:
        exp[("area", f"亩（{dynasty}）")] = mu
        exp[("area", f"顷（{dynasty}）")] = mu * 100

    for dynasty, sheng, _cite, _conf, hu_dou in gen.VOLUME_BASES:
        dou = 10 * sheng
        exp[("volume", f"升（{dynasty}）")] = sheng
        exp[("volume", f"斗（{dynasty}）")] = dou
        exp[("volume", f"斛（{dynasty}）")] = hu_dou * dou
        exp[("volume", f"石（{dynasty}）")] = 10 * dou

    for dynasty, jin, _cite, _conf in gen.WEIGHT_BASES:
        liang = jin / 16
        exp[("weight", f"铢（{dynasty}）")] = liang / 24
        exp[("weight", f"两（{dynasty}）")] = liang
        exp[("weight", f"斤（{dynasty}）")] = jin
        exp[("weight", f"钧（{dynasty}）")] = 30 * jin
        exp[("weight", f"衡石（{dynasty}）")] = 120 * jin

    for name, _dynasty, val, _cite, _conf in gen.SPECIAL_WEIGHT:
        exp[("weight", name)] = val

    for name, _dynasty, val, _cite, _conf in gen.TIME_UNITS:
        exp[("time", name)] = val

    return exp


def main() -> int:
    if not os.path.isfile(MEASURE_TSV):
        print("MEASURE-VERIFY: FAIL（measure.tsv 不存在）")
        return 1

    with open(MEASURE_TSV, encoding="utf-8") as f:
        rows = list(csv.reader(f, delimiter="\t"))
    body = [r for r in rows[1:] if r and any(c.strip() for c in r)
            and not r[0].startswith("#")]

    problems: list[str] = []
    exp = expected_rows()
    matched = 0

    if rows and rows[0] and not rows[0][0].startswith("#"):
        problems.append("缺注释表头行")
    header = next((r for r in rows if r and r[0].startswith("#")), None)
    if header:
        hdr = [header[0].lstrip("# ").strip()] + [h.strip() for h in header[1:]]
        if hdr != gen.HEADER:
            problems.append(f"表头不符：{header}")

    for i, r in enumerate(body, start=2):
        if len(r) != 7:
            problems.append(f"行 {i} 列数={len(r)}（应为 7）")
            continue
        name, kind, dynasty, val, base, note, conf = (c.strip() for c in r)
        if not name or not val or not base or not note or not conf:
            problems.append(f"行 {i} 必填列空：{name}")
        if kind not in KINDS:
            problems.append(f"行 {i} kind 非法：{kind}")
        elif BASE_UNIT.get(kind) and base != BASE_UNIT[kind]:
            problems.append(f"行 {i} base_unit 不符：{name} {base}")
        if conf not in CONF:
            problems.append(f"行 {i} confidence 非法：{conf}")
        try:
            v = float(val)
            if not math.isfinite(v) or v <= 0:
                problems.append(f"行 {i} 数值非正有限：{name} {val}")
        except ValueError:
            problems.append(f"行 {i} 数值不可解析：{name} {val}")
            continue
        if not (any(ch.isdigit() for ch in note) or "推定" in note or "实测" in note):
            problems.append(f"行 {i} note 缺出处/进率：{name}")
        key = (kind, name)
        if key in exp:
            target = exp[key]
            if abs(v - target) <= TOL * max(1.0, abs(target)):
                matched += 1
            else:
                problems.append(f"行 {i} 复算不符：{name} 表 {v} / 应 {target:.6f}")
        else:
            problems.append(f"行 {i} 不在基准常量表内：{name}")

    # 反向：基准常量有、表内缺行。
    present = {(r[1].strip(), r[0].strip()) for r in body if len(r) == 7}
    missing = [k for k in exp if k not in present]
    for k in missing[:20]:
        problems.append(f"表内缺行：{k[1]}")

    for p in problems[:30]:
        print("  ✗ " + p)
    failed = bool(problems)
    verdict = "FAIL" if failed else "PASS"
    print(f"MEASURE-VERIFY: {verdict}（{len(body)} 条 / 复算一致 {matched}）")
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
