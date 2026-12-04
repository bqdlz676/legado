#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""D20 离线探测：2211 失锚 id 与 allusion.txt / 三份索引的实际交集。只读，不写产物。"""
import os, re, json, collections

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
ASSETS = os.path.join(ROOT, "app", "src", "main", "assets")
LOST = os.path.join(ASSETS, "_unresolved", "_allusion_lost_anchor_ids.tsv")
SRC = os.path.join(ASSETS, "allusion.txt")
LX = os.path.join(ASSETS, "lexicon", "allusion")

# 1. 读失锚清单
lost = []
with open(LOST, encoding="utf-8") as f:
    for raw in f:
        line = raw.rstrip("\n")
        if not line.strip() or line.lstrip().startswith("#"):
            continue
        cols = line.split("\t")
        if cols[0] == "id":
            continue
        lost.append({"id": cols[0], "subject": cols[1] if len(cols) > 1 else "",
                     "note": cols[2] if len(cols) > 2 else ""})
print("lost rows:", len(lost))

# 2. 读 allusion.txt
term_rows = collections.defaultdict(list)
src_rows = []
ncols = collections.Counter()
with open(SRC, encoding="utf-8") as f:
    for ln, raw in enumerate(f, start=1):
        line = raw.rstrip("\n")
        if not line.strip() or line.lstrip().startswith("#"):
            continue
        cols = line.split("\t")
        ncols[len(cols)] += 1
        term = cols[0].strip()
        term_rows[term].append({"line": ln, "cols": cols})
        src_rows.append(cols)
print("allusion.txt cols dist:", dict(ncols))

# 3. 交叉：subject 精确命中
exact = 0
absent = 0
multi = 0
src_dist = collections.Counter()
short_def = 0
for r in lost:
    t = r["subject"]
    hits = term_rows.get(t, [])
    if not hits:
        absent += 1
        continue
    exact += 1
    if len(hits) > 1:
        multi += 1
    for h in hits:
        c = h["cols"]
        src_dist[c[3].strip() if len(c) > 3 else "<short>"] += 1
        defn = c[2].strip() if len(c) > 2 else ""
        if len(defn) <= 4:
            short_def += 1
print("exact present:", exact, "absent:", absent, "multi-row exact:", multi)
print("source dist (top):", src_dist.most_common(15))
print("matched rows with def len<=4:", short_def)

# 4. 缺失样例
absent_samples = [r["subject"] for r in lost if r["subject"] not in term_rows][:15]
print("absent samples:", absent_samples)

# 5. subject 空 / 异常字符
weird = [r for r in lost if not r["subject"] or re.search(r"[\t\r\n]", r["subject"]) or len(r["subject"]) == 0]
print("weird lost rows:", len(weird))

# 6. by_term / by_head2 / by_source 行数
for fn in ("by_term.tsv", "by_head2.tsv", "by_source.tsv"):
    p = os.path.join(LX, fn)
    n = sum(1 for _ in open(p, encoding="utf-8") if _.strip() and not _.lstrip().startswith("#"))
    print(fn, "rows:", n)
