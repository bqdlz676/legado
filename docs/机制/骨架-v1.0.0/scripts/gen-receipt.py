#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""回执骨架生成：把"改了哪些文件、基线是哪次提交"从版本控制里自动取出来，
人只补三样（读了什么、引用了哪条、跑了什么命令及其输出、未验证什么）。

为什么：回执是回执层的入口，但手写回执每单要五到十分钟，而且最容易漏的就是
"改了哪些文件"——漏了它，回执就失去追溯价值。凡是机器能取的不该让人抄。

用法：
    python3 scripts/gen-receipt.py --repo . --staged          # 取暂存区改动
    python3 scripts/gen-receipt.py --repo . --worktree        # 取工作区全部改动
    python3 scripts/gen-receipt.py --repo . --out 报告.md --append

退出码：0 生成成功 / 3 环境错误（非 git 仓库、取不到基线）
"""
import argparse
import os
import subprocess
import sys

TEMPLATE = """## 守则回执

- 读了：<待填：本单必读文件清单>
- 引用条款：<待填：条号 + 逐字原文一句>
- 改动（自动·{n} 个文件）：
{files}
- 版本锚点（自动）：`{sha}`
- 校验：<待填：命令> → <待填：输出摘要>
- 未做：<待填：未验证项，显式列出>
"""


def git(repo, *args):
    return subprocess.run(['git', '-c', 'core.quotepath=false'] + list(args),
                          cwd=repo, capture_output=True, text=True)


def build(repo, staged):
    if git(repo, 'rev-parse', '--is-inside-work-tree').returncode != 0:
        return None, '不是 git 工作区：%s' % repo
    if staged:
        r = git(repo, 'diff', '--cached', '--name-only')
    else:
        r1 = git(repo, 'diff', '--name-only')
        r2 = git(repo, 'diff', '--cached', '--name-only')
        r3 = git(repo, 'ls-files', '--others', '--exclude-standard')
        if any(x.returncode != 0 for x in (r1, r2, r3)):
            return None, '取改动失败'
        names = sorted(set(r1.stdout.split()) | set(r2.stdout.split()) | set(r3.stdout.split()))
        r = type(r1)(args=['x'], returncode=0, stdout='\n'.join(names), stderr='')
    if r.returncode != 0:
        return None, r.stderr.strip()
    files = [x.strip().strip('"') for x in r.stdout.splitlines() if x.strip()]
    head = git(repo, 'rev-parse', 'HEAD')
    sha = head.stdout.strip()[:12] if head.returncode == 0 and head.stdout.strip() else '<无提交>'
    if not files:
        return None, '没有可取的改动（暂存与工作区都为空）'
    body = '\n'.join('  - `%s`' % f for f in files)
    return TEMPLATE.format(n=len(files), files=body, sha=sha), None


def main():
    ap = argparse.ArgumentParser(description='回执骨架生成')
    ap.add_argument('--repo', default='.')
    ap.add_argument('--staged', action='store_true', help='只取暂存区改动')
    ap.add_argument('--worktree', action='store_true', help='取工作区全部改动（默认）')
    ap.add_argument('--out', help='写入文件（默认打印）')
    ap.add_argument('--append', action='store_true', help='追加到 --out 而不是覆盖')
    a = ap.parse_args()

    text, err = build(a.repo, a.staged and not a.worktree)
    if err:
        print('GEN-RECEIPT: ENV %s' % err)
        return 3
    if a.out:
        mode = 'a' if a.append else 'w'
        with open(a.out, mode, encoding='utf-8') as f:
            f.write(('\n' if a.append else '') + text)
        print('GEN-RECEIPT: 已写入 %s（%d 个文件）' % (a.out, text.count('  - `')))
    else:
        print(text)
    return 0


if __name__ == '__main__':
    sys.exit(main())
