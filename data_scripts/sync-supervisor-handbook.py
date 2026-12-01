#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""把第十大机制正文同源嵌入监察代理必读，并刷新"重读时间戳"。

为什么需要生成而不是手抄：必读若手抄机制，机制一改就两份漂移，代理按旧机制监督新现实。
这里用 GEN 区间（同 `docs/索引-机制.md` 的既有做法）保证"必读里看到的机制"永远等于
`docs/机制-监察.md` 当前正文；监察闸 M8 会校验两者哈希一致。

用法：
  python3 data_scripts/sync-supervisor-handbook.py           # 同步正文（不刷时间戳）
  python3 data_scripts/sync-supervisor-handbook.py --reread   # 同步 + 刷新 docs/.supervisor-reread
  python3 data_scripts/sync-supervisor-handbook.py --check    # 只校验，不同步（供闸调用）
"""
import hashlib
import os
import sys
import datetime

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
MECH = 'docs/机制-监察.md'
BOOK = 'docs/机制-监察代理必读.md'
STAMP = 'docs/.supervisor-reread'
BEGIN = '<!-- GEN:MECH:BEGIN -->'
END = '<!-- GEN:MECH:END -->'


def sha12(text):
    return hashlib.sha256(text.encode('utf-8')).hexdigest()[:12]


def read(p):
    with open(os.path.join(ROOT, p), encoding='utf-8') as f:
        return f.read()


def write(p, s):
    with open(os.path.join(ROOT, p), 'w', encoding='utf-8') as f:
        f.write(s)


def embedded_body(book):
    """取必读里 GEN 区间内的机制正文（去掉首尾标记行与哈希注释行）。"""
    if BEGIN not in book or END not in book:
        return None
    inner = book.split(BEGIN, 1)[1].split(END, 1)[0]
    lines = [ln for ln in inner.strip('\n').split('\n') if not ln.startswith('<!-- sha12:')]
    return '\n'.join(lines).strip()


def main():
    mech = read(MECH)
    book = read(BOOK)
    if '--check' in sys.argv:
        got = embedded_body(book)
        want = mech.strip()
        if got is None:
            print('HANDBOOK-SYNC: FAIL 必读缺 GEN:MECH 区间')
            return 1
        if got != want:
            print('HANDBOOK-SYNC: FAIL 必读内嵌机制与 %s 不一致（sha %s vs %s）'
                  % (MECH, sha12(got), sha12(want)))
            return 1
        print('HANDBOOK-SYNC: PASS（必读内嵌机制与正文同源 sha12=%s）' % sha12(want))
        return 0

    block = '%s\n<!-- sha12:%s · 由 data_scripts/sync-supervisor-handbook.py 生成，勿手改 -->\n%s\n%s' % (
        BEGIN, sha12(mech.strip()), mech.strip(), END)
    if BEGIN in book:
        head, rest = book.split(BEGIN, 1)
        tail = rest.split(END, 1)[1]
        book = head + block + tail
    else:
        book = book.rstrip('\n') + '\n\n## 附：第十大机制正文（同源嵌入，勿手改；改机制请改 `docs/机制-监察.md` 后重跑同步脚本）\n\n' + block + '\n'
    write(BOOK, book)
    print('HANDBOOK-SYNC: 已同步，sha12=%s' % sha12(mech.strip()))

    if '--reread' in sys.argv:
        ts = datetime.datetime.now().strftime('%Y-%m-%dT%H:%M:%S')
        write(STAMP, '%s %s\n' % (ts, sha12(mech.strip())))
        print('REREAD-STAMP: %s sha12=%s' % (ts, sha12(mech.strip())))
    return 0


if __name__ == '__main__':
    sys.exit(main())
