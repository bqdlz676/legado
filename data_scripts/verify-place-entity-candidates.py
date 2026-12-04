#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · O-04「地名时空本体」候选表回源自证脚本。

为什么是这段
  place_entity_candidates.tsv 只出候选、不落产品数据；每条候选必须可回源：
  - books/<书目>:<行号>：打开 books/ 下对应 txt，取第 line 行（1-based），
    校验正名为该行子串；
  - table/<既有表相对路径>:<行号>：打开 assets 下既有表文件，校验正名
    为该行子串（既有表来源用于复用 landscape.tsv 已抽条目锚点）。
  另校验：name 非空、kind 白名单、tier 在 1–4、confidence 取值合法；
  同名同 tier 成组重复时，组内每条都必须带 conflictNote（不许静默择一）。

口径
  - 候选表：app/src/main/assets/_unresolved/_evidence/place_entity_candidates.tsv
  - kind 白名单：capital/commandery/county/mountain/pass/river/lake/region
  - tier：1 都城级 / 2 州郡级 / 3 县级 / 4 山川关隘
  - 纯标准库；不联网；不做本地编译；失败清单非空则 exit 1。

用法（仓库根）
  python3 data_scripts/verify-place-entity-candidates.py
"""
from __future__ import annotations

import os
import sys
from collections import Counter, defaultdict

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets")
BOOKS_DIR = os.path.join(ASSETS_DIR, "books")
CAND_TSV = os.path.join(
    ASSETS_DIR, "_unresolved", "_evidence", "place_entity_candidates.tsv"
)

HEADER = ["name", "alias", "kind", "tier", "dynastyScope", "source",
          "conflictNote", "confidence"]
VALID_KINDS = {
    "capital", "commandery", "county", "mountain",
    "pass", "river", "lake", "region",
}
VALID_TIERS = {1, 2, 3, 4}
VALID_CONF = {"high", "medium", "low"}


def load_lines(path: str) -> list[str]:
    with open(path, encoding="utf-8") as f:
        return f.read().splitlines()


def resolve_source(source: str) -> tuple[str, int]:
    """把 source 拆成 (文件绝对路径, 行号)；格式非法抛 ValueError。"""
    if "/" not in source or ":" not in source.rsplit("/", 1)[1]:
        raise ValueError(f"source 格式非法：{source}")
    prefix, rest = source.split("/", 1)
    rel, line_s = rest.rsplit(":", 1)
    if prefix == "books":
        return os.path.join(BOOKS_DIR, rel), int(line_s)
    if prefix == "table":
        return os.path.join(ASSETS_DIR, rel), int(line_s)
    raise ValueError(f"source 前缀非法：{prefix}（{source}）")


def main() -> int:
    failures: list[str] = []
    rows: list[dict] = []
    cache: dict[str, list[str]] = {}

    if not os.path.isfile(CAND_TSV):
        print(f"候选表不存在：{CAND_TSV}")
        return 1

    raw = load_lines(CAND_TSV)
    header_seen = False
    for idx, line in enumerate(raw, start=1):
        if line.startswith("#"):
            header_seen = True
            continue
        if not line.strip():
            continue
        cols = line.split("\t")
        if len(cols) != len(HEADER):
            failures.append(f"第{idx}行列数={len(cols)}（应{len(HEADER)}）：{line}")
            continue
        rec = dict(zip(HEADER, cols))
        rows.append(rec)

    if not header_seen:
        failures.append("缺少表头注释行")

    for rec in rows:
        name = rec["name"].strip()
        if not name:
            failures.append(f"第{idx}行 name 为空")
            continue
        if rec["kind"] not in VALID_KINDS:
            failures.append(f"{name}：kind 非法 {rec['kind']}")
        try:
            tier = int(rec["tier"])
            if tier not in VALID_TIERS:
                failures.append(f"{name}：tier 越界 {rec['tier']}")
        except ValueError:
            failures.append(f"{name}：tier 非整数 {rec['tier']}")
            tier = None
        if rec["confidence"] not in VALID_CONF:
            failures.append(f"{name}：confidence 非法 {rec['confidence']}")

        # 回源校验
        try:
            path, line_no = resolve_source(rec["source"])
        except ValueError as e:
            failures.append(f"{name}：{e}")
            continue
        if path not in cache:
            if not os.path.isfile(path):
                failures.append(f"{name}：来源文件不存在 {path}")
                cache[path] = []
            else:
                cache[path] = load_lines(path)
        book_lines = cache[path]
        if line_no < 1 or line_no > len(book_lines):
            failures.append(f"{name}：行号越界 {rec['source']}")
            continue
        if name not in book_lines[line_no - 1]:
            failures.append(
                f"{name}：回源失败 {rec['source']} 不含正名「{name}」"
            )

    # 同名同 tier 成组：组内每条都必须带 conflictNote
    groups: dict[tuple[str, int], list[dict]] = defaultdict(list)
    for rec in rows:
        try:
            tier = int(rec["tier"])
        except ValueError:
            continue
        groups[(rec["name"].strip(), tier)].append(rec)
    for (name, tier), grp in groups.items():
        if len(grp) > 1:
            for rec in grp:
                if not rec["conflictNote"].strip():
                    failures.append(
                        f"{name}（tier {tier}）同名重复但缺 conflictNote"
                    )

    tier_counter = Counter(int(r["tier"]) for r in rows if r["tier"].isdigit())
    print(f"候选总条数：{len(rows)}")
    print("tier 分布：")
    for t in sorted(VALID_TIERS):
        print(f"  tier {t}: {tier_counter.get(t, 0)}")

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
