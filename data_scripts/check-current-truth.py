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
import argparse
import io
import os
import re
import shutil
import sys
import tempfile
import datetime

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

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


def check(root):
    """核心判定（C1~C6），与生产 main 同口径；root 可指向临时目录供 --selftest 双向夹具。

    为什么抽 root 入参：纯解析函数 read/module_rows/table_ids 一字未动，只把原硬编码的
    ROOT 路径换成入参；生产调用传 ROOT，输入输出与改动前逐行对照不变。
    返回 (fails, missing)：missing 为缺失文件相对路径（生产短路 FAIL 通路），
    fails 为六条判据违规文案列表；二者互斥。
    """
    fails = []
    now_p = os.path.join(root, 'docs/现状/00-现在.md')
    mod_p = os.path.join(root, 'docs/现状/模块状态.md')
    spec_p = os.path.join(root, 'docs/现状/规格状态.md')
    table_p = os.path.join(root, 'docs/落文-模块契约索引.md')

    missing = None
    for p in (now_p, mod_p, spec_p):
        if not os.path.exists(p):
            missing = os.path.relpath(p, root)
            break
    if missing is not None:
        return fails, missing

    now = read(now_p)
    m = re.search(r'更新日期：(\d{4}-\d{2}-\d{2})', now)
    if not m:
        fails.append('C1 00-现在.md 缺「更新日期：YYYY-MM-DD」')
    else:
        d = datetime.date.fromisoformat(m.group(1))
        if (datetime.date.today() - d).days > 7:
            fails.append('C1 00-现在.md 更新日期已过 7 天（%s）' % m.group(1))

    rows = module_rows(read(mod_p))
    if len(rows) != 36:
        fails.append('C2 模块状态.md 有 %d 个数据行（应为 36）' % len(rows))
    for r in rows:
        if r[2] not in STATES:
            fails.append('C3 %s 状态词非法：%s' % (r[0], r[2]))
        ev = r[3].strip('`')
        if ev and ev != '—':
            if not os.path.exists(os.path.join(root, ev)):
                fails.append('C4 %s 证据路径不存在：%s' % (r[0], ev))

    tids = table_ids(read(table_p))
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

    return fails, None


