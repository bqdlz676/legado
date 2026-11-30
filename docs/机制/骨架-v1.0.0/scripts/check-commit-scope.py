#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""提交范围自检（g01）：暂存区里的文件必须全部在"本单声明"之内。

为什么要有它：逐文件 add 仍然会带入别人写在同一文件里的改动；而在多代理共用
一个工作区时，更常见的是"A 先 add、B 后 commit"，把 A 的半成品一起带走。
门禁只能查"声明与实际不一致"，查不出"两单产物被同一提交带走"——所以它只是
下限，不是全部。

用法：
    python3 scripts/check-commit-scope.py --declared 报告文件.md
    python3 scripts/check-commit-scope.py --declared "a.py,b.md"
    python3 scripts/check-commit-scope.py --selftest

退出码（四态）：
    0 PASS   暂存集合 ⊆ 声明集合，且暂存非空
    1 FAIL   出现未声明文件
    2 EMPTY  暂存区为空（没有可检查对象，不许当通过）
    3 ENV    不是 git 仓库 / 声明为空 / git 命令失败
"""
import argparse
import os
import re
import subprocess
import sys
import tempfile

# 声明文件里出现的路径候选：反引号包裹或以常见扩展名结尾的相对路径
PATH_RE = re.compile(r'(?:[\w./\-]+\.[A-Za-z0-9]{1,6})')


def run(cmd, cwd):
    return subprocess.run(cmd, cwd=cwd, capture_output=True, text=True)


def staged_files(repo):
    r = run(['git', 'diff', '--cached', '--name-only'], repo)
    if r.returncode != 0:
        return None, r.stderr.strip()
    return [ln for ln in r.stdout.splitlines() if ln.strip()], None


def parse_declared(declared_arg, repo):
    """声明来源三种形态：逗号清单 / 报告文档（.md/.txt，从中提取路径）/ 单个文件路径。
    只有文档形态才做正则抽取；其余一律当"文件路径清单"，避免把 'a.py' 误读成文档。"""
    if ',' in declared_arg:
        return [x.strip() for x in declared_arg.split(',') if x.strip()]
    if declared_arg.lower().endswith(('.md', '.markdown', '.txt')):
        p = declared_arg if os.path.isabs(declared_arg) else os.path.join(repo, declared_arg)
        if not os.path.exists(p):
            return None  # 报告不存在属于环境问题，不许静默退化
        text = open(p, encoding='utf-8', errors='replace').read()
        return sorted(set(PATH_RE.findall(text)))
    return [declared_arg]


def check(repo, declared_arg):
    if run(['git', 'rev-parse', '--is-inside-work-tree'], repo).returncode != 0:
        print('COMMIT-SCOPE: ENV 不是 git 工作区：%s' % repo)
        return 3
    declared = parse_declared(declared_arg, repo)
    if declared is None:
        print('COMMIT-SCOPE: ENV 声明来源不可读：%s' % declared_arg)
        return 3
    if not declared:
        print('COMMIT-SCOPE: ENV 声明为空，无法判定')
        return 3
    staged, err = staged_files(repo)
    if staged is None:
        print('COMMIT-SCOPE: ENV git 失败：%s' % err)
        return 3
    if not staged:
        print('COMMIT-SCOPE: EMPTY 暂存区为空，无可检查对象（不计通过）')
        return 2
    extra = [f for f in staged if f not in declared]
    if extra:
        print('COMMIT-SCOPE: FAIL 暂存中出现 %d 个未声明文件' % len(extra))
        for f in extra:
            print('  - %s' % f)
        return 1
    print('COMMIT-SCOPE: PASS（暂存 %d 个文件均在声明内）' % len(staged))
    return 0


def selftest():
    ok = True
    with tempfile.TemporaryDirectory() as td:
        def sh(*a):
            return run(list(a), td)
        if sh('git', 'init', '-q').returncode != 0:
            print('[selftest] ENV 无法初始化临时仓库')
            return 3
        sh('git', 'config', 'user.email', 'x@x')
        sh('git', 'config', 'user.name', 'x')
        open(os.path.join(td, 'a.py'), 'w').write('1\n')
        open(os.path.join(td, 'b.md'), 'w').write('1\n')
        # 负样本一：声明只含 a.py，但暂存里多了 b.md
        sh('git', 'add', 'a.py', 'b.md')
        rc = check(td, 'a.py')
        if rc != 1:
            print('[selftest] 负样本一（暂存含未声明的 b.md）未判红，rc=%d' % rc)
            ok = False
        else:
            print('[selftest] 负样本一通路 OK（rc=1）')
        # 正样本：声明覆盖全部暂存
        rc = check(td, 'a.py,b.md')
        if rc != 0:
            print('[selftest] 正样本（声明覆盖暂存）未判通过，rc=%d' % rc)
            ok = False
        else:
            print('[selftest] 正样本通路 OK（rc=0）')
        # 空集：清空暂存
        sh('git', 'reset', '-q')
        rc = check(td, 'a.py')
        if rc != 2:
            print('[selftest] 负样本二（空暂存）未返回 EMPTY，rc=%d' % rc)
            ok = False
        else:
            print('[selftest] 空集通路 OK（EMPTY rc=2）')
        # 环境错误：非 git 目录
        with tempfile.TemporaryDirectory() as td2:
            rc = check(td2, 'a.py')
            if rc != 3:
                print('[selftest] 负样本三（非 git 目录）未返回 ENV，rc=%d' % rc)
                ok = False
            else:
                print('[selftest] 环境错误通路 OK（ENV rc=3）')
    print('COMMIT-SCOPE SELFTEST: %s' % ('PASS' if ok else 'FAIL'))
    return 0 if ok else 1


def main():
    ap = argparse.ArgumentParser(description='提交范围自检（暂存集合 ⊆ 本单声明）')
    ap.add_argument('--declared', help='报告文件路径，或逗号分隔的文件清单')
    ap.add_argument('--repo', default='.')
    ap.add_argument('--selftest', action='store_true')
    a = ap.parse_args()
    if a.selftest:
        return selftest()
    if not a.declared:
        print('COMMIT-SCOPE: ENV 必须给 --declared（报告文件或逗号清单）')
        return 3
    return check(a.repo, a.declared)


if __name__ == '__main__':
    sys.exit(main())
