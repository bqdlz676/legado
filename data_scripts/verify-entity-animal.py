#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""O-08 鸟兽虫鱼名物表回源校验（只读、纯标准库、可复跑）。

为什么需要它：animal.tsv 每条必须能按 book + line 回到底本原文，
gloss 必须是该行原文的子串；宁可少收，不许编释义。本脚本机械复核：
  ① 锚点有效：book 对应 txt 存在，line 落在文件行数内；
  ② 训释回源：gloss 逐字出现在该 line 原文中（子串匹配）；
  ③ 类别合法：kind ∈ bird/beast/insect/fish/livestock；
  ④ 字段完整：name / book / line / confidence 非空。

边界口径：
  - 不跑 gradle / javac / kotlinc，不写仓库，只读 assets 下底本与 entity 表；
  - unresolved 表只校验锚点可解析，不要求 gloss 为子串（其条目本就是存疑分流）；
  - 退出码：main 表回源失败为 0 时 0，否则 1。

用法：
  python3 data_scripts/verify-entity-animal.py
"""
import os
import sys
from collections import Counter

REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
BOOKS_DIR = os.path.join(REPO, "app/src/main/assets/books")
ENTITY_DIR = os.path.join(REPO, "app/src/main/assets/entity")
MAIN_TSV = os.path.join(ENTITY_DIR, "animal.tsv")
UNRES_TSV = os.path.join(ENTITY_DIR, "animal_unresolved.tsv")

VALID_KIND = {"bird", "beast", "insect", "fish", "livestock"}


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

    # unresolved 锚点可解析性（非阻断，仅报告）
    unres_bad = 0
    if os.path.isfile(UNRES_TSV):
        with open(UNRES_TSV, encoding="utf-8") as f:
            f.readline()
            for raw in f:
                raw = raw.rstrip("\n")
                if not raw.strip():
                    continue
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

    print("== 鸟兽虫鱼名物表回源校验 ==")
    print("main 总条数: %d" % total)
    print("kind 分布: " + ", ".join("%s=%d" % (k, kind_dist[k]) for k in sorted(kind_dist)))
    print("confidence 分布: " + ", ".join("%s=%d" % (k, conf_dist[k]) for k in sorted(conf_dist)))
    print("底本分布: " + ", ".join("%s=%d" % (k, book_dist[k]) for k in sorted(book_dist)))
    print("unresolved 条数: %d（锚点不可解析 %d）" % (
        sum(1 for _ in open(UNRES_TSV, encoding="utf-8")) - 1, unres_bad))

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
