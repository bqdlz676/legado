#!/usr/bin/env python3
# -*- coding: utf-8 -*-
import json, os, re

m = json.load(open("data_scripts/_cache/xiaoshuo-import-20261202.json"))
term = set("。！？…」』!?！？")
susp = []
for e in m["entries"]:
    t = e["tail"]
    if t and t[-1] not in term and "下回" not in t:
        susp.append((e["lines"], e["title"], t))
for l, t, tail in sorted(susp)[:30]:
    print(l, "|", t, "|", tail)
print("--- 下回再表/未完/未竟 ---")
for e in m["entries"]:
    if any(k in e["tail"] for k in ("下回", "未完", "未竟", "再表")):
        print(e["title"], "|", e["tail"])
