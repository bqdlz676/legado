#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""回执骨架生成（落文适配版）· gen-receipt.py

为什么：回执是回执层的入口，但手写回执每单要五到十分钟，而且最容易漏的就是
"改了哪些文件"——漏了它，回执就失去追溯价值。凡是机器能取的不该让人抄：改动文件
清单与基线提交锚点从版本控制自动取出，人只补读了什么、引用了哪条、跑了什么命令及
输出、未验证什么。

落文适配点：
  - 默认仓库根 = 脚本所在目录的上一级（data_scripts/ 的父目录即仓库根），可用 --repo 覆盖；
  - git 一律带 `-c core.quotepath=false`：落文有大量中文路径，不放开会被转义成
    八进制串（如 `docs/\346\264\276...`），回执里的文件名就无法回查；
  - 仓库还没有任何提交时，版本锚点写 `<无提交>`，不许留空或报错；
  - 回执块标题用「守则回执」，与落文现有报告及 check-report-receipt.py 闸口径一致。

用法：
    python3 data_scripts/gen-receipt.py --staged          # 取暂存区改动
    python3 data_scripts/gen-receipt.py --worktree        # 取工作区全部改动（默认）
    python3 data_scripts/gen-receipt.py --repo . --out 报告.md --append

退出码：0 生成成功 / 3 环境错误（非 git 仓库、取改动失败、没有可取的改动、取不到基线）
"""
import argparse
import os
import subprocess
import sys

# 仓库根：脚本在 data_scripts/ 下，上一级即仓库根。
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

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
    # core.quotepath=false：中文/非 ASCII 路径保持原文，不转义八进制。
    return subprocess.run(['git', '-c', 'core.quotepath=false'] + list(args),
                          cwd=repo, capture_output=True, text=True)


def build(repo, staged):
    if git(repo, 'rev-parse', '--is-inside-work-tree').returncode != 0:
        return None, '不是 git 工作区：%s' % repo
    if staged:
        r = git(repo, 'diff', '--cached', '--name-only')
        if r.returncode != 0:
            return None, r.stderr.strip()
        files = [x.strip().strip('"') for x in r.stdout.splitlines() if x.strip()]
    else:
        rs = [
            git(repo, 'diff', '--name-only'),
            git(repo, 'diff', '--cached', '--name-only'),
            git(repo, 'ls-files', '--others', '--exclude-standard'),
        ]
        if any(x.returncode != 0 for x in rs):
            return None, '取改动失败'
        files = sorted({f.strip().strip('"') for x in rs for f in x.stdout.splitlines() if f.strip()})

    head = git(repo, 'rev-parse', 'HEAD')
    if head.returncode == 0 and head.stdout.strip():
        sha = head.stdout.strip()[:12]
    else:
        # 尚无任何提交（新仓首次提交前）：锚点显式写 <无提交>，不留空。
        sha = '<无提交>'

    if not files:
        return None, '没有可取的改动（暂存与工作区都为空）'
    body = '\n'.join('  - `%s`' % f for f in files)
    return TEMPLATE.format(n=len(files), files=body, sha=sha), None


def main():
    ap = argparse.ArgumentParser(description='回执骨架生成（落文适配版）')
    ap.add_argument('--repo', help='仓库根（默认：脚本上一级目录）')
    ap.add_argument('--staged', action='store_true', help='只取暂存区改动')
    ap.add_argument('--worktree', action='store_true', help='取工作区全部改动（默认）')
    ap.add_argument('--out', help='写入文件（默认打印）')
    ap.add_argument('--append', action='store_true', help='追加到 --out 而不是覆盖')
    a = ap.parse_args()

    repo = a.repo or ROOT
    text, err = build(repo, a.staged and not a.worktree)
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
