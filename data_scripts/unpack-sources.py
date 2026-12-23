#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""把 sources_chunks/ 还原成 data_scripts/_cache/，并逐项校验 MANIFEST 的 sha256。
为什么：仓里只存目标盘上的分片；任何一台机器 clone 后跑本脚本即得与出仓时逐字节一致的源快照，
   不用再猜哪个源是从哪下的、是不是被改过。
用法：python3 data_scripts/unpack-sources.py            # 全量还原
      python3 data_scripts/unpack-sources.py --verify   # 只校验不写盘
"""
import hashlib, os, subprocess, sys
CH = 'sources_chunks'
DST = 'data_scripts/_cache'
verify_only = '--verify' in sys.argv
rows = []
with open(os.path.join(CH, 'MANIFEST.tsv'), encoding='utf-8') as f:
    for line in f:
        if line.startswith('#') or not line.strip():
            continue
        n, b, h, p = line.rstrip('\n').split('\t')
        rows.append((n, int(b), h, int(p)))
bad = []
for n, b, h, p in rows:
    parts = [os.path.join(CH, n, 'part-%04d.tgz' % i) for i in range(p)]
    miss = [x for x in parts if not os.path.exists(x)]
    if miss:
        bad.append((n, 'MISSING-PART', len(miss))); continue
    hh = hashlib.sha256(); total = 0
    for x in parts:
        with open(x, 'rb') as fh:
            for c in iter(lambda: fh.read(1 << 20), b''):
                hh.update(c); total += len(c)
    if hh.hexdigest() != h or total != b:
        bad.append((n, 'SHA-MISMATCH', total)); continue
    if verify_only:
        print('OK %s %d 片' % (n, p)); continue
    os.makedirs(DST, exist_ok=True)
    gz = subprocess.Popen(['gzip', '-dc'] + parts, stdout=subprocess.PIPE)
    tar = subprocess.Popen(['tar', '-xf', '-'], cwd=DST, stdin=gz.stdout)
    gz.stdout.close(); tar.wait(); gz.wait()
    print('UNPACK %s %d 片' % (n, p))
print('UNPACK-SOURCES: %s（项 %d / 坏 %d）' % ('OK' if not bad else 'FAIL', len(rows), len(bad)))
for x in bad: print('  ✗', *x)
sys.exit(0 if not bad else 1)
