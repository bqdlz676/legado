#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""机制副本同步器（落文 · 通用机制 v1.0.0）。

为什么要有它（机制不变量 1：单一正文源；副本层只许生成，不许手写）：
仓内 `docs/机制/` 下两份文件是机制骨架的副本。上一轮靠手工拷贝，源已登记落文接入与
继承反馈（`CHANGELOG.md` §接入登记 11 行），副本漏了整节——手抄必然漂移。本脚本把
副本变成"可再生成、可机检"：源在冻结快照目录里，副本由脚本生成，`--check` 逐行比对，
漂了当场判红，不靠人眼比对。

快照与副本对应关系（固定，不读外部配置）：
  源 `docs/机制/骨架-v1.0.0/flow/04-继承协议.md` → 副本 `docs/机制/04-继承协议.md`
  源 `docs/机制/骨架-v1.0.0/CHANGELOG.md`       → 副本 `docs/机制/机制变更日志.md`

生成规则：副本第 1、2 行照录源第 1、2 行；第 3 行插入且只插入一行副本声明；
第 4 行起逐字等于源第 3 行起。除声明行外不得有任何手改。

退出码四态（与 data_scripts 既有门禁同口径，空集不许返回 0）：
  0 PASS   两份副本均与快照同源；
  1 FAIL   存在漂移，打印 文件:行号 与首个不一致行两侧原文；
  2 EMPTY  副本登记表为空（法定空集，不计通过；本脚本登记表固定，防御性出口）；
  3 ENV    快照目录 / 源文件 / 副本文件缺失或读取失败（环境错误，不许按空集静默 PASS）。

用法：
  python3 data_scripts/sync-mechanism-copies.py --check   # 门禁态：只比对，不写盘
  python3 data_scripts/sync-mechanism-copies.py --write   # 按快照重生成两份副本（幂等）
