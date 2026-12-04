#!/usr/bin/env python3
# -*- coding: utf-8 -*-
# 按 decisions.json 回写 poetry.tsv 台账尾巴，并生成词牌耗尽清单。
# 只动：_unresolved/poetry.tsv、_unresolved/_poetry_cipai_exhausted_ids.tsv。
import os, json, hashlib

REPO = "/home/user/Doubao/chats/38454122521460994/legado"
UNRES = os.path.join(REPO, "app/src/main/assets/_unresolved")
LEDGER = os.path.join(UNRES, "poetry.tsv")
EXHAUST = os.path.join(UNRES, "_poetry_cipai_exhausted_ids.tsv")

decisions = {x["id"]: x for x in
             json.load(open(os.path.join(REPO, "scratch/poetry-cipai-20261204/decisions.json"),
                            encoding="utf-8"))["decisions"]}

def tail_for(d):
    if d["verdict"] == "unique":
        return f"回扫候选：《全宋词.txt》:{d['anchor'].split(':')[1]} 词牌={d['cands'][0]}"
    if d["verdict"] == "multiHit":
        names = "；".join(f"词牌={c}" for c in d["cands"])
        return f"回扫候选：《全宋词.txt》:{d['anchor'].split(':')[1]} {names}（multiHit）"
    return "回扫候选：source_exhausted:词牌（三轮回扫无命中）"

out_rows = []
exhaust = []
counts = {"unique": 0, "multiHit": 0, "exhausted": 0}
with open(LEDGER, encoding="utf-8") as f:
    lines = f.read().splitlines(keepends=True)

for raw in lines:
    if raw.startswith("#") or raw.split("\t", 1)[0] == "id":
        out_rows.append(raw)
        continue
    cols = raw.rstrip("\n").split("\t")
    if len(cols) < 11:
        out_rows.append(raw)
        continue
    rid = cols[0]
    if rid not in decisions:
        out_rows.append(raw)
        continue
    d = decisions[rid]
    counts[d["verdict"]] += 1
    base_note = cols[10].rstrip("\n")
    cols[10] = base_note + "；" + tail_for(d)
    out_rows.append("\t".join(cols) + "\n")
    if d["verdict"] == "exhausted":
        exhaust.append((rid, d["first"]))

# 原子写台账
tmp = LEDGER + ".tmp"
with open(tmp, "w", encoding="utf-8") as f:
    f.writelines(out_rows)
os.replace(tmp, LEDGER)

# 耗尽清单：两列 id / 首句
with open(EXHAUST, "w", encoding="utf-8") as f:
    f.write("# poetry 词牌缺失三轮回扫无命中 id 清单（2026-12-04 词牌回源补牌轮；role=poetry-cipai-exhausted）\n")
    f.write("id\t首句\n")
    for rid, first in exhaust:
        f.write(f"{rid}\t{first}\n")

print("counts:", counts, "exhausted list rows:", len(exhaust))
print("ledger lines:", len(out_rows))
