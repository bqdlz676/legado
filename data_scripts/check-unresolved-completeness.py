#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""未解条目完整性闸（W321 / D-16；合并时三项闸门之一，判红不只告警）。

三项主判据（对应任务书 W321）：
1. **三样齐全**：台账任一行缺 ``triedSources`` / ``nextSources`` / ``retryPolicy``
   即计入「三样缺 m」；``retryPolicy`` 枚举非法另列告警。dict.tsv 为 R4 自有
   五列格式，豁免三样检查（其契约由 R4 流水线脚本保证）。
2. **孤儿域 k**：源表（``*_unresolved.tsv``）归出的域在台账里没有对应登记，
   或台账出现预留清单之外、两边都对不上的域。预留域见 ``RESERVED_REGISTRY_ONLY``。
3. **跨表矛盾**：域级台账 tsv 与源表 ``*_unresolved.tsv`` 在条目身份上对不上——
   源表有而台账缺行、台账有而源表已无（待销账）、同 id 对象名不一致。

次级判据（沿用既有底座保护，不进末行计数）：
- 裸待考：业务数据行出现「待考」但同域台账无对应条目，判 FAIL；
- 候选积压：``SOLVED-CANDIDATE`` 超 14 天未复核记 WARN。

只读约束：不回写台账、不联网、纯标准库。

退出码：0=PASS（含 WARN） | 1=FAIL | 2=参数错

用法（仓库根）：
  python3 data_scripts/check-unresolved-completeness.py
