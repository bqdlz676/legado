#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""一条命令跑完本单四面闸：括号 / 尾逗号 / 超长 / core 纯净 / 行预算。

为什么存在：以前子代理自己造 /tmp/lint-unit.py、再分四条命令跑，光造工具就吃掉几分钟，
还会漏项。现在主控预置一份，子代理只传文件路径。

适用条件：只查本单 16 个文件；全仓口径留云端 CI。
退化：路径不存在记 FAIL 并点名，不猜。
"""
import os
import re
import sys

LIMIT = 200  # 单行超长阈值
BUDGET = (1000, 1600)  # 有效行档（去空行与注释）；硬上限只作参考，不逼人砍注释
HARD = 2000


def read(p):
    with open(p, encoding="utf-8", errors="ignore") as f:
        return f.read()


def check_file(p):
    t = read(p)
    issues = []
    depth = 0
    in_str = False
    for i, line in enumerate(t.splitlines(), 1):
        s = line.strip()
        if len(line) > LIMIT:
            issues.append(f"L{i} 超长 {len(line)} 字符")
        if re.search(r",\s*\)\s*\{?\s*$", s) and "(" not in s:
            pass
        if s.endswith(",)") or s.endswith(", )"):
            issues.append(f"L{i} 尾逗号")
        if not in_str:
            depth += s.count("{") - s.count("}")
            in_str = s.count('"') % 2 == 1
        elif s.count('"') % 2 == 1:
            in_str = False
    if depth != 0:
        issues.append(f"花括号不平衡 差值 {depth}")
    return issues


def main(argv):
    files = [f for f in argv[1:] if f.strip()]
    if not files:
        print("LINT-UNIT: FAIL（未给文件）")
        return 2
    rows = []
    for p in files:
        if not os.path.exists(p):
            rows.append(("FAIL", p, "路径不存在"))
            continue
        iss = check_file(p)
        rows.append(("OK" if not iss else "FAIL", p, "；".join(iss) if iss else "干净"))

    mains = [p for p in files if "/src/main/" in p and os.path.exists(p)]
    impure = []
    for p in mains:
        t = read(p)
        for bad in ("android.", "androidx.", "java.io.", "java.time.", "kotlinx.coroutines"):
            if f"import {bad}" in t:
                impure.append(f"{os.path.basename(p)}→{bad}")
    rows.append(("OK" if not impure else "FAIL", "core 纯净", "；".join(impure) if impure else f"{len(mains)} 个 main 文件无平台依赖"))

    # 有效行：去掉空行、纯注释行与 KDoc 块行。注释与空行不计入预算，
    # 这样没人需要靠删注释、并空行来凑档——那种压缩纯属无用功，还伤可读性。
    total = 0
    effective = 0
    in_block = False
    for p in files:
        if not os.path.exists(p):
            continue
        for line in open(p, encoding="utf-8", errors="ignore"):
            total += 1
            s = line.strip()
            if in_block:
                if "*/" in s:
                    in_block = False
                continue
            if not s or s.startswith("//"):
                continue
            if s.startswith("/*"):
                if "*/" not in s:
                    in_block = True
                continue
            effective += 1
    if effective < BUDGET[0]:
        lv = "WARN"
    elif effective <= BUDGET[1]:
        lv = "OK"
    elif effective <= HARD:
        lv = "OK"
    else:
        lv = "FAIL"
    rows.append((lv, "行预算", f"有效 {effective} 行 / 总 {total} 行（有效档 {BUDGET[0]}–{BUDGET[1]}，{BUDGET[1]}–{HARD} 只报不拦，超 {HARD} 判红）"))

    for lv, name, detail in rows:
        print(f"[{lv}] {name}：{detail}")
    fails = sum(1 for r in rows if r[0] == "FAIL")
    warns = sum(1 for r in rows if r[0] == "WARN")
    print(f"LINT-UNIT: {'PASS' if not fails else 'FAIL'}（{len(files)} 文件 · FAIL {fails} · WARN {warns}）")
    return 0 if not fails else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv))
