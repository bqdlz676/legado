#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""台账闸：每条台账记录必须带六状态词之一 + 至少一类可回查证据。

为什么要有它：台账是整套闭环唯一的合拢点——下一轮接手从它读起。如果它的状态
靠自由文本、证据靠"我处理了"，那"闭环"只是说法。前面几个层都有机器件，唯独
这一层没有，等于把最关键的接头交给了自觉。

判定（四态）：
    0 PASS   所有条目状态词合法且带证据
    1 FAIL   有条目缺状态词 / 状态词不在白名单 / 条目内查不到任何可回查痕迹
    2 EMPTY  台账里没有任何条目（法定空集，不计通过）
    3 ENV    台账文件不存在 / 不是文件 / 读取失败

条目形态（按 "**编号 · 标题** —— 状态" 起头，或 "| 编号 | ... | 状态 |" 表格行）：
    证据可以是该条目附近（同一条目的后续行内）出现的：文件:行号、提交 sha、命令（含 python3/bash/npm 等）、
    或以常见扩展名结尾的仓内路径。

用法：
    python3 scripts/check-ledger.py --ledger docs/台账.md
    python3 scripts/check-ledger.py --selftest
"""
import argparse
import os
import re
import sys
import tempfile

STATES = ('已修', '已入队', '判废', '待裁', '已闭环', '已处置')

# 条目起头：加粗编号行，或表格行
ITEM_RE = re.compile(r'^\s*(?:\*\*[^*]+\*\*|\|[^|]+\|)')
# 证据：file:line / sha / 命令 / 路径
EVID_RE = re.compile(
    r'([\w./\-]+\.[A-Za-z0-9]{1,6}:\d+)'          # 文件:行
    r'|(\b[0-9a-f]{7,40}\b)'                       # 提交 sha
    r'|(`[^`]*(?:python3|bash|sh |npm|npx|pytest|make|git )[^`]*`)'  # 命令
    r'|([\w./\-]+\.(?:md|py|sh|json|yml|yaml|kt|java|ts|js|txt))'    # 路径
)
# 条目内允许的续行长度上限，防把下一条吞进来
MAX_CONT = 12


def parse_items(text):
    """把台账切成条目块：每个条目 = 起头行 + 后续 hasta 下一个起头行。"""
    lines = text.split('\n')
    items, cur = [], None
    for i, ln in enumerate(lines):
        if ITEM_RE.match(ln) and ('——' in ln or ln.lstrip().startswith('|')):
            if cur:
                items.append(cur)
            cur = {'line': i + 1, 'head': ln, 'body': [ln]}
        elif cur is not None:
            if len(cur['body']) < MAX_CONT:
                cur['body'].append(ln)
            else:
                items.append(cur)
                cur = None
    if cur:
        items.append(cur)
    return items


def check_text(text, states=STATES):
    """返回 (errors, n_items, n_ok)。states 允许按台账类型替换词表——
    问题台账用六状态词，进度台账用进度词表；同一份台账内部必须统一，
    两套混用等于没有词表（原项目即因此产生"进行中/已修"并存）。"""
    items = parse_items(text)
    if not items:
        return None, 0, 0
    errors, ok = [], 0
    for it in items:
        blob = '\n'.join(it['body'])
        head = it['head']
        # 状态词：起头行里出现的六词之一
        has_state = any(s in head for s in states)
        # 证据：条目块内任何位置
        has_evid = bool(EVID_RE.search(blob))
        label = head.strip()[:48]
        if not has_state:
            errors.append('第 %d 行条目无六状态词：%s' % (it['line'], label))
        if not has_evid:
            errors.append('第 %d 行条目查不到可回查证据：%s' % (it['line'], label))
        if has_state and has_evid:
            ok += 1
    return errors, len(items), ok


def run(path, states=None):
    if not os.path.isfile(path):
        print('LEDGER: ENV 台账文件不存在：%s' % path)
        return 3
    try:
        text = open(path, encoding='utf-8', errors='replace').read()
    except OSError as exc:
        print('LEDGER: ENV 读取失败：%s' % exc)
        return 3
    errors, n, ok = check_text(text, states or STATES)
    if errors is None:
        print('LEDGER: EMPTY 台账内没有任何条目（法定空集，不计通过）')
        return 2
    if errors:
        print('LEDGER: FAIL 共 %d 条，合规 %d 条，问题 %d 条' % (n, ok, len(errors)))
        for e in errors:
            print('  - ' + e)
        return 1
    print('LEDGER: PASS（%d 条全部带状态词与可回查证据）' % n)
    return 0


def selftest():
    ok = True
    with tempfile.TemporaryDirectory() as td:
        # 正样本
        good = os.path.join(td, 'good.md')
        open(good, 'w', encoding='utf-8').write(
            '# 台账\n\n**A1 · 示例问题** —— 已闭环\n证据：docs/a.md:31，提交 `abc1234`\n\n'
            '**A2 · 另一条** —— 待裁\n证据：`bash scripts/x.sh`\n')
        if run(good) != 0:
            ok = False; print('[selftest] 正样本未通过')
        else:
            print('[selftest] 正样本 PASS 通路 OK')
        # 负样本一：缺状态词
        bad1 = os.path.join(td, 'bad1.md')
        open(bad1, 'w', encoding='utf-8').write('**B1 · 某问题** —— 大概处理了吧\n证据：docs/b.md:9\n')
        if run(bad1) != 1:
            ok = False; print('[selftest] 负样本一（无状态词）未判红')
        else:
            print('[selftest] 负样本一（无六状态词）FAIL 通路 OK')
        # 负样本二：有状态词无证据
        bad2 = os.path.join(td, 'bad2.md')
        open(bad2, 'w', encoding='utf-8').write('**C1 · 某问题** —— 已修\n我处理好了。\n')
        if run(bad2) != 1:
            ok = False; print('[selftest] 负样本二（无证据）未判红')
        else:
            print('[selftest] 负样本二（无可回查证据）FAIL 通路 OK')
        # 空集
        empty = os.path.join(td, 'empty.md')
        open(empty, 'w', encoding='utf-8').write('# 台账\n\n（暂无）\n')
        if run(empty) != 2:
            ok = False; print('[selftest] 空集未返回 EMPTY')
        else:
            print('[selftest] 空集通路 OK（EMPTY rc=2）')
        # 环境错误
        if run(os.path.join(td, 'nope.md')) != 3:
            ok = False; print('[selftest] 环境错误未返回 ENV')
        else:
            print('[selftest] 环境错误通路 OK（ENV rc=3）')
    print('LEDGER SELFTEST: %s（四通路：正样本 / 无状态词 / 无证据 / 空集 / 环境错误）' % ('PASS' if ok else 'FAIL'))
    return 0 if ok else 1


def main():
    ap = argparse.ArgumentParser(description='台账闸：六状态词 + 可回查证据')
    ap.add_argument('--ledger', help='台账文件路径')
    ap.add_argument('--states', help='逗号分隔的状态词表（默认六状态词；进度台账请显式给）')
    ap.add_argument('--selftest', action='store_true')
    a = ap.parse_args()
    if a.selftest:
        return selftest()
    if not a.ledger:
        print('LEDGER: ENV 必须给 --ledger')
        return 3
    states = tuple(s.strip() for s in a.states.split(',') if s.strip()) if a.states else None
    return run(a.ledger, states)


if __name__ == '__main__':
    sys.exit(main())
