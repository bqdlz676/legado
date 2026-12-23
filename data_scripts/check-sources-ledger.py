#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""SOURCES 总账零漂移门禁（槽6 新增）。

为什么要有它：
    data_scripts/_cache/SOURCES.tsv 是 _cache 源快照的唯一总账——入库的小件逐字在仓，
    不入库的大件靠总账里的 bytes/sha256 回源校验。此前没有任何对账脚本，台账丢账、
    缓存日志残留都要等下一轮人工清扫才发现（差距清单三、六节）。本闸在 CI 可手动调用，
    机械判两类漂移：台账路径集合与仓内 _cache 跟踪文件集合不一致，或行字段不合法。

判定（退出码）：
    0 PASS   集合一致且全部行字段合法
    1 FAIL   存在孤儿行 / 未登记文件 / 重复路径 / 字段非法
    3 ENV    总账文件不存在或不可读

用法：
    python3 data_scripts/check-sources-ledger.py
    python3 data_scripts/check-sources-ledger.py --rev a49fe36253c33fb0c11d6266bf52edb77225cb5f
        （--rev 按指定提交树 `git ls-tree -r --name-only` 对账，用于基线复核；
          不传则对工作树跟踪集 `git ls-files`）
    python3 data_scripts/check-sources-ledger.py --verify-hashes
        （--verify-hashes 额外按工作树逐件重算 bytes/sha256；_cache 约 2GB，
          默认关闭，只在灾后复核或换机对账时手动开）

口径：
    - 树内文件集合默认取 `git ls-files data_scripts/_cache`（CI 检出即跟踪集）；
      `--rev <commit>` 时取 `git ls-tree -r --name-only <commit> -- data_scripts/_cache`；
      非 git 环境退化为遍历工作目录文件。
    - 总账自身（data_scripts/_cache/SOURCES.tsv）记录的是基线快照体积/摘要，
      改写后工作树内容必然不同，因此自身行只要求在册，不参与实时摘要比对。
