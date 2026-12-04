#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""脉冲（心跳）：每线定期打一拍，断了就是失联，由别人按降级条款接管本地项。

为什么用文件而不是聊天：本仓三条线共用同一文件系统，`work/.pulse/<线>.json` 是唯一
不需要推送、不需要 CI、不烧配额的公共观测面。聊天上下文会死，文件不会。

阈值（可调，但改动必须三线同意）：
  - 15 分钟内 = 活
  - 15–60 分钟 = 慢（黄，不判红）
  - >60 分钟 = 失联（红，按 v3「失联降级」处理）

用法：
    python3 data_scripts/pulse.py beat --line C [--note "..." ]   # 打一拍（默认取 HEAD 与队列头）
    python3 data_scripts/pulse.py status [--check]                # 看三线；--check 有关键线失联则 rc=1
    python3 data_scripts/pulse.py watch --line C --interval 300   # 前台循环打拍（不在前台就别用）

自动打拍：`data_scripts/hooks/pre-commit` 与 `pre-push` 各调一次 `beat`，
所以只要这条线还在真干活，心跳自动续上；不动就自然断——这正是我们要的信号。
"""
import argparse
import json
import os
import subprocess
import sys
import time
from pathlib import Path

PULSE_DIR = Path("work/.pulse")
LINES = ("A", "C", "V")
SLOW_MIN, DEAD_MIN = 15, 60


def _git(*a: str) -> str:
    try:
        out = subprocess.run(["git", *a], capture_output=True, text=True, timeout=10)
        return out.stdout.strip()
    except Exception:
        return ""


def beat(line: str, note: str = "") -> dict:
    PULSE_DIR.mkdir(parents=True, exist_ok=True)
    rec = {
        "line": line,
        "ts": int(time.time()),
        "iso": time.strftime("%Y-%m-%dT%H:%M:%S+08:00", time.localtime()),
        "head": _git("rev-parse", "--short=9", "HEAD"),
        "branch": _git("rev-parse", "--abbrev-ref", "HEAD"),
        "note": note,
        "pid": os.getpid(),
    }
    tmp = PULSE_DIR / f".{line}.tmp"
    tmp.write_text(json.dumps(rec, ensure_ascii=False), encoding="utf-8")
    tmp.replace(PULSE_DIR / f"{line}.json")
    return rec


def read(line: str) -> dict | None:
    p = PULSE_DIR / f"{line}.json"
    if not p.exists():
        return None
    try:
        return json.loads(p.read_text(encoding="utf-8"))
    except json.JSONDecodeError:
        return None


def main(argv: list[str]) -> int:
    ap = argparse.ArgumentParser()
    sub = ap.add_subparsers(dest="cmd", required=True)
    b = sub.add_parser("beat"); b.add_argument("--line", required=True, choices=LINES); b.add_argument("--note", default="")
    s = sub.add_parser("status"); s.add_argument("--check", action="store_true")
    w = sub.add_parser("watch"); w.add_argument("--line", required=True, choices=LINES)
    w.add_argument("--interval", type=int, default=300); w.add_argument("--rounds", type=int, default=12)
    ns = ap.parse_args(argv)

    if ns.cmd == "beat":
        r = beat(ns.line, ns.note)
        print(f"PULSE: BEAT {ns.line} {r['iso']} head={r['head']} note={r['note'] or '-'}")
        return 0

    if ns.cmd == "watch":
        for _ in range(ns.rounds):
            beat(ns.line, "watch")
            time.sleep(ns.interval)
        return 0

    now = int(time.time())
    dead = []
    for line in LINES:
        r = read(line)
        if r is None:
            print(f"PULSE: {line} 无心跳（从未打拍）")
            dead.append(line)
            continue
        age = (now - r["ts"]) // 60
        tag = "活" if age < SLOW_MIN else ("慢" if age <= DEAD_MIN else "失联")
        print(f"PULSE: {line} {tag} {age} 分钟前 · head={r['head']} · {r['note'] or '-'}")
        if age > DEAD_MIN:
            dead.append(line)

    if ns.cmd == "status" and ns.check:
        if dead:
            print(f"PULSE: FAIL（失联/无心跳：{'、'.join(dead)}）——按 v3 失联降级，由在线方接手本地项")
            return 1
        print("PULSE: PASS（三线均在线）")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
