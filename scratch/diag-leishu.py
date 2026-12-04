#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""类书索引诊断（只读，不入产物）：分书统计、拒识桶、锚点回查。"""
import os, re, sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
BOOKS = os.path.join(ROOT, "app", "src", "main", "assets", "books")
LEX = os.path.join(ROOT, "app", "src", "main", "assets", "lexicon", "leishu")

VOL_YULAN = re.compile(r"^卷([一二三四五六七八九十百千零〇]+)[　\s]+(.+)$")
VOL_LEIJU = re.compile(r"^●卷([0-9一二三四五六七八九十]+)\s+(.+?)[［\[].*?$")
VOL_SHUCHAO = re.compile(r"^●?北堂书钞卷第([一二三四五六七八九十百零〇]+)\s*(.*)$")
VOL_CHUXUE = re.compile(r"^卷([0-9一二三四五六七八九十]+)\s+(.+?)(?:\u3000○.*)?$")
CIT = re.compile(r"(《[^》]{1,12}》|又曰|又云|曰：|云：)")
PUNCT = re.compile(r"[，。、：；！？「」『』（）《》【】…—·]")

def load(fn):
    return open(os.path.join(BOOKS, fn), encoding="utf-8").read().splitlines()

def second_header(lines, rx):
    first = next((i for i, ln in enumerate(lines) if rx.match(ln.strip())), None)
    if first is None: return 0
    f = lines[first].strip()
    for i in range(first+1, len(lines)):
        if lines[i].strip() == f: return i
    return first

def diag_yulan():
    lines = load("太平御览.txt")
    bs = second_header(lines, VOL_YULAN)
    vol = section = ""
    buckets = {"accept":0, "punct":0, "long":0, "bu":0, "citation":0, "placeholder":0, "other":0}
    vols = {}
    reject_samples = {"punct":[], "long":[], "bu":[]}
    for i in range(bs, len(lines)):
        s = lines[i].strip()
        if not s: continue
        m = VOL_YULAN.match(s)
        if m:
            vol, section = "卷"+m.group(1), m.group(2).strip()
            vols.setdefault(vol, 0)
            continue
        if CIT.search(s):
            buckets["citation"] += 1; continue
        if len(s) <= 12 and not PUNCT.search(s) and "部" not in s and s.strip("□"):
            buckets["accept"] += 1
            vols[vol] = vols.get(vol, 0) + 1
            continue
        if not s.strip("□"):
            buckets["placeholder"] += 1; continue
        if PUNCT.search(s): buckets["punct"] += 1; reject_samples["punct"].append((i+1, s[:30]))
        elif len(s) > 12: buckets["long"] += 1; reject_samples["long"].append((i+1, s[:30]))
        elif "部" in s: buckets["bu"] += 1; reject_samples["bu"].append((i+1, s[:30]))
        else: buckets["other"] += 1
    print("== 太平御览  body_start=%d 总行=%d" % (bs+1, len(lines)))
    print("  卷数=%d  分布: 有子目卷=%d  空目卷=%d" % (len(vols), sum(1 for v in vols.values() if v>0), sum(1 for v in vols.values() if v==0)))
    print("  桶:", buckets)
    for k, samp in reject_samples.items():
        print("  拒样[%s] 前8:" % k)
        for ln, t in samp[:8]: print("    %d %s" % (ln, t))
    return vols

def diag_shuchao():
    lines = load("北堂书钞.txt")
    bs = second_header(lines, VOL_SHUCHAO)
    BR = re.compile(r"【([^】]*)】")
    # 现有条目回查 + 注文切碎抽样
    rows = [ln.rstrip("\n").split("\t") for ln in open(os.path.join(LEX,"entries.tsv"), encoding="utf-8")][1:]
    own = [r for r in rows if r[0]=="北堂书钞"]
    bad_anchor = 0
    labels = []
    for r in own:
        ln = int(r[4])
        if ln < 1 or ln > len(lines) or not lines[ln-1].strip(): bad_anchor += 1; continue
        labels.append(r[3])
    print("== 北堂书钞  body_start=%d 总行=%d 现有条目=%d 坏锚点=%d" % (bs+1, len(lines), len(own), bad_anchor))
    import random
    random.seed(1)
    for r in random.sample(own, 25):
        ln = int(r[4])
        print("  L%d title=%s head=%s" % (ln, r[3], r[5][:24]))

if __name__ == "__main__":
    diag_yulan()
    print()
    diag_shuchao()
