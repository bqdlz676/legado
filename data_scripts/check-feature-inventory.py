#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""check-feature-inventory.py — 功能层清单穷举性机械校验

为什么：视觉面冻结后，「功能面一行不漏」只能靠机械比对，不能靠人眼通读 280 行清单。
适用条件：仅校验 docs/清单-功能层全覆盖-*.md 对 docs/落文-模块契约索引.md 第 3 节模块表的覆盖；
         不校验模块内部功能点是否拆全（那是人工判断，脚本不越界）。

判据：
  - 模块表 36 行每行的模块编号，必须在清单正文里以「**编号 名称」或「编号 」形式出现且落在条目行；
  - 缺任一编号 → exit 1（穷举失败）；
  - 清单出现模块表没有的编号 → 打印警告，exit 0（可能是非模块功能面，允许）。
"""
import io
import re
import sys

MODULE_TABLE = 'docs/落文-模块契约索引.md'
INVENTORY = 'docs/清单-功能层全覆盖-2026-11-30.md'


def load(p):
    with io.open(p, encoding='utf-8') as f:
        return f.read().splitlines()


def module_ids(lines):
    """从模块表取第一列编号；表以 | 开头，跳过表头与分隔行。"""
    ids = []
    started = False
    for ln in lines:
        if ln.startswith('| 模块 |'):
            started = True
            continue
        if not started:
            continue
        if re.match(r'^\|[\s\-|:]+\|$', ln):
            continue
        if not ln.startswith('|'):
            break
        cell = ln.split('|')[1].strip()
        if not cell:
            continue
        # 编号取首段：C2 / C1 / V1 / U10 / D14/D15 / D17 扩项 · N-020 /
        # D23 现状修复 / M-91 接手链 / B2 CI
        m = re.match(r'^(D14/D15|D17 扩项|M-91|[A-Z]\d{1,2}(?:/\d{1,2})?)', cell)
        if m:
            ids.append(m.group(1))
    return ids


def main():
    table = load(MODULE_TABLE)
    inv = load(INVENTORY)
    ids = module_ids(table)
    if not ids:
        print('INVENTORY: FAIL（模块表解析 0 行，检查 :186 段格式）')
        return 1

    body = [ln for ln in inv if ln.strip() and not ln.startswith('# 锚点卡')]
    text = '\n'.join(body)
    missing = []
    for mid in ids:
        # 接受「**1.1 C2 」这类条目行，或「D14/D15」直接出现，或「D17 扩项」
        pat = re.escape(mid)
        if not re.search(pat + r'(?![\d])', text):
            missing.append(mid)

    extra = []
    inv_ids = set(re.findall(r'^\*\*\d+\.\d+ ([A-Z]\d{1,2}(?:/\d{1,2})?|D17 扩项|M-91)', text, re.M))
    for i in inv_ids:
        if i not in ids:
            extra.append(i)

    print('模块表编号 %d 个：%s' % (len(ids), ' '.join(ids)))
    if missing:
        print('INVENTORY: FAIL（清单缺 %d 个模块：%s）' % (len(missing), ' '.join(missing)))
        return 1
    if extra:
        print('警告：清单多出模块表外编号：%s（若非模块功能面请复核）' % ' '.join(sorted(extra)))
    print('INVENTORY: PASS（%d 个模块全部进清单）' % len(ids))
    return 0


if __name__ == '__main__':
    sys.exit(main())
