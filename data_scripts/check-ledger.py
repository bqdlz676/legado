#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""台账闸（落文适配版）· check-ledger.py

为什么要有它：台账是整套闭环唯一的合拢点——下一轮接手从它读起。如果状态靠自由文本、
证据靠"我处理了"，那"闭环"只是说法。前面几个层都有机器件，唯独这一层没有，等于把
最关键的接头交给了自觉。本闸逐条机械判：状态词必须在白名单内，且条目内必须留得下
至少一类可回查痕迹。

落文存在两套状态词，不许混用（混用等于没有词表）：
  - 问题回执六词（脚本默认）：已修 / 已入队 / 判废 / 待裁 / 已闭环 / 已处置
  - 进度台账七词（必须 --states 显式给）：进行中 / 未开始 / 待裁 / 已闭环 / 判废 / 待拍板 / 已处置
  为什么默认六词：问题回执是本闸主用途；不显式给词表就按六词判，防止进度词混进来
  被当成合法状态放行。词表按子串命中，故「待裁定」可被「待裁」命中。

判定（四态退出码）：
    0 PASS   所有条目状态词合法且带证据
    1 FAIL   有条目缺状态词 / 条目内查不到任何可回查痕迹
    2 EMPTY  台账里没有任何条目（法定空集，不计通过）
    3 ENV    台账文件不存在 / 不是文件 / 读取失败 / 未给台账路径

条目形态（按 "**编号 · 标题** —— 状态" 起头，或 "| 编号 | ... | 状态 |" 表格行）：
    证据可以是该条目附近（同一条目的后续行内）出现的：文件:行号、提交 sha、
    命令（反引号内含 python3/bash/sh/npm/npx/pytest/make/git 等）、或以常见扩展名
    结尾的仓内路径。

用法：
    python3 data_scripts/check-ledger.py
    python3 data_scripts/check-ledger.py --ledger docs/现状/待办总账.md
    python3 data_scripts/check-ledger.py --states "进行中,未开始,待裁,已闭环,判废,待拍板,已处置"
    python3 data_scripts/check-ledger.py --selftest
