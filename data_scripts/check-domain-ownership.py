#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""门禁 · 域所有权（两线并行专用）

为什么立它：`check-file-domain-conflict.py` 只读 `docs/派单台账.md` 里声明的「文件域」，
看不到真实改动的路径；声明写窄了它就拦不住。两线并行要真稳，判据必须是「这条路径在不在
我这份域清单里」，而不是「台账上怎么写的」。

判据来源：docs/域/域清单-A.tsv、domain-B.tsv（一行一个 glob，`#` 开头为注释，`!glob` 为排除）。
两种用法：
  --staged            看本沙箱暂存区（提交前自检，防 git add -A 带走别人的活）
  --branch <ref>      看 `<共同祖先>..<ref>` 的真实改动路径（跨沙箱合并前查重叠）

退出码：0=PASS | 1=FAIL（有路径落不进清单）| 2=参数错 | 3=UNVERIFIED（清单缺失或路径集为空）

只读：不写任何文件，不碰 index.lock（GIT_OPTIONAL_LOCKS=0）。
"""
from __future__ import annotations
import os as _os; _os.environ.setdefault("GIT_OPTIONAL_LOCKS", "0")

import argparse
import fnmatch
import pathlib
import subprocess
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
MANIFESTS = {"A": ROOT / "docs/域/域清单-A.tsv", "B": ROOT / "docs/域/域清单-B.tsv"}


def load_manifest(side: str):
    path = MANIFESTS[side]
    if not path.exists():
        return None
    allow, deny = [], []
    for line in path.read_text(encoding="utf-8").splitlines():
        s = line.strip()
        if not s or s.startswith("#"):
            continue
        (deny if s.startswith("!") else allow).append(s.lstrip("!"))
    return allow, deny


def matches(path: str, pat: str) -> bool:
    # 目录 glob 以 /** 结尾时，按前缀匹配，兼容 fnmatch 与「目录本身」两种写法
    if pat.endswith("/**"):
        base = pat[:-3]
        return path == base or path.startswith(base + "/")
    return fnmatch.fnmatchcase(path, pat)


def git(*args: str) -> str:
    # core.quotepath=false：中文路径默认会被 git 转义成 \345\206\231 形式，转义后与清单永远匹配不上。
    r = subprocess.run(["git", "-c", "core.quotepath=false", *args], cwd=ROOT, capture_output=True, text=True)
    if r.returncode != 0:
        print(f"git {' '.join(args)} 失败：{r.stderr.strip()}")
        sys.exit(2)
    return r.stdout


def collect(args) -> list[str]:
    if args.staged:
        out = git("diff", "--cached", "--name-only")
    elif args.branch:
        base = git("merge-base", "HEAD", args.branch).strip()
        out = git("diff", "--name-only", f"{base}..{args.branch}")
    elif args.paths:
        out = "\n".join(args.paths)
    else:
        print("需要 --staged / --branch <ref> / --paths ... 之一")
        sys.exit(2)
    return [p for p in (x.strip() for x in out.splitlines()) if p]


def main() -> int:
    ap = argparse.ArgumentParser(description="域所有权闸：真实改动路径必须在自己的域清单内")
    ap.add_argument("--side", required=True, choices=["A", "B"])
    ap.add_argument("--staged", action="store_true")
    ap.add_argument("--branch")
    ap.add_argument("--paths", nargs="*")
    args = ap.parse_args()

    man = load_manifest(args.side)
    if man is None:
        print(f"DOMAIN-OWNERSHIP: UNVERIFIED（缺清单 {MANIFESTS[args.side]}）")
        return 3
    allow, deny = man

    paths = collect(args)
    if not paths:
        print("DOMAIN-OWNERSHIP: UNVERIFIED（改动路径为空集，空集不判 PASS）")
        return 3

    offenders = []
    for p in paths:
        if any(matches(p, d) for d in deny):
            offenders.append((p, "被 !排除 规则挡住"))
            continue
        if not any(matches(p, a) for a in allow):
            offenders.append((p, "不在本线清单内"))

    if offenders:
        print(f"DOMAIN-OWNERSHIP: FAIL（{args.side} 线 {len(offenders)} 条越界 / 共查 {len(paths)} 条）")
        for p, why in offenders[:40]:
            print(f"  - {p}  ← {why}")
        return 1

    print(f"DOMAIN-OWNERSHIP: PASS（{args.side} 线 {len(paths)} 条路径全部在清单内）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
