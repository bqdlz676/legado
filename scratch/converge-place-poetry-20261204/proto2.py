# -*- coding: utf-8 -*-
"""抽查 body-bounded 行：句读率与散文嫌疑。"""
import os, collections, re
BASE = "app/src/main/assets"
rows = []
with open(f"{BASE}/poetry/_unresolved.tsv", encoding="utf-8") as f:
    for raw in f:
        line = raw.rstrip("\n")
        if not line.strip() or line.startswith("#"):
            continue
        rows.append(line.split("\t"))
bound = [c for c in rows if c[3] == "正文边界不明"]
cache = {}


def lines(book):
    if book not in cache:
        with open(os.path.join(BASE, "books", book), encoding="utf-8", errors="ignore") as f:
            cache[book] = f.read().split("\n")
    return cache[book]


PUNCT = "。！？，、；：·"
noproof = []
for c in bound:
    book, start, end = c[0], int(c[1]), int(c[2])
    L = lines(book)

    def g(i):
        return L[i - 1] if 1 <= i <= len(L) else ""

    heads = [i for i in range(max(1, start - 6), min(len(L), end + 6) + 1)
             if g(i).startswith("## ")]
    above = [i for i in heads if i <= start]
    below = [i for i in heads if i > end]
    if not above:
        continue
    h = above[-1]
    nxt = below[0] if below else len(L) + 1
    body = [g(i) for i in range(h + 1, nxt) if g(i).strip()]
    if not body:
        continue
    if any(p in "".join(body) for p in ("（缺词文）", "（缺文）")):
        continue
    joined = "".join(body)
    if not any(p in joined for p in PUNCT):
        noproof.append((book, start, end, c[6], len(joined), joined[:50]))

print("无句读 body-bounded 条数:", len(noproof))
for s in noproof[:25]:
    print(s)
