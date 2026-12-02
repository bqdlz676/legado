#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""O-08 名物种子落盘一致性校验（只读、纯标准库、可复跑）。

为什么需要它：种子当前是「Kotlin 内存表 + assets/artifact/seed/*.json」双轨并存，
本脚本机械比对两侧，防止改了一侧漏改另一侧。四项全绿才算过：
  ① 条数一致：每类 Kotlin 侧条目数 == JSON 侧 count / entries 条数；
  ② id 一致：每类两侧 id 集合相同，列出缺漏 / 多出 id；
  ③ 无重复：类内与全局均不允许重复 id（Kotlin 侧与 JSON 侧各查一遍）；
  ④ source 全非空：每条 source 去空白后不为空串（对应 schema 硬约束 source 非空）。

边界口径：
  - person / place 为 EXISTING_SLOT，Kotlin 内存表本就不登记条目，两侧 0 条即一致；
    JSON 文件以 delegatedTo 指向 D2 / D3 原库，脚本不把 delegatedTo 算作条目。
  - 本脚本只读 Kotlin 与 assets 下 JSON，不跑 gradle / javac / kotlinc，不写仓库。

用法：
  python3 data_scripts/verify-artifact-seed.py
退出码：四项全绿 0；任一不绿 1。
"""
import json
import os
import re
import sys
from collections import Counter, defaultdict

REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
KT_PATH = os.path.join(
    REPO, "app/src/main/java/io/legado/app/help/artifact/seed/ArtifactSeedTable.kt"
)
SEED_DIR = os.path.join(REPO, "app/src/main/assets/artifact/seed")

# 18 类顺序对齐 ArtifactRegistry.kt 的 REGISTRATIONS 名单。
CATEGORIES = [
    "person", "place", "plant", "animal", "medicine", "sword", "horse",
    "temple", "daoist", "tower", "instrument", "vessel", "astronomy",
    "wine", "dish", "textile", "landscape", "deity",
]

ENTRY_RE = re.compile(r"ArtifactEntry\(")
CAT_RE = re.compile(r'^\s*"(\w+)"\s+to\s+listOf\(', re.M)
FIELD_RE = {
    "id": re.compile(r'\bid\s*=\s*"([^"]*)"'),
    "name": re.compile(r'\bname\s*=\s*"([^"]*)"'),
    "source": re.compile(r'\bsource\s*=\s*"([^"]*)"'),
}


def parse_kotlin():
    """解析内存表，返回 {category: [ {id,name,source}, ... ]}。"""
    text = open(KT_PATH, encoding="utf-8").read()
    mo = re.search(r"val entries:.*?=\s*mapOf\(", text, re.S)
    if not mo:
        raise SystemExit("未定位 entries mapOf 起点，Kotlin 源可能已改结构")
    depth, i = 1, mo.end()
    while depth:
        if text[i] == "(":
            depth += 1
        elif text[i] == ")":
            depth -= 1
        i += 1
    body = text[mo.end():i - 1]

    marks = list(CAT_RE.finditer(body))
    result = {}
    for idx, mark in enumerate(marks):
        cid = mark.group(1)
        end = marks[idx + 1].start() if idx + 1 < len(marks) else len(body)
        block = body[mark.end():end]
        entries = []
        for em in ENTRY_RE.finditer(block):
            j = em.end()
            d = 1
            while d:
                if block[j] == "(":
                    d += 1
                elif block[j] == ")":
                    d -= 1
                j += 1
            piece = block[em.start():j]
            rec = {}
            for key, rx in FIELD_RE.items():
                fm = rx.search(piece)
                rec[key] = fm.group(1) if fm else ""
            entries.append(rec)
        result[cid] = entries
    return result


def parse_json(cid):
    """读取一类 JSON，返回 (count 字段值, entries 列表)；文件缺失返回 (None, None)。"""
    path = os.path.join(SEED_DIR, f"{cid}.json")
    if not os.path.exists(path):
        return None, None
    doc = json.load(open(path, encoding="utf-8"))
    return doc.get("count"), doc.get("entries", [])


def duplicates(ids):
    return [k for k, v in Counter(ids).items() if v > 1]


def main():
    kotlin = parse_kotlin()
    failures = []
    all_kotlin_ids, all_json_ids = [], []
    rows = []

    for cid in CATEGORIES:
        k_entries = kotlin.get(cid, [])
        k_ids = [e["id"] for e in k_entries]
        count, j_entries = parse_json(cid)

        if j_entries is None:
            rows.append(f"{cid}: JSON 文件缺失（Kotlin {len(k_entries)} 条）")
            failures.append(f"{cid} 缺 JSON 文件")
            continue

        j_ids = [e.get("id", "") for e in j_entries]
        all_kotlin_ids.extend(k_ids)
        all_json_ids.extend(j_ids)

        missing_in_json = sorted(set(k_ids) - set(j_ids))
        extra_in_json = sorted(set(j_ids) - set(k_ids))
        dup_k = duplicates(k_ids)
        dup_j = duplicates(j_ids)
        empty_source_j = [e.get("id", "?") for e in j_entries if not str(e.get("source", "")).strip()]
        empty_source_k = [e["id"] for e in k_entries if not e["source"].strip()]

        ok_count = len(k_ids) == len(j_entries) == count
        ok_set = not missing_in_json and not extra_in_json
        ok_dup = not dup_k and not dup_j
        ok_source = not empty_source_j and not empty_source_k

        rows.append(
            f"{cid}: Kotlin={len(k_ids)} JSON={len(j_entries)} count字段={count} "
            f"条数={'OK' if ok_count else 'X'} id集合={'OK' if ok_set else 'X'} "
            f"重复={'无' if ok_dup else '有'} source={'全非空' if ok_source else '有空'}"
        )
        if missing_in_json:
            rows.append(f"  缺漏（Kotlin 有 / JSON 无）: {missing_in_json}")
        if extra_in_json:
            rows.append(f"  多出（JSON 有 / Kotlin 无）: {extra_in_json}")
        if dup_k:
            rows.append(f"  Kotlin 重复 id: {dup_k}")
        if dup_j:
            rows.append(f"  JSON 重复 id: {dup_j}")
        if empty_source_j:
            rows.append(f"  JSON source 为空: {empty_source_j}")
        if empty_source_k:
            rows.append(f"  Kotlin source 为空: {empty_source_k}")

        if not ok_count:
            failures.append(f"{cid} 条数不一致")
        if not ok_set:
            failures.append(f"{cid} id 集合不一致")
        if not ok_dup:
            failures.append(f"{cid} 存在重复 id")
        if not ok_source:
            failures.append(f"{cid} source 存在空值")

    # 全局重复检查（跨类）。
    global_dup_k = duplicates(all_kotlin_ids)
    global_dup_j = duplicates(all_json_ids)
    if global_dup_k:
        failures.append(f"Kotlin 全局重复 id: {global_dup_k}")
    if global_dup_j:
        failures.append(f"JSON 全局重复 id: {global_dup_j}")

    print("== 名物种子双轨校验（O-08） ==")
    for row in rows:
        print(row)
    print("== 汇总 ==")
    print(f"Kotlin 总条数: {len(all_kotlin_ids)}；JSON 总条数: {len(all_json_ids)}")
    print(f"全局重复 Kotlin: {global_dup_k or '无'}；JSON: {global_dup_j or '无'}")

    gate = {
        "① 条数一致": not any("条数不一致" in f for f in failures),
        "② id 一致": not any("id 集合不一致" in f for f in failures),
        "③ 无重复": not any("重复" in f for f in failures),
        "④ source 全非空": not any("source" in f for f in failures),
    }
    for name, passed in gate.items():
        print(f"{name}: {'PASS' if passed else 'FAIL'}")

    if failures:
        print("未通过项：")
        for f in failures:
            print(f"  - {f}")
        sys.exit(1)
    print("四项全绿：种子内存表与资产文件一致。")
    sys.exit(0)


if __name__ == "__main__":
    main()
