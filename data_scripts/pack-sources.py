#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""把 _cache 里全部源快照打成 ≤45MB 分片入仓。
为什么：GitHub 单文件 50MB 建议 / 100MB 硬限，5.4GB 一次性进不去；
   分片后每片可入库，配合 manifest 的 sha256 与 unpack-sources.py 可逐字节复原。
   克隆仓的 .git 目录不入包（那是上游仓库元数据，不是数据源本体；工作树入包）。
"""
import hashlib, os, subprocess, sys
SRC = 'data_scripts/_cache'
OUT = 'sources_chunks'
PART = 45 * 1024 * 1024
os.makedirs(OUT, exist_ok=True)
man = []
items = sorted(os.listdir(SRC))
for it in items:
    if it in ('SOURCES.tsv',) or it.startswith('.'):
        continue
    p = os.path.join(SRC, it)
    if os.path.isfile(p) and os.path.getsize(p) > 45 * 1024 * 1024:
        src_arg = p; targets = [p]
    elif os.path.isdir(p):
        src_arg = p; targets = [p]
    else:
        continue
    name = it.replace('/', '_')
    d = os.path.join(OUT, name)
    os.makedirs(d, exist_ok=True)
    tar = subprocess.Popen(['tar', '-cf', '-', '--exclude=.git', it], cwd=SRC, stdout=subprocess.PIPE)
    gz = subprocess.Popen(['gzip', '-1', '-c'], stdin=tar.stdout, stdout=subprocess.PIPE)
    tar.stdout.close()
    h = hashlib.sha256(); total = 0; idx = 0; cur = None; cur_bytes = 0
    while True:
        buf = gz.stdout.read(1 << 20)
        if not buf: break
        h.update(buf); total += len(buf)
        if cur is None or cur_bytes + len(buf) > PART:
            if cur: cur.close()
            cur = open(os.path.join(d, 'part-%04d.tgz' % idx), 'wb'); idx += 1; cur_bytes = 0
        cur.write(buf); cur_bytes += len(buf)
    if cur: cur.close()
    gz.wait(); tar.wait()
    man.append((it, total, h.hexdigest(), idx))
    print('%s  %.1fMB  %d 片' % (it, total / 2**20, idx), flush=True)
with open(os.path.join(OUT, 'MANIFEST.tsv'), 'w', encoding='utf-8') as f:
    f.write('# name\tbytes(gzip)\tsha256(gzip-stream)\tparts\n')
    for r in man: f.write('%s\t%d\t%s\t%d\n' % r)
print('DONE %d 项 合计 %.2f GB' % (len(man), sum(r[1] for r in man) / 2**30))
