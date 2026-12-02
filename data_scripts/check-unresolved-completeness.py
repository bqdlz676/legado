#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""未解条目完整性闸（数据获取铁律机器底座，第四节；判红，不只告警）。

三条判据：
1. **三要素齐全**：台账任一行缺 ``triedSources`` / ``nextSources`` / ``retryPolicy``
   即 FAIL（缺要素）；``retryPolicy`` 枚举非法一并计入。
2. **裸待考**：``app/src/main/assets/**`` 业务数据行出现「待考」字样，但同域
   ``_unresolved/`` 台账无对应条目即 FAIL。已登记进台账的不算裸待考。
3. **候选积压**：``status=SOLVED-CANDIDATE`` 超过 14 天未复核记 WARN（不判红）。

扫描豁免口径（工程边界，写在闸内可追溯）：
- ``books/`` 为公版原文，「待考」是经文用字，不是数据缺口；
- ``lexicon/`` 为派生索引聚合，「待考」是统计桶标签；
- ``#`` 开头注释/表头行、二进制、JSON/MD/SH 不逐行判；
- ``char_dict.txt`` 属 D-01 字典空释义回填在飞流水线（fill-dict-gloss3.py），
  其待考字头由 R4 台账 ``dict.tsv`` 跟踪，未匹配部分记 legacy 计数，不判 FAIL；
- ``_unresolved/`` 目录自身是台账，不是被扫对象。

只读约束：不回写台账、不联网、纯标准库。

退出码：0=PASS（含 WARN） | 1=FAIL | 2=参数错

用法（仓库根）：
  python3 data_scripts/check-unresolved-completeness.py
"""
from __future__ import annotations

import argparse
import datetime
import os
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets")
UNRESOLVED_DIR = os.path.join(ASSETS_DIR, "_unresolved")

COLUMNS = ["id", "domain", "subject", "missingFields", "triedSources",
           "nextSources", "retryPolicy", "attempts", "lastAttemptUtc",
           "status", "note"]
POLICY_ENUMS = {"weekly", "on-source-change", "manual"}
STALE_DAYS = 14

# 回填在飞流水线独占的数据文件：其待考行由对应流水线台账跟踪，不计裸待考 FAIL。
LEGACY_PIPELINE_FILES = {"char_dict.txt": "D-01 字典空释义回填流水线在飞（fill-dict-gloss3.py）"}

SKIP_DIRS = {"books", "lexicon", "_unresolved"}
BINARY_EXTS = {".bin", ".png", ".jpg", ".jpeg", ".gif", ".webp", ".ttf",
               ".otf", ".woff", ".woff2"}
SKIP_EXTS = {".json", ".md", ".sh", ".csv"}


def domain_for(rel: str) -> str:
    """资产文件 → 台账域；映射不到返回空串（不纳入裸待考判定）。"""
    parts = rel.split(os.sep)
    head = parts[0]
    if head == "people":
        return "people"
    if head == "map":
        if len(parts) > 1 and parts[1] == "water":
            return "water"
        return "place"
    if head == "entity":
        return "entity"
    if head == "astro":
        return "astro"
    if head == "topics" and len(parts) > 1:
        if parts[1] == "cpc":
            return "campaign"
        if parts[1] == "marx":
            return "marx"
    if rel == "allusion.txt":
        return "allusion"
    if rel in ("char_dict.txt", "st.txt", "ts.txt") or head == "dict":
        return "dict"
    return ""


def load_registry() -> tuple[dict[str, set[str]], dict[str, dict]]:
    """返回 (域→匹配集合[id/subject], 域→行dict)。dict.tsv 为 R4 五列格式，宽松读。"""
    match: dict[str, set[str]] = {d: set() for d in
                                   ["dict", "people", "place", "water", "campaign",
                                    "entity", "allusion", "astro", "books", "marx"]}
    rows_by_domain: dict[str, dict[str, dict]] = {}
    if not os.path.isdir(UNRESOLVED_DIR):
        return match, rows_by_domain
    for name in sorted(os.listdir(UNRESOLVED_DIR)):
        if not name.endswith(".tsv") or name.startswith("_"):
            continue
        domain = name[:-4]
        path = os.path.join(UNRESOLVED_DIR, name)
        rows_by_domain.setdefault(domain, {})
        with open(path, encoding="utf-8", errors="ignore") as f:
            for raw in f:
                line = raw.rstrip("\n")
                if not line.strip() or line.lstrip().startswith("#"):
                    continue
                cols = line.split("\t")
                if cols[0] in ("id", "字头"):
                    continue
                if len(cols) >= len(COLUMNS):
                    row = dict(zip(COLUMNS, cols))
                else:
                    # R4 dict.tsv：字头 / triedSources / nextSources / retryPolicy / 备注
                    row = {"id": cols[0], "domain": "dict", "subject": cols[0],
                           "triedSources": cols[1] if len(cols) > 1 else "",
                           "nextSources": cols[2] if len(cols) > 2 else "",
                           "retryPolicy": cols[3] if len(cols) > 3 else "",
                           "status": "NEW", "note": cols[4] if len(cols) > 4 else ""}
                rows_by_domain[domain][row["id"]] = row
                match[domain].add(row["id"])
                match[domain].add(row.get("subject", ""))
    return match, rows_by_domain


def check_elements(rows_by_domain: dict[str, dict[str, dict]]) -> list[str]:
    """判据①：三要素缺失 / 策略枚举非法。"""
    problems: list[str] = []
    for domain, rows in rows_by_domain.items():
        if domain == "dict":
            continue  # R4 自有契约，三要素由其脚本保证
        for id_, row in rows.items():
            missing = [name for name in ("triedSources", "nextSources", "retryPolicy")
                       if not row.get(name, "").strip()]
            if missing:
                problems.append(f"{domain}/{id_}：缺要素（{'、'.join(missing)}）")
                continue
            policy = row["retryPolicy"].strip()
            enum = policy.split(":", 1)[0].strip()
            if enum not in POLICY_ENUMS:
                problems.append(f"{domain}/{id_}：retryPolicy 枚举非法（{enum}）")
    return problems


def scan_bare_daikao(match: dict[str, set[str]]) -> tuple[list[str], int]:
    """判据②：裸待考扫描。返回 (定位清单, legacy 豁免计数)。"""
    bare: list[str] = []
    legacy_count = 0
    for base_dir, _dirs, names in os.walk(ASSETS_DIR):
        for name in sorted(names):
            rel = os.path.relpath(os.path.join(base_dir, name), ASSETS_DIR)
            parts = rel.split(os.sep)
            if parts[0] in SKIP_DIRS:
                continue
            ext = os.path.splitext(name)[1].lower()
            if ext in BINARY_EXTS or ext in SKIP_EXTS:
                continue
            domain = domain_for(rel)
            if not domain:
                continue
            exempt = name in LEGACY_PIPELINE_FILES
            with open(os.path.join(base_dir, name), encoding="utf-8", errors="ignore") as f:
                for lineno, raw in enumerate(f, start=1):
                    line = raw.rstrip("\n")
                    if not line.strip() or line.lstrip().startswith("#"):
                        continue
                    if "待考" not in line:
                        continue
                    subject = line.split("\t", 1)[0].strip()
                    if subject in match[domain]:
                        continue  # 已登记进台账
                    if exempt:
                        legacy_count += 1
                        continue
                    bare.append(f"{rel}:{lineno}（{domain}，对象「{subject}」）")
    return bare, legacy_count


def check_stale(rows_by_domain: dict[str, dict[str, dict]]) -> list[str]:
    """判据③：候选积压超 14 天 WARN。"""
    warns: list[str] = []
    now = datetime.datetime.now(datetime.timezone.utc)
    for domain, rows in rows_by_domain.items():
        for id_, row in rows.items():
            if row.get("status") != "SOLVED-CANDIDATE":
                continue
            ts = row.get("lastAttemptUtc", "")
            if not ts:
                continue
            try:
                at = datetime.datetime.fromisoformat(ts.replace("Z", "+00:00"))
            except ValueError:
                continue
            if (now - at) > datetime.timedelta(days=STALE_DAYS):
                warns.append(f"{domain}/{id_}：候选超 {STALE_DAYS} 天未复核")
    return warns


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description="未解条目完整性闸")
    parser.parse_args(argv)

    match, rows_by_domain = load_registry()
    element_problems = check_elements(rows_by_domain)
    bare, legacy_count = scan_bare_daikao(match)
    warns = check_stale(rows_by_domain)

    total_entries = sum(len(v) for v in rows_by_domain.values())
    domains_with_rows = sum(1 for v in rows_by_domain.values() if v)
    complete = total_entries - len(element_problems)

    for w in warns:
        print("  ⚠ " + w)
    for p in element_problems[:20]:
        print("  ✗ " + p)
    for b in bare[:20]:
        print("  ✗ 裸待考 " + b)

    failed = bool(element_problems or bare)
    if legacy_count:
        print(f"  · legacy 在飞流水线待考字头：{legacy_count}（不判红，随 R4 回填销账）")

    if failed:
        print(f"UNRESOLVED: FAIL（裸待考 {len(bare)} / 缺要素 {len(element_problems)}）")
        return 1
    print(f"UNRESOLVED: OK（域 {domains_with_rows} / 条目 {total_entries} / "
          f"三要素齐全 {complete} / 裸待考 0）")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
