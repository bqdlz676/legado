#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""抽样回源：新增注本千分之三（下限 50 条）逐条逐字核对被注句与注文。

只读 books/ 与 reading/notes、reading/parallel；不回写。
错 1 条即失败（退出码 1）。
"""
import csv, glob, hashlib, os, sys, re

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
BOOKS = os.path.join(ROOT, "app", "src", "main", "assets", "books")
NOTES = os.path.join(ROOT, "app", "src", "main", "assets", "reading", "notes")
PAR = os.path.join(ROOT, "app", "src", "main", "assets", "reading", "parallel")

SAMPLE_RATE = 0.003
SAMPLE_MIN = 50


def load_rows(path):
    rows = []
    with open(path, encoding="utf-8", errors="ignore") as fh:
        header = [h.strip().lstrip("#").strip() for h in
                  fh.readline().rstrip("\n").split("\t")]
        for raw in fh:
            if not raw.strip() or raw.startswith("#"):
                continue
            cells = raw.rstrip("\n").split("\t")
            rows.append(dict(zip(header, cells)))
    return rows


def sample_indices(n, rate, minimum):
    if n == 0:
        return []
    k = max(minimum, int(round(n * rate)))
    k = min(k, n)
    step = n / k
    return sorted({int(i * step) for i in range(k)})


def book_line(book, line):
    path = os.path.join(BOOKS, book)
    if not os.path.exists(path):
        return None
    with open(path, encoding="utf-8", errors="ignore") as fh:
        for i, raw in enumerate(fh, start=1):
            if i == line:
                return raw.rstrip("\n")
    return None


def main():
    # 平行双锚点表
    anchor_map = {}
    for pf in glob.glob(os.path.join(PAR, "py*.tsv")):
        for r in load_rows(pf):
            anchor_map[r["anchor_zh"]] = r["anchor_other"]

    new_files = ["nt046.tsv", "nt047.tsv", "nt048.tsv", "nt049.tsv"]
    picked = []
    for fn in new_files:
        rows = load_rows(os.path.join(NOTES, fn))
        for i in sample_indices(len(rows), SAMPLE_RATE, SAMPLE_MIN // len(new_files) + 1):
            picked.append((fn, rows[i]))
    if len(picked) < SAMPLE_MIN:
        # 补足下限：按确定性顺序再取
        all_rows = [(fn, r) for fn in new_files
                    for r in load_rows(os.path.join(NOTES, fn))]
        for fn, r in all_rows:
            if (fn, r) not in picked:
                picked.append((fn, r))
            if len(picked) >= SAMPLE_MIN:
                break

    failures = []
    checked = 0
    for fn, r in picked:
        book, line, lemma, gloss, ntype = (r["book"], int(r["line"]),
                                          r["lemma"], r["gloss"], r["type"])
        raw = book_line(book, line)
        if raw is None:
            failures.append(f"{fn} {r['entry']}：底本 {book} 行 {line} 缺失")
            continue
        if lemma not in raw:
            failures.append(f"{fn} {r['entry']}：lemma「{lemma}」未在 {book}::{line} 逐字出现")
        if ntype == "异文":
            other = anchor_map.get(f"{book}::{line}")
            if not other:
                failures.append(f"{fn} {r['entry']}：缺异本锚点 {book}::{line}")
            else:
                ob, ol = other.split("::")
                oraw = book_line(ob, int(ol))
                if oraw is None:
                    failures.append(f"{fn} {r['entry']}：异本行 {other} 缺失")
                elif gloss not in oraw:
                    failures.append(f"{fn} {r['entry']}：gloss「{gloss}」未在异本行 {other} 逐字出现")
        elif gloss not in raw:
            failures.append(f"{fn} {r['entry']}：gloss「{gloss}」未在 {book}::{line} 逐字出现")
        checked += 1

    print(f"抽样核对 {checked} 条（下限 {SAMPLE_MIN}）；失败 {len(failures)}")
    for f in failures:
        print("  ✗ " + f)
    if failures:
        sys.exit(1)
    print("BACKSOURCE: PASS（被注句/注文逐字回源全部命中）")


if __name__ == "__main__":
    main()
