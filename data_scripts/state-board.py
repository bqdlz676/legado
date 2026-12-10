#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""状态板：三条线互相看见对方此刻在干什么。

动态协商的前提不是「话说得多」，是**三方都能看见对方的真实状态**。聊天线程只能看见
「谁说了话」，看不见「谁的头在哪、手里有几单、卡在哪、下一步做什么」。状态板补这一块。

数据面：`work/state/<线>.json`（三线共用一个文件系统，各自写自己那份，谁也不写别人）。
派生面：`git`（头与分支）、`work/.pulse`（心跳）、`.queue/queue.json`（队列）。

用法：
    python3 data_scripts/state-board.py report --line C --head $(git rev-parse --short=9 HEAD) \
        --in-flight "G-14 新基准首跑" --blocker "A 头 584 条 e:" --next "① 叠补丁层 ② 派编译 ③ 出分账"
    python3 data_scripts/state-board.py show          # 三线状态一屏
    python3 data_scripts/state-board.py show --md     # 输出 Markdown 表（可直接贴 issue）
"""
import argparse
import json
import subprocess
import sys
import time
from pathlib import Path

STATE_DIR = Path("work/state")
PULSE_DIR = Path("work/.pulse")
LINES = ("A", "C", "V")


def _git(*a: str) -> str:
    try:
        r = subprocess.run(["git", "-c", "core.quotepath=false", *a], capture_output=True, text=True, timeout=15)
        return r.stdout.strip()
    except Exception:
        return ""


def load(line: str) -> dict:
    p = STATE_DIR / f"{line}.json"
    if p.exists():
        try:
            return json.loads(p.read_text(encoding="utf-8"))
        except json.JSONDecodeError:
            pass
    return {}


def derive(line: str) -> dict:
    """没有状态切片时，用 git/pulse 派生一份最小可见面——宁可粗，不可空。"""
    ref = {"A": "origin/a-head", "C": "origin/green", "V": "origin/green"}[line]
    head = _git("rev-parse", "--short=9", ref) or "-"
    subject = _git("log", "-1", "--format=%s", ref) or "（无）"
    when = _git("log", "-1", "--format=%ci", ref) or "-"
    beat = load_pulse(line)
    return {
        "line": line, "derived": True, "head": head, "head_subject": subject, "head_time": when,
        "in_flight": [], "blockers": [], "next": [], "beat_age_min": beat,
    }


def load_pulse(line: str) -> int | None:
    p = PULSE_DIR / f"{line}.json"
    if not p.exists():
        return None
    try:
        return (int(time.time()) - int(json.loads(p.read_text(encoding="utf-8"))["ts"])) // 60
    except Exception:
        return None


def beat_tag(age: int | None) -> str:
    if age is None:
        return "无心跳"
    if age <= 15:
        return f"活 {age}m"
    if age <= 60:
        return f"慢 {age}m"
    return f"失联 {age}m"


def show(md: bool) -> None:
    rows = []
    for line in LINES:
        d = load(line) or derive(line)
        age = load_pulse(line)
        declared = not d.get("derived")
        rows.append((line, d.get("head", "-"), ("（未申报·派生）" if not declared else (d.get("head_subject") or "")[:26]),
                     beat_tag(age), "; ".join(d.get("in_flight") or []) or "-",
                     "; ".join(d.get("blockers") or []) or "-",
                     "; ".join((d.get("next") or [])[:2]) or "-"))
    if md:
        print("| 线 | 头 | 头主题 | 心跳 | 在飞 | 卡点 | 下一步 |")
        print("|---|---|---|---|---|---|---|")
        for r in rows:
            print("| " + " | ".join(r) + " |")
    else:
        for r in rows:
            print(f"[{r[0]}] {r[1]} {r[2]} · {r[3]}")
            print(f"     在飞: {r[4]}")
            print(f"     卡点: {r[5]}")
            print(f"     下一步: {r[6]}")


def report(ns) -> int:
    STATE_DIR.mkdir(parents=True, exist_ok=True)
    rec = {
        "line": ns.line, "ts": int(time.time()),
        "iso": time.strftime("%Y-%m-%dT%H:%M:%S+08:00", time.localtime()),
        "head": ns.head or _git("rev-parse", "--short=9", "HEAD"),
        "head_subject": _git("log", "-1", "--format=%s", "HEAD")[:60],
        "in_flight": [x for x in (ns.in_flight or []) if x],
        "blockers": [x for x in (ns.blocker or []) if x],
        "next": [x for x in (ns.next or []) if x],
    }
    (STATE_DIR / f"{ns.line}.json").write_text(json.dumps(rec, ensure_ascii=False, indent=2), encoding="utf-8")
    print(f"STATE: {ns.line} 自报已更新 head={rec['head']} 在飞={len(rec['in_flight'])} 卡点={len(rec['blockers'])}")
    return 0


def main(argv: list[str]) -> int:
    ap = argparse.ArgumentParser()
    sub = ap.add_subparsers(dest="cmd", required=True)
    r = sub.add_parser("report")
    r.add_argument("--line", required=True, choices=LINES)
    r.add_argument("--head", default="")
    r.add_argument("--in-flight", action="append", default=[])
    r.add_argument("--blocker", action="append", default=[])
    r.add_argument("--next", action="append", default=[])
    s = sub.add_parser("show")
    s.add_argument("--md", action="store_true")
    ns = ap.parse_args(argv)
    if ns.cmd == "report":
        return report(ns)
    show(ns.md)
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
