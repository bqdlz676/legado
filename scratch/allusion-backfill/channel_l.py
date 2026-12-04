#!/usr/bin/env python3
# -*- coding: utf-8 -*-
# Channel L：类书/政书索引 title 列与典故词条精确对齐；输出可升级候选（不写盘）。
import csv
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / "app/src/main/assets"

terms = {}  # term -> (line, source, conf)
for i, line in enumerate((ASSETS / "allusion.txt").read_text(encoding="utf-8").splitlines(), 1):
    f = line.split("\t")
    terms.setdefault(f[0].strip(), []).append((i, f[3].strip(), f[4]))

def scan(rel, cols):
    hits = []
    with open(ASSETS / rel, encoding="utf-8") as f:
        r = csv.reader(f, delimiter="\t")
        header = next(r)
        for row in r:
            if len(row) < len(cols):
                continue
            title = row[cols["title"]].strip()
            if title in terms:
                hits.append((title, row))
    return hits

leishu = scan("lexicon/leishu/entries.tsv", {"title": 3})
dianzhang = scan("lexicon/dianzhang/entries.tsv", {"title": 3})
print("leishu title 命中:", len(leishu))
for t, row in leishu:
    print("  L", t, row[:5])
print("dianzhang title 命中:", len(dianzhang))
for t, row in dianzhang:
    print("  D", t, row[:5])