"""
from __future__ import annotations

import argparse
import datetime
import importlib.util
import json
import os
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets")
UNRESOLVED_DIR = os.path.join(ASSETS_DIR, "_unresolved")

# 复用同目录 collect-unresolved.py 的源表适配器与台账读取口径，避免三套归域/解析逻辑漂移。
_here = os.path.dirname(os.path.abspath(__file__))
_spec = importlib.util.spec_from_file_location(
    "collect_unresolved", os.path.join(_here, "collect-unresolved.py"))
collect = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(collect)

POLICY_ENUMS = {"weekly", "on-source-change", "manual"}
STALE_DAYS = 14

# 台账侧合法的「预留域」：有台账但源表不走 *_unresolved.tsv，不算孤儿域。
# 每条注明预留理由，便于后续裁撤时逐条核对。
RESERVED_REGISTRY_ONLY = {
    "dict": "R4 字典回填流水线自有五列格式，源表在流水线内",
    "allusion": "铁律前遗留典故由 allusion.txt 待考行登记，不走源表；另含人工交叉回填积压",
    "books": "公版原文预留空表头，当前无未解条目",
    # 党史规格 1921—2021 百年时间轴缺口年台账：条目由规格年差分析逐 年 登记，
    # 被补对象是 events.json 主表本身，没有独立的 *_unresolved.tsv 源表，故预留对账豁免。
    "cpc": "党史规格 1921—2021 时间轴缺口年台账；缺口由规格年差分析登记，无独立 *_unresolved.tsv 源表",
}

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
        if len(parts) > 1 and parts[1] == "world":
            return "world"
        return "place"
    if head == "entity":
        return "entity"
    if head == "astro":
        return "astro"
    if head == "reading":
        return "reading"
    if head == "topics":
        if len(parts) > 1 and parts[1] == "cpc":
            return "campaign"
        if len(parts) > 1 and parts[1] == "marx":
            return "marx"
    if rel == "allusion.txt":
        return "allusion"
    if rel in ("char_dict.txt", "st.txt", "ts.txt") or head == "dict":
        return "dict"
    return ""


def check_elements(rows_by_domain: dict[str, dict[str, dict]]) -> tuple[list[str], int, list[str]]:
    """判据①：三样缺失。返回 (缺要素定位清单, 缺要素行数 m, 策略非法清单)。"""
    problems: list[str] = []
    policy_bad: list[str] = []
    missing_rows = 0
    for domain, rows in rows_by_domain.items():
        if domain == "dict":
            continue  # R4 自有契约，三样由其脚本保证
        for id_, row in rows.items():
            missing = [name for name in ("triedSources", "nextSources", "retryPolicy")
                       if not row.get(name, "").strip()]
            if missing:
                missing_rows += 1
                problems.append(f"{domain}/{id_}：缺要素（{'、'.join(missing)}）")
                continue
            enum = row["retryPolicy"].split(":", 1)[0].strip()
            if enum not in POLICY_ENUMS:
                policy_bad.append(f"{domain}/{id_}：retryPolicy 枚举非法（{enum}）")
    return problems, missing_rows, policy_bad


def find_orphan_domains(registry: dict[str, dict[str, dict]],
                        derived: dict[str, dict[str, dict]]) -> tuple[list[str], list[str]]:
    """判据②：孤儿域。返回 (孤儿域清单, 说明清单)。

    - 源表归出、台账零登记的域 → 源侧孤儿；
    - 台账有域、不在预留清单、源表也推不出的域 → 台账侧孤儿。
    """
    notes: list[str] = []
    orphans: list[str] = []
    source_domains = {d for d, rows in derived.items() if rows}
    # 台账侧只认有行的域；空表头预留域不在此列（books 由预留清单豁免）。
    registry_domains = {d for d, rows in registry.items() if rows}
    for dom in sorted(source_domains - registry_domains):
        orphans.append(dom)
        notes.append(f"孤儿域 {dom}：源表已登记，台账无对应域 tsv")
    for dom in sorted(registry_domains - source_domains - set(RESERVED_REGISTRY_ONLY)):
        orphans.append(dom)
        notes.append(f"孤儿域 {dom}：台账有域，源表推不出且不在预留清单")
    return orphans, notes


def verify_aux(registry: dict[str, dict[str, dict]]) -> list[str]:
    """aux 辅助块隔离与账实核对。

    为什么单列判据：aux 是下划线（或点）命名的留痕 / 派生视图 / 状态 / 证据文件，
    不属于待办域；若被当成域登记，孤儿域闸会误判成台账侧孤儿，totals.rows 也会虚高。
    核对三条：① aux 路径与 domains 无交集；② aux 登记的 rows/bytes/sha256 与实盘
    一致；③ totals.auxRows 等于 aux 条目行数合计（域行数 + aux 行数可在 index 自证）。
    """
    problems: list[str] = []
    try:
        with open(collect.INDEX_FILE, encoding="utf-8") as f:
            idx = json.load(f)
    except (ValueError, OSError):
        return problems  # index 缺失：纯旧骨架，本判据不参与
    aux = idx.get("aux") or []
    registry_doms = set(registry)
    aux_rows = 0
    for entry in aux:
        rel = entry.get("path", "")
        base = os.path.splitext(os.path.basename(rel.rstrip("/")))[0]
        if base in registry_doms:
            problems.append(f"aux/{rel}：同时出现在域台账登记，aux/domain 隔离被破坏")
        full = os.path.join(collect.UNRESOLVED_DIR, rel)
        if not os.path.exists(full):
            problems.append(f"aux/{rel}：已登记但实盘缺失")
            continue
        rows, total_bytes, sha = collect._aux_metrics(rel)
        aux_rows += rows
        if rows != entry.get("rows"):
            problems.append(f"aux/{rel}：行数不符（登记 {entry.get('rows')} / 实盘 {rows}）")
        if total_bytes != entry.get("bytes"):
            problems.append(f"aux/{rel}：字节数不符（登记 {entry.get('bytes')} / 实盘 {total_bytes}）")
        if sha != entry.get("sha256"):
            problems.append(f"aux/{rel}：sha256 不符（登记 "
                            f"{str(entry.get('sha256'))[:12]}… / 实盘 {str(sha)[:12]}…）")
    totals = idx.get("totals") or {}
    if totals.get("auxRows") is not None and totals["auxRows"] != aux_rows:
        problems.append(f"totals.auxRows 不符（登记 {totals['auxRows']} / aux 合计 {aux_rows}）")
    return problems


def check_cross_table(registry: dict[str, dict[str, dict]],
                      derived: dict[str, dict[str, dict]]) -> list[str]:
    """判据③：域级台账 tsv 与源表 *_unresolved.tsv 互相矛盾。"""
    problems: list[str] = []
    all_doms = sorted(set(registry) | set(derived))
    for dom in all_doms:
        old, new = registry.get(dom, {}), derived.get(dom, {})
        for id_, row in new.items():
            if id_ not in old:
                problems.append(f"{dom}/{id_}：源表有登记，台账缺行")
                continue
            old_subj = collect.clean(old[id_].get("subject", ""))
            new_subj = collect.clean(row.get("subject", ""))
            if old_subj and new_subj and old_subj != new_subj:
                problems.append(f"{dom}/{id_}：对象名不一致（台账「{old_subj}」/ 源表「{new_subj}」）")
        if dom in RESERVED_REGISTRY_ONLY:
            continue  # 预留域（dict/allusion/books）不做销账对账
        for id_ in old:
            if id_ not in new:
                problems.append(f"{dom}/{id_}：台账有行，源表已无（待销账）")
    return problems


def scan_bare_daikao(match: dict[str, set[str]]) -> tuple[list[str], int]:
    """次级判据：裸待考扫描。返回 (定位清单, legacy 豁免计数)。"""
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
    """次级判据：候选积压超 14 天 WARN。"""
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


def build_match(registry: dict[str, dict[str, dict]]) -> dict[str, set[str]]:
    match: dict[str, set[str]] = {}
    for dom, rows in registry.items():
        match[dom] = {row["id"] for row in rows.values()}
        match[dom].update(row.get("subject", "") for row in rows.values())
    return match


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description="未解条目完整性闸")
    parser.parse_args(argv)

    registry = collect.load_existing_registry()
    derived, _unmapped, _skipped, _scanned = collect.collect_from_sources(None)
    collect.collect_legacy_allusion(derived)

    element_problems, missing_rows, policy_bad = check_elements(registry)
    orphans, orphan_notes = find_orphan_domains(registry, derived)
    aux_problems = verify_aux(registry)
    cross_problems = check_cross_table(registry, derived)
    bare, legacy_count = scan_bare_daikao(build_match(registry))
    warns = check_stale(registry)
    # 分片域自检：分片行数合计 == index 总行数；每片 sha256/bytes 与登记一致。
    shard_problems = collect.verify_shards()

    total_entries = sum(len(v) for v in registry.values())

    for w in warns:
        print("  ⚠ " + w)
    for p in element_problems[:20]:
        print("  ✗ " + p)
    for p in policy_bad[:20]:
        print("  ✗ " + p)
    for o in orphan_notes[:20]:
        print("  ✗ " + o)
    for p in aux_problems[:20]:
        print("  ✗ aux " + p)
    for c in cross_problems[:20]:
        print("  ✗ " + c)
    for b in bare[:20]:
        print("  ✗ 裸待考 " + b)
    for s in shard_problems[:20]:
        print("  ✗ 分片校验 " + s)

    failed = bool(element_problems or orphans or aux_problems
                   or cross_problems or bare or shard_problems)
    if legacy_count:
        print(f"  · legacy 在飞流水线待考字头：{legacy_count}（不判红，随 R4 回填销账）")

    verdict = "FAIL" if failed else "PASS"
    print(f"UNRESOLVED-COMPLETENESS: {verdict}（条目 {total_entries} / "
          f"三样缺 {missing_rows} / 孤儿域 {len(orphans)}）")
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
