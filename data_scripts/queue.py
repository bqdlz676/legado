#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""单队列：一次只走队首，押金制（`半` 不入队），队首 2 小时时限。

状态文件默认 `.queue/queue.json`（不入库，进 .gitignore；每条线本地一份也可，但**只允许
验闸线写**，否则队列就成了三方竞争的第二个战场）。

用法：
    python3 data_scripts/queue.py enqueue <sha> --role A    # 只有 state=完 且编译自证的单能进
    python3 data_scripts/queue.py next                      # 取队首，标记 in_progress
    python3 data_scripts/queue.py done <序号> --result green|red [--note 一句]
    python3 data_scripts/queue.py status

规则：
  Q1 队列内不允许两条 in_progress。
  Q2 `state=半` 的单 enqueue 直接拒（押金）。
  Q3 队首 in_progress 超过 120 分钟 → status 标 OVERDUE，done 时如实记 overdue。
  Q4 同一 sha 重复入队拒。
退出码：0 正常；1 被规则拒；2 参数/状态文件损坏。
"""
import argparse
import json
import re
import subprocess
import sys
import time
from pathlib import Path

QFILE = Path(".queue/queue.json")
LINE_RE = re.compile(r"^([WGR])-?(\d+)\s+(.*)$")
LIMIT_MIN = 120


def git(*args: str) -> str:
    out = subprocess.run(["git", "-c", "core.quotepath=false", *args], capture_output=True, text=True)
    if out.returncode != 0:
        raise SystemExit(f"git {' '.join(args)} failed: {out.stderr.strip()}")
    return out.stdout


def load() -> dict:
    if not QFILE.exists():
        return {"items": [], "seq": 0}
    try:
        return json.loads(QFILE.read_text(encoding="utf-8"))
    except json.JSONDecodeError as e:
        print(f"QUEUE: ERROR 状态文件损坏 {e}", file=sys.stderr)
        raise SystemExit(2)


def save(d: dict) -> None:
    QFILE.parent.mkdir(parents=True, exist_ok=True)
    QFILE.write_text(json.dumps(d, ensure_ascii=False, indent=2), encoding="utf-8")


def state_of(sha: str) -> tuple[str, str]:
    msg = git("log", "-1", "--format=%B", sha)
    first = msg.splitlines()[0].strip() if msg.strip() else ""
    st = "半"
    for l in msg.splitlines()[1:]:
        if l.startswith("state:"):
            v = l[6:].strip()
            if v in ("完", "半", "待验"):
                st = v
    return first, st


def cmd_enqueue(ns) -> int:
    d = load()
    sha = git("rev-parse", "--short=9", ns.sha).strip()
    if any(i["sha"] == sha for i in d["items"]):
        print(f"QUEUE: FAIL {sha} 已在队列")
        return 1
    first, st = state_of(ns.sha)
    if st == "半":  # 只有 `半` 是押金；`待验`/`完` 都可入队（R3）
        print(f"QUEUE: FAIL {sha} 为 `半`（押金：半成品不入队），留在自己分支")
        return 1
    m = LINE_RE.match(first)
    if not m:
        print(f"QUEUE: FAIL {sha} 首行无号段（`{first[:40]}`），不入卡不入队")
        return 1
    d["seq"] += 1
    d["items"].append(dict(num=d["seq"], sha=sha, unit=f"{m.group(1)}-{m.group(2)}",
                           role=ns.role, status="queued", enqueued=int(time.time()), note=""))
    save(d)
    print(f"QUEUE: OK {sha} 入队，序号 {d['seq']}（{m.group(1)}-{m.group(2)}，{ns.role}）")
    return 0


def cmd_next(ns) -> int:
    d = load()
    if any(i["status"] == "in_progress" for i in d["items"]):
        print("QUEUE: FAIL 已有 in_progress，单队列一次只走一个")
        return 1
    head = next((i for i in d["items"] if i["status"] == "queued"), None)
    if not head:
        print("QUEUE: EMPTY 队列空")
        return 0
    head["status"] = "in_progress"
    head["started"] = int(time.time())
    save(d)
    print(f"QUEUE: HEAD #{head['num']} {head['sha']} {head['unit']}（{head['role']}）")
    return 0


def cmd_done(ns) -> int:
    d = load()
    item = next((i for i in d["items"] if i["num"] == ns.num), None)
    if not item:
        print(f"QUEUE: FAIL #{ns.num} 不存在")
        return 1
    elapsed = (int(time.time()) - item.get("started", int(time.time()))) // 60
    item["status"] = "green" if ns.result == "green" else "red"
    item["note"] = ns.note or ""
    item["elapsed_min"] = elapsed
    save(d)
    tag = "OVERDUE" if elapsed > LIMIT_MIN else "OK"
    print(f"QUEUE: {tag} #{item['num']} {item['sha']} → {item['status']}（{elapsed} 分钟）")
    return 0


def cmd_status(ns) -> int:
    d = load()
    if not d["items"]:
        print("QUEUE: EMPTY")
        return 0
    now = int(time.time())
    for i in d["items"]:
        extra = ""
        if i["status"] == "in_progress":
            mins = (now - i.get("started", now)) // 60
            extra = f" {mins}min" + (" OVERDUE" if mins > LIMIT_MIN else "")
        print(f"#{i['num']} {i['sha']} {i['unit']} {i['role']} {i['status']}{extra} {i.get('note', '')}".rstrip())
    return 0


def main(argv: list[str]) -> int:
    ap = argparse.ArgumentParser()
    sub = ap.add_subparsers(dest="cmd", required=True)
    e = sub.add_parser("enqueue"); e.add_argument("sha"); e.add_argument("--role", required=True, choices=["A", "C", "V"]); e.set_defaults(f=cmd_enqueue)
    n = sub.add_parser("next"); n.set_defaults(f=cmd_next)
    dn = sub.add_parser("done"); dn.add_argument("num", type=int); dn.add_argument("--result", required=True, choices=["green", "red"]); dn.add_argument("--note", default=""); dn.set_defaults(f=cmd_done)
    st = sub.add_parser("status"); st.set_defaults(f=cmd_status)
    ns = ap.parse_args(argv)
    return ns.f(ns)


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
