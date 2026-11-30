#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""门禁 57 空槽即红（2026-11-26 用户质问「怎么每次都要我说满槽位」）。

为什么需要它：槽位空着＝机器闲着，而队列里还有 PENDING；这种"等用户提醒才派单"的停顿
每次都靠人喊才修，必须机械判。判据只有一条：PENDING 存在时 RUNNING 必须等于硬上限 5。
另外补一条反向判据：RUNNING 超过 5 也要红（超编＝并发失控）。

口径来源：`docs/派单队列.md` 表格状态格。硬上限取环境变量 SLOT_CAP，默认 5。
豁免：队列清空（PENDING=0 且 RUNNING=0）时判 PASS 并打印 EMPTY 说明，不判假绿。

用法：python3 data_scripts/check-slot-full.py [--selftest]
退出码：0 PASS；1 FAIL；2 EMPTY（队列空，非同题）。
"""
import re
import sys
import tempfile
import os
import pathlib

ROOT = pathlib.Path(__file__).resolve().parent.parent
QUEUE = ROOT / 'docs' / '派单队列.md'
CAP = int(os.environ.get('SLOT_CAP', '5'))
ROW = re.compile(r'^\|\s*(Q-\d+)\s*\|')


def voided_with_agent(path: pathlib.Path) -> list[tuple[str, str]]:
    """收「状态格写 作废/被作废 但备注里带 agent id」的行。

    为什么单列一条：2026-11-30 实测（事故 D-16）共享台账被并行工作流改写，
    把本工作流仍在跑的行标成「作废（容器重启…）」，于是 SLOT-FULL 的在飞数
    变成别人的数、我的人不算入账。这里不判红（作废可能是真的），只在末行
    前打 WARN，让调度层看得见「被作废但轨迹还活着」的行。
    """
    out = []
    aid_re = re.compile(r'(s_[0-9A-Za-z]{8,})')
    for line in path.read_text(encoding='utf-8').splitlines():
        m = ROW.match(line)
        if not m:
            continue
        cells = [c.strip() for c in line.strip().strip('|').split('|')]
        if len(cells) <= 3:
            continue
        status = cells[3]
        if not re.match(r'^[⛔\s]*作废', status) and '作废' not in status:
            continue
        ids = aid_re.findall(line)
        if ids:
            out.append((m.group(1), ids[0]))
    return out


def parse(path: pathlib.Path) -> tuple[int, int, list[str]]:
    pend = run = 0
    rows = []
    for line in path.read_text(encoding='utf-8').splitlines():
        m = ROW.match(line)
        if not m:
            continue
        cells = [c.strip() for c in line.strip().strip('|').split('|')]
        status = cells[3] if len(cells) > 3 else ''
        if status.startswith('RUNNING'):
            run += 1
        elif status.startswith('PENDING'):
            pend += 1
            rows.append(m.group(1))
    return pend, run, rows


def judge(pend: int, run: int) -> tuple[bool, str]:
    if run > CAP:
        return False, f'RUNNING {run} 超硬上限 {CAP}（并发失控）'
    if pend > 0 and run < CAP:
        return False, f'空槽 {CAP - run} 个，队列仍有 {pend} 条 PENDING 没派'
    if pend == 0 and run == 0:
        return True, 'EMPTY：队列已清空（无 PENDING 无在飞），非空转'
    return True, f'满槽：RUNNING {run}/{CAP}，PENDING {pend}'


def main(argv: list[str]) -> int:
    if '--selftest' in argv:
        cases = [((1, 3), False), ((0, 5), True), ((2, 5), True), ((0, 6), False), ((0, 0), True)]
        ok = True
        for (p, r), want in cases:
            got, why = judge(p, r)
            if got != want:
                print(f'  SELFTEST FAIL pend={p} run={r}: expect {want} got {got} ({why})')
                ok = False
        print('SELFTEST: ' + ('PASS（5 组边界：空槽红/满槽绿/超编红/清空豁免）' if ok else 'FAIL'))
        return 0 if ok else 1
    if not QUEUE.is_file():
        print('SLOT-FULL: FAIL（队列文件不存在）')
        return 1
    p, r, names = parse(QUEUE)
    ok, why = judge(p, r)

    # 作废活体提示（不判红）：状态写「作废」但 agent 轨迹近 30 分钟内有更新 → 可能被并行
    # 工作流误标。为什么只 WARN：作废也可能是真的（代理已死、结果已废），判红会逼人删行。
    import glob as _glob, time as _time
    for qid, aid in voided_with_agent(QUEUE):
        hits = sorted(_glob.glob(os.path.expanduser(
            '~/.doubao/agent_mode/workspace/.sessions/*/agents/%s/system/trajectory.jsonl' % aid)),
            key=os.path.getmtime)
        if not hits:
            continue
        age = (_time.time() - os.path.getmtime(hits[-1])) / 60.0
        if age <= 30:
            print('  WARN  %s 状态写「作废」但 %s 的轨迹 %.0f 分钟前仍在写（疑似被误标，查是不是共享台账被并行工作流改写）'
                  % (qid, aid, age))
    if not ok:
        print('SLOT-FULL: FAIL（' + why + '）')
        if names:
            print('  待派：' + '、'.join(names))
        return 1
    print('SLOT-FULL: PASS（' + why + '）')
    return 0


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
