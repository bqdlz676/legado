#!/usr/bin/env python3
"""CL（改动批次）体量门：一条 diff 超过阈值就判红。

为什么要有这道门（来自 Google eng-practices 的 small-cls 一节，CC-BY 3.0，开源可引）：
「100 行左右是合适的 CL 大小，1000 行通常就太大了；跨文件数量也计入体量」。本仓 2026-12-14
一次合入 28 文件 +2699/-1831（合成批 4660aed62），随后连破三轮编译，正是这条规则的反例。
大 CL 的三阶代价：红一次要多付一整轮 CI（20~30 分钟）+ 修红要重新定位（错误分散在多个互不相关文件）。

适用条件：只判「新提交相对 BASE 的净改动」。纯文档（docs/**、*.md）与纯测试快照（screenshot/**/snapshots）
不计入体量——它们不携带运行时代码风险。

用法：
    python3 docs/tools/cl_size_check.py --diff <BASE>..<HEAD>
    python3 docs/tools/cl_size_check.py --diff A..B --max-lines 400 --max-files 15
    python3 docs/tools/cl_size_check.py --diff A..B --json

退出码：0 通过；1 超限；2 参数/环境错误。
"""

from __future__ import annotations

import argparse
import json
import subprocess
import sys

# 与 Google 的「100 行合适 / 1000 行过大」相比，本仓是多人多代理并行改一个已有大仓，
# 单槽一次能读透并自测的量级经验值在 400 行；超过就必须拆成串联两单（前单接口、后单实现）。
DEFAULT_MAX_LINES = 400
DEFAULT_MAX_FILES = 15

# 这些路径只进文档/快照，不进运行时二进制，不参与体量判红。
EXEMPT_PREFIXES = ("docs/", "screenshot/src/test/snapshots/")
EXEMPT_SUFFIXES = (".md", ".png", ".webp", ".jpg")


def is_exempt(path: str) -> bool:
    if any(path.startswith(p) for p in EXEMPT_PREFIXES):
        return True
    return path.endswith(EXEMPT_SUFFIXES)


def run(*args: str) -> str:
    return subprocess.run(args, check=True, capture_output=True, text=True).stdout


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--diff", required=True, help="git 范围，如 BASE..HEAD 或 BASE..<tree>")
    ap.add_argument("--max-lines", type=int, default=DEFAULT_MAX_LINES)
    ap.add_argument("--max-files", type=int, default=DEFAULT_MAX_FILES)
    ap.add_argument("--json", action="store_true")
    args = ap.parse_args()

    try:
        numstat = run("git", "diff", "--numstat", args.diff)
    except subprocess.CalledProcessError as exc:
        print(f"cl_size_check: git diff 失败：{exc.stderr.strip()}", file=sys.stderr)
        return 2

    files = 0
    lines = 0
    details = []
    for row in numstat.splitlines():
        parts = row.split("\t")
        if len(parts) != 3:
            continue
        add, delete, path = parts
        if is_exempt(path):
            continue
        # 二进制文件 numstat 给的是 "-"，只计一个文件不计量。
        n = 0 if (add == "-" or delete == "-") else int(add) + int(delete)
        files += 1
        lines += n
        details.append({"path": path, "lines": n})

    over_lines = lines > args.max_lines
    over_files = files > args.max_files
    ok = not (over_lines or over_files)

    report = {
        "range": args.diff,
        "files": files,
        "lines": lines,
        "max_lines": args.max_lines,
        "max_files": args.max_files,
        "ok": ok,
        "reason": (
            "行数超限" if over_lines else ("文件数超限" if over_files else "")
        ),
        "largest": sorted(details, key=lambda d: -d["lines"])[:5],
    }
    if args.json:
        print(json.dumps(report, ensure_ascii=False, indent=2))
    else:
        print(f"cl_size_check: {args.diff} files={files} lines={lines} "
              f"(阈值 lines<={args.max_lines} files<={args.max_files})")
        if not ok:
            print(f"cl_size_check: 判红（{report['reason']}）", file=sys.stderr)
            for d in report["largest"]:
                print(f"  最大件 {d['lines']:>5} 行  {d['path']}", file=sys.stderr)
            print("  处置：拆成串联两单（前单落接口/壳，后单落实体），或把纯文档/快照移出本单。",
                  file=sys.stderr)
        else:
            print("cl_size_check: OK")
    return 0 if ok else 1


if __name__ == "__main__":
    raise SystemExit(main())
