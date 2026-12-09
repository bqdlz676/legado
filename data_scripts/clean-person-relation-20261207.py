#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
clean-person-relation-20261207.py

力导向图 / 人物关系表列数归一清洗。

背景（实测）:
  app/src/main/assets/people/person_relation.tsv 表头 15 列:
    # id, source_person, target_person, relation, directed, era, book,
    chapter, line, raw, source, confidence, char_offset, source_path,
    kind_origin
  - 27,415 行新格式: 14 个 tab / 15 字段，三尾列齐全。
  - 1,111 行旧格式: 11 个 tab / 12 字段，尾部三列
    (char_offset, source_path, kind_origin) 缺失。
  - 不存在真正的内嵌换行续行（无非 rel- 开头的物理行）；异常成因为旧行
    尾部三列缺省，而非断行。

清洗口径（保守）:
  - 仅把旧 12 列行尾部补三个空字段，归一到 15 列；
  - 不从现有列反推 char_offset / source_path / kind_origin；
  - 不改任何语义关系、边含义、方向、置信度、引文；
  - 新格式 15 列行字节原样保留。

用法:
  python3 clean-person-relation-20261207.py            # dry-run，只报规模与对齐，不写盘
  python3 clean-person-relation-20261207.py --apply    # 备份后落地归一
  python3 clean-person-relation-20261207.py --check    # 落地后契约复核（列数一致 + 边/节点复算）
"""
import argparse
import csv
import os
import shutil
from collections import Counter

csv.field_size_limit(10_000_000)

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
REL = os.path.join(ROOT, "app/src/main/assets/people/person_relation.tsv")
BACKUP_DIR = os.path.join(ROOT, "data_scripts/_backup/relation-20261207")

NCOL = 15
TAIL = ["char_offset", "source_path", "kind_origin"]


def read_lines(path):
    with open(path, encoding="utf-8", newline="") as f:
        text = f.read()
    nl = "\r\n" if "\r\n" in text else "\n"
    return text.split(nl), nl


def split_rows(lines):
    header = lines[0].split("\t")
    rows = []
    for ln in lines[1:]:
        if ln == "":  # 末尾空行（文件尾换行产生），跳过
            continue
        rows.append(ln.split("\t"))
    return header, rows


def stats(rows):
    edges = len(rows)
    nodes = set()
    directed_pairs = set()
    undirected_pairs = set()
    conf = Counter()
    rel = Counter()
    for f in rows:
        nodes.add(f[1])
        nodes.add(f[2])
        directed_pairs.add((f[1], f[2], f[3], f[4]))
        undirected_pairs.add(frozenset((f[1], f[2])))
        conf[f[11]] += 1
        rel[f[3]] += 1
    return {
        "edges": edges,
        "nodes": len(nodes),
        "directed_pairs": len(directed_pairs),
        "undirected_pairs": len(undirected_pairs),
        "confidence": dict(conf),
        "relation": rel.most_common(10),
    }


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--apply", action="store_true", help="落地写回（默认 dry-run）")
    ap.add_argument("--check", action="store_true", help="仅做落地后契约复核")
    args = ap.parse_args()

    lines, nl = read_lines(REL)
    header, rows = split_rows(lines)
    assert len(header) == NCOL, f"表头列数异常: {len(header)}"

    dist = Counter(len(f) for f in rows)
    legacy_idx = [i for i, f in enumerate(rows) if len(f) == 12]
    new_idx = [i for i, f in enumerate(rows) if len(f) == NCOL]
    other = [(i, len(f)) for i, f in enumerate(rows) if len(f) not in (12, NCOL)]

    before = stats(rows)

    print("=" * 64)
    print("清洗前基线")
    print("=" * 64)
    print(f"数据行: {before['edges']}  去重节点: {before['nodes']}")
    print(f"有向唯一对: {before['directed_pairs']}  无向唯一对: {before['undirected_pairs']}")
    print(f"字段数分布: {dict(dist)}")
    print(f"  15 列新格式: {len(new_idx)}")
    print(f"  12 列旧格式(待补尾列): {len(legacy_idx)}")
    print(f"  其他列数(异常): {len(other)}")
    print(f"置信度: {before['confidence']}")
    print("关系 top10:", before["relation"])

    if other:
        print("\n[中止] 存在未预期列数行:", other[:10])
        raise SystemExit(1)

    # 归一化产物
    normalized = []
    for f in rows:
        if len(f) == NCOL:
            normalized.append(f)
        else:  # 12 列旧格式：尾部补三个空字段
            normalized.append(f + ["", "", ""])

    after = stats(normalized)

    print("\n" + "=" * 64)
    print("归一化 dry-run 对齐（旧 12 列样例 → 补尾列后 15 列）")
    print("=" * 64)
    for i in legacy_idx[:3]:
        f = rows[i]
        print(f"\n物理行 {i + 2}（补前 {len(f)} 字段）:")
        for k, v in enumerate(f):
            print(f"  {k + 1:2d} {header[k]}: {v}")
        print(f"  13 {TAIL[0]}: <空>")
        print(f"  14 {TAIL[1]}: <空>")
        print(f"  15 {TAIL[2]}: <空>")

    print("\n" + "=" * 64)
    print("清洗后复算（预期边/节点/关系/置信度与清洗前一致，仅列数归一）")
    print("=" * 64)
    print(f"数据行: {after['edges']}  去重节点: {after['nodes']}")
    print(f"有向唯一对: {after['directed_pairs']}  无向唯一对: {after['undirected_pairs']}")
    print(f"置信度: {after['confidence']}")

    drift = (
        before["edges"] != after["edges"]
        or before["nodes"] != after["nodes"]
        or before["directed_pairs"] != after["directed_pairs"]
        or before["undirected_pairs"] != after["undirected_pairs"]
        or before["confidence"] != after["confidence"]
    )
    print(f"语义漂移检查: {'存在漂移(中止)' if drift else '无漂移（仅列数归一）'}")

    if args.check:
        bad = [i for i, f in enumerate(normalized) if len(f) != NCOL]
        print("\n[CHECK] 非 15 列行:", len(bad))
        raise SystemExit(1 if bad else 0)

    if not args.apply:
        print("\n[dry-run] 未写盘。加 --apply 落地（落地前自动备份）。")
        return

    if drift:
        print("\n[中止] 检测到语义漂移，未写盘。")
        raise SystemExit(1)

    os.makedirs(BACKUP_DIR, exist_ok=True)
    backup = os.path.join(BACKUP_DIR, "person_relation.tsv")
    shutil.copy2(REL, backup)
    print(f"\n已备份原文件 → {os.path.relpath(backup, ROOT)}")

    with open(REL, "w", encoding="utf-8", newline="") as out:
        out.write("\t".join(header) + nl)
        for row in normalized:
            out.write("\t".join(row) + nl)

    print(f"已落地归一: {REL}")
    print(f"补尾列旧行: {len(legacy_idx)}  保留新行: {len(new_idx)}")


if __name__ == "__main__":
    main()
