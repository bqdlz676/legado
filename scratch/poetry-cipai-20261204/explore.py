#!/usr/bin/env python3
# -*- coding: utf-8 -*-
# 探索稿：核对 5425 条词牌缺失行的台账锚点与底本头行的对应关系（不进仓、不写盘台账）。
import re, os, sys

REPO = "/home/user/Doubao/chats/38454122521460994/legado"
LEDGER = os.path.join(REPO, "app/src/main/assets/_unresolved/poetry.tsv")
BOOKS = os.path.join(REPO, "app/src/main/assets/books")

rows = []
with open(LEDGER, encoding="utf-8") as f:
    next(f); next(f)
    for raw in f:
        cols = raw.rstrip("\n").split("\t")
        if len(cols) < 11: continue
        if cols[3] != "词牌缺失": continue
        rows.append(cols)

print("cipai-missing rows:", len(rows))

# 读源书
src_lines = {}
def get_lines(book):
    if book not in src_lines:
        p = os.path.join(BOOKS, book)
        with open(p, encoding="utf-8", errors="ignore") as f:
            src_lines[book] = f.read().splitlines()
    return src_lines[book]

mismatch, agree, header_bad = 0, 0, 0
samples_mismatch = []
title_eq_header = 0
for cols in rows:
    rid, subject, note = cols[0], cols[2], cols[10]
    m = re.search(r"-(.+?\.txt):(\d+)-(\d+):", rid)
    book, start, end = m.group(1), int(m.group(2)), int(m.group(3))
    sm = re.search(r"^(.+?)（", subject)
    title = sm.group(1) if sm else ""
    lines = get_lines(book)
    header = lines[start-1] if start-1 < len(lines) else ""
    hm = re.match(r"##\s*(.+?)\s*·", header)
    header_cipai = hm.group(1) if hm else ""
    if not header.startswith("## "):
        header_bad += 1
        continue
    if title == header_cipai:
        agree += 1
    else:
        mismatch += 1
        if len(samples_mismatch) < 15:
            samples_mismatch.append((rid, title, header))

print("header 非 ## 开头:", header_bad)
print("题目==头行词牌:", agree, " 不一致:", mismatch)
print("\n不一致样本:")
for rid, title, header in samples_mismatch:
    print(f"  {title!r} | {header!r}")
