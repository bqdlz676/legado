#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""80 事故台账自洽门（g80）· check-incident-ledger.py

为什么要有这一条：`docs/事故清单.md` 是本项目唯一的事故登记处，但它是人手写的散文台账——
2026-11-30 实测三处同时漂移：统计句写「K23/A9/S6/D12、合计 41」，实际已是 25/11/8/13；
A 族章节标题写「共 8 例判废」，实际 11 条；§六 的 K-20/K-21 与 §一 重号。
三处都不是「写错内容」，而是「新增条目时没人回头改合计」——典型记账漂移，验收代理一眼看出，
调度层却没有任何机判拦。所以立三条机械判据：

  C1 编号全局唯一：每条 `- **K-01**` / `A-` / `S-` / `D-` 形条目，编号在同族内不得重复。
     为什么按族判：跨族同号（K-01 与 D-01）是设计允许的族内独立编号。
  C2 统计句与实测一致：形如「K 族 25 条」的数字，必须等于该族 `grep -c` 的条数；若同一行
     出现「合计 N 条」，N 必须等于四族之和。
  C3 章节标题例数与实测一致：形如「（A 族，共 11 例判废）」的例数必须等于 A 族条数。
  C4 处置归类覆盖：每条事故编号必须出现在「已闭环 ✅」「机制化 🔁」「仍未闭环 ⚠」三段
     之一（支持 `K-01~K-08` 区间写法）。为什么：本条闸上线前 D-12~D-17 六条新事故
     已写了处置，却没人把这些编号回填进「机制化」行——事故写了一堆，机制化清单还是
     D-08~D-11，等于「沉淀成判据」只停留在人脑里（W-16 要求每条事故落到判据）。
     为什么单独判标题：标题是滚动时第一眼看到的口径，漂移了比正文漂移更误导。

退出码：0 = 全 PASS；1 = 有判红项。任一条判据读不到数据（文件缺失）也判红，不许静默放行。

用法：
  python3 data_scripts/check-incident-ledger.py          # 判真台账
  python3 data_scripts/check-incident-ledger.py --selftest
