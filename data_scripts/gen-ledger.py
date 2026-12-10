#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""台账生成器：把 `git log` 里的提交变成台账行，禁止手写台账。

读法（与 docs/协作/统一机制-v3-押金单主干.md 规则六一致）：
    <W|G|R>-<号> <一句话>
    域: ...
    未验证: ...
    state: 完|半

用法：
    python3 data_scripts/gen-ledger.py --base <sha> [--out work/ledger.tsv]
    python3 data_scripts/gen-ledger.py --base <sha> --check     # 只判重号/跳号，不写文件

判据：
  L1 首行必须匹配号段；否则该提交记为「无号」，不生成台账行（前史与迁移提交属此类）。
  L2 同一号段内号重复 → FAIL 并点名。
  L3 缺 `state:` → 视为 `半`（保守：没写就当自己没写完），不 FAIL。
退出码：0 正常；1 重号；2 参数错。
"""
import argparse
import re
import subprocess
import sys
from pathlib import Path

LINE_RE = re.compile(r"^([WGR])-?(\d+)\s+(.*)$")
BASE_CUTOFF_NOTE = "前史不入卡"


def git(*args: str) -> str:
    out = subprocess.run(["git", "-c", "core.quotepath=false", *args], capture_output=True, text=True)
    if out.returncode != 0:
        raise SystemExit(f"git {' '.join(args)} failed: {out.stderr.strip()}")
    return out.stdout


def parse(sha: str) -> dict | None:
    msg = git("log", "-1", "--format=%B", sha)
    lines = [l.rstrip() for l in msg.splitlines()]
    while lines and not lines[0].strip():
        lines.pop(0)
    if not lines:
        return None
    m = LINE_RE.match(lines[0].strip())
    if not m:
        return None  # 无号提交：前史/迁移/机制文件提交，不入台账
    prefix, num, subject = m.group(1), int(m.group(2)), m.group(3).strip()
    domain, unverified, state = "", "", "半"
    for l in lines[1:]:
        if l.startswith("域:"):
            domain = l[2:].strip()
        elif l.startswith("未验证:"):
            unverified = l[4:].strip()
        elif l.startswith("state:"):
            v = l[6:].strip()
            state = v if v in ("完", "半") else "半"
    author = git("log", "-1", "--format=%an", sha).strip()
    date = git("log", "-1", "--format=%cI", sha).strip()
    short = git("rev-parse", "--short=9", sha).strip()
    return dict(prefix=prefix, num=num, subject=subject, domain=domain,
                unverified=unverified, state=state, author=author, date=date, sha=short)


def main(argv: list[str]) -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--base", required=True, help="台账起点 sha（不含），通常是第一个 green")
    ap.add_argument("--out", default="work/ledger.tsv")
    ap.add_argument("--check", action="store_true")
    ns = ap.parse_args(argv)

    shas = [s for s in git("rev-list", "--reverse", f"{ns.base}..HEAD").splitlines() if s.strip()]
    rows, skipped = [], []
    for sha in shas:
        r = parse(sha)
        (rows.append(r) if r else skipped.append(sha[:9]))

    dup: list[str] = []
    seen: dict[tuple[str, int], str] = {}
    for r in rows:
        key = (r["prefix"], r["num"])
        if key in seen:
            dup.append(f"{r['prefix']}-{r['num']} 重复：{seen[key]} 与 {r['sha']}")
        seen[key] = r["sha"]

    for d in dup:
        print(f"LEDGER: FAIL {d}")
    if dup:
        print(f"LEDGER: FAIL（{len(dup)} 处重号 / {len(rows)} 条台账行）")
        return 1

    if ns.check:
        print(f"LEDGER: PASS（{len(rows)} 条台账行，{len(skipped)} 个无号提交跳过（{BASE_CUTOFF_NOTE}））")
        return 0

    out = Path(ns.out)
    out.parent.mkdir(parents=True, exist_ok=True)
    header = "\t".join(["号", "sha", "主题", "域", "未验证", "state", "作者", "时间"])
    lines = [header] + [
        "\t".join([f"{r['prefix']}-{r['num']}", r["sha"], r["subject"], r["domain"],
                   r["unverified"], r["state"], r["author"], r["date"]])
        for r in rows
    ]
    out.write_text("\n".join(lines) + "\n", encoding="utf-8")
    done = sum(1 for r in rows if r["state"] == "完")
    print(f"LEDGER: OK 写出 {out}（{len(rows)} 行：完 {done} / 半 {len(rows) - done}；跳过无号 {len(skipped)}）")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
