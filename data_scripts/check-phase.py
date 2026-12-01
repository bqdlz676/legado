#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""段位开关闸。为什么存在：前/后期两套机制各自有总控必读与子代理必读，靠人记必读错件；
段位写进 docs/.phase 一个文件，人手与机器读同一个口子，接棒才稳。
适用条件：每次开工、每次派单前、每次棒末都可跑；--switch 只允许用户点头后由总控执行。
"""
import argparse
import os
import sys
import time

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PHASE = os.path.join(ROOT, 'docs', '.phase')
REQUIRED = {
    'A': ['docs/机制-双段模式.md', 'docs/机制-写码期操作手册.md',
          'docs/机制-总控必读-写码期.md', 'docs/机制-子代理必读-写码期.md'],
    'B': ['docs/机制-双段模式.md', 'docs/机制-总控必读.md', 'docs/机制-子代理必读.md',
          'docs/机制-验收代理必读.md'],
}
MARK = {'A': 'A 段', 'B': 'B 段'}


def read_phase():
    if not os.path.exists(PHASE):
        return None
    for line in open(PHASE, encoding='utf-8'):
        s = line.strip()
        if s.startswith('#'):
            continue
        if s in ('A', 'B'):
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
    forbid = 'docs/机制-子代理必读.md' if phase == 'A' else 'docs/机制-子代理必读-写码期.md'
    return bad, forbid


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--switch', choices=['A', 'B'])
    args = ap.parse_args()
    if args.switch:
        old = read_phase()
        with open(PHASE, 'w', encoding='utf-8') as f:
            f.write('%s\n# 段位开关（python3 data_scripts/check-phase.py 校验）\n'
                    '# A = 前期写码机制｜B = 后期验收机制\n'
                    '# 切换 %s→%s @ %s（由总控执行，用户点头前提）\n'
                    % (args.switch, old, args.switch, time.strftime('%Y-%m-%d %H:%M')))
        print('PHASE-SWITCH: %s -> %s' % (old, args.switch))
        return 0
    phase = read_phase()
    if phase is None:
        print('PHASE: FAIL（docs/.phase 缺失或未写 A/B）')
        return 1
    bad, forbid = check(phase)
    for b in bad:
        print('  WARN ' + b)
    print('PHASE: %s（%s）｜必读 %d 件齐=%s｜A 段禁用件=%s'
          % (phase, MARK[phase], len(REQUIRED[phase]), 'Y' if not bad else 'N', forbid))
    return 0


if __name__ == '__main__':
    sys.exit(main())
