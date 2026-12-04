#!/usr/bin/env python3
# -*- coding: utf-8 -*-
# 独立回源复核（验收层，不采信 dryrun 自报）：
# unique：登记头行作者一致，且探针子句出现在该头行向下的块内；
# multiHit：登记的每位作者块内都能命中探针子句；
# exhausted：三轮回扫确实 0 命中（复核 dryrun 判定）。
import os, re, json, csv

REPO = "/home/user/Doubao/chats/38454122521460994/legado"
BOOKS = os.path.join(REPO, "app/src/main/assets/books")
PUNCT = "，。、；：？！「」『』（）《》〈〉·…—～.,;:!?()[]{}\"'’‘“”~-—· "
MASK = "□▢▣▤▥▦▧▨▩�"

def norm(s):
    return "".join(c for c in s if c not in PUNCT and c not in MASK and not c.isspace())

def block(lines, idx):
    """头行 idx 向下到下一个 ## 头行为止的正文行。"""
    j = idx + 1
    out = []
    while j < len(lines) and not lines[j].startswith("## "):
        out.append(lines[j])
        j += 1
    return out

def header_above(lines, idx):
    i = idx
    while i >= 0:
        if lines[i].startswith("## "):
            return i, lines[i][3:].strip()
        i -= 1
    return None, ""

d = json.load(open(os.path.join(REPO, "scratch/poetry-sametitle-20261204/dryrun.json"),
                   encoding="utf-8"))
rows = d["rows"]
cache = {}
def lines_of(book):
    if book not in cache:
        cache[book] = open(os.path.join(BOOKS, book), encoding="utf-8",
                           errors="ignore").read().splitlines()
    return cache[book]

problems = []
for o in rows:
    lines = lines_of(o["book"])
    probe = norm(o["first"])
    clauses = [norm(x) for x in re.split(r"[，。、；：？！]", o["first"]) if norm(x)]
    probe_c = clauses[0] if clauses else probe
    if o["verdict"] == "exhausted":
        # 复核：整库确实不含归一探针（占位符剥净后为空本就无实字可锚）
        if probe and any(probe in norm(ln) for ln in lines):
            problems.append((o["id"], "exhausted 误判：库内仍有命中"))
        continue
    hno = int(o["anchor"].split(":")[1])
    hi = hno - 1
    if not o["authors"]:
        # 无作者署名源（鼓词）：锚点即正文命中行，不要求 ## 头行
        if not (0 <= hi < len(lines) and probe_c and probe_c in norm(lines[hi])):
            problems.append((o["id"], "无署名源锚点正文未命中探针"))
        continue
    if not (0 <= hi < len(lines) and lines[hi].startswith("## ")):
        problems.append((o["id"], f"锚点 {hno} 非头行")); continue
    header = lines[hi][3:].strip()
    title, author = (header.rsplit("·", 1) + [""])[:2] if "·" in header else (header, "")
    author = author.strip(); title = title.strip()
    body = "".join(block(lines, hi))
    if o["verdict"] == "unique":
        if author != o["authors"][0]:
            problems.append((o["id"], f"作者不符：登记 {o['authors'][0]} / 头行 {author}"))
        if probe_c and probe_c not in norm(body):
            problems.append((o["id"], "唯一块正文不含探针子句"))
    else:
        # multiHit：登记作者每人在库内有块命中探针；头行作者必须在候选集
        if o["authors"] and author not in o["authors"]:
            problems.append((o["id"], f"就近头行作者 {author} 不在候选 {o['authors']}"))
        for a in o["authors"]:
            found = False
            for k, ln in enumerate(lines):
                if not ln.startswith("## "):
                    continue
                hd = ln[3:].strip()
                ha = hd.rsplit("·", 1)[1].strip() if "·" in hd else ""
                if ha == a:
                    if probe_c and probe_c in norm("".join(block(lines, k))):
                        found = True; break
            if not found:
                problems.append((o["id"], f"候选作者 {a} 块内未命中探针"))

print("复核条目:", len(rows), "问题:", len(problems))
for p in problems[:30]:
    print("  ✗", p)
