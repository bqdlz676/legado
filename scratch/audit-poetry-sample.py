#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""抽样回源审计（规格 I）：确定性千分之三（下限 60）逐条回底本核对。

核对口径（与生成器 verify_anchors 同源但独立实现）：
- book 文件存在；锚点 1 ≤ start_line ≤ end_line ≤ 总行数；
- title 逐字出现在题行物理行；
- first_line 逐字出现在题后首条非空正文物理行；
- 起止行之间确有正文。
任一条不符即判失败（退出码 1）。纯标准库，离线只读。
"""
import csv
import os
import sys

REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(REPO, "app", "src", "main", "assets")
POETRY = os.path.join(ASSETS, "poetry")
BOOKS = os.path.join(ASSETS, "books")

FILES = ["poetry_shi.tsv", "poetry_ci.tsv", "poetry_qu.tsv", "poetry_other.tsv"]


def clean(text: str) -> str:
    return (text or "").replace("\t", " ").replace("\r", " ").replace("\n", " ") \
        .strip().strip("　").strip()


def load_rows():
    rows = []
    for fname in FILES:
        path = os.path.join(POETRY, fname)
        with open(path, encoding="utf-8") as fh:
            lines = [ln.rstrip("\n") for ln in fh]
        header = lines[0].lstrip("# ").rstrip("\n").split("\t")
        for ln in lines[1:]:
            if ln:
                rows.append(dict(zip(header, ln.split("\t"))))
    rows.sort(key=lambda r: r["id"])
    return rows


def sample(rows):
    n = len(rows)
    k = max(60, round(n * 0.003))
    if k >= n:
        return list(rows)
    step = n / k
    return [rows[int(i * step)] for i in range(k)]


def main() -> int:
    rows = load_rows()
    picked = sample(rows)
    cache: dict[str, list[str]] = {}
    failures: list[str] = []

    def lines_of(book: str) -> list[str]:
        if book not in cache:
            with open(os.path.join(BOOKS, book), encoding="utf-8",
                      errors="ignore") as fh:
                cache[book] = [x.rstrip("\n").rstrip("\r") for x in fh]
            if len(cache) > 4:
                old = next(iter(cache))
                cache.pop(old)
        return cache[book]

    for rec in picked:
        book, s, e = rec["book"], int(rec["start_line"]), int(rec["end_line"])
        path = os.path.join(BOOKS, book)
        if not os.path.exists(path):
            failures.append(f"{rec['id']} {book}: 底本缺失")
            continue
        lines = lines_of(book)
        if not (1 <= s <= e <= len(lines)):
            failures.append(f"{rec['id']} {book}:{s}-{e} 锚越界")
            continue
        title_line = clean(lines[s - 1])
        if clean(rec["title"]) and clean(rec["title"]) not in title_line:
            failures.append(f"{rec['id']} {book}:{s} 题名未逐字命中")
            continue
        body = [clean(x) for x in lines[s:e] if clean(x)]
        if not body:
            failures.append(f"{rec['id']} {book}:{s}-{e} 正文为空")
            continue
        if clean(rec["first_line"]) and clean(rec["first_line"]) not in body[0]:
            failures.append(f"{rec['id']} {book}:{s} 首行未逐字命中")
            continue

    print(f"AUDIT-SAMPLE: 总条目 {len(rows)} / 抽样 {len(picked)} / 回源通过 "
          f"{len(picked) - len(failures)} / 失败 {len(failures)}")
    for f in failures[:20]:
        print("  ✗ " + f)
    return 1 if failures else 0


if __name__ == "__main__":
    sys.exit(main())
