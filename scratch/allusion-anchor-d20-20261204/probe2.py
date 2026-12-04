#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""D20 探测二轮：2211 命中行的字段级异常 / 截断 / 近形歧义。只读。"""
import os, re, collections, difflib

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
ASSETS = os.path.join(ROOT, "app", "src", "main", "assets")
LOST = os.path.join(ASSETS, "_unresolved", "_allusion_lost_anchor_ids.tsv")
SRC = os.path.join(ASSETS, "allusion.txt")

lost = []
with open(LOST, encoding="utf-8") as f:
    for raw in f:
        line = raw.rstrip("\n")
        if not line.strip() or line.lstrip().startswith("#"): continue
        c = line.split("\t")
        if c[0] == "id": continue
        lost.append((c[0], c[1]))

term_rows = {}
with open(SRC, encoding="utf-8") as f:
    for ln, raw in enumerate(f, start=1):
        line = raw.rstrip("\n")
        if not line.strip() or line.lstrip().startswith("#"): continue
        c = line.split("\t")
        term_rows.setdefault(c[0].strip(), []).append((ln, c))

# 字段级审计
empty_pinyin = empty_def = empty_conf = bad_conf = 0
src_empty = 0
short_def = []
nopunct = []
conf_dist = collections.Counter()
for id_, subj in lost:
    hits = term_rows.get(subj, [])
    if not hits: continue
    ln, c = hits[0]
    pinyin, defn, src, conf = (c[1] if len(c)>1 else "", c[2] if len(c)>2 else "",
                               c[3] if len(c)>3 else "", c[4] if len(c)>4 else "")
    conf_dist[conf.strip()] += 1
    if not pinyin.strip(): empty_pinyin += 1
    if not defn.strip(): empty_def += 1
    if not conf.strip(): empty_conf += 1
    if conf.strip() not in ("high","medium","low"): bad_conf += 1
    if not src.strip(): src_empty += 1
    if len(defn.strip()) <= 4: short_def.append((id_, subj, defn))
    if defn.strip() and defn.strip()[-1] not in "。！？”」）.":
        nopunct.append((id_, subj, defn[-12:]))

print("empty_pinyin:", empty_pinyin, "empty_def:", empty_def, "empty_conf:", empty_conf,
      "bad_conf:", bad_conf, "src_empty:", src_empty)
print("conf dist:", conf_dist.most_common())
print("short_def<=4:", len(short_def))
for s in short_def: print("  SHORT", s)
print("def not end punct:", len(nopunct))
for s in nopunct[:20]: print("  NOPUNCT", s)

# 近形歧义：subject 的前两字(head2)桶内是否挂多条同词
head2 = collections.defaultdict(list)
for term, hits in term_rows.items():
    if len(term) >= 2:
        head2[term[:2]].append(term)
amb = 0
amb_samples = []
for id_, subj in lost:
    bucket = head2.get(subj[:2], [])
    # 桶内与 subj 共享同一 lemma 根（互为子串 / 高相似度）的其他词
    rel = [t for t in bucket if t != subj and (subj in t or t in subj or difflib.SequenceMatcher(None, subj, t).ratio() > 0.8)]
    if len(bucket) > 1 and rel:
        amb += 1
        if len(amb_samples) < 12: amb_samples.append((id_, subj, bucket[:6]))
print("head2-bucket near-ambiguous:", amb)
for s in amb_samples: print("  AMB", s)