"""
import argparse
import contextlib
import io
import os
import re
import sys
import tempfile

# 仓库根：脚本在 data_scripts/ 下，上一级即仓库根（与 data_scripts 内其他闸同口径）。
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DEFAULT_LEDGER = 'docs/现状/待办总账.md'

# 问题回执六词：默认词表。
SIX_STATES = ('已修', '已入队', '判废', '待裁', '已闭环', '已处置')
# 进度台账七词：判进度总账时由 --states 显式传入，此处留作自测与口径对照。
PROGRESS_STATES = ('进行中', '未开始', '待裁', '已闭环', '判废', '待拍板', '已处置')

# 条目起头：加粗编号行，或表格行。
ITEM_RE = re.compile(r'^\s*(?:\*\*[^*]+\*\*|\|[^|]+\|)')
# 证据：file:line / sha / 命令 / 路径，四类任一命中即算有可回查痕迹。
EVID_RE = re.compile(
    r'([\w./\-]+\.[A-Za-z0-9]{1,6}:\d+)'          # 文件:行
    r'|(\b[0-9a-f]{7,40}\b)'                       # 提交 sha
    r'|(`[^`]*(?:python3|bash|sh |npm|npx|pytest|make|git )[^`]*`)'  # 命令
    r'|([\w./\-]+\.(?:md|py|sh|json|yml|yaml|kt|java|ts|js|txt))'    # 路径
)
# 条目内允许的续行长度上限，防把下一条吞进来。
MAX_CONT = 12


def parse_items(text):
    """把台账切成条目块：每个条目 = 起头行 + 后续直到下一个起头行。"""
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


def check_text(text, states=SIX_STATES):
    """返回 (errors, n_items, n_ok)。states 按台账类型替换词表；同一份台账内部必须统一，
    两套混用等于没有词表。"""
    items = parse_items(text)
    if not items:
        return None, 0, 0
    errors, ok = [], 0
    for it in items:
        blob = '\n'.join(it['body'])
        head = it['head']
        # 状态词：起头行里出现词表之一（子串命中，兼容「待裁定」这类带注记写法）。
        has_state = any(s in head for s in states)
        # 证据：条目块内任何位置。
        has_evid = bool(EVID_RE.search(blob))
        label = head.strip()[:48]
        if not has_state:
            errors.append('第 %d 行条目无状态词（词表：%s）：%s'
                          % (it['line'], '/'.join(states), label))
        if not has_evid:
            errors.append('第 %d 行条目查不到可回查证据：%s' % (it['line'], label))
        if has_state and has_evid:
            ok += 1
    return errors, len(items), ok


def run(path, states=None):
    if not path:
        print('LEDGER: ENV 必须给 --ledger（默认台账：%s）' % DEFAULT_LEDGER)
        return 3
    full = path if os.path.isabs(path) else os.path.join(ROOT, path)
    if not os.path.isfile(full):
        print('LEDGER: ENV 台账文件不存在：%s' % path)
        return 3
    try:
        text = open(full, encoding='utf-8', errors='replace').read()
    except OSError as exc:
        print('LEDGER: ENV 读取失败：%s' % exc)
        return 3
    errors, n, ok = check_text(text, states or SIX_STATES)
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


def _rc(path, states=None):
    """捕获自测通路的打印，只取退出码，避免自测输出被正文冲刷。"""
    buf = io.StringIO()
    with contextlib.redirect_stdout(buf):
        return run(path, states), buf.getvalue()


def selftest():
    """五通路 + 词表切换回归：正样本 / 无状态词 / 无证据 / 空集 EMPTY / 环境错误 ENV，
    另加进度词表正反向两条，验证 --states 换表真的生效（只测一套词表等于默许另一套
    退化成空判）。"""
    ok = True
    with tempfile.TemporaryDirectory() as td:
        # 通路一：正样本（六词）→ rc=0
        good = os.path.join(td, 'good.md')
        open(good, 'w', encoding='utf-8').write(
            '# 台账\n\n**A1 · 示例问题** —— 已闭环\n证据：docs/a.md:31，提交 `abc1234`\n\n'
            '**A2 · 另一条** —— 待裁\n证据：`bash scripts/x.sh`\n')
        rc, out = _rc(good)
        if rc != 0:
            ok = False; print('[selftest] 正样本未通过：%s' % out.strip())
        else:
            print('[selftest] 通路一 正样本 PASS OK（rc=0）')

        # 通路二：缺状态词 → rc=1
        bad1 = os.path.join(td, 'bad1.md')
        open(bad1, 'w', encoding='utf-8').write(
            '**B1 · 某问题** —— 大概处理了吧\n证据：docs/b.md:9\n')
        rc, out = _rc(bad1)
        if rc != 1:
            ok = False; print('[selftest] 负样本一（无状态词）未判红：rc=%d' % rc)
        else:
            print('[selftest] 通路二 无状态词 FAIL OK（rc=1）')

        # 通路三：有状态词无证据 → rc=1
        bad2 = os.path.join(td, 'bad2.md')
        open(bad2, 'w', encoding='utf-8').write('**C1 · 某问题** —— 已修\n我处理好了。\n')
        rc, out = _rc(bad2)
        if rc != 1:
            ok = False; print('[selftest] 负样本二（无证据）未判红：rc=%d' % rc)
        else:
            print('[selftest] 通路三 无可回查证据 FAIL OK（rc=1）')

        # 通路四：空集 → rc=2
        empty = os.path.join(td, 'empty.md')
        open(empty, 'w', encoding='utf-8').write('# 台账\n\n（暂无）\n')
        rc, out = _rc(empty)
        if rc != 2:
            ok = False; print('[selftest] 空集未返回 EMPTY：rc=%d' % rc)
        else:
            print('[selftest] 通路四 空集 EMPTY OK（rc=2）')

        # 通路五：环境错误（文件不存在）→ rc=3
        rc, out = _rc(os.path.join(td, 'nope.md'))
        if rc != 3:
            ok = False; print('[selftest] 环境错误未返回 ENV：rc=%d' % rc)
        else:
            print('[selftest] 通路五 环境错误 ENV OK（rc=3）')

        # 回归一：进度词表正样本（进行中）必须放行 → rc=0
        prog = os.path.join(td, 'prog.md')
        open(prog, 'w', encoding='utf-8').write(
            '**P1 · 进度项** —— 进行中\n证据：docs/p.md:12，提交 `deadbeef`\n')
        rc, _ = _rc(prog, PROGRESS_STATES)
        if rc != 0:
            ok = False; print('[selftest] 回归一 进度词表正样本被误判：rc=%d' % rc)
        else:
            print('[selftest] 回归一 进度词表正样本 PASS OK（rc=0）')

        # 回归二：六词「已修」在进度词表下必须判无状态词 → rc=1
        prog2 = os.path.join(td, 'prog2.md')
        open(prog2, 'w', encoding='utf-8').write(
            '**P2 · 混用项** —— 已修\n证据：docs/q.md:5\n')
        rc, _ = _rc(prog2, PROGRESS_STATES)
        if rc != 1:
            ok = False; print('[selftest] 回归二 词表切换未生效：rc=%d' % rc)
        else:
            print('[selftest] 回归二 词表切换判红 OK（rc=1）')

    print('LEDGER SELFTEST: %s（五通路：正样本 / 无状态词 / 无证据 / 空集 / 环境错误；另含词表切换正反回归）'
          % ('PASS' if ok else 'FAIL'))
    return 0 if ok else 1


def main():
    ap = argparse.ArgumentParser(description='台账闸：状态词白名单 + 可回查证据')
    ap.add_argument('--ledger', help='台账文件路径（默认 %s）' % DEFAULT_LEDGER)
    ap.add_argument('--states', help='逗号分隔的状态词表（默认六状态词；进度台账请显式给）')
    ap.add_argument('--selftest', action='store_true')
    a = ap.parse_args()
    if a.selftest:
        return selftest()
    states = tuple(s.strip() for s in a.states.split(',') if s.strip()) if a.states else None
    return run(a.ledger or DEFAULT_LEDGER, states)


if __name__ == '__main__':
    sys.exit(main())
