#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""终轮判定：仅接受「原词 / 简繁异体」在 books/ 原文行逐字出现的锚点。

口径（铁律 C4：book+line 双锚可回源，禁估算、禁跨句串入）：
  - 轮1 原词逐字；轮2 opencc 简繁/异体归一；轮3 定义/书证长片段经审计均为现代
    转述，与古籍无逐字对应，本环节不据此落锚（避免伪锚点）。
  - 唯一命中 unique；多处命中 multiHit（首条为首选锚，note 留痕候选数）；
    三轮皆不中 lostAnchor。
只读 assets；产物写 scratch/allusion-anchor-20261204/final.json。
"""
from __future__ import annotations
import json, os, subprocess, tempfile
from pathlib import Path
import opencc

ROOT = Path('/home/user/Doubao/chats/38454122521460994/legado')
ASSETS = ROOT / 'app/src/main/assets'
BOOKS = ASSETS / 'books'
UNRES = ASSETS / '_unresolved'
SCR = ROOT / 'scratch/allusion-anchor-20261204'
T2S = opencc.OpenCC('t2s'); S2T = opencc.OpenCC('s2t')

def load_lost():
    out = []
    for line in open(UNRES / '_allusion_lost_tail_ids.tsv', encoding='utf-8'):
        if line.startswith('#') or not line.strip():
            continue
        c = line.rstrip('\n').split('\t')
        if c[0] == 'id':
            continue
        out.append(c[0])
    return out

def main():
    lost = load_lost()
    ledger = set()
    for line in open(UNRES / 'allusion.tsv', encoding='utf-8'):
        if line.startswith('#'):
            continue
        c = line.rstrip('\n').split('\t')
        if len(c) >= 11:
            ledger.add(c[0])

    active, absent = [], []
    for i in lost:
        t = i.replace('allusion-legacy-', '', 1)
        (active if i in ledger else absent).append((i, t))

    variants = []
    for _, t in active:
        variants += [t, T2S.convert(t), S2T.convert(t)]
    patterns = sorted({p for p in variants if p})

    with tempfile.NamedTemporaryFile('w', suffix='.txt', encoding='utf-8', delete=False) as tf:
        tf.write('\n'.join(patterns) + '\n'); pf = tf.name
    cmd = ['grep', '-nF', '-f', pf] + [str(p) for p in sorted(BOOKS.glob('*.txt'))]
    proc = subprocess.run(cmd, capture_output=True, text=True)

    hits = {t: [] for _, t in active}
    for raw in proc.stdout.splitlines():
        first = raw.find(':'); second = raw.find(':', first + 1)
        if first < 0 or second < 0:
            continue
        fname, ln, text = raw[:first], raw[first+1:second], raw[second+1:]
        for _, t in active:
            if t in text or T2S.convert(t) in text or S2T.convert(t) in text:
                k = (fname, int(ln))
                if k not in [(h[0], h[1]) for h in hits[t]]:
                    hits[t].append((fname, int(ln), text))

    decisions, cnt = [], {'unique': 0, 'multiHit': 0, 'lostAnchor': 0, 'absent': len(absent)}
    for i, t in active:
        hs = hits[t]
        if not hs:
            cls, anchor = 'lostAnchor', ''
        elif len(hs) == 1:
            cls, anchor = 'unique', f'{hs[0][0]}:{hs[0][1]}'
        else:
            cls, anchor = 'multiHit', f'{hs[0][0]}:{hs[0][1]}'
        cnt[cls] += 1
        decisions.append({'id': i, 'term': t, 'class': cls, 'anchor': anchor,
                          'hitCount': len(hs),
                          'evidence': [{'file': f, 'line': ln, 'text': tx[:60]} for f, ln, tx in hs[:3]]})
    for i, t in absent:
        decisions.append({'id': i, 'term': t, 'class': 'absent', 'anchor': '', 'hitCount': 0, 'evidence': []})

    SCR.mkdir(parents=True, exist_ok=True)
    (SCR / 'final.json').write_text(
        json.dumps({'counts': cnt, 'decisions': decisions}, ensure_ascii=False, indent=1),
        encoding='utf-8')
    print('counts:', cnt, 'active', len(active), 'absent', len(absent))

if __name__ == '__main__':
    main()