"""
import argparse
import hashlib
import os
import re
import subprocess
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CACHE_DIR = os.path.join('data_scripts', '_cache')
LEDGER_REL = os.path.join(CACHE_DIR, 'SOURCES.tsv')
LEDGER_SELF = LEDGER_REL  # 总账自身路径，豁免实时摘要比对
BIG = 50 * 1024 * 1024  # 与 index-sources.py 同口径：50MB 建议线以上记 OUT-OF-REPO

KINDS = {'clone', 'snapshot', 'lockfile'}
VERDICTS = {'REPO', 'OUT-OF-REPO'}
SHA_RE = re.compile(r'[0-9a-f]{64}')
BYTES_RE = re.compile(r'\d+')


def tree_files(rev: str | None = None) -> set:
    """仓内 _cache 文件集合；--rev 走 ls-tree 基线树，否则 ls-files 跟踪集，非 git 环境退化遍历。"""
    try:
        if rev:
            # 基线复核：只列提交树内文件名，不读 2GB 内容
            out = subprocess.run(
                ['git', '-c', 'core.quotepath=false', 'ls-tree', '-r', '--name-only', rev, '--', CACHE_DIR],
                cwd=ROOT, capture_output=True, text=True, check=True,
            )
        else:
            # core.quotepath=false：中文路径默认会被 git 转义成八进制引号，必须关闭否则集合比对全错
            out = subprocess.run(
                ['git', '-c', 'core.quotepath=false', 'ls-files', '--', CACHE_DIR],
                cwd=ROOT, capture_output=True, text=True, check=True,
            )
        return set(p for p in out.stdout.splitlines() if p)
    except (OSError, subprocess.CalledProcessError):
        walked = set()
        base = os.path.join(ROOT, CACHE_DIR)
        for dp, _, fns in os.walk(base):
            for fn in fns:
                rel = os.path.relpath(os.path.join(dp, fn), ROOT)
                walked.add(rel.replace(os.sep, '/'))
        return walked


def parse_ledger(path):
    """解析总账，返回 (rows, errors)。rows: path -> (bytes, sha256, kind/verdict)。"""
    rows = {}
    errors = []
    dup = []
    with open(path, encoding='utf-8') as fh:
        for ln, line in enumerate(fh, 1):
            line = line.rstrip('\n')
            if not line or line.startswith('#'):
                continue
            parts = line.split('\t')
            if len(parts) != 4:
                errors.append('第 %d 行字段数=%d（应为4）: %s' % (ln, len(parts), line[:120]))
                continue
            p, b, h, k = parts
            if not BYTES_RE.fullmatch(b):
                errors.append('第 %d 行 bytes 非法: %s' % (ln, b))
            if not SHA_RE.fullmatch(h):
                errors.append('第 %d 行 sha256 非法: %s' % (ln, h))
            if '/' not in k:
                errors.append('第 %d 行 kind 缺少 verdict: %s' % (ln, k))
            else:
                kind, verdict = k.split('/', 1)
                if kind not in KINDS:
                    errors.append('第 %d 行 kind 非法: %s' % (ln, kind))
                if verdict not in VERDICTS:
                    errors.append('第 %d 行 verdict 非法: %s' % (ln, verdict))
                size = int(b) if BYTES_RE.fullmatch(b) else -1
                if verdict == 'REPO' and size >= BIG:
                    errors.append('第 %d 行 %d 字节超 50MB 却记 REPO: %s' % (ln, size, p))
                if verdict == 'OUT-OF-REPO' and 0 <= size < BIG:
                    errors.append('第 %d 行 %d 字节未超限却记 OUT-OF-REPO: %s' % (ln, size, p))
            if p in rows:
                dup.append(p)
            rows[p] = (int(b) if BYTES_RE.fullmatch(b) else -1, h, k)
    for p in dup:
        errors.append('重复路径: %s' % p)
    return rows, errors


def verify_hashes(rows):
    """可选：按工作树重算非豁免行的 bytes/sha256，返回不一致清单。"""
    mismatch = []
    for p, (size, h, _) in rows.items():
        if p == LEDGER_SELF:
            continue  # 总账自身记录基线快照，改写后必然不同，豁免
        abs_p = os.path.join(ROOT, p)
        if not os.path.isfile(abs_p):
            mismatch.append('%s: 工作树缺失' % p)
            continue
        data = open(abs_p, 'rb').read()
        if len(data) != size:
            mismatch.append('%s: bytes 台账=%d 工作树=%d' % (p, size, len(data)))
        elif hashlib.sha256(data).hexdigest() != h:
            mismatch.append('%s: sha256 不一致' % p)
    return mismatch


def main():
    ap = argparse.ArgumentParser(description='SOURCES 总账零漂移门禁')
    ap.add_argument('--rev', default=None,
                    help='按指定提交树（ls-tree）对账，默认对工作树跟踪集（ls-files）')
    ap.add_argument('--verify-hashes', action='store_true',
                    help='逐件重算 bytes/sha256（约 2GB，默认关）')
    args = ap.parse_args()

    ledger = os.path.join(ROOT, LEDGER_REL)
    if not os.path.isfile(ledger):
        print('ENV: 总账不存在: %s' % LEDGER_REL)
        return 3

    try:
        rows, errors = parse_ledger(ledger)
    except OSError as e:
        print('ENV: 总账不可读: %s' % e)
        return 3

    tree = tree_files(args.rev)
    ledger_only = sorted(set(rows) - tree)
    tree_only = sorted(tree - set(rows))

    for p in ledger_only:
        errors.append('孤儿行（树中不存在）: %s' % p)
    for p in tree_only:
        errors.append('未登记文件: %s' % p)

    if args.verify_hashes:
        errors.extend(verify_hashes(rows))

    print('总账行数: %d；树内 _cache 文件: %d' % (len(rows), len(tree)))
    print('孤儿行: %d；未登记: %d；字段错误: %d' % (
        len(ledger_only), len(tree_only),
        len([e for e in errors if not e.startswith(('孤儿行', '未登记'))])))
    if errors:
        print('FAIL:')
        for e in errors[:200]:
            print('  - ' + e)
        if len(errors) > 200:
            print('  … 其余 %d 条略' % (len(errors) - 200))
        return 1
    print('PASS: SOURCES 总账与树内集合零漂移，字段全部合法。')
    return 0


if __name__ == '__main__':
    sys.exit(main())
