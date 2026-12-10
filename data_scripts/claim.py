#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""租约（claim）：用时间戳 + TTL 抵消消息延迟带来的写冲突。

为什么需要：三线之间靠 issue 说话，消息有**延迟**（几分钟到几十分钟不等）。等到 A 看见
「C 在改这个文件」时，C 可能已经改完推走了，A 又基于旧内容改了一遍——两边内容不同，谁都没错，
但合起来就是冲突。**延迟不可消除，只能靠「先占位」把重叠期挡住。**

规则：
  1. 动手前先占位：`claim.py take --line C --scope <路径或前缀> --ttl 45`（分钟）；
  2. 同一 scope 只允许一个持有者；被占则拒，除非原持有者已过期；
  3. **TTL 到点自动失效**：持有者死了（上下文断、进程没了）不会把锁永远攥着；
  4. 占位只声明**你要写的那一小块**，不要声明整域——租约越细，冲突面越小；
  5. 写完就 `release`；不 release 也会随 TTL 自动释放，但别人会看到「过期租约」并重占。

状态面：`work/claims/<sha1(scope)>.json`（三线共用文件系统，原子替换）。

用法：
    python3 data_scripts/claim.py take --line C --scope core/src/main/java/io/legado/app/core/text --ttl 45
    python3 data_scripts/claim.py list
    python3 data_scripts/claim.py release --line C --scope <同上>
    python3 data_scripts/claim.py check --scope <同上>   # 我要动这个，能不能动？（rc=1 表示被占）
"""
import argparse
import hashlib
import json
import sys
import time
from pathlib import Path

DIR = Path("work/claims")


def key(scope: str) -> Path:
    return DIR / (hashlib.sha1(scope.encode("utf-8")).hexdigest()[:12] + ".json")


def load(p: Path) -> dict | None:
    if not p.exists():
        return None
    try:
        return json.loads(p.read_text(encoding="utf-8"))
    except json.JSONDecodeError:
        return None


def expired(rec: dict, now: int | None = None) -> bool:
    return (now or int(time.time())) > rec["expires"]


def take(ns) -> int:
    DIR.mkdir(parents=True, exist_ok=True)
    p = key(ns.scope)
    rec = load(p)
    now = int(time.time())
    if rec and not expired(rec, now) and rec["line"] != ns.line:
        print(f"CLAIM: FAIL {ns.scope} 被 {rec['line']} 持有至 {rec['expires_iso']}"
              f"（{max(0, rec['expires'] - now) // 60} 分钟后到期）")
        return 1
    new = {
        "scope": ns.scope, "line": ns.line, "ts": now,
        "expires": now + ns.ttl * 60,
        "expires_iso": time.strftime("%Y-%m-%dT%H:%M:%S", time.localtime(now + ns.ttl * 60)),
        "note": ns.note,
    }
    tmp = p.with_suffix(".tmp")
    tmp.write_text(json.dumps(new, ensure_ascii=False, indent=2), encoding="utf-8")
    tmp.replace(p)
    print(f"CLAIM: OK {ns.line} 持有 {ns.scope}，至 {new['expires_iso']}（TTL {ns.ttl} 分钟）")
    return 0


def release(ns) -> int:
    p = key(ns.scope)
    rec = load(p)
    if not rec:
        print(f"CLAIM: NONE {ns.scope} 无租约")
        return 0
    if rec["line"] != ns.line:
        print(f"CLAIM: FAIL {ns.scope} 属 {rec['line']}，不能由 {ns.line} 释放")
        return 1
    p.unlink()
    print(f"CLAIM: OK {ns.line} 释放 {ns.scope}")
    return 0


def check(ns) -> int:
    rec = load(key(ns.scope))
    now = int(time.time())
    if not rec:
        print(f"CLAIM: FREE {ns.scope}（可动）")
        return 0
    if expired(rec, now):
        print(f"CLAIM: FREE {ns.scope}（原租约属 {rec['line']}，已过期，可重占）")
        return 0
    print(f"CLAIM: BUSY {ns.scope} 被 {rec['line']} 持有至 {rec['expires_iso']}")
    return 1


def list_all(ns) -> int:
    if not DIR.exists() or not any(DIR.glob("*.json")):
        print("CLAIM: EMPTY（无租约）")
        return 0
    now = int(time.time())
    for p in sorted(DIR.glob("*.json")):
        rec = load(p)
        if not rec:
            continue
        tag = "过期" if expired(rec, now) else "有效"
        print(f"CLAIM: {rec['line']} {tag} {rec['scope']} → {rec['expires_iso']} {rec['note']}")
    return 0


def main(argv: list[str]) -> int:
    ap = argparse.ArgumentParser()
    sub = ap.add_subparsers(dest="cmd", required=True)
    t = sub.add_parser("take"); t.add_argument("--line", required=True); t.add_argument("--scope", required=True)
    t.add_argument("--ttl", type=int, default=45); t.add_argument("--note", default="")
    r = sub.add_parser("release"); r.add_argument("--line", required=True); r.add_argument("--scope", required=True)
    c = sub.add_parser("check"); c.add_argument("--scope", required=True)
    l = sub.add_parser("list")
    ns = ap.parse_args(argv)
    return {"take": take, "release": release, "check": check, "list": list_all}[ns.cmd](ns)


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
