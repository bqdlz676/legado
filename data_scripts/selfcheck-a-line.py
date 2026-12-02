#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""自检 · A 线单线完成（一条命令跑完「单线完成定义」的三个条件）

为什么立它：总纲「单线完成定义」写了三个条件——域内可提交 / 段内闸全绿 / 台账记账并推送。
条件写了但没人一条命令能验，实际执行时就会漏项（过去靠人记，漏过两次）。
本脚本把可机检的部分收成一条命令，缺的那部分明确标「需人工」而不是装作通过。

跑什么（五项，全部只读）
  1 域所有权：拿 HEAD 这次提交改动的路径，逐条比 A 线域清单（空提交按工作树 diff 兜底）
  2 数据契约：check-data-contract.py --legacy-flat（法定口径，strict 口径不作判据）
  3 数据清单：data-manifest.py --check
  4 未解完整性：check-unresolved-completeness.py
  5 段位：check-phase.py（必读件齐且不跳段）

人工项（脚本只提示，不代替）
  - 台账记账、收件箱留言、`git ls-remote` 核实推送——这三件本脚本无法判定，输出 UNVERIFIED 提醒。

退出码：0=五项全 PASS | 1=有 FAIL | 2=脚本自身异常
"""
from __future__ import annotations

import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent


def run(cmd: list[str]) -> tuple[int, str]:
    r = subprocess.run(cmd, cwd=ROOT, capture_output=True, text=True)
    return r.returncode, (r.stdout + r.stderr).strip()


def head_paths() -> list[str]:
    # 优先用 HEAD 的改动路径；HEAD 是空提交（如 tag/merge commit）时退回工作树 diff。
    rc, out = run(["git", "-c", "core.quotepath=false", "show", "--name-only", "--pretty=format:", "HEAD"])
    paths = [p for p in out.splitlines() if p.strip()]
    if paths:
        return paths
    rc, out = run(["git", "-c", "core.quotepath=false", "status", "--porcelain"])
    paths = []
    for line in out.splitlines():
        s = line[3:].strip()
        if " -> " in s:
            s = s.split(" -> ", 1)[1]
        if s:
            paths.append(s)
    return paths


def main() -> int:
    results: list[tuple[str, str, str]] = []

    paths = head_paths()
    if not paths:
        results.append(("域所有权", "UNVERIFIED", "HEAD 与工作树都无改动路径，空集不判 PASS"))
    else:
        rc, out = run([sys.executable, "data_scripts/check-domain-ownership.py",
                       "--side", "A", "--paths", *paths])
        verdict = "PASS" if rc == 0 else ("FAIL" if rc == 1 else "UNVERIFIED")
        tail = out.splitlines()[-1] if out else ""
        results.append(("域所有权", verdict, tail))

    for label, cmd in (
        ("数据契约", [sys.executable, "data_scripts/check-data-contract.py", "--legacy-flat"]),
        ("数据清单", [sys.executable, "data_scripts/data-manifest.py", "--check"]),
        ("未解完整性", [sys.executable, "data_scripts/check-unresolved-completeness.py"]),
        ("段位", [sys.executable, "data_scripts/check-phase.py"]),
    ):
        rc, out = run(cmd)
        verdict = "PASS" if rc == 0 else "FAIL"
        tail = [ln for ln in out.splitlines() if ln.strip()]
        results.append((label, verdict, tail[-1] if tail else f"rc={rc}"))

    bad = [r for r in results if r[1] != "PASS"]
    for label, verdict, note in results:
        print(f"{verdict:<10} {label}｜{note}")
    print("UNVERIFIED 人工项｜台账记账、收件箱留言、git ls-remote 核实推送（脚本不代判）")

    if bad:
        print(f"SELFCHECK-A: FAIL（{len(bad)} 项未过：{'、'.join(r[0] for r in bad)}）")
        return 1
    print("SELFCHECK-A: PASS（五项机检全绿；三件人工项见上）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
