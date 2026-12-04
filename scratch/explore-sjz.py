#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""探查：解析水经注底本章节/经文/郦注块，统计 200 行水名命中覆盖。只读 scratch。"""
from __future__ import annotations
import csv, os, re, json

ROOT = "/home/user/Doubao/chats/38454122521460994/legado"
CACHE = os.path.join(ROOT, "data_scripts/_cache/shuijingzhu-20261202")
TSV = os.path.join(ROOT, "app/src/main/assets/map/water/shuijingzhu.tsv")

VOL_RE = re.compile(r"^卷([一二三四五六七八九十]+)$")
CN = {"一":1,"二":2,"三":3,"四":4,"五":5,"六":6,"七":7,"八":8,"九":9,"十":10}
def cn2int(s: str) -> int:
    if s == "十": return 10
    if s.startswith("十"): return 10 + CN[s[1]]
    if "十" in s:
        a, b = s.split("十"); return CN[a]*10 + (CN[b] if b else 0)
    return CN[s]

def load_lines(fn):
    return open(os.path.join(CACHE, fn), encoding="utf-8").read().splitlines()

zhu_lines = load_lines("水经注.txt")
jing_lines = load_lines("水经.txt")

# 解析水经注：section（○头） + block（△经文行 + 后续注行）
sections = []  # {vol, header, hline, blocks:[{line, jing, zhu:[{line,text}]}], zhu:[{line,text}]}
cur_vol = 0
cur_sec = None
cur_block = None
for i, raw in enumerate(zhu_lines, start=1):
    line = raw.strip()
    if not line:
        continue
    m = VOL_RE.match(line)
    if m:
        cur_vol = cn2int(m.group(1)); cur_sec = None; cur_block = None; continue
    if line.startswith("○"):
        cur_sec = {"vol": cur_vol, "header": line[1:].strip(), "hline": i,
                   "blocks": [], "zhu": []}
        sections.append(cur_sec); cur_block = None; continue
    if line.startswith("△"):
        cur_block = {"line": i, "jing": line[1:].strip(), "zhu": []}
        if cur_sec is None:
            cur_sec = {"vol": cur_vol, "header": "", "hline": i, "blocks": [], "zhu": []}
            sections.append(cur_sec)
        cur_sec["blocks"].append(cur_block); continue
    # 注行
    if cur_sec is not None:
        cur_sec["zhu"].append({"line": i, "text": line})
        if cur_block is not None:
            cur_block["zhu"].append({"line": i, "text": line})

print("sections:", len(sections), "blocks:", sum(len(s['blocks']) for s in sections))

# 水经.txt 章节：独立成行的水名头
jing_secs = []
cur = None
for i, raw in enumerate(jing_lines, start=1):
    line = raw.strip()
    if not line: continue
    if re.fullmatch(r"[一-鿿○·]{1,5}水", line) or line in ("漯水",):
        cur = {"name": line, "hline": i, "body": []}
        jing_secs.append(cur)
    elif cur is not None:
        cur["body"].append({"line": i, "text": line})
print("水经 sections:", len(jing_secs))

# 异体字归一（TSV 写法 → 底本候选写法）
VARIANTS = {
    "鲍丘水": ["鲍邱水", "鲍丘水"],
    "㶟水": ["漯馀水", "㶟水", "漯水"],
    "洞过水": ["洞涡水", "洞过水"],
    "穀水": ["谷水", "穀水"],
    "潛水": ["潜水", "潛水"],
    "巨马水": ["巨马河", "巨马水"],
    "淇水": ["淇水"],
}
def variants(name):
    vs = [name]
    vs += VARIANTS.get(name, [])
    # 去重保序
    out = []
    for v in vs:
        if v not in out: out.append(v)
    return out

rows = list(csv.DictReader(open(TSV, encoding="utf-8"), delimiter="\t"))
print("rows:", len(rows))

def vol_of(source):
    m = re.search(r"卷([一二三四五六七八九十]+)", source or "")
    return cn2int(m.group(1)) if m else 0

report = []
for r in rows:
    name = r["ancientName"].strip()
    vol = vol_of(r["source"])
    vs = variants(name)
    # 经文命中：先卷内 △ 块
    jing_hit = None
    for s in sections:
        if s["vol"] != vol: continue
        for b in s["blocks"]:
            if any(v in b["jing"] for v in vs):
                jing_hit = ("sec", s["header"], b["line"], b["jing"][:40]); break
        if jing_hit: break
    if not jing_hit:
        for s in sections:
            for b in s["blocks"]:
                if any(v in b["jing"] for v in vs):
                    jing_hit = ("book", s["header"], b["line"], b["jing"][:40]); break
            if jing_hit: break
    # 注命中：卷内非△行
    zhu_hit = None
    for s in sections:
        if s["vol"] != vol: continue
        for z in s["zhu"]:
            if any(v in z["text"] for v in vs):
                zhu_hit = ("sec", s["header"], z["line"], z["text"][:40]); break
        if zhu_hit: break
    if not zhu_hit:
        for s in sections:
            for z in s["zhu"]:
                if any(v in z["text"] for v in vs):
                    zhu_hit = ("book", s["header"], z["line"], z["text"][:40]); break
            if zhu_hit: break
    # 水经.txt 命中
    j_hit = None
    for s in jing_secs:
        if any(v == s["name"] or v in s["name"] for v in vs):
            j_hit = (s["hline"], s["body"][0]["text"][:30] if s["body"] else ""); break
    report.append({"name": name, "vol": vol, "reach": r["reach"],
                   "jing": jing_hit, "zhu": zhu_hit, "jing_txt": j_hit})

# 汇总
both = sum(1 for x in report if x["jing"] and x["zhu"])
only_j = sum(1 for x in report if x["jing"] and not x["zhu"])
only_z = sum(1 for x in report if x["zhu"] and not x["jing"])
neither = [x for x in report if not x["jing"] and not x["zhu"]]
print(f"双锚 {both} 仅经 {only_j} 仅注 {only_z} 双失 {len(neither)}")
print("---- 双失 ----")
for x in neither:
    print(x["vol"], x["name"], x["reach"], "| 水经:", x["jing_txt"])
print("---- 仅注 ----")
for x in report:
    if x["zhu"] and not x["jing"]:
        print(x["vol"], x["name"], "->", x["zhu"])
