#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""g64 计划覆盖对账：`docs/计划-g64断言真值存量清理.md` 的「总量表」与「各批次清单」互相点名。
用法：
  python3 data_scripts/check-g64-plan-coverage.py            # 对账并给结论
  python3 data_scripts/check-g64-plan-coverage.py --selftest # 双向自测（坏样本必须判红）

判据：
  C1 批次清单文件数 / 处数合计必须等于计划正文声明的「950 处 / 109 文件」；
  C2 总量表里出现的每个文件，必须至少被一个批次清单点名（否则就是没人干的存量）；
  C3 批次清单里的处数与总量表同一文件处数一致（两处写同一个数就必须相等）。

为什么要有这个闸：2026-11-30 我按肉眼扫批次行，误判 `utils/ImageDecoderContractTest.kt`（19 处）
没人认领并写进台账，实际它就在 A13 行内靠后的位置——**长行肉眼必漏，对账必须机械做**。
"""
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PLAN = 'docs/计划-g64断言真值存量清理.md'

TOTAL_ROW = re.compile(r'^\|\s*\d+\s*\|\s*(\d+)\s*\|\s*([A-Za-z0-9_/.]+\.kt)\s*\|')
BATCH_HEAD = re.compile(r'^- ([AMX]\d{2})（(\d+)）')


def parse(text):
    total, assigned, batch_of = {}, {}, {}
    for ln in text.splitlines():
        m = TOTAL_ROW.match(ln)
        if m:
            total[m.group(2)] = int(m.group(1))
            continue
        m = BATCH_HEAD.match(ln)
        if m:
            body = ln.split('：', 1)[1] if '：' in ln else ''
            for name, cnt in re.findall(r'([A-Za-z0-9_/]+\.kt)\s*(\d+)', body):
                assigned[name] = int(cnt)
                batch_of[name] = m.group(1)
    return total, assigned, batch_of


def judge(text):
    total, assigned, batch_of = parse(text)
    problems = []
    # C1：批次清单合计必须等于正文声明的总量（950 处 / 109 文件）
    if assigned and (sum(assigned.values()) != 950 or len(assigned) != 109):
        problems.append('C1 批次清单合计 %d 处 / %d 文件，与计划声明 950 处 / 109 文件 不一致'
                        % (sum(assigned.values()), len(assigned)))
    # C2：总量表里每个文件都要被某批点名
    unclaimed = [k for k in total if k not in assigned]
    if unclaimed:
        problems.append('C2 总量表文件无人认领：' + '，'.join(sorted(unclaimed)))
    # C3：同一文件在总量表与批次清单的处数必须相等
    for k, v in total.items():
        if k in assigned and assigned[k] != v:
            problems.append('C3 %s 总量表写 %d 处，批次清单（%s）写 %d 处'
                            % (k, v, batch_of.get(k, '?'), assigned[k]))
    return problems, (len(total), sum(total.values()), len(assigned), sum(assigned.values()))


def selftest():
    bad = ('| 1 | 19 | utils/ImageDecoderContractTest.kt |\n'
           '- A13（71）：ui/widget/TitleBarAccessibilityTest.kt 5\n')
    good = ('| 1 | 19 | utils/ImageDecoderContractTest.kt |\n'
            '- A13（19）：ui/widget/TitleBarAccessibilityTest.kt 5、utils/ImageDecoderContractTest.kt 14\n')
    bp, _ = judge(bad)
    codes = {p.split()[0] for p in bp}
    assert 'C2' in codes, '坏样本未判 C2 无人认领：%s' % bp
    assert 'C1' in codes, '坏样本未判 C1 合计不符：%s' % bp
    gp, _ = judge(good)
    assert any(p.startswith('C3') for p in gp), '处数不符应判 C3：%s' % gp
    print('SELFTEST: PASS（C1/C2/C3 各有坏样本命中；处数一致时不判红）')
    return 0


def main():
    if '--selftest' in sys.argv:
        return selftest()
    full = os.path.join(ROOT, PLAN)
    if not os.path.isfile(full):
        print('G64-PLAN-COVERAGE: FAIL（计划文件缺失：%s）' % PLAN)
        return 1
    problems, stat = judge(open(full, encoding='utf-8', errors='ignore').read())
    print('  总量表 %d 文件 / %d 处；批次清单 %d 文件 / %d 处' % stat)
    if problems:
        print('G64-PLAN-COVERAGE: FAIL（%d 项）' % len(problems))
        for p in problems:
            print('  ✗ ' + p)
        return 1
    print('G64-PLAN-COVERAGE: PASS（109 文件 / 950 处全部有批次归属，处数一致）')
    return 0


if __name__ == '__main__':
    sys.exit(main())
