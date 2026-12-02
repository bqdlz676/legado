#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""people 域未解台账登记脚本（幂等、离线、纯标准库，不联网、不编译、不跑 git）。

职责：
- 读三张 people 源表（原始证据，只读不改写）：
  ``people/person_l1_unresolved.tsv``、``people/person_events_unresolved.tsv``、
  ``people/person_alias_unresolved.tsv``；
- 经 ``collect-unresolved.py`` 既有适配器派生 11 列统一行，台账口径与汇总器
  严格同源，避免两套归域/解析逻辑漂移；
- 按条目 id 合并去重：同一 id 在源表多处出现时，首条为基准，缺因与备注
  去重后用全角分号合并；
- 落盘 ``app/src/main/assets/_unresolved/people.tsv``。

为什么独立成脚本：``collect-unresolved.py --apply`` 只写 ``_summary.tsv``，
不回写域 tsv（四条 map 数据单并行在飞，重写整表会抹掉它们刚追加的未解行）；
people 域台账由本脚本独占生成。

幂等保证：列序固定、行按 id 字典序、无时间戳、无随机序；同一输入两次跑出
字节一致。

用法（仓库根）：
  python3 data_scripts/build-people-unresolved-ledger.py          # 落盘
  python3 data_scripts/build-people-unresolved-ledger.py --check # 比对字节，一致才 0
"""
from __future__ import annotations

import argparse
import importlib.util
import os
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets")
UNRESOLVED_DIR = os.path.join(ASSETS_DIR, "_unresolved")
LEDGER = os.path.join(UNRESOLVED_DIR, "people.tsv")

# 源表（相对 assets）→ 适配器名；顺序即合并优先级，同 id 先到先得。
SOURCES = [
    ("people/person_l1_unresolved.tsv", "person_l1"),
    ("people/person_events_unresolved.tsv", "person_events"),
    ("people/person_alias_unresolved.tsv", "person_alias"),
]

# 同 id 多处出现时，缺因 / 备注的合并分隔符（全角分号，不撑破 TSV 列）。
JOIN_SEP = "；"

_here = os.path.dirname(os.path.abspath(__file__))
_spec = importlib.util.spec_from_file_location(
    "collect_unresolved", os.path.join(_here, "collect-unresolved.py"))
collect = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(collect)


def _merge_cell(old: str, new: str) -> str:
    """同 id 重复行：缺因 / 备注去重合并，保持源表出现顺序。"""
    old, new = (old or "").strip(), (new or "").strip()
    if not old:
        return new
    if not new or new in old.split(JOIN_SEP):
        return old
    return old + JOIN_SEP + new


def collect_ledger_rows() -> tuple[dict[str, dict], dict[str, int]]:
    """派生台账行。返回 (id→行, 各源表原始数据行数统计)。"""
    rows: dict[str, dict] = {}
    raw_counts: dict[str, int] = {}
    for rel, adapter_name in SOURCES:
        path = os.path.join(ASSETS_DIR, rel)
        adapter = collect.ADAPTERS[adapter_name]
        source_rows, skipped = collect.read_source_rows(path)
        raw_counts[rel] = len(source_rows)
        for lineno, cols in enumerate(source_rows, start=1):
            row = adapter(rel, cols, lineno)
            if row is None:  # 适配器判无效行：兜底告警口径与汇总器一致，不崩溃
                continue
            existing = rows.get(row["id"])
            if existing is None:
                rows[row["id"]] = row
                continue
            # 同 id 合并去重：基准字段保留首条，缺因 / 备注去重追加。
            existing["missingFields"] = _merge_cell(
                existing["missingFields"], row["missingFields"])
            existing["note"] = _merge_cell(existing["note"], row["note"])
    return rows, raw_counts


def render(rows: dict[str, dict]) -> str:
    """按固定列序与 id 字典序渲染台账文本（确定性输出，保证幂等）。"""
    lines = [
        "# people 域未解台账（build-people-unresolved-ledger.py 登记；"
        "统一 schema 见 README.md）",
        "\t".join(collect.COLUMNS),
    ]
    for id_ in sorted(rows):
        row = rows[id_]
        lines.append("\t".join(collect.clean(row.get(c, ""))
                               for c in collect.COLUMNS))
    return "\n".join(lines) + "\n"


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description="people 域未解台账登记")
    parser.add_argument("--check", action="store_true",
                        help="只比对磁盘字节，一致才退出 0")
    args = parser.parse_args(argv)

    rows, raw_counts = collect_ledger_rows()
    rendered = render(rows)

    raw_total = sum(raw_counts.values())
    ledger_total = len(rows)
    reduced = raw_total - ledger_total

    if args.check:
        existing = ""
        if os.path.exists(LEDGER):
            with open(LEDGER, encoding="utf-8") as f:
                existing = f.read()
        match = existing == rendered
        print(f"PEOPLE-LEDGER: {'CHECK-PASS' if match else 'CHECK-FAIL'}"
              f"（台账 {ledger_total} / 源表原始 {raw_total} / 去重减少 {reduced}）")
        for rel, n in raw_counts.items():
            print(f"  · {rel}: {n}")
        return 0 if match else 1

    os.makedirs(UNRESOLVED_DIR, exist_ok=True)
    tmp = LEDGER + ".tmp"
    with open(tmp, "w", encoding="utf-8") as f:
        f.write(rendered)
    os.replace(tmp, LEDGER)
    print(f"PEOPLE-LEDGER: APPLY（台账 {ledger_total} / 源表原始 {raw_total} / "
          f"去重减少 {reduced}）")
    for rel, n in raw_counts.items():
        print(f"  · {rel}: {n}")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
