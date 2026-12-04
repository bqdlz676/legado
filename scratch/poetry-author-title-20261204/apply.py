# -*- coding: utf-8 -*-
"""把作者/题行回扫结果写回 poetry.tsv note 尾巴，并生成两份耗尽清单。

铁律：
- 只改 poetry.tsv 的 note 列；其余列逐字不动；
- 只碰 missingFields ∈ {作者缺失, 题行不可判}；词牌缺失/同名同题一行不动；
- 锚点 book+line 均可回源；耗尽清单两列 id/首句。
"""
import csv, json, os, re, hashlib, sys

ROOT = '/home/user/Doubao/chats/38454122521460994/legado'
UN = ROOT + '/app/src/main/assets/_unresolved/'
WORK = ROOT + '/scratch/poetry-author-title-20261204/'

auth = {x['id']: x for x in json.load(open(WORK + 'author_result.json', encoding='utf-8'))}
title = {x['id']: x for x in json.load(open(WORK + 'title_result.json', encoding='utf-8'))}

TARGET = {'作者缺失': auth, '题行不可判': title}

def tail_for(reason: str, res: dict) -> str:
    if reason == '作者缺失':
        if res['cls'] == 'unique':
            return f"回扫候选：《{res['book']}》:{res['line']} 作者={res['author']}"
        return '回扫候选：source_exhausted:作者（三轮回扫无命中）'
    else:
        if res['cls'] == 'unique':
            return f"回扫候选：《{res['book']}》:{res['line']} 题={res['title']}"
        return '回扫候选：source_exhausted:题行（三轮回扫无命中）'

def main():
    dry = '--apply' not in sys.argv
    src = UN + 'poetry.tsv'
    with open(src, encoding='utf-8') as f:
        raw_lines = f.read().splitlines(keepends=True)

    # 第 1 行注释，第 2 行表头；其余数据行
    header_line = raw_lines[1]
    cols = header_line.rstrip('\n').split('\t')
    idx = {c: i for i, c in enumerate(cols)}

    out_lines = [raw_lines[0], raw_lines[1]]
    n_author = n_title = 0
    auth_exhaust, title_exhaust = [], []
    changed = 0

    for line in raw_lines[2:]:
        if not line.strip():
            out_lines.append(line); continue
        row = next(csv.reader([line.rstrip('\n')], delimiter='\t'))
        reason = row[idx['missingFields']]
        rid = row[idx['id']]
        if reason not in TARGET:
            out_lines.append(line); continue
        res = TARGET[reason][rid]
        note = row[idx['note']]
        tail = tail_for(reason, res)
        # 幂等：已带本轮回扫候选尾巴则不重复拼接
        if '回扫候选：' in note:
            new_note = note
        else:
            new_note = note + '；' + tail
        row[idx['note']] = new_note
        out_lines.append('\t'.join(row) + '\n')
        changed += 1
        if reason == '作者缺失':
            n_author += 1
            if res['cls'] != 'unique':
                auth_exhaust.append((rid, res['first']))
        else:
            n_title += 1
            if res['cls'] != 'unique':
                title_exhaust.append((rid, res['first']))

    print(f'author rows touched: {n_author}, title rows touched: {n_title}, changed: {changed}')
    print(f'author exhausted: {len(auth_exhaust)}, title exhausted: {len(title_exhaust)}')

    if dry:
        print('DRY-RUN（加 --apply 落盘）')
        return

    with open(src, 'w', encoding='utf-8') as f:
        f.writelines(out_lines)

    def write_exhaust(name, role, rows, reason_label):
        p = UN + name
        with open(p, 'w', encoding='utf-8') as f:
            f.write(f'# poetry {reason_label}三轮回扫无命中 id 清单（2026-12-04 作者题行收敛轮；role={role}）\n')
            f.write('id\t首句\n')
            for rid, first in rows:
                f.write(f'{rid}\t{first}\n')
        return p, os.path.getsize(p), hashlib.sha256(open(p, 'rb').read()).hexdigest(), len(rows)

    a = write_exhaust('_poetry_author_exhausted_ids.tsv', 'poetry-author-exhausted',
                      auth_exhaust, '作者缺失')
    t = write_exhaust('_poetry_title_exhausted_ids.tsv', 'poetry-title-exhausted',
                      title_exhaust, '题行不可判')
    print('author exhausted file:', a)
    print('title exhausted file:', t)

if __name__ == '__main__':
    main()
