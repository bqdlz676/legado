#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""段位开关闸。为什么存在：三段机制各自有必读件，靠人记必读错件；
段位写进 docs/.phase 一个文件，人手与机器读同一个口子，接棒才稳。
适用条件：每次开工、每次派单前、每次棒末都可跑；--switch 只允许用户点头后由主控执行。

三段口径（2026-12-02 用户拍板）：
  A = 前期写码机制（只写不验，产出全部标「未验证」）
  C = 中间全量验收闸（只证明「跑得通」：全量编译 + 单测全绿 + V 卡逐张对账）
  B = 后期验收机制（判「做得对、好不好看」，门禁分批开闸）
为什么要在 A 与 B 之间插 C：A 段产出从未编译，直接进 B 会让第一轮验收炸出成片编译错，
把「验收品质」稀释成「修编译」。先过 C 证明能跑，B 才有资格谈好坏。
"""
import argparse
import os
import sys
import time

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PHASE = os.path.join(ROOT, 'docs', '.phase')
REQUIRED = {
    # S = 单线模式（2026-12-05 用户令「机制改回来，改成只有一条线的」）；A/C/B 仅回源
    'S': ['docs/机制-单线模式.md', 'docs/机制-总控必读.md',
          'docs/机制-子代理必读.md', 'docs/机制-验收代理必读.md'],
    'A': ['docs/机制-双段模式.md', 'docs/机制-写码期操作手册.md',
          'docs/机制-总控必读-写码期.md', 'docs/机制-子代理必读-写码期.md'],
    'C': ['docs/机制-双段模式.md', 'docs/机制-C段全量验收闸.md',
          'docs/机制-总控必读.md', 'docs/机制-子代理必读.md',
          'docs/机制-验收代理必读.md'],
    'B': ['docs/机制-双段模式.md', 'docs/机制-总控必读.md', 'docs/机制-子代理必读.md',
          'docs/机制-验收代理必读.md'],
}
MARK = {'S': '单线模式', 'A': 'A 段', 'C': 'C 段（全量验收闸）', 'B': 'B 段'}
# 禁用件：A 段禁后期总控必读；C/B 段禁写码期必读，防止两套规程串味
FORBID = {'S': '无', 'A': 'docs/机制-子代理必读.md',
          'C': 'docs/机制-子代理必读-写码期.md',
          'B': 'docs/机制-子代理必读-写码期.md'}


def read_phase():
    if not os.path.exists(PHASE):
        return None
    for line in open(PHASE, encoding='utf-8'):
        s = line.strip()
        if s.startswith('#'):
            continue
        if s in ('S', 'A', 'B', 'C'):
            return s
    return None


def check(phase):
    bad = []
    for rel in REQUIRED[phase]:
        if not os.path.exists(os.path.join(ROOT, rel)):
            bad.append('缺件 %s' % rel)
    for rel in ('docs/当前状态.md', 'docs/接手/00-入口.md'):
        p = os.path.join(ROOT, rel)
        if not os.path.exists(p):
            bad.append('缺件 %s' % rel)
            continue
        head = '\n'.join(open(p, encoding='utf-8').read().split('\n')[:14])
        if 'docs/.phase' not in head:
            bad.append('%s 顶部口径块未写段位判定（docs/.phase）' % rel)
    return bad, FORBID[phase]


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--switch', choices=['S', 'A', 'B', 'C'])
    args = ap.parse_args()
    if args.switch:
        old = read_phase()
        # C 段必须由 A 段进入、且只准一步一跳：防跳段导致「未编译就验收」
        if args.switch == 'B' and old != 'C':
            print('PHASE-SWITCH: 拒绝（A→B 必须经 C 段，当前 %s）' % old)
            return 1
        with open(PHASE, 'w', encoding='utf-8') as f:
            f.write('%s\n# 段位开关（python3 data_scripts/check-phase.py 校验）\n'
                    '# S = 单线模式（现行）｜A/C/B = 旧三段，仅回源\n'
                    '# 切换 %s→%s @ %s（由主控执行，用户点头前提）\n'
                    % (args.switch, old, args.switch, time.strftime('%Y-%m-%d %H:%M')))
        print('PHASE-SWITCH: %s -> %s' % (old, args.switch))
        return 0
    phase = read_phase()
    if phase is None:
        print('PHASE: FAIL（docs/.phase 缺失或未写 S/A/B/C）')
        return 1
    bad, forbid = check(phase)
    for b in bad:
        print('  WARN ' + b)
    print('PHASE: %s（%s）｜必读 %d 件齐=%s｜本段禁用件=%s'
          % (phase, MARK[phase], len(REQUIRED[phase]), 'Y' if not bad else 'N', forbid))
    return 0


if __name__ == '__main__':
    sys.exit(main())
