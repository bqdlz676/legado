#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""check-current-truth.py — 当前值层机械校验

为什么：项目最痛的不是规格多，而是「状态不可信」——同一事实在四处不同版本。
          本脚本保证 docs/现状/ 这一层始终可被验证，否则它就退化成又一份会腐烂的文档。
适用条件：只在 docs/现状/ 三层文件存在时运行；不改任何文件，只判红/绿。

判据（六条，任一不过 exit 1）：
  C1 00-现在.md 存在，且「更新日期：YYYY-MM-DD」格式合法，距今天不超过 7 天
  C2 模块状态.md 恰好 36 个模块数据行
  C3 每行状态词属于六词枚举：已验收/有条件通过/已交付待验/部分落地/未开工/已归档
  C4 证据列若非「—」，其路径必须真实存在（目录或文件）
  C5 模块状态.md 的模块编号集合 == 模块表的模块编号集合（D17 扩项 单列计入）
  C6 00-现在.md 第 6 节「下一步三步」恰好三步
"""
import io
import os
import re
import sys
import datetime

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
NOW = os.path.join(ROOT, 'docs/现状/00-现在.md')
MOD = os.path.join(ROOT, 'docs/现状/模块状态.md')
SPEC = os.path.join(ROOT, 'docs/现状/规格状态.md')
TABLE = os.path.join(ROOT, 'docs/落文-模块契约索引.md')

STATES = {'已验收', '有条件通过', '已交付待验', '部分落地', '未开工', '已归档'}


def read(p):
    with io.open(p, encoding='utf-8') as f:
        return f.read()


def module_rows(text):
    rows = []
    for ln in text.splitlines():
        if not ln.startswith('|'):
            continue
        cells = [c.strip() for c in ln.strip('|').split('|')]
        if len(cells) < 4:
            continue
        if cells[0] in ('模块', '') or cells[1] == '名称':
            continue
        if set(cells[0]) <= set('-: '):
            continue
        rows.append(cells)
    return rows


def table_ids(text):
    # 只在「## 3. 模块表」段内解析，避免把组装单元表 L1-A/L2 之类误收
    parts = text.split('## 3. 模块表', 1)
    body = parts[1] if len(parts) > 1 else text
    body = body.split('\n## ', 1)[0]
    ids = []
    for ln in body.splitlines():
        if not ln.startswith('|'):
            continue
        cell = ln.split('|')[1].strip()
        if not cell or cell == '模块':
            continue
        if set(cell) <= set('-: '):
            continue
        m = re.match(r'^(D14/D15|D17 扩项|M-91|[A-Z]\d{1,2})', cell)
        if m:
            # 「D17 扩项」归一到 D17：它是同一模块的第二行，不是独立编号
            ids.append('D17' if m.group(1) == 'D17 扩项' else m.group(1))
    return ids


def main():
    fails = []
    for p in (NOW, MOD, SPEC):
        if not os.path.exists(p):
            print('CURRENT-TRUTH: FAIL（缺 %s）' % os.path.relpath(p, ROOT))
            return 1

    now = read(NOW)
    m = re.search(r'更新日期：(\d{4}-\d{2}-\d{2})', now)
    if not m:
        fails.append('C1 00-现在.md 缺「更新日期：YYYY-MM-DD」')
    else:
        d = datetime.date.fromisoformat(m.group(1))
        if (datetime.date.today() - d).days > 7:
            fails.append('C1 00-现在.md 更新日期已过 7 天（%s）' % m.group(1))

    rows = module_rows(read(MOD))
    if len(rows) != 36:
        fails.append('C2 模块状态.md 有 %d 个数据行（应为 36）' % len(rows))
    for r in rows:
        if r[2] not in STATES:
            fails.append('C3 %s 状态词非法：%s' % (r[0], r[2]))
        ev = r[3].strip('`')
        if ev and ev != '—':
            if not os.path.exists(os.path.join(ROOT, ev)):
                fails.append('C4 %s 证据路径不存在：%s' % (r[0], ev))

    tids = table_ids(read(TABLE))
    mids = [r[0] for r in rows]
    if sorted(tids) != sorted(mids):
        miss = set(tids) - set(mids)
        extra = set(mids) - set(tids)
        fails.append('C5 模块集合不一致：模块表独有 %s，状态表独有 %s' % (sorted(miss), sorted(extra)))

    sec = now.split('## 6. 下一步三步', 1)
    if len(sec) < 2:
        fails.append('C6 00-现在.md 缺第 6 节「下一步三步」')
    else:
        body = sec[1].split('## 7.', 1)[0]
        steps = [l for l in body.splitlines() if l.startswith('第')]
        if len(steps) != 3:
            fails.append('C6 第 6 节有 %d 步（应为 3）' % len(steps))

    if fails:
        print('CURRENT-TRUTH: FAIL（%d 条）' % len(fails))
        for f in fails:
            print('  - %s' % f)
        return 1
    print('CURRENT-TRUTH: PASS（当前值层 3 份、36 模块、六词状态、证据路径全在）')
    return 0


if __name__ == '__main__':
    sys.exit(main())
