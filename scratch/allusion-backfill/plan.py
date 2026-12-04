#!/usr/bin/env python3
# -*- coding: utf-8 -*-
# 回源规划：列出结构化仓内文件中「仅书名」条目，命中次数 + 紧邻卷/篇头（人工验收用，不写产物）。
import re, csv, collections
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
A = ROOT / "app/src/main/assets"
B = A / "books"

ALIAS = {"庄子": "庄子集释", "左传": "春秋左传", "诗": "诗经", "论语": "论语集注",
         "老子": "老子道德经王弼注", "楚辞": "楚辞补注", "孟子": "孟子集注",
         "书": "尚书", "易": "周易", "列子": "列子"}
RE_JUAN = re.compile(r"^\s*#{0,2}\s*卷([0-9一二三四五六七八九十百千]+)(上|下|中)?\s+(.+?)\s*$")

def main():
    titles = {}
    for line in (B / "_catalog.tsv").read_text(encoding="utf-8").splitlines()[1:]:
        c = line.split("\t")
        if len(c) >= 6:
            titles[c[5]] = c[0]
    rows = []
    for i, line in enumerate((A / "allusion.txt").read_text(encoding="utf-8").splitlines(), 1):
        f = line.split("\t")
        rows.append((i, f[0].strip(), f[3].strip(), f[4]))

    cache = {}
    for ln, term, src, conf in rows:
        if "·" in src or src in ("", "待考"):
            continue
        target = ALIAS.get(src, src)
        if target not in titles:
            continue
        fn = titles[target]
        if fn not in cache:
            lines = (B / fn).read_text(encoding="utf-8", errors="ignore").splitlines()
            hdrs = [(i, RE_JUAN.match(l).group(0).strip())
                    for i, l in enumerate(lines, 1) if RE_JUAN.match(l)]
            cache[fn] = (lines, hdrs)
        lines, hdrs = cache[fn]
        hits = [i for i, l in enumerate(lines, 1) if term in l]
        if not hdrs:
            continue
        cur = ""
        if len(hits) == 1:
            h = hits[0]
            cur = next((x[1] for x in reversed(hdrs) if x[0] <= h), "")
        print(f"{ln}\t{term}\t{src}\t命中{len(hits)}\t{hits[:3]}\t头:{cur}")

if __name__ == "__main__":
    main()
