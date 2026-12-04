# -*- coding: utf-8 -*-
"""调试：556 条边界不明的回扫分布与抽样。"""
import os, collections, importlib.util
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

PH = ("（缺词文）", "（缺文）", "缺词文")
stat = collections.Counter()
samples = collections.defaultdict(list)
for c in bound:
    book, start, end = c[0], int(c[1]), int(c[2])
    L = lines(book)
    def g(i): return L[i-1] if 1 <= i <= len(L) else ""
    heads = [i for i in range(max(1, start-6), min(len(L), end+6)+1) if g(i).startswith("## ")]
    above = [i for i in heads if i <= start]
    below = [i for i in heads if i > end]
    if not above:
        k = "no-heading"
    elif len(above) >= 2:
        k = "multi-above"
    else:
        h = above[-1]; nxt = below[0] if below else len(L)+1
        body = [g(i) for i in range(h+1, nxt) if g(i).strip()]
        if not body: k = "no-body"
        elif any(p in "".join(body) for p in PH): k = "placeholder"
        elif not any(p in "".join(body) for p in "。！？，、；：·") and len("".join(body)) > 30: k = "prose"
        else: k = "bounded"
    stat[(c[6], k)] += 1
    samples[(c[6], k)].append((book, start, end, above, g(above[-1])[:28] if above else "", body[:1] if above else []))

for k, v in sorted(stat.items()):
    print(v, k)
print("\n--- multi-above 抽样 ---")
for s in samples.get(("正文字数不足", "multi-above"), [])[:8]:
    print(s)
