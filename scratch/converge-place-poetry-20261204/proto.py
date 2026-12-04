# -*- coding: utf-8 -*-
"""边界回扫原型：打印 556 条正文边界不明的分类分布与抽样。"""
import os, collections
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


PHRASE = ("（缺词文）", "（缺文）", "缺词文")
stat = collections.Counter()
samples = collections.defaultdict(list)
for c in bound:
    book, start, end = c[0], int(c[1]), int(c[2])
    note = c[6] if len(c) > 6 else ""
    L = lines(book)

    def g(i):
        return L[i - 1] if 1 <= i <= len(L) else ""

    heads = [i for i in range(max(1, start - 6), min(len(L), end + 6) + 1)
             if g(i).startswith("## ")]
    above = [i for i in heads if i <= start]
    below = [i for i in heads if i > end]
    body = []
    if above:
        h = above[-1]
        nxt = below[0] if below else len(L) + 1
        body = [g(i) for i in range(h + 1, nxt) if g(i).strip()]
    placeholder = any(any(p in b for p in PHRASE) for b in body)
    if not heads:
        cls = "no-heading"
    elif not body:
        cls = "heading-no-body"
    elif placeholder:
        cls = "body-placeholder"
    else:
        cls = "body-bounded"
    stat[(note, cls)] += 1
    samples[(note, cls)].append((book, start, end, c[4][:18], body[:2]))

for k, v in sorted(stat.items()):
    print(v, k)

print("\n--- 字数不足 no-heading ---")
for s in samples.get(("正文字数不足", "no-heading"), []):
    print(s)
