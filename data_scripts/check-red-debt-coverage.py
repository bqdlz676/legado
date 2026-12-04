#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""残红—债号覆盖闸（red-debt-map 与当轮失败清单对账）。

为什么要有它：C 段验收口径是「编译干净 + 能跑 + 债在册能查」。前两项由云端 CI 读数
判定，第三项要求每一条残红都能在台账 / 规格债 / 保护避让清单里对上唯一债号；不能靠
人工通读 TSV 目测，必须机判。本闸把映射表（map）与任意一轮的失败清单对账，输出三类
问题：缺口（清单里有、map 里没挂债）、幽灵行（map 里列了、清单里没有）、重复挂债
（同一用例在 map 里出现多行）。

输入：
  --map       映射表 TSV，必含列「测试类#方法」「债号」；键形为 `全限定类名#方法名`。
  --failures  当轮失败清单 TSV。默认读 `class` / `method` 两列；若清单只有
              `测试类#方法` 合并列，用 --combined-col 指定。可换任意一轮复跑。

判据：
  - 清单每条在 map 中有且仅有一个非空债号 → 已挂债；
  - 缺口 = 清单中未挂债的条数（含缺失行与空债号行）；
  - 幽灵 = map 中存在、清单中不存在的键；
  - map 内同一键重复出现即判重复挂债（计入不合格，单列打印）。

末行固定格式：
  RED-DEBT-COVERAGE: PASS（红 N / 已挂债 M / 缺口 0）
  RED-DEBT-COVERAGE: FAIL（缺口 K）
退出码：PASS 为 0；FAIL（含缺口 / 幽灵 / 重复）为 1。

用法示例：
  python3 data_scripts/check-red-debt-coverage.py \
      --map work/red-debt-map.tsv \
      --failures work/wb336-scratch/r2-reds.tsv
"""
import argparse
import csv
import os
import sys


def read_tsv(path):
    with open(path, encoding="utf-8") as f:
        return list(csv.DictReader(f, delimiter="\t"))


def split_key(key):
    """兼容 `类#方法` 键；返回 (class, method)。"""
    if "#" in key:
        cls, method = key.split("#", 1)
        return cls.strip(), method.strip()
    return key.strip(), ""


def norm(cls, method):
    return f"{cls.strip()}#{method.strip()}"


def parse_args(argv):
    p = argparse.ArgumentParser(description="残红—债号覆盖对账闸")
    p.add_argument("--map", required=True, help="映射表 TSV 路径")
    p.add_argument("--failures", required=True, help="当轮失败清单 TSV 路径")
    p.add_argument("--map-id-col", default="测试类#方法", help="map 键列名")
    p.add_argument("--map-debt-col", default="债号", help="map 债号列名")
    p.add_argument("--class-col", default="class", help="清单类名列名")
    p.add_argument("--method-col", default="method", help="清单方法名列名")
    p.add_argument("--combined-col", default="", help="清单合并键列名（无 class/method 两列时用）")
    return p.parse_args(argv)


def main(argv=None):
    args = parse_args(argv)

    if not os.path.exists(args.map):
        print(f"RED-DEBT-COVERAGE: FAIL（映射表不存在：{args.map}）")
        return 1
    if not os.path.exists(args.failures):
        print(f"RED-DEBT-COVERAGE: FAIL（失败清单不存在：{args.failures}）")
        return 1

    # ---- 读 map ----
    map_rows = read_tsv(args.map)
    map_debt = {}
    duplicates = []
    for row in map_rows:
        key = (row.get(args.map_id_col) or "").strip()
        debt = (row.get(args.map_debt_col) or "").strip()
        if not key:
            continue
        if key in map_debt:
            duplicates.append(key)
            continue
        map_debt[key] = debt

    # ---- 读失败清单 ----
    failure_keys = []
    failure_set = set()
    for row in read_tsv(args.failures):
        if args.combined_col:
            key = (row.get(args.combined_col) or "").strip()
        else:
            cls = (row.get(args.class_col) or "").strip()
            method = (row.get(args.method_col) or "").strip()
            key = norm(cls, method)
        if key:
            failure_keys.append(key)
            failure_set.add(key)

    # ---- 对账 ----
    gaps = []          # 清单有、map 缺债
    for key in failure_keys:
        debt = map_debt.get(key)
        if debt is None or not debt:
            gaps.append(key)

    ghosts = sorted(set(map_debt) - failure_set)
    gap_set = set(gaps)

    print(f"失败清单条数：{len(failure_keys)}（去重 {len(failure_set)}）")
    print(f"映射表条目数：{len(map_debt)}（重复 {len(duplicates)}）")

    if gaps:
        print(f"\n缺口 {len(gap_set)} 条（清单未挂债）：")
        for key in sorted(gap_set):
            print(f"  GAP  {key}")
    if ghosts:
        print(f"\n幽灵行 {len(ghosts)} 条（map 有、清单无）：")
        for key in ghosts:
            print(f"  GHOST {key}")
    if duplicates:
        print(f"\n重复挂债 {len(duplicates)} 行：")
        for key in duplicates:
            print(f"  DUP  {key}")

    covered = len(failure_set - gap_set)
    ok = not gaps and not ghosts and not duplicates

    if ok:
        print(f"RED-DEBT-COVERAGE: PASS（红 {len(failure_set)} / 已挂债 {covered} / 缺口 0）")
        return 0
    print(f"RED-DEBT-COVERAGE: FAIL（缺口 {len(gap_set)}）")
    return 1


if __name__ == "__main__":
    sys.exit(main())
