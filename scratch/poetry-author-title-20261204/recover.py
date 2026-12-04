# -*- coding: utf-8 -*-
"""作者缺失 / 题行不可判 三轮回扫 dry-run 分类器（只读写 scratch，不动台账）。

口径：
- 直锚优先：id 自带 book:start-end，先在区间内取最近 ## 头行解析；
- 直锚缺头行 / 头行缺署名段，再三轮探针 grep 同书定位块，向上取最近头行；
- 三轮仍无署名/题名块 → exhausted。
"""
import json, re, os
from opencc import OpenCC
from collections import Counter

ROOT = '/home/user/Doubao/chats/38454122521460994/legado'
UN = ROOT + '/app/src/main/assets/_unresolved/'
BK = ROOT + '/app/src/main/assets/books/'
WORK = ROOT + '/scratch/poetry-author-title-20261204/'

cc = OpenCC('t2s')
PUNCT = '，。！？、；：「」『』（）()《》〈〉【】〔〕[]{}·…—―－~～□　 \t\u3000○◇※●'

def norm(s: str) -> str:
    s = cc.convert(s)
    for p in PUNCT:
        s = s.replace(p, '')
    return s

_raw: dict[str, list[str]] = {}
_nrm: dict[str, list[str]] = {}

def book_lines(book: str):
    if book not in _raw:
        p = BK + book
        if os.path.exists(p):
            ls = open(p, encoding='utf-8').read().splitlines()
            _raw[book] = ls
            _nrm[book] = [norm(x) for x in ls]
        else:
            _raw[book] = None; _nrm[book] = None
    return _raw[book]

def first_line(note: str) -> str:
    m = re.search(r'首行：(.*)$', note)
    return m.group(1).strip() if m else ''

def probes(fl: str) -> list[str]:
    n = norm(fl)
    out = [n[:10], n[4:14], n[-6:]]
    seen, res = set(), []
    for p in out:
        if len(p) >= 4 and p not in seen:
            seen.add(p); res.append(p)
    return res

def header_at(lines, idx):
    i = idx
    while i >= 0:
        if lines[i].startswith('## '):
            return i + 1, lines[i]
        i -= 1
    return None, None

PSEUDO_AUTHORS = {'失撰人名', '佚名', '失名', '不知名', '無名氏', '无名氏'}

def parse_header(header: str):
    body = header[3:].strip()
    if '·' in body:
        title, author = body.rsplit('·', 1)
        return title.strip(), author.strip()
    return body.strip(), ''

def grep_hits(book, fl):
    lines, nrms = _raw[book], _nrm[book]
    hits = []
    used = set()
    for probe in probes(fl):
        for i, nline in enumerate(nrms):
            if probe in nline and i not in used:
                used.add(i)
                hln, hdr = header_at(lines, i)
                hits.append((i + 1, hln, hdr))
        if hits:
            break
    return hits

def direct_header(row):
    lines = book_lines(row['_book'])
    if lines is None:
        return None, None
    for i in range(row['_start'] - 1, min(row['_end'], len(lines))):
        if lines[i].startswith('## '):
            return i + 1, lines[i]
    return None, None