def selftest() -> int:
    """双向自测：合规夹具（36 模块 / 六词枚举 / 证据全在 / 日期 7 天内 / 恰好三步）→ PASS；
    违规夹具逐条打 C1~C6 核心判据 → FAIL；临时目录用完 rmtree 自删，仓内零残留。

    夹具编号用 A1..A37（命中 table_ids 正则 [A-Z]\\d{1,2}），不借用真实模块编号，
    避免与 docs/现状 真身串号；证据列合规样本一律用「—」，不向仓内落任何证据文件。
    """
    states = ['已验收', '有条件通过', '已交付待验', '部分落地', '未开工', '已归档']
    ids = ['A%d' % i for i in range(1, 37)]

    def write_tree(root, *, date=None, rows=None, steps=3, table_ids_override=None,
                   bad_state=None, bad_ev=None):
        os.makedirs(os.path.join(root, 'docs', '现状'), exist_ok=True)
        date = date or datetime.date.today().isoformat()
        now_doc = '# 00-现在（自测夹具）\n\n更新日期：%s\n\n## 6. 下一步三步\n' % date
        for i in range(1, steps + 1):
            now_doc += '第 %d 步，夹具步骤 %d。\n' % (i, i)
        now_doc += '\n## 7. 收尾\n'
        io.open(os.path.join(root, 'docs/现状/00-现在.md'), 'w', encoding='utf-8').write(now_doc)
        io.open(os.path.join(root, 'docs/现状/规格状态.md'), 'w', encoding='utf-8').write('# 规格状态（自测夹具）\n')
        rows = rows if rows is not None else ids
        state_lines = ['| 模块 | 名称 | 状态 | 证据 |', '|---|---|---|---|']
        for idx, mid in enumerate(rows):
            st = bad_state if (bad_state and mid == rows[0]) else states[idx % len(states)]
            ev = bad_ev if (bad_ev and mid == rows[0]) else '—'
            state_lines.append('| %s | 夹具模块%s | %s | %s |' % (mid, mid, st, ev))
        io.open(os.path.join(root, 'docs/现状/模块状态.md'), 'w', encoding='utf-8').write(
            '\n'.join(state_lines) + '\n')
        table = '# 模块契约索引（自测夹具）\n\n## 3. 模块表\n\n| 模块 | 名称 |\n|---|---|\n'
        for mid in (table_ids_override if table_ids_override is not None else rows):
            table += '| %s | 夹具模块%s |\n' % (mid, mid)
        io.open(os.path.join(root, 'docs/落文-模块契约索引.md'), 'w', encoding='utf-8').write(table)

    # 合规样本：六条判据全过 → check 应返回空 fails、无缺失文件。
    tmp = tempfile.mkdtemp(prefix='current-truth-selftest-')
    try:
        write_tree(tmp)
        fails, missing = check(tmp)
        assert missing is None, '合规夹具不应缺文件，实际缺：%s' % missing
        assert not fails, '合规夹具应 PASS，实际违规：%s' % fails
        print('[selftest] 合规夹具 PASS 通路 OK：36 模块 / 六词状态 / 证据全在 / 日期 7 天内 / 恰好三步')
    finally:
        shutil.rmtree(tmp, ignore_errors=True)

    def run_bad(label, crit, **kw):
        tmp = tempfile.mkdtemp(prefix='current-truth-selftest-')
        try:
            write_tree(tmp, **kw)
            fails, missing = check(tmp)
            assert missing is None, '%s 夹具不应缺文件，实际缺：%s' % (label, missing)
            hit = [f for f in fails if f.startswith(crit)]
            assert hit, '%s 判据应 FAIL，实际违规：%s' % (crit, fails)
            print('[selftest] %s FAIL 通路 OK，命中：%s' % (crit, hit[0]))
        finally:
            shutil.rmtree(tmp, ignore_errors=True)

    # 违规 1（C1）：更新日期距今超过 7 天。
    stale = (datetime.date.today() - datetime.timedelta(days=30)).isoformat()
    run_bad('C1', 'C1', date=stale)
    # 违规 2（C2）：数据行 37（应为 36）。
    run_bad('C2', 'C2', rows=ids + ['A37'], table_ids_override=ids + ['A37'])
    # 违规 3（C3）：状态词不在六词枚举内。
    run_bad('C3', 'C3', bad_state='进行中')
    # 违规 4（C4）：证据列非「—」但路径在夹具树内不存在。
    run_bad('C4', 'C4', bad_ev='docs/现状/不存在-夹具证据.md')
    # 违规 5（C5）：模块表比状态表少 A36，集合不一致。
    run_bad('C5', 'C5', table_ids_override=ids[:-1])
    # 违规 6（C6）：第 6 节写成四步（应为三步）。
    run_bad('C6', 'C6', steps=4)

    print('[selftest] 夹具已自删，双向自测通过。')
    return 0


def main():
    ap = argparse.ArgumentParser(description='当前值层机械校验（C1~C6）')
    ap.add_argument('--selftest', action='store_true', help='双向夹具自测，临时目录跑完自删')
    args = ap.parse_args()
    if args.selftest:
        return selftest()
    fails, missing = check(ROOT)
    if missing is not None:
        print('CURRENT-TRUTH: FAIL（缺 %s）' % missing)
        return 1

    if fails:
        print('CURRENT-TRUTH: FAIL（%d 条）' % len(fails))
        for f in fails:
            print('  - %s' % f)
        return 1
    print('CURRENT-TRUTH: PASS（当前值层 3 份、36 模块、六词状态、证据路径全在）')
    return 0


if __name__ == '__main__':
    sys.exit(main())
