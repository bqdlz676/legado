#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""未解台账四档构成深挖 —— 只读分析 / 小样本命中实测脚本（20261207）。

用途（与交付报告《未解构成深挖-20261207.md》配套）：
  1. 按 `_index.json` 域清单解析现行台账（people 取 people/part-*.tsv；
     `_retired/` 为退役留痕，不计入现行未解池）。
  2. 对 A 档各候选桶做本地交叉匹配的小样本实测：
       - people 别名/归并候选 vs person.txt / person_alias.txt / person_terms.txt
       - world 条目 vs world_place.txt / world_place_en.txt
       - poetry 作者缺失 vs books/_catalog.tsv 目录作者
       - dict 字头 vs 本地字书（char_dict_cn / char_shuowen / char_pinyin）
       - allusion 条目 vs 本地 books/*.txt 回扫候选 + allusion.txt
       - entity 条目 vs 本地 entity 分表
  3. 样本口径：各桶前 N 条（确定性、可复跑）；不联网、不编译、不回写任何数据文件。

红线遵守：本脚本只读 assets 下文件；不写 books/、不碰 data_manifest.json；
不执行 git add/commit/push。运行：`python3 data_scripts/analyze-unresolved-tiers-20261207.py`。
"""
import glob
import os
import re

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, 'app', 'src', 'main', 'assets')
UNRES = os.path.join(ASSETS, '_unresolved')


def load_set(path, col=0, skip=1):
    s = set()
    if not os.path.exists(path):
        return s
    for i, line in enumerate(open(path, encoding='utf-8')):
        if i < skip:
            continue
        parts = line.rstrip('\n').split('\t')
        if parts and parts[0]:
            s.add(parts[col])
    return s


def ledger_rows(dom):
    p = os.path.join(UNRES, dom + '.tsv')
    if not os.path.exists(p):
        return
    for line in open(p, encoding='utf-8'):
        if line.startswith('#') or not line.strip() or line.startswith('id\t'):
            continue
        r = line.rstrip('\n').split('\t')
        if len(r) >= 11:
            yield r


def people_rows():
    for p in sorted(glob.glob(UNRES + '/people/part-*.tsv')):
        for line in open(p, encoding='utf-8'):
            if line.startswith('#') or not line.strip() or line.startswith('id\t'):
                continue
            r = line.rstrip('\n').split('\t')
            if len(r) >= 11:
                yield r


def main():
    # 本地名册索引
    names = load_set(ASSETS + '/person.txt', 0, 1)
    zi = load_set(ASSETS + '/person.txt', 1, 1)
    alias_target = {}
    for line in open(ASSETS + '/person_alias.txt', encoding='utf-8'):
        if line.startswith('#'):
            continue
        p = line.rstrip('\n').split('\t')
        if len(p) >= 2:
            alias_target[p[0]] = p[1]
    alias_names = set(alias_target)
    terms = load_set(ASSETS + '/person_terms.txt', 0, 0)

    def hit_roster(token):
        return (token in names or token in zi or token in alias_names
                or token in alias_target.values() or token in terms)

    # A1 people-alias 样本 300
    alias_rows = [r for r in people_rows() if r[3].startswith('别名有书证')][:300]
    h = sum(1 for r in alias_rows if hit_roster(r[2].split('#')[0].strip()))
    print(f'[A1 people-alias 样本={len(alias_rows)}] 本地名册命中={h} '
          f'命中率={h/len(alias_rows)*100:.1f}%')

    # A1b people-review 全量（next 含本地源）
    review = [r for r in people_rows()
              if '本地公版原文回目' in r[5] or '本地 person_alias' in r[5]]
    rh = sum(1 for r in review if hit_roster(r[2]))
    print(f'[A1b people-review 全量={len(review)}] 本地名册命中={rh} '
          f'命中率={rh/max(1,len(review))*100:.1f}%')

    # A2 world 全量对本地世界地名表（大小写归一）
    en = {}
    for line in open(ASSETS + '/world_place_en.txt', encoding='utf-8'):
        if line.startswith('#'):
            continue
        p = line.rstrip('\n').split('\t')
        if len(p) >= 2:
            en[p[0].strip().lower()] = p[1]
    zh = load_set(ASSETS + '/world_place.txt', 0, 1)
    w = list(ledger_rows('world'))
    wh = sum(1 for r in w if r[2].lower() in en or r[2] in zh)
    print(f'[A2 world 全量={len(w)}] 本地世界地名表命中={wh} '
          f'命中率={wh/len(w)*100:.2f}%')

    # A3 poetry 作者缺失样本 200：目录是否有可继承作者
    cat = {}
    for line in open(ASSETS + '/books/_catalog.tsv', encoding='utf-8'):
        if line.startswith('#'):
            continue
        p = line.rstrip('\n').split('\t')
        if len(p) >= 7:
            cat[p[0]] = p[6]
    pa = [r for r in ledger_rows('poetry') if r[3] == '作者缺失'][:200]
    ch = 0
    for r in pa:
        m = re.search(r'([^:]+)\.txt', r[0])
        if m and cat.get(m.group(1) + '.txt') not in (None, '', '待核'):
            ch += 1
    print(f'[A3 poetry-作者 样本={len(pa)}] 目录有可继承作者={ch} '
          f'占比={ch/len(pa)*100:.1f}%')

    # A4 dict 样本 300：本地字书是否已收且有释义
    ch_mean = {}
    for line in open(ASSETS + '/dict/char_dict_cn.tsv', encoding='utf-8'):
        if line.startswith('#'):
            continue
        p = line.rstrip('\n').split('\t')
        if len(p) >= 3:
            ch_mean[p[0]] = p[2]
    cp = list(ledger_rows('dict'))[:300]
    dh = sum(1 for g in cp if g[2] in ch_mean and ch_mean[g[2]].strip())
    print(f'[A4 dict 样本={len(cp)}] 本地字书已有成训={dh} '
          f'占比={dh/len(cp)*100:.1f}%')

    # A5 allusion 样本 200：note 回扫候选文件是否在本地 books/
    books_files = {os.path.basename(x) for x in glob.glob(ASSETS + '/books/*.txt')}
    subj = {l.split('\t')[0] for l in open(ASSETS + '/allusion.txt', encoding='utf-8')
            if not l.startswith('#')}
    ar = list(ledger_rows('allusion'))[:200]
    ah = 0
    for r in ar:
        cands = re.findall(r'([^《》:\s;]+\.txt)', r[10])
        if any(c in books_files for c in cands) or r[2] in subj:
            ah += 1
    print(f'[A5 allusion 样本={len(ar)}] 本地可回扫/已在典故表={ah} '
          f'占比={ah/len(ar)*100:.1f}%')

    # A6 entity 样本 200：subject 是否落在本地 entity 分表
    ent_local = set()
    for p in glob.glob(ASSETS + '/entity/*.tsv'):
        for line in open(p, encoding='utf-8'):
            if line.startswith('#'):
                continue
            ent_local.add(line.split('\t')[0])
    er = list(ledger_rows('entity'))[:200]
    eh = sum(1 for r in er if r[2] in ent_local)
    print(f'[A6 entity 样本={len(er)}] 本地分表已见={eh} '
          f'占比={eh/len(er)*100:.1f}%')


if __name__ == '__main__':
    main()
