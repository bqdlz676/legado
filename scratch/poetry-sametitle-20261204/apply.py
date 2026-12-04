#!/usr/bin/env python3
# -*- coding: utf-8 -*-
# 按 dryrun.json 决策回写 poetry.tsv 台账 note 尾巴，并生成同名同题耗尽清单。
# 只动：_unresolved/poetry.tsv 的 note 列、_unresolved/_poetry_sametitle_exhausted_ids.tsv。
# 其他列、其他域文件一律不碰；--dry 只推演不落盘。
import os, json, csv, sys

REPO = "/home/user/Doubao/chats/38454122521460994/legado"
UNRES = os.path.join(REPO, "app/src/main/assets/_unresolved")
LEDGER = os.path.join(UNRES, "poetry.tsv")
EXHAUST = os.path.join(UNRES, "_poetry_sametitle_exhausted_ids.tsv")

DRY = "--dry" in sys.argv

decisions = {x["id"]: x for x in
             json.load(open(os.path.join(REPO, "scratch/poetry-sametitle-20261204/dryrun.json"),
                            encoding="utf-8"))["rows"]}

def tail_for(d):
    book = d["book"]
    if d["verdict"] == "unique":
        hno = d["anchor"].split(":")[1]
        return f"回扫候选：《{book}》:{hno} 消歧={d['authors'][0]}"
    if d["verdict"] == "multiHit":
        hno = d["anchor"].split(":")[1]
        if d["authors"]:
            cands = "、".join(d["authors"])
            return (f"回扫候选：《{book}》:{hno}；multiHit: {d['hits']} 处候选"
                    f"（消歧候选：{cands}）")
        lines = ",".join(str(x) for x in d["hit_linenos"])
        return (f"回扫候选：《{book}》:{lines}；multiHit: {d['hits']} 处候选"
                f"（源块无作者署名）")
    return "回扫候选：source_exhausted:同名同题（三轮回扫无命中）"

out_rows = []
exhaust = []
counts = {"unique": 0, "multiHit": 0, "exhausted": 0}
changed = 0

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
    changed += 1
    out_rows.append("\t".join(cols) + "\n")
    if d["verdict"] == "exhausted":
        exhaust.append((rid, d.get("first_raw") or d["first"]))

print("counts:", counts, "changed rows:", changed, "exhausted:", len(exhaust))
assert counts["unique"] + counts["multiHit"] + counts["exhausted"] == len(decisions) == 993

if DRY:
    print("[dry] 未落盘")
    sys.exit(0)

tmp = LEDGER + ".tmp"
with open(tmp, "w", encoding="utf-8") as f:
    f.writelines(out_rows)
os.replace(tmp, LEDGER)

with open(EXHAUST, "w", encoding="utf-8") as f:
    f.write("# poetry 同名同题歧义三轮回扫无命中 id 清单（2026-12-04 同名同题消歧轮；"
            "role=poetry-sametitle-exhausted）\n")
    f.write("id\t首句\n")
    for rid, first in exhaust:
        f.write(f"{rid}\t{first}\n")

print("ledger lines:", len(out_rows), "exhaust list rows:", len(exhaust))
