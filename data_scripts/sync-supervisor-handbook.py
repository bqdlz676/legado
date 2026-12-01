#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""刷新监察代理的"重读时间戳"（机制已合并为单文件，不再需要把正文嵌入必读）。

背景：2026-12-01 用户口径「没必要写那么多文件」——原 `机制-监察.md` / `机制-监察代理必读.md`
/ `机制-监察登记.md` 三份已合并为 `docs/机制-监察.md` 一份。因此本脚本只剩一个职责：
按 M9 判据刷新 `docs/.supervisor-reread`（时间戳 + 机制正文哈希前 12 位）。

用法：
  python3 data_scripts/sync-supervisor-handbook.py            # 只打印当前哈希
  python3 data_scripts/sync-supervisor-handbook.py --reread    # 刷新时间戳（监察代理每 30 分钟跑一次）
"""
import datetime
import hashlib
import os
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
MECH = 'docs/机制-监察.md'
STAMP = 'docs/.supervisor-reread'


def sha12(text):
    return hashlib.sha256(text.encode('utf-8')).hexdigest()[:12]


def main():
    with open(os.path.join(ROOT, MECH), encoding='utf-8') as f:
        mech = f.read()
    h = sha12(mech.strip())
    if '--reread' in sys.argv:
        ts = datetime.datetime.now().strftime('%Y-%m-%dT%H:%M:%S')
        with open(os.path.join(ROOT, STAMP), 'w', encoding='utf-8') as f:
            f.write('%s %s\n' % (ts, h))
        print('REREAD-STAMP: %s sha12=%s' % (ts, h))
    else:
        print('MECH-SHA12: %s（机制单文件，%d 行）' % (h, mech.count(chr(10))))
    return 0


if __name__ == '__main__':
    sys.exit(main())
