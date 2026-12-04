#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""把 final.json 判定写回 _unresolved/allusion.tsv 备注尾巴；只动 note 列。

口径：
  - unique：note 尾追 `；回扫候选：<底本>.txt:<行号>`。
  - multiHit：同上锚点 + `；multiHit: <n> 处候选` 留痕。
  - lostAnchor：note 尾追 `；lostAnchor`。
  - 不改 subject/status/attempts/lastAttemptUtc 等任何既有列；不追加通用复核话术。
另写 `_unresolved/_allusion_lost_anchor_ids.tsv`（仍缺清单，供 aux 登记）。
"""
from __future__ import annotations
import json, os
from pathlib import Path

ROOT = Path('/home/user/Doubao/chats/38454122521460994/legado')
UNRES = ROOT / 'app/src/main/assets/_unresolved'
LEDGER = UNRES / 'allusion.tsv'
SCR = ROOT / 'scratch/allusion-anchor-20261204'

def main():
    dec = json.loads((SCR / 'final.json').read_text(encoding='utf-8'))['decisions']
    by_id = {d['id']: d for d in dec}

    raw = LEDGER.read_text(encoding='utf-8').splitlines(keepends=True)
    out = []
    touched = {'unique': 0, 'multiHit': 0, 'lostAnchor': 0}
    lost_rows = []
    for line in raw:
        if line.startswith('#') or not line.strip():
            out.append(line); continue
        cols = line.rstrip('\n').split('\t')
        if len(cols) < 11:
            out.append(line); continue
        id_ = cols[0]
        d = by_id.get(id_)
        if not d:
            out.append(line); continue
        note = cols[10].rstrip('；')
        if d['class'] == 'unique':
            note = f"{note}；回扫候选：{os.path.basename(d['anchor'])}"
            touched['unique'] += 1
        elif d['class'] == 'multiHit':
            note = f"{note}；回扫候选：{os.path.basename(d['anchor'])}；multiHit: {d['hitCount']} 处候选"
            touched['multiHit'] += 1
        elif d['class'] == 'lostAnchor':
            note = f"{note}；lostAnchor"
            touched['lostAnchor'] += 1
            lost_rows.append((id_, d['term']))
        cols[10] = note
        out.append('\t'.join(cols) + '\n')

    LEDGER.write_text(''.join(out), encoding='utf-8')

    # 仍缺清单（aux 登记用）
    lines = ['# allusion 典故三轮回扫仍无逐字回源锚点的 id 清单（2026-12-04 丢锚补锚轮）\n',
             'id\tsubject\t说明\n']
    for id_, term in lost_rows:
        lines.append(f'{id_}\t{term}\t原词/简繁异体/定义书证三轮均未在 books/ 命中逐字行；待后续底本扩充或人工核源。\n')
    (UNRES / '_allusion_lost_anchor_ids.tsv').write_text(''.join(lines), encoding='utf-8')

    print('touched:', touched, 'lost rows:', len(lost_rows))

if __name__ == '__main__':
    main()
