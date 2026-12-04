#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""20261204 典故丢锚回扫补锚 · 只读扫描，不落主表。

三轮匹配口径（结论必须可在 books/ 原文行 grep 到逐字子串）：
  轮1 原词逐字；轮2 简繁/异体归一再匹配；轮3 定义/书证里最长连续中文片段 ≥6 字。
命中唯一 -> unique；命中多处 -> multiHit（按出处书名别名优先，否则取首条）；
三轮皆不中 -> lostAnchor。
只读：allusion.txt / dict/allusion_full.tsv / dict/allusion_delta.tsv / books/。
"""
from __future__ import annotations
import json, re, subprocess, tempfile
from pathlib import Path

ROOT = Path('/home/user/Doubao/chats/38454122521460994/legado')
ASSETS = ROOT / 'app/src/main/assets'
BOOKS = ASSETS / 'books'
UNRES = ASSETS / '_unresolved'
SCR = ROOT / 'scratch/allusion-anchor-20261204'

CJK = re.compile(r'[一-鿿，。、；：？！“”‘’（）《》]{6,}')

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

def load_ledger_ids():
    ids = set()
    for line in open(UNRES / 'allusion.tsv', encoding='utf-8'):
        if line.startswith('#'):
            continue
        c = line.rstrip('\n').split('\t')
        if len(c) >= 11:
            ids.add(c[0])
    return ids

def load_source():
    defm, usem = {}, {}
    for line in open(ASSETS / 'allusion.txt', encoding='utf-8'):
        c = line.rstrip('\n').split('\t')
        if len(c) >= 5:
            defm[c[0]] = {'def': c[2], 'src': c[3], 'conf': c[4]}
    for fn in ('dict/allusion_full.tsv', 'dict/allusion_delta.tsv'):
        p = ASSETS / fn
        if not p.exists():
            continue
        for line in open(p, encoding='utf-8'):
            if line.startswith('#'):
                continue
            c = line.rstrip('\n').split('\t')
            if len(c) >= 4:
                usem.setdefault(c[0], c[3])
    return defm, usem

def grep_fragments(patterns: list[str]) -> dict[str, list[tuple[str, int, str]]]:
    """patterns -> {fragment: [(file, lineno, line), ...]}；grep -F 逐字。"""
    patterns = [p for p in dict.fromkeys(patterns) if p]
    res = {p: [] for p in patterns}
    if not patterns:
        return res
    with tempfile.NamedTemporaryFile('w', suffix='.txt', encoding='utf-8', delete=False) as tf:
        tf.write('\n'.join(patterns) + '\n')
        pf = tf.name
    cmd = ['grep', '-nF', '-f', pf]
    cmd += [str(p) for p in sorted(BOOKS.glob('*.txt'))]
    proc = subprocess.run(cmd, capture_output=True, text=True)
    for raw in proc.stdout.splitlines():
        # file:lineno:line（文件名不含冒号）
        first = raw.find(':')
        second = raw.find(':', first + 1)
        if first < 0 or second < 0:
            continue
        fname, lineno, text = raw[:first], raw[first+1:second], raw[second+1:]
        for p in patterns:
            if p in text:
                res[p].append((fname, int(lineno), text))
    return res

def main():
    lost = load_lost()
    ledger = load_ledger_ids()
    defm, usem = load_source()

    active, absent = [], []
    for i in lost:
        term = i.replace('allusion-legacy-', '', 1)
        (active if i in ledger else absent).append((i, term))

    # 轮1+2：原词 / 简繁异体
    variants = []
    for _, t in active:
        variants += [t]
        try:
            import opencc
            variants.append(opencc.OpenCC('t2s').convert(t))
            variants.append(opencc.OpenCC('s2t').convert(t))
        except Exception:
            pass
    hit_var = grep_fragments(variants)

    # 轮3：定义 / 书证里的长中文片段
    frags = []
    for _, t in active:
        blob = (defm.get(t, {}).get('def', '') + ' ' + usem.get(t, ''))
        for m in CJK.findall(blob):
            run = m.strip('，。、；：？！“”‘’（）《》')
            if len(run) >= 6 and run != t:
                frags.append(run)
    hit_frag = grep_fragments(frags)

    decisions = []
    cnt = {'unique': 0, 'multiHit': 0, 'lostAnchor': 0, 'absent': len(absent)}
    for i, t in active:
        hits = []
        # 轮1/2
        for cand in {t,
                     __import__('opencc').OpenCC('t2s').convert(t),
                     __import__('opencc').OpenCC('s2t').convert(t)}:
            hits += hit_var.get(cand, [])
        # 轮3
        blob = (defm.get(t, {}).get('def', '') + ' ' + usem.get(t, ''))
        for m in CJK.findall(blob):
            run = m.strip('，。、；：？！“”‘’（）《》')
            if len(run) >= 6 and run != t:
                hits += hit_frag.get(run, [])
        # 去重 (file,line)
        uniq = []
        seen = set()
        for f, ln, text in hits:
            k = (f, ln)
            if k not in seen:
                seen.add(k)
                uniq.append((f, ln, text))
        if not uniq:
            cls = 'lostAnchor'
            anchor = ''
        elif len(uniq) == 1:
            cls = 'unique'
            anchor = f'{uniq[0][0]}:{uniq[0][1]}'
        else:
            cls = 'multiHit'
            anchor = f'{uniq[0][0]}:{uniq[0][1]}'
        cnt[cls] += 1
        decisions.append({
            'id': i, 'term': t, 'class': cls, 'anchor': anchor,
            'hits': [{'file': f, 'line': ln, 'text': text[:60]} for f, ln, text in uniq[:5]],
            'hitCount': len(uniq),
            'def': defm.get(t, {}).get('def', ''),
            'use': usem.get(t, ''),
        })

    for i, t in absent:
        decisions.append({'id': i, 'term': t, 'class': 'absent', 'anchor': '',
                          'hits': [], 'hitCount': 0})

    SCR.mkdir(parents=True, exist_ok=True)
    (SCR / 'decisions.json').write_text(
        json.dumps({'counts': cnt, 'decisions': decisions}, ensure_ascii=False, indent=1),
        encoding='utf-8')
    print('counts:', cnt)
    print('active', len(active), 'absent', len(absent))

if __name__ == '__main__':
    main()