def recover_author(row):
    lines = book_lines(row['_book'])
    fl = first_line(row['note'])
    if lines is None:
        return {'cls': 'exhausted', 'reason': 'book-missing'}
    hln, hdr = direct_header(row)
    hits = []
    if hdr:
        # 直锚优先：区间内头行即本块署名；残缺/缺署直接归耗尽，不用他块作者顶替。
        _, au = parse_header(hdr)
        if au and len(au) >= 2 and au not in PSEUDO_AUTHORS:
            return {'cls': 'unique', 'author': au, 'line': hln, 'anchor': 'direct'}
        reason = 'author-truncated' if au and au not in PSEUDO_AUTHORS else 'header-no-author'
        return {'cls': 'exhausted', 'reason': reason, 'line': hln, 'header': hdr}
    gh = grep_hits(row['_book'], fl)
    hits += gh
    authors = {}
    for _, ln, h in hits:
        if h:
            _, au = parse_header(h)
            if au:
                authors.setdefault(au, ln)
    if not authors:
        return {'cls': 'exhausted', 'reason': 'header-no-author',
                'hits': [(h, ln) for _, ln, h in hits]}
    # 署名门槛：单字为底本残缺所剩姓氏，不可采信为完整姓名，归耗尽。
    full = {a: ln for a, ln in authors.items() if len(a) >= 2 and a not in PSEUDO_AUTHORS}
    if not full:
        return {'cls': 'exhausted', 'reason': 'author-truncated',
                'raw': list(authors.keys()), 'hits': len(hits)}
    if len(full) == 1:
        au, ln = next(iter(full.items()))
        return {'cls': 'unique', 'author': au, 'line': ln, 'anchor': 'grep' if not hdr else 'direct-or-grep'}
    return {'cls': 'multiHit', 'authors': list(full.items()), 'hits': len(hits)}

SYM_HEAD = re.compile(r'^\s*[○◇●※]\s*')

def recover_title(row):
    lines = book_lines(row['_book'])
    fl = first_line(row['note'])
    if lines is None:
        return {'cls': 'exhausted', 'reason': 'book-missing'}
    hln, hdr = direct_header(row)
    hits = []
    if hdr:
        t, _ = parse_header(hdr)
        if t:
            return {'cls': 'unique', 'title': t, 'line': hln, 'anchor': 'direct'}
        return {'cls': 'exhausted', 'reason': 'header-no-title', 'line': hln, 'header': hdr}
    hits += grep_hits(row['_book'], fl)
    titles = {}
    for ln, hln2, h in hits:
        title = None
        if h:
            title, _ = parse_header(h)
        else:
            i = (ln or row['_start']) - 1
            while i >= 0 and i > ln - 12:
                m = SYM_HEAD.match(lines[i])
                if m:
                    title = SYM_HEAD.sub('', lines[i]).strip(); hln2 = i + 1
                    break
                i -= 1
        if title:
            titles.setdefault(title, hln2)
    if not titles:
        return {'cls': 'exhausted', 'reason': 'header-no-title',
                'hits': [(h, ln) for _, ln, h in hits]}
    if len(titles) == 1:
        t, ln = next(iter(titles.items()))
        return {'cls': 'unique', 'title': t, 'line': ln, 'anchor': 'grep' if not hdr else 'direct-or-grep'}
    return {'cls': 'multiHit', 'titles': list(titles.items()), 'hits': len(hits)}

def main():
    auth = json.load(open(WORK + '作者缺失.json', encoding='utf-8'))
    title = json.load(open(WORK + '题行不可判.json', encoding='utf-8'))
    ar, tr = [], []
    for r in auth:
        res = recover_author(r)
        res.update(id=r['id'], book=r['_book'], first=first_line(r['note']))
        ar.append(res)
    for r in title:
        res = recover_title(r)
        res.update(id=r['id'], book=r['_book'], first=first_line(r['note']))
        tr.append(res)
    json.dump(ar, open(WORK + 'author_result.json', 'w', encoding='utf-8'), ensure_ascii=False, indent=1)
    json.dump(tr, open(WORK + 'title_result.json', 'w', encoding='utf-8'), ensure_ascii=False, indent=1)
    print('AUTHOR', dict(Counter(x['cls'] for x in ar)), 'total', len(ar))
    print('  exhausted:', Counter(x['reason'] for x in ar if x['cls'] == 'exhausted'))
    print('TITLE', dict(Counter(x['cls'] for x in tr)), 'total', len(tr))
    print('  exhausted:', Counter(x['reason'] for x in tr if x['cls'] == 'exhausted'))
    for label, res in [('AUTHOR', ar), ('TITLE', tr)]:
        print(label, dict(Counter((x['book'], x['cls']) for x in res)))

if __name__ == '__main__':
    main()