"""
import contextlib
import io
import os
import re
import sys
import tempfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
LEDGER = 'docs/事故清单.md'
FAMILIES = ('K', 'A', 'S', 'D')

ENTRY_RE = re.compile(r'^- \*\*([KASD])-(\d+)\*\*', re.M)
COUNT_RE = re.compile(r'([KASD]) 族\s*(\d+)\s*条')
TOTAL_RE = re.compile(r'合计\s*(\d+)\s*条')
TITLE_RE = re.compile(r'（A 族，共\s*(\d+)\s*例判废')


# C4 用：区间写法 `K-01~K-08` 与单点写法 `K-11`（只在处置归类三行内解析）
RANGE_RE = re.compile(r'([KASD])-(\d+)\s*[~～]\s*\1?-(\d+)')
BARE_RE = re.compile(r'([KASD])-(\d+)')


def actual_counts(text):
    """按 `- **X-nn**` 行首前缀数各族条数（与验收代理口径一致：grep -c '^- **A-'）。"""
    counts = {f: 0 for f in FAMILIES}
    for fam, _ in ENTRY_RE.findall(text):
        counts[fam] += 1
    return counts


def judge(text):
    """返回 (problems, notes)。只判可机械核对的三条，不评价事故内容是否写得对。"""
    problems = []
    notes = []
    counts = actual_counts(text)
    notes.append('实测条数：' + ' / '.join('%s 族 %d' % (f, counts[f]) for f in FAMILIES)
                 + ' / 合计 %d' % sum(counts.values()))

    # C1 族内编号唯一
    seen = {}
    for fam, num in ENTRY_RE.findall(text):
        key = (fam, int(num))
        seen[key] = seen.get(key, 0) + 1
    dups = ['%s-%s ×%d' % (f, n, c) for (f, n), c in sorted(seen.items()) if c > 1]
    if dups:
        problems.append('C1 编号重复：' + '，'.join(dups))

    # C2 统计句与实测一致
    for fam, num in COUNT_RE.findall(text):
        if int(num) != counts[fam]:
            problems.append('C2 统计句 %s 族写 %s 条，实测 %d 条' % (fam, num, counts[fam]))
    for num in TOTAL_RE.findall(text):
        if int(num) != sum(counts.values()):
            problems.append('C2 合计写 %s 条，实测 %d 条' % (num, sum(counts.values())))

    # C4 处置归类覆盖（机制化清单必须回填新编号）
    placed = set()
    for line in text.splitlines():
        ls = line.strip().lstrip('-* ').strip()
        if not (ls.startswith('已闭环') or ls.startswith('机制化') or ls.startswith('仍未闭环')):
            continue
        for fam, a, b in RANGE_RE.findall(ls):
            for n in range(int(a), int(b) + 1):
                placed.add((fam, n))
        for fam, n in BARE_RE.findall(ls):
            placed.add((fam, int(n)))
    unplaced = ['%s-%s' % (f, n) for (f, n) in sorted(
        {(f, int(n)) for f, n in ENTRY_RE.findall(text)} - placed)]
    if unplaced:
        problems.append('C4 事故编号未做处置归类（已闭环/机制化/仍未闭环三段都没提到）：'
                        + '，'.join(unplaced))

    # C3 章节标题例数
    for num in TITLE_RE.findall(text):
        if int(num) != counts['A']:
            problems.append('C3 A 族标题写共 %s 例，实测 %d 条' % (num, counts['A']))
    return problems, notes


def main(path=None):
    rel = path or LEDGER
    full = rel if os.path.isabs(rel) else os.path.join(ROOT, rel)
    if not os.path.isfile(full):
        print('INCIDENT-LEDGER: FAIL（台账文件缺失：%s）' % rel)
        return 1
    text = open(full, encoding='utf-8', errors='ignore').read()
    problems, notes = judge(text)
    for n in notes:
        print('  ' + n)
    if problems:
        print('INCIDENT-LEDGER: FAIL（%d 项）' % len(problems))
        for p in problems:
            print('  ✗ ' + p)
        return 1
    print('INCIDENT-LEDGER: PASS（编号唯一 / 统计句与实测一致 / 标题例数一致 / 处置归类全覆盖）')
    return 0


BAD = """## 一、K 族
- **K-01** a
- **K-02** b
## 二、子代理事故（A 族，共 8 例判废）
- **A-01** c
- **A-02** d
- **A-02** e
- 逐条计数：K 族 1 条；A 族 2 条；S 族 0 条；D 族 0 条。合计 41 条。
"""

GOOD = """## 一、K 族
- **K-01** a
- **K-02** b
## 二、子代理事故（A 族，共 2 例判废）
- **A-01** c
- **A-02** d
- 逐条计数：K 族 2 条；A 族 2 条；S 族 0 条；D 族 0 条。合计 4 条。
- 已闭环 ✅：K-01。
- 机制化 🔁：K-02、A-01~A-02。
"""


def selftest():
    """双向自测：坏样本必须同时触发 C1/C2/C3，好样本必须放行。

    为什么三条都要有：只测一条等于默许另外两条退化成空集还报 PASS（本项目已踩过
    「负向自测空转成假 PASS」的坑，见事故 D-08）。
    """
    bad_problems, _ = judge(BAD)
    codes = {p.split()[0] for p in bad_problems}
    assert 'C1' in codes, '坏样本未判 C1 编号重复：%s' % bad_problems
    assert 'C2' in codes, '坏样本未判 C2 统计漂移：%s' % bad_problems
    assert 'C3' in codes, '坏样本未判 C3 标题例数：%s' % bad_problems
    assert 'C4' in codes, '坏样本未判 C4 处置归类缺失：%s' % bad_problems
    good_problems, _ = judge(GOOD)
    assert not good_problems, '好样本被误判：%s' % good_problems
    # 文件路径不存在时不许静默 PASS
    with tempfile.TemporaryDirectory() as td:
        missing = os.path.join(td, 'nope.md')
        buf = io.StringIO()
        with contextlib.redirect_stdout(buf):
            rc = main(missing)
        assert rc == 1, '台账缺失时应判红'
    # C4 单独再验一条：编号齐全但归类漏一条必须判红（防止好样本靠区间蒙过去）
    partial, _ = judge(GOOD.replace('A-01~A-02', 'A-01'))
    assert any(x.startswith('C4') for x in partial), '漏归类一条应判 C4：%s' % partial
    print('SELFTEST: PASS（C1/C2/C3/C4 四判据各有坏样本命中；好样本放行；漏归类单验判红；缺文件判红）')
    return 0


if __name__ == '__main__':
    if '--selftest' in sys.argv:
        sys.exit(selftest())
    sys.exit(main(sys.argv[1] if len(sys.argv) > 1 else None))
