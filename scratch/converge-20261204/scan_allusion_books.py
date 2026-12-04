#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""离线回扫：allusion legacy 待考词在 books/ 底本中的逐字子串命中。

只读 assets/lexicon/allusion 既有索引、allusion.txt、books/*.txt；
不写任何数据产物，只把扫描结论落到 scratch 供收敛脚本判定。
口径：命中 = 词条整串作为行内逐字子串出现；每词最多记 3 个命中书，多挂交歧义保留。
"""
from __future__ import annotations

import os
import sys
from collections import defaultdict

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
ASSETS = os.path.join(ROOT, "app", "src", "main", "assets")
LEDGER = os.path.join(ASSETS, "_unresolved", "allusion.tsv")
BOOKS = os.path.join(ASSETS, "books")
OUT = os.path.join(ROOT, "scratch", "converge-20261204", "allusion_book_hits.tsv")


def load_legacy() -> dict[str, str]:
    rows: dict[str, str] = {}
    with open(LEDGER, encoding="utf-8") as f:
        for line in f:
            c = line.rstrip("\n").split("\t")
            if c[0].startswith("allusion-legacy-"):
                rows[c[0][len("allusion-legacy-"):]] = c[0]
    return rows


def main() -> int:
    legacy = load_legacy()
    by_first: dict[str, list[str]] = defaultdict(list)
    for term in legacy:
        by_first[term[0]].append(term)

    hits: dict[str, list[tuple[str, int, str]]] = defaultdict(list)
    books = sorted(n for n in os.listdir(BOOKS) if n.endswith(".txt"))
    for bi, name in enumerate(books, 1):
        path = os.path.join(BOOKS, name)
        with open(path, encoding="utf-8", errors="ignore") as fh:
            for lineno, raw in enumerate(fh, 1):
                line = raw.rstrip("\n").rstrip("\r")
                if not line:
                    continue
                seen_first = {ch for ch in line}
                for ch in seen_first:
                    for term in by_first.get(ch, ()):
                        if term in line:
                            rec = (name, lineno, line[:60])
                            bucket = hits[term]
                            if len(bucket) < 3 and not any(b[0] == name for b in bucket):
                                bucket.append(rec)
        if bi % 100 == 0:
            print(f"  scanned {bi}/{len(books)}", file=sys.stderr)

    matched = {t: v for t, v in hits.items() if v}
    with open(OUT, "w", encoding="utf-8") as out:
        for term in sorted(legacy):
            recs = matched.get(term, [])
            books_hit = ";".join(f"{b}:{n}" for b, n, _ in recs)
            out.write(f"{term}\t{legacy[term]}\t{len(recs)}\t{books_hit}\n")
    print(f"legacy={len(legacy)} matched={len(matched)} unmatched={len(legacy)-len(matched)}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
