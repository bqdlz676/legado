#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""A 段（写码期）在带质量审计。

为什么存在：B 段用来收集 A 段产出的证据面（报告缺节、假测试、队列见底）。A 段休眠不跑。
本脚本只做审计（status=AUDIT，永远 exit 0），把缺失项汇总成一行末行给主控看，
不作为阻断——阻断会退化成旧机制，与双段模式 A 段定义冲突。
适用条件：只在 B 段跑；A 段按用户口径不查问题，禁用本脚本作为阻断。

四检：
  V1 写码报告必须含「未验证项」与「交接」两节（B 段按这两节排修红）。
  V2 新代码禁 @Ignore / assertTrue(true) 之类恒真断言（假测试比无测试更坏）。
  V3 质量债台账 docs/台账-写码期质量债.md 必须存在且有表头（B 段要按它排序）。
  V4 派单队列 docs/派单队列.md 的「写码期队列」条目数 >= 6（槽空即补，队列不能见底）。

性质声明（体检闸退出码豁免通道）：本脚本只登记不阻断、只读统计、不做机械闸，
属 A 段审计型汇总闸——缺失项汇总成一行末行给主控看，刻意不设 FAIL 出口；
阻断会退化成旧机制，与双段模式 A 段定义冲突。
"""
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DOCS = os.path.join(ROOT, 'docs')
LEDGER = os.path.join(DOCS, '台账-写码期质量债.md')
QUEUE = os.path.join(DOCS, '派单队列.md')
QUEUE_MIN = 6

FAKE_ASSERT = re.compile(r'assertTrue\(\s*true\s*\)|assertTrue\(\s*1\s*==\s*1\s*\)|assertNotNull\(\s*"?"?\s*\)')


def write_reports():
    out = []
    for name in sorted(os.listdir(DOCS)):
        if not name.startswith('写码-') or not name.endswith('.md'):
            continue
        out.append(os.path.join(DOCS, name))
    return out


def v1():
    missing = []
    for p in write_reports():
        txt = open(p, encoding='utf-8', errors='replace').read()
        bad = []
        if '未验证项' not in txt:
            bad.append('缺未验证项')
        if '交接' not in txt:
            bad.append('缺交接')
        if bad:
            missing.append('%s(%s)' % (os.path.basename(p), '/'.join(bad)))
    return missing


def v2():
    hits = []
    for base in ('core/src', 'app/src'):
        for dirpath, _dirs, files in os.walk(os.path.join(ROOT, base)):
            for f in files:
                if not f.endswith('.kt'):
                    continue
                p = os.path.join(dirpath, f)
                try:
                    txt = open(p, encoding='utf-8', errors='replace').read()
                except OSError:
                    continue
                if '@Ignore' in txt:
                    hits.append('%s(@Ignore)' % os.path.relpath(p, ROOT))
                m = FAKE_ASSERT.search(txt)
                if m:
                    hits.append('%s(恒真断言:%s)' % (os.path.relpath(p, ROOT), m.group(0)[:24]))
    return hits


def v3():
    if not os.path.exists(LEDGER):
        return ['台账缺失: docs/台账-写码期质量债.md']
    txt = open(LEDGER, encoding='utf-8', errors='replace').read()
    if '单名' not in txt:
        return ['台账缺表头（需含 单名 列）']
    return []


def v4():
    if not os.path.exists(QUEUE):
        return ['队列文件缺失: docs/派单队列.md']
    txt = open(QUEUE, encoding='utf-8', errors='replace').read()
    idx = txt.find('写码期队列')
    if idx < 0:
        return ['队列缺「写码期队列」段']
    seg = txt[idx:]
    n = len(re.findall(r'^\s*[-*]\s*\*\*W\d+', seg, re.M))
    if n < QUEUE_MIN:
        return ['写码期队列仅 %d 单，低于下限 %d' % (n, QUEUE_MIN)]
    return []


def main():
    fails = []
    for tag, fn in (('V1报告节', v1), ('V2假测试', v2), ('V3台账', v3), ('V4队列', v4)):
        for item in fn():
            fails.append('[%s] %s' % (tag, item))
    print('WRITE-PHASE: status=AUDIT 报告 %d 份' % len(write_reports()))
    if fails:
        for f in fails[:20]:
            print('  WARN ' + f)
        if len(fails) > 20:
            print('  … 另有 %d 条' % (len(fails) - 20))
    print('WRITE-PHASE: %s（A 段只登记不阻断；%d 条待补）'
          % ('WARN' if fails else 'PASS', len(fails)))
    return 0


if __name__ == '__main__':
    sys.exit(main())
