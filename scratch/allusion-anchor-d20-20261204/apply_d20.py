#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""D20 典故失锚离线收敛 · 落盘阶段。

只读源：allusion.txt、lexicon/allusion 三份索引、allusion_polysemy.tsv、失锚清单。
写入口（受硬约束）：
  - scratch/allusion-anchor-d20-20261204/ 中间稿（causes.tsv / decisions.json /
    multihit_alternatives.tsv / exhausted_preview.tsv）；
  - data_scripts/_overlay/allusion.tsv 仅逐行 append 采信锚点行，不改旧行；
  - app/src/main/assets/_unresolved/_allusion_lost_anchor_exhausted_ids.tsv 耗尽台账。

不联网、不编译、不做 git 写；不改 allusion.txt 与任何成品 tsv 既有行。
默认 dry-run；--commit 才落 overlay 与台账。
"""
from __future__ import annotations

import argparse
import json
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import converge as cv  # noqa: E402

ROOT = cv.ROOT
ASSETS = cv.ASSETS
UNRES = cv.UNRES
OVERLAY = os.path.join(ROOT, "data_scripts", "_overlay", "allusion.tsv")
SCR = os.path.dirname(os.path.abspath(__file__))
EXHAUSTED = os.path.join(UNRES, "_allusion_lost_anchor_exhausted_ids.tsv")

SNAP = "20261204"


def load_existing_overlay() -> set[tuple[str, str]]:
    pairs: set[tuple[str, str]] = set()
    if not os.path.exists(OVERLAY):
        return pairs
    with open(OVERLAY, encoding="utf-8") as f:
        for raw in f:
            line = raw.rstrip("\n")
            if not line.strip() or line.lstrip().startswith("#"):
                continue
            c = line.split("\t")
            if len(c) >= 2:
                pairs.add((c[0].strip(), c[1].strip()))
    return pairs


def main(argv: list[str]) -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--commit", action="store_true", help="真正落 overlay 与耗尽台账")
    args = ap.parse_args(argv)

    lost = cv.load_lost()
    src = cv.load_source()
    by_term = cv.load_by_term()
    head2 = cv.load_by_head2()
    cv.load_by_source()
    poly = cv.load_polysemy()

    decisions: list[dict] = []
    causes: dict[str, list[dict]] = {k: [] for k in
                                     ("format_anomaly", "source_absent", "ambiguous_multi",
                                      "body_truncated", "present_no_anchor")}
    for row in lost:
        bucket, flags = cv.classify(row, src, head2, poly)
        causes[bucket].append(row)
        dec = {"id": row["id"], "subject": row["subject"], "cause": bucket,
               "flags": flags}
        if bucket == "present_no_anchor":
            dec.update(cv.backfill(row["subject"], src, by_term, head2))
        else:
            dec.update({"state": "not_eligible", "picked": "", "line": 0,
                        "candidates": [], "alt": []})
        decisions.append(dec)

    # ---- 汇总计数（数字来自实跑，不估算）----
    cause_counts = {k: len(v) for k, v in causes.items()}
    state_counts: dict[str, int] = {}
    for d in decisions:
        state_counts[d["state"]] = state_counts.get(d["state"], 0) + 1
    eligible = [d for d in decisions if d["cause"] == "present_no_anchor"]
    acc = [d for d in eligible if d["state"] == "accepted"]
    multi = [d for d in eligible if d["state"] == "multiHit"]
    exh = [d for d in eligible if d["state"] == "exhausted"]
    held_amb = [d for d in decisions if d["cause"] == "ambiguous_multi"]
    held_trunc = [d for d in decisions if d["cause"] == "body_truncated"]

    print("入口条数：", len(lost))
    for k in ("format_anomaly", "source_absent", "ambiguous_multi",
              "body_truncated", "present_no_anchor"):
        print(f"  {k}: {cause_counts[k]}")
    print("回填三态（eligible=%d）：采信 %d / 并列 %d / 耗尽 %d"
          % (len(eligible), len(acc), len(multi), len(exh)))
    print("人工保留：歧义 %d / 截断 %d" % (len(held_amb), len(held_trunc)))
    # 闭合自检
    assert sum(cause_counts.values()) == len(lost), "成因桶未闭合"
    assert len(eligible) == len(acc) + len(multi) + len(exh), "三态未闭合"

    # ---- scratch 中间稿 ----
    with open(os.path.join(SCR, "decisions.json"), "w", encoding="utf-8") as f:
        json.dump({"decisions": decisions}, f, ensure_ascii=False, indent=1)

    with open(os.path.join(SCR, "causes.tsv"), "w", encoding="utf-8") as f:
        f.write("# 失锚成因分类（D20 离线收敛；首条命中优先，桶间互斥，合计闭合到入口条数）\n")
        f.write("cause\tcount\tsample_ids\n")
        labels = {"format_anomaly": "格式异常", "source_absent": "源文无该条目",
                  "ambiguous_multi": "条目名歧义多重命中", "body_truncated": "正文截断",
                  "present_no_anchor": "源文有该条目但无锚句"}
        for k in ("format_anomaly", "source_absent", "ambiguous_multi",
                  "body_truncated", "present_no_anchor"):
            samples = ";".join(r["id"] for r in causes[k][:5])
            f.write(f"{k}\t{cause_counts[k]}\t{samples}\t# {labels[k]}\n")

    with open(os.path.join(SCR, "multihit_alternatives.tsv"), "w", encoding="utf-8") as f:
        f.write("# multiHit 并列候选留档（首选按最长公共子串降序、再按正文行号升序）\n")
        f.write("id\tsubject\tpicked\tcandidates\talternatives\n")
        for d in multi:
            f.write("\t".join([d["id"], d["subject"], d["picked"],
                               ";".join(d["candidates"]), ";".join(d["alt"])]) + "\n")

    # 耗尽预览（零命中 + 人工保留，逐条带原因）
    with open(os.path.join(SCR, "exhausted_preview.tsv"), "w", encoding="utf-8") as f:
        f.write("# 离线收敛后仍无可回源锚点的条目预览\n")
        f.write("id\tsubject\tstate\treason\n")
        for d in exh:
            f.write(f"{d['id']}\t{d['subject']}\texhausted_zero\t三索引与正文零候选\n")
        for d in held_amb:
            f.write(f"{d['id']}\t{d['subject']}\theld_ambiguous\thead2 桶内竞争词形，待人工裁决\n")
        for d in held_trunc:
            f.write(f"{d['id']}\t{d['subject']}\theld_truncated\t释义正文截断/残缺\n")

    if not args.commit:
        print("\n[dry-run] 未写 overlay / 台账；加 --commit 落盘。")
        return 0

    # ---- overlay 逐行 append（采信锚点；不改旧行；幂等去重）----
    existing = load_existing_overlay()
    new_rows: list[str] = []
    for d in acc:
        pair = (d["subject"], "anchor")
        if pair in existing:
            continue
        anchor = f"{d['picked']}@allusion.txt:{d['line']}"
        new_rows.append("\t".join([d["subject"], "anchor", anchor,
                                   "offline-cross", SNAP]))
    if new_rows:
        with open(OVERLAY, "a", encoding="utf-8") as f:
            for r in new_rows:
                f.write(r + "\n")
    print(f"overlay 追加采信锚点行：{len(new_rows)}（既有行未改）")

    # ---- 耗尽台账 ----
    os.makedirs(UNRES, exist_ok=True)
    lines = ["# allusion D20 离线交叉收敛后仍无可回源锚点的 id 清单（2026-12-04；"
             "role=allusion-lost-anchor-exhausted）\n",
             "id\tsubject\tstate\treason\n"]
    for d in exh:
        lines.append(f"{d['id']}\t{d['subject']}\texhausted_zero\t三索引与正文零候选\n")
    for d in held_amb:
        lines.append(f"{d['id']}\t{d['subject']}\theld_ambiguous\thead2 桶内竞争词形，待人工裁决\n")
    for d in held_trunc:
        lines.append(f"{d['id']}\t{d['subject']}\theld_truncated\t释义正文截断/残缺\n")
    with open(EXHAUSTED, "w", encoding="utf-8") as f:
        f.writelines(lines)
    print(f"耗尽台账落盘：{EXHAUSTED}（零命中 {len(exh)} / 歧义保留 {len(held_amb)} / 截断保留 {len(held_trunc)}）")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