"""
import argparse
import pathlib
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
SNAPSHOT_DIR = ROOT / 'docs/机制/骨架-v1.0.0'

# 副本登记表：(快照内相对路径, 仓内副本相对路径)。为什么写死：两份副本是 v1.0.0 接入
# 的固定落点；换版本时新建快照目录并改本表，不在副本里手改。
COPIES = [
    ('flow/04-继承协议.md', 'docs/机制/04-继承协议.md'),
    ('CHANGELOG.md', 'docs/机制/机制变更日志.md'),
]

DECLARATION = (
    '> 本文件是副本，由 data_scripts/sync-mechanism-copies.py 从 '
    'docs/机制/骨架-v1.0.0/ 生成，手改无效；机制升级时换快照目录并重跑本脚本。'
)


def render_expected(src_text):
    """按生成规则拼出副本应为的全文：前两行照录源，第 3 行声明，其后逐字照录源。

    保留源文件换行风格；源不足两行时按环境错误处理（调用方判 3）。
    """
    src_lines = src_text.splitlines(keepends=True)
    if len(src_lines) < 2:
        return None
    decl_line = DECLARATION + '\n'
    return ''.join([src_lines[0], src_lines[1], decl_line] + src_lines[2:])


def read_text(path):
    """读文本；文件缺失/不可读抛 OSError，由调用方归为 rc=3。"""
    return path.read_text(encoding='utf-8')


def check_one(src_rel, dst_rel):
    """比对一对源/副本。返回 (状态, 消息列表)；状态 ∈ 'ok' / 'diff' / 'env'。"""
    src_path = SNAPSHOT_DIR / src_rel
    dst_path = ROOT / dst_rel
    problems = []

    if not SNAPSHOT_DIR.is_dir():
        return 'env', ['快照目录缺失：%s' % SNAPSHOT_DIR.relative_to(ROOT)]
    if not src_path.is_file():
        return 'env', ['源快照文件缺失：%s' % src_rel]
    if not dst_path.is_file():
        return 'env', ['副本文件缺失：%s' % dst_rel]

    try:
        expected = render_expected(read_text(src_path))
        actual = read_text(dst_path)
    except OSError as exc:
        return 'env', ['读取失败 %s：%s' % (dst_rel, exc)]
    if expected is None:
        return 'env', ['源文件不足两行，无法生成：%s' % src_rel]

    exp_lines = expected.splitlines(keepends=True)
    act_lines = actual.splitlines(keepends=True)
    width = max(len(exp_lines), len(act_lines))
    for i in range(width):
        exp = exp_lines[i] if i < len(exp_lines) else '<文件到此结束>'
        act = act_lines[i] if i < len(act_lines) else '<文件到此结束>'
        if exp != act:
            lineno = i + 1
            problems.append(
                '%s:%d\n    快照应为: %s\n    副本现为: %s'
                % (dst_rel, lineno, exp.rstrip('\n'), act.rstrip('\n'))
            )
            break  # 只报首个不一致行（任务口径：首个不一致行的两侧原文）
    if problems:
        return 'diff', problems
    return 'ok', ['%s 同源（%d 行）' % (dst_rel, len(act_lines))]


def cmd_check():
    if not COPIES:
        print('MECH-COPIES: EMPTY（副本登记表为空，法定空集不计通过）')
        return 2

    env_problems, diff_problems, oks = [], [], []
    for src_rel, dst_rel in COPIES:
        status, msgs = check_one(src_rel, dst_rel)
        if status == 'env':
            env_problems.extend(msgs)
        elif status == 'diff':
            diff_problems.extend(msgs)
        else:
            oks.extend(msgs)

    for m in oks:
        print('MECH-COPIES: ok    %s' % m)
    if env_problems:
        for m in env_problems:
            print('MECH-COPIES: ENV   %s' % m)
        print('MECH-COPIES: ENV（环境错误：快照或文件缺失，不许按空集静默 PASS）')
        return 3
    if diff_problems:
        for m in diff_problems:
            print('MECH-COPIES: FAIL  %s' % m)
        print('MECH-COPIES: FAIL（%d 份副本与 v1.0.0 快照漂移；跑 --write 重生成）'
              % len(diff_problems))
        return 1
    print('MECH-COPIES: PASS（%d 份副本均与 docs/机制/骨架-v1.0.0/ 逐行同源）' % len(oks))
    return 0


def cmd_write():
    if not COPIES:
        print('MECH-COPIES: EMPTY（副本登记表为空，无可写对象）')
        return 2
    if not SNAPSHOT_DIR.is_dir():
        print('MECH-COPIES: ENV 快照目录缺失：%s' % SNAPSHOT_DIR.relative_to(ROOT))
        return 3

    written = []
    for src_rel, dst_rel in COPIES:
        src_path = SNAPSHOT_DIR / src_rel
        dst_path = ROOT / dst_rel
        if not src_path.is_file():
            print('MECH-COPIES: ENV 源快照文件缺失：%s' % src_rel)
            return 3
        try:
            expected = render_expected(read_text(src_path))
        except OSError as exc:
            print('MECH-COPIES: ENV 读取失败 %s：%s' % (src_rel, exc))
            return 3
        if expected is None:
            print('MECH-COPIES: ENV 源文件不足两行：%s' % src_rel)
            return 3
        dst_path.parent.mkdir(parents=True, exist_ok=True)
        dst_path.write_text(expected, encoding='utf-8')
        written.append(dst_rel)

    for m in written:
        print('MECH-COPIES: write  %s（由快照 %s 生成）'
              % (m, dict((d, s) for s, d in COPIES)[m]))
    print('MECH-COPIES: PASS（%d 份副本已重生成；手改无效，重跑 --write 即复原）' % len(written))
    return 0


def main():
    parser = argparse.ArgumentParser(description='机制副本生成与同源校验（v1.0.0 快照）')
    group = parser.add_mutually_exclusive_group()
    group.add_argument('--check', action='store_true', help='只比对，不写盘（门禁态）')
    group.add_argument('--write', action='store_true', help='按快照重生成两份副本')
    args = parser.parse_args()

    # 默认行为与既有闸同口径：不带参数按 --check 判，防止误写。
    if args.write:
        return cmd_write()
    return cmd_check()


if __name__ == '__main__':
    sys.exit(main())
