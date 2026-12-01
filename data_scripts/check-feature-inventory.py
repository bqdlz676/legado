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
import argparse
import io
import os
import re
import shutil
import sys
import tempfile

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


def check(table_lines, inv_lines):
    """核心穷举判定，与生产 main 同口径；入参为行列表，供 --selftest 在临时目录夹具上同口径调用。

    为什么抽成行列表入参：module_ids 解析函数一字未动，只把原 main 里的读文件与判定拆开；
    生产调用 load() 读真身文件后传入，判据、正则、退出口径一律不变。
    返回 (missing, extra, ids, parse_fail)：missing＝清单缺的编号；extra＝表外编号（仅警告）；
    ids＝模块表解析出的编号；parse_fail＝模块表解析 0 行（短路 FAIL 通路）。
    """
    ids = module_ids(table_lines)
    if not ids:
        return [], [], [], True

    body = [ln for ln in inv_lines if ln.strip() and not ln.startswith('# 锚点卡')]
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
    return missing, extra, ids, False


def selftest() -> int:
    """双向自测：合规夹具（模块表编号全部进清单）→ PASS；缺编号 / 模块表解析 0 行 → FAIL；
    表外编号仅进 extra 警告、不升级 FAIL（锁死既有口径）；临时目录用完 rmtree 自删，仓内零残留。
    """
    tmp = tempfile.mkdtemp(prefix='feature-inventory-selftest-')
    try:
        table_lines = ['| 模块 | 名称 |', '|---|---|',
                       '| C1 夹具模块一 | 域一 |', '| C2 夹具模块二 | 域二 |']
        good_inv = ['# 清单（自测夹具）', '**1.1 C1 夹具模块一** 说明一', '**1.2 C2 夹具模块二** 说明二']
        # 夹具落临时目录文件，走生产 load() 读取，避免只在内存里绕过文件解析通路。
        tdir = os.path.join(tmp, 'docs')
        os.makedirs(tdir, exist_ok=True)
        io.open(os.path.join(tdir, 'table.md'), 'w', encoding='utf-8').write('\n'.join(table_lines) + '\n')
        io.open(os.path.join(tdir, 'inventory.md'), 'w', encoding='utf-8').write('\n'.join(good_inv) + '\n')

        missing, extra, ids, parse_fail = check(load(os.path.join(tdir, 'table.md')),
                                                load(os.path.join(tdir, 'inventory.md')))
        assert not parse_fail, '合规夹具模块表不应解析 0 行'
        assert not missing, '合规夹具应 PASS，实际缺编号：%s' % missing
        assert not extra, '合规夹具不应有表外编号，实际：%s' % extra
        print('[selftest] 合规夹具 PASS 通路 OK：%s 全部进清单' % ' '.join(ids))

        # 违规 1（核心穷举判据）：清单只写 C1，缺 C2 → missing 必含 C2。
        bad_inv = ['# 清单（自测夹具）', '**1.1 C1 夹具模块一** 说明一']
        io.open(os.path.join(tdir, 'inventory.md'), 'w', encoding='utf-8').write('\n'.join(bad_inv) + '\n')
        missing, extra, ids, parse_fail = check(load(os.path.join(tdir, 'table.md')),
                                                load(os.path.join(tdir, 'inventory.md')))
        assert not parse_fail, '模块表正常时不应判解析失败'
        assert missing == ['C2'], '缺编号应 FAIL，实际 missing=%s' % missing
        print('[selftest] 缺模块编号 FAIL 通路 OK，命中：%s' % ' '.join(missing))

        # 违规 2：模块表解析 0 行（空表/格式坏）→ parse_fail 短路 FAIL。
        missing, extra, ids, parse_fail = check([], good_inv)
        assert parse_fail, '空模块表应判解析失败 FAIL，实际 ids=%s' % ids
        print('[selftest] 模块表解析 0 行 FAIL 通路 OK')

        # 口径边界：清单多出表外编号 B99 只进 extra 警告，不进 missing、不判 FAIL。
        warn_inv = ['# 清单（自测夹具）', '**1.1 C1 夹具模块一** 说明一',
                    '**1.2 C2 夹具模块二** 说明二', '**1.3 B99 表外编号** 说明三']
        io.open(os.path.join(tdir, 'inventory.md'), 'w', encoding='utf-8').write('\n'.join(warn_inv) + '\n')
        missing, extra, ids, parse_fail = check(load(os.path.join(tdir, 'table.md')),
                                                 load(os.path.join(tdir, 'inventory.md')))
        assert not parse_fail and not missing and 'B99' in extra, \
            '表外编号应仅进 extra 警告，实际 missing=%s extra=%s' % (missing, extra)
        print('[selftest] 表外编号仅警告通路 OK：%s' % ' '.join(extra))
    finally:
        shutil.rmtree(tmp, ignore_errors=True)

    print('[selftest] 夹具已自删，双向自测通过。')
    return 0


def main():
    ap = argparse.ArgumentParser(description='功能层清单穷举性机械校验')
    ap.add_argument('--selftest', action='store_true', help='双向夹具自测，临时目录跑完自删')
    args = ap.parse_args()
    if args.selftest:
        return selftest()
    table = load(MODULE_TABLE)
    inv = load(INVENTORY)
    missing, extra, ids, parse_fail = check(table, inv)
    if parse_fail:
        print('INVENTORY: FAIL（模块表解析 0 行，检查 :186 段格式）')
        return 1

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
