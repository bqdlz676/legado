#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""机制机检：把"机制"从记忆里搬到脚本里。

为什么存在：用户原话「在上下文里面，所以你总是忘」。上一棒的三本账腐化（批单到 W688、
队列停 W494、台账停 W308）证明靠人记的状态一定会漂。本脚本只做一件事——每次开工/收口
跑一遍，末行给出 MECHANISM: PASS/FAIL，机制是否在轨一目了然。

适用条件：仓库根下有 docs/机制.md 与 docs/模板-写码单.md；无在飞目录时按 0 计。
退化：任一文件缺失记 FAIL，不猜、不补写。
"""
import os
import re
import subprocess
import sys
import time

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DOCS = os.path.join(ROOT, "docs")
MECH = os.path.join(ROOT, "写码令.md")
TMPL = os.path.join(ROOT, "写码单格式.md")
FLY = os.path.join(DOCS, "在飞")

rows = []


def add(level, name, detail=""):
    rows.append((level, name, detail))


def read(path):
    try:
        with open(path, encoding="utf-8") as f:
            return f.read()
    except OSError:
        return ""


def ver(text, key):
    m = re.search(rf"{key}\s*[:：]\s*(v[\d.]+)", text)
    return m.group(1) if m else ""


def check_files():
    mech = read(MECH)
    tmpl = read(TMPL)
    if not mech:
        add("FAIL", "写码令", "缺 写码令.md（仓库根）")
        return "", ""
    if not tmpl:
        add("FAIL", "写码单格式", "缺 写码单格式.md（仓库根）")
        return ver(mech, "写码令版本"), ""
    mv = ver(mech, "写码令版本")
    tv_mech = ver(mech, "配套格式")
    tv_tmpl = ver(tmpl, "格式版本")
    add("OK" if mv else "FAIL", "写码令版本", mv or "缺 写码令版本 行")
    add("OK" if tv_tmpl else "FAIL", "格式版本", tv_tmpl or "缺 格式版本 行")
    if tv_mech and tv_tmpl and tv_mech != tv_tmpl:
        add("FAIL", "版本一致", f"写码令引 {tv_mech}，格式自述 {tv_tmpl}")
    elif tv_mech:
        add("OK", "版本一致", tv_mech)
    return mv, tv_tmpl


def check_fly():
    if not os.path.isdir(FLY):
        add("OK", "在飞心跳", "目录不在，按 0 计")
        return 0
    files = [f for f in os.listdir(FLY) if f.endswith(".txt")]
    n = len(files)
    add("OK" if n <= 5 else "FAIL", "在飞心跳", f"{n} 个（硬上限 5）")
    now = time.time()
    stale = [f for f in files if now - os.path.getmtime(os.path.join(FLY, f)) > 1800]
    if stale:
        add("WARN", "僵死槽", "、".join(sorted(stale)[:5]))
    else:
        add("OK", "僵死槽", "无")
    return n


def check_recent_reports():
    # 只查写码令生效之后写的批单；更早的是旧格式，不追责，否则永远在报警
    cut = os.path.getmtime(MECH) if os.path.exists(MECH) else time.time() - 86400
    bad, total = [], 0
    for name in os.listdir(DOCS):
        if not (name.startswith("写码-") and "批单" in name and name.endswith(".md")):
            continue
        p = os.path.join(DOCS, name)
        if os.path.getmtime(p) < cut:
            continue
        total += 1
        t = read(p)
        miss = [k for k in ("FORMAT:", "RECEIPT:") if k not in t]
        if miss:
            bad.append(f"{name}(缺 {','.join(miss)})")
    if total == 0:
        add("OK", "生效后批单", "无新增，跳过")
    elif bad:
        add("WARN", "生效后批单", f"{len(bad)}/{total} 缺字段：" + "；".join(bad[:3]))
    else:
        add("OK", "生效后批单", f"{total} 份字段齐")


def check_lock():
    lock = os.path.join(ROOT, ".git", "index.lock")
    if not os.path.exists(lock):
        add("OK", "index.lock", "无")
        return
    try:
        out = subprocess.run(["pgrep", "-af", "git "], capture_output=True, text=True, timeout=5)
        holders = [l for l in out.stdout.splitlines() if "index.lock" in l or "git commit" in l or "git add" in l]
    except Exception:
        holders = []
    if holders:
        add("WARN", "index.lock", f"有进程持有 {len(holders)} 个，禁删，等窗口")
    else:
        add("WARN", "index.lock", "0 字节且无持有者可删（僵尸锁）" if os.path.getsize(lock) == 0 else "无持有者")


def check_py_concurrency():
    try:
        out = subprocess.run(["pgrep", "-af", "check-|rule-gate|gen-acceptance"], capture_output=True, text=True, timeout=5)
        n = len([l for l in out.stdout.splitlines() if "python" in l])
    except Exception:
        n = 0
    add("OK" if n <= 3 else "WARN", "python 并发", f"{n} 个闸进程（上限 3，与三槽同跑线一致）")


def main():
    check_files()
    check_fly()
    check_recent_reports()
    check_lock()
    check_py_concurrency()
    for level, name, detail in rows:
        print(f"[{level}] {name}：{detail}")
    fails = sum(1 for r in rows if r[0] == "FAIL")
    warns = sum(1 for r in rows if r[0] == "WARN")
    if fails:
        print(f"MECHANISM: FAIL（{len(rows)} 项 · FAIL {fails} · WARN {warns}）")
        return 1
    print(f"MECHANISM: PASS（{len(rows)} 项 · WARN {warns}）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
