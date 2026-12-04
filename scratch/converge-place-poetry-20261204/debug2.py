# -*- coding: utf-8 -*-
import os, collections
ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
ASSETS = os.path.join(ROOT, "app", "src", "main", "assets")
rows = []
with open(os.path.join(ASSETS, "poetry/_unresolved.tsv"), encoding="utf-8") as f:
    for raw in f:
        line = raw.rstrip("\n")
        if not line.strip() or line.startswith("#"):
            continue
        rows.append(line.split("\t"))
bound = [c for c in rows if c[3] == "正文边界不明"]
cache = {}
def lines(b):
    if b not in cache:
        with open(os.path.join(ASSETS, "books", b), encoding="utf-8", errors="ignore") as f:
            cache[b] = f.read().split("\n")
    return cache[b]

for c in bound:
    if c[6] not in ("题后无正文", "超长无标点散文行", "单行无句读长片段（散文）"):
        continue
    book, start, end = c[0], int(c[1]), int(c[2])
    L = lines(book)
    def g(i): return L[i-1] if 1 <= i <= len(L) else ""
    heads = [i for i in range(max(1, start-6), min(len(L), end+6)+1) if g(i).startswith("## ")]
    above = [i for i in heads if i <= start]
    below = [i for i in heads if i > end]
    if not above: continue
    h = above[-1]; nxt = below[0] if below else len(L)+1
    body = [g(i) for i in range(h+1, nxt) if g(i).strip()]
    if len(above) >= 2 or (body and not any(p in "".join(body) for p in "。！？，、；：·") and len("".join(body))>30):
        print(c[6], book, start, end, "above", above, "head=", g(h)[:26], "body=", body[:2])
