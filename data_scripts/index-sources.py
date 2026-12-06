#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""源快照总账：给 _cache 下每一个源文件记 路径/字节/sha256/类型/入库判定。
为什么需要：_cache 被 .gitignore 排除，源全在盘上、不在仓里，换机或灾后就「仓内无源」。
解法：小件直接入库，大件入不了（GitHub 单文件 50MB 建议 / 100MB 硬限）就把 sha256 记进仓，
      任何人按 SOURCES.md 的 URL 重下，sha256 一致即等价于原源。
"""
import hashlib, os, sys
ROOT = 'data_scripts/_cache'
BIG = 50 * 1024 * 1024
rows = []
why = {}
for dp, dn, fn in os.walk(ROOT):
    for f in fn:
        p = os.path.join(dp, f)
        try: s = os.path.getsize(p)
        except OSError: continue
        h = hashlib.sha256()
        try:
            with open(p, 'rb') as fh:
                for chunk in iter(lambda: fh.read(1 << 20), b''):
                    h.update(chunk)
        except OSError:
            rows.append((p, s, 'READ-FAIL', 'unreadable')); continue
        kind = 'clone' if '/.git/' in p else ('lockfile' if f.endswith(('.lock', '.cidb')) else 'snapshot')
        verdict = 'REPO' if s < BIG else 'OUT-OF-REPO'
        rows.append((p, s, h.hexdigest(), kind + '/' + verdict))
with open(os.path.join(ROOT, 'SOURCES.tsv'), 'w', encoding='utf-8') as f:
    f.write('# path\tbytes\tsha256\tkind\n')
    f.write('# kind = 类型/入库判定：REPO 可直接入仓，OUT-OF-REPO 超 GitHub 单文件限，按 SOURCES.md 的 URL 重下并用 sha256 校验\n')
    for r in sorted(rows):
        f.write('%s\t%d\t%s\t%s\n' % r)
print('SOURCES.tsv 行 %d' % len(rows))
