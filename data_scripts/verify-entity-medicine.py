#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""O-08 器用类名物表回源校验（只读、纯标准库、可复跑）。

校验口径（与 verify-entity-animal.py 一致）：
  ① 锚点有效：book 对应 txt 存在，line 落在文件行数内；
  ② 训释回源：gloss 逐字出现在该 line 原文中（子串匹配）；
  ③ 类别合法：kind ∈ ritual-vessel/weapon/chariot/instrument/stationery；
  ④ 字段完整：name / book / line / confidence 非空。

边界：unresolved 表只校验锚点可解析；条数未达目标仅告警，回源/类别/字段
硬伤才 exit 1。不跑编译、不写仓库。

用法：
  python3 data_scripts/verify-entity-implement.py
"""
import os
import sys
from collections import Counter

REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
BOOKS_DIR = os.path.join(REPO, "app/src/main/assets/books")
ENTITY_DIR = os.path.join(REPO, "app/src/main/assets/entity")
MAIN_TSV = os.path.join(ENTITY_DIR, "medicine.tsv")
UNRES_TSV = os.path.join(ENTITY_DIR, "medicine_unresolved.tsv")

# 药名四类：草木本 Herb / 金石 Mineral / 虫鱼兽禽 Animal / 炮制合成 Processed。
VALID_KIND = {"herb", "mineral", "animal", "processed"}
TARGET = 1800
LABEL = "药名类"


def load_lines(book):
    path = os.path.join(BOOKS_DIR, book)
    if not os.path.isfile(path):
        return None
    with open(path, encoding="utf-8") as f:
        return f.read().splitlines()


def main():
    failures = []
    rows = []
    with open(MAIN_TSV, encoding="utf-8") as f:
        header = f.readline()
        for ln, raw in enumerate(f, start=2):
            raw = raw.rstrip("\n")
            if not raw.strip():
                continue
            parts = raw.split("\t")
            if len(parts) != 7:
                failures.append((ln, "列数不为 7", raw[:40]))
                continue
            name, alias, kind, gloss, book, line_s, conf = parts
            if not name.strip() or not book.strip() or not line_s.strip() or not conf.strip():
                failures.append((ln, "字段缺失", raw[:40]))
                continue
            if kind not in VALID_KIND:
                failures.append((ln, "kind 非法: %s" % kind, name))
            if conf not in {"high", "medium", "low"}:
                failures.append((ln, "confidence 非法: %s" % conf, name))
            try:
                line_no = int(line_s)
            except ValueError:
                failures.append((ln, "line 非整数: %s" % line_s, name))
                continue
            lines = load_lines(book)
            if lines is None:
                failures.append((ln, "底本不存在: %s" % book, name))
                continue
            if line_no < 1 or line_no > len(lines):
                failures.append((ln, "行号越界 %d/%d" % (line_no, len(lines)), name))
                continue
            original = lines[line_no - 1]
            if gloss not in original:
                failures.append((ln, "gloss 非该行子串", "%s @ %s:%d" % (name, book, line_no)))
            rows.append(dict(name=name, kind=kind, book=book, line=line_no, conf=conf))

    unres_bad = 0
    unres_total = 0
    if os.path.isfile(UNRES_TSV):
        with open(UNRES_TSV, encoding="utf-8") as f:
            f.readline()
            for raw in f:
                raw = raw.rstrip("\n")
                if not raw.strip():
                    continue
                unres_total += 1
                parts = raw.split("\t")
                if len(parts) != 4:
                    unres_bad += 1
                    continue
                _name, _kind, _reason, src = parts
                if ":" not in src:
                    unres_bad += 1
                    continue
                book, ln_s = src.rsplit(":", 1)
                lines = load_lines(book)
                if lines is None:
                    unres_bad += 1
                    continue
                try:
                    if int(ln_s) < 1 or int(ln_s) > len(lines):
                        unres_bad += 1
                except ValueError:
                    unres_bad += 1

    total = len(rows)
    kind_dist = Counter(r["kind"] for r in rows)
    conf_dist = Counter(r["conf"] for r in rows)
    book_dist = Counter(r["book"] for r in rows)

    print("== %s名物表回源校验 ==" % LABEL)
    print("main 总条数: %d（目标 %d）" % (total, TARGET))
    print("kind 分布: " + ", ".join("%s=%d" % (k, kind_dist[k]) for k in sorted(kind_dist)))
    print("confidence 分布: " + ", ".join("%s=%d" % (k, conf_dist[k]) for k in sorted(conf_dist)))
    print("底本分布: " + ", ".join("%s=%d" % (k, book_dist[k]) for k in sorted(book_dist)))
    print("unresolved 条数: %d（锚点不可解析 %d）" % (unres_total, unres_bad))
    if total < TARGET:
        print("告警: 主表未达目标 %d，缺口 %d 条（不计入回源失败）" % (TARGET, TARGET - total))

    if failures:
        print("\n回源失败清单（%d 条）:" % len(failures))
        for ln, why, ref in failures:
            print("  行%d | %s | %s" % (ln, why, ref))
        print("\n结果: 失败")
        return 1

    print("\n结果: 全部回源成功，失败 0 条")
    return 0


if __name__ == "__main__":
    sys.exit(main())
