#!/usr/bin/env python3
"""提交说明门：一条提交必须说清「改了什么类型 / 为什么改 / 怎么验证的」。

为什么要有这道门（来自 Google eng-practices 的 cl-descriptions 一节，CC-BY 3.0）：
评审者看 diff 之前先看描述；描述缺「为什么」和「验证证据」时，评审只能猜意图，
于是把猜测写进断言、把猜测写进实现——本仓 2026-12-13 一次 `ToolAction` 尾随 lambda
误绑，两轮才修对，根因就是提交描述只说「接线」没说「按被调函数签名核对」。

适用条件：只看新提交（默认 HEAD~1..HEAD）。历史提交不追溯。
放行规则：docs-only / merge 提交豁免体量之外的格式要求，但仍需一句话标题。

用法：
    python3 docs/tools/commit_msg_lint.py                 # 检 HEAD
    python3 docs/tools/commit_msg_lint.py --range A..B    # 检一段
    python3 docs/tools/commit_msg_lint.py --rev <sha>

退出码：0 通过；1 不合规；2 环境错误。
"""

from __future__ import annotations

import argparse
import re
import subprocess
import sys

TYPES = ("feat", "fix", "docs", "test", "refactor", "perf", "build", "ci", "chore", "merge", "revert")
HEADER = re.compile(r"^(%s)(\([^)]+\))?!?:\s+\S.*$" % "|".join(TYPES))
# 验证证据行：中文「验证/自检」或英文 Verify / RC= / CI 结论任一即可。
EVIDENCE = re.compile(r"(验证|自检|Verify|RC\s*=|CI\s*(绿|红|green|red)|BUILD SUCCESSFUL|compile-gate)")


def git(*args: str) -> str:
    return subprocess.run(("git",) + args, check=True, capture_output=True, text=True).stdout


def check_one(sha: str) -> list[str]:
    msg = git("show", "-s", "--format=%B", sha).rstrip("\n")
    lines = [ln.rstrip() for ln in msg.splitlines()]
    problems: list[str] = []
    subject = lines[0] if lines else ""
    if not subject:
        return [f"{sha[:9]} 空提交说明"]
    if not HEADER.match(subject):
        problems.append(f"{sha[:9]} 标题不合规：{subject!r}（应形如 fix(scope): 一句话）")
    if len(subject) > 100:
        problems.append(f"{sha[:9]} 标题过长（{len(subject)} 字符，上限 100）")
    body = [ln for ln in lines[1:] if ln.strip()]
    if len(body) < 2:
        problems.append(f"{sha[:9]} 正文过短：至少两行（一行写「为什么」，一行写「验证」）")
    if not any(EVIDENCE.search(ln) for ln in body):
        problems.append(f"{sha[:9]} 缺验证证据行：正文需出现「验证/自检/Verify/RC=/CI 绿红」之一")
    return problems


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--range", dest="rng", help="如 BASE..HEAD")
    ap.add_argument("--rev", help="单个提交")
    args = ap.parse_args()

    if args.rev:
        revs = [args.rev]
    elif args.rng:
        revs = git("rev-list", args.rng).split()
        if not revs:
            print("commit_msg_lint: 该范围没有提交")
            return 0
    else:
        revs = ["HEAD"]

    problems = []
    for sha in revs:
        problems.extend(check_one(sha))

    if problems:
        for p in problems:
            print(f"commit_msg_lint: {p}", file=sys.stderr)
        print("commit_msg_lint: 判红", file=sys.stderr)
        return 1
    print(f"commit_msg_lint: OK checked={len(revs)}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
