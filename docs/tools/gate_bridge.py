#!/usr/bin/env python3
"""把「要判定哪一个 commit」变成一条可直接交给本机判定站的信息。

背景（2026-12-13 实测）：本机判定站已跑通——main 全量编译 613 秒 GREEN，单文件增量 30.1 秒 GREEN，
26MB 源码包走豆包 CDN 8.4 秒（3.0MB/s）。它没有 .git，也不出包，只做"给我一份树 → 我 30 秒给红点"。

所以两条链路要衔接的地方只有一处：**判定站怎么拿到某个 commit 的树**。
本仓的触发规则已确认：Verify 只在 main 与 wip/** 上跑；Screenshot 与 Package 只在 main 上跑。
因此把 integ/* 分支推到 origin 不会产生任何 CI 运行——这正是免费给判定站提供"可按 sha 打包"的地址的办法。

用法：
  python3 docs/tools/gate_bridge.py --branch integ/R88
  python3 docs/tools/gate_bridge.py --branch integ/R88 --push

输出：commit sha、差异面（按基点算）、可否推送、推送后的 codeload 地址（判定站可按 sha 取树）。
"""
import subprocess, sys, argparse


def sh(*a, check=True):
    r = subprocess.run(['git'] + list(a), capture_output=True)
    if r.returncode and check:
        sys.stderr.write(r.stderr.decode())
        sys.exit(2)
    return r.stdout.decode()


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--branch', required=True)
    ap.add_argument('--push', action='store_true', help='把该分支推到 origin（不触发 CI）')
    ap.add_argument('--main', default='main')
    a = ap.parse_args()

    sha = sh('rev-parse', a.branch).strip()
    main_sha = sh('rev-parse', a.main).strip()
    base = sh('merge-base', a.main, a.branch).strip()
    behind = sh('rev-list', '--count', f'{a.branch}..{a.main}').strip()

    surface = sh('-c', 'core.quotePath=false', 'diff', '--name-status', base, a.branch).strip()
    n = len([l for l in surface.splitlines() if l.strip()])

    print(f'branch      = {a.branch}')
    print(f'commit      = {sha}')
    print(f'main        = {main_sha}')
    print(f'merge-base  = {base}')
    print(f'main 领先该分支 {behind} 个提交（并 main 前必须按基点算差异，绝不能对当前 main 算）')
    print(f'差异面文件数 = {n}')
    for line in surface.splitlines():
        print('  ' + line)

    if a.push:
        out = sh('push', 'origin', f'{a.branch}:{a.branch}', check=False)
        print('push:', out.strip().splitlines()[-1] if out.strip() else '(no output)')

    print('判定站取树地址（按 sha，不会取到别人）：')
    print(f'  https://codeload.github.com/bqdlz676/legado/tar.gz/{sha}')
    print('判定站要的就是这个 sha 的树；判绿后我再并 main。')
    return 0


if __name__ == '__main__':
    sys.exit(main())
