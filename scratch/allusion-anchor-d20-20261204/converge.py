#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""D20 典故失锚离线多源交叉收敛（只读分析层；产物落本 scratch 目录）。

口径（纯标准库、不联网、不编译、不做 git 写）：
- 失锚清单：`_unresolved/_allusion_lost_anchor_ids.tsv`（2211 数据行）。
- 仓内交叉源：lexicon/allusion/by_term.tsv、by_head2.tsv、by_source.tsv、allusion_polysemy.tsv
  与正文 allusion.txt。
- 成因分桶（首条命中优先，互斥，合计闭合到入口条数）：
  format_anomaly  格式异常：清单行/命中行结构不合规（空对象、id 后缀不符、含控制符、
                  列数≠5、必填结构字段空、confidence 非三档枚举）。
  source_absent   源文无该条目：allusion.txt 与三份索引均定位不到对应记录。
  ambiguous_multi 条目名歧义多重命中：head2/lemma 桶内挂出 ≥2 个竞争词形（异体/同音/近形）。
  body_truncated  正文截断：释义起于收束标点、止于开放标点、或极短且无句读收束。
  present_no_anchor 源文有该条目但无锚句：余量；记录在、结构正、唯一、不截断，仅缺出处锚。
- 回填三态（仅对 present_no_anchor 类）：
  accepted  采信：交叉检索唯一候选。
  multiHit  并列：≥2 候选；按最长公共子串降序、再按正文行号升序取首选，候选并列留档。
  exhausted 耗尽：零候选。

本脚本默认 dry-run：只写 scratch 下中间稿，不触碰 overlay / 台账 / 任何成品 tsv。
"""
from __future__ import annotations

import argparse
import collections
import difflib
import json
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
ASSETS = os.path.join(ROOT, "app", "src", "main", "assets")
UNRES = os.path.join(ASSETS, "_unresolved")
LX = os.path.join(ASSETS, "lexicon", "allusion")
LOST = os.path.join(UNRES, "_allusion_lost_anchor_ids.tsv")
SRC = os.path.join(ASSETS, "allusion.txt")

CONF_VALID = {"high", "medium", "low"}
CLOSE_PUNCT = "。！？”」）.》"
OPEN_PUNCT = "，、“‘（《"
TERMINAL = "。！？”」）.》"


# --------------------------------------------------------------------------- #
# 装载
# --------------------------------------------------------------------------- #

def load_lost() -> list[dict]:
    out = []
    with open(LOST, encoding="utf-8") as f:
        for raw in f:
            line = raw.rstrip("\n")
            if not line.strip() or line.lstrip().startswith("#"):
                continue
            c = line.split("\t")
            if c[0] == "id":
                continue
            out.append({"id": c[0], "subject": c[1] if len(c) > 1 else "",
                        "note": c[2] if len(c) > 2 else ""})
    return out


def load_source() -> dict:
    by_term: dict[str, list[dict]] = collections.defaultdict(list)
    by_line: dict[int, dict] = {}
    by_id: dict[str, dict] = {}
    with open(SRC, encoding="utf-8") as f:
        for ln, raw in enumerate(f, start=1):
            line = raw.rstrip("\n")
            if not line.strip() or line.lstrip().startswith("#"):
                continue
            c = line.split("\t")
            rec = {"line": ln, "cols": c, "term": c[0].strip(),
                   "pinyin": c[1].strip() if len(c) > 1 else "",
                   "defn": c[2].strip() if len(c) > 2 else "",
                   "source": c[3].strip() if len(c) > 3 else "",
                   "conf": c[4].strip() if len(c) > 4 else ""}
            by_term[rec["term"]].append(rec)
            by_line[ln] = rec
            al_id = f"al:{ln:05d}"
            by_id[al_id] = rec
    return {"by_term": dict(by_term), "by_line": by_line, "by_id": by_id}


def load_by_term() -> dict[str, list[tuple[str, int]]]:
    idx: dict[str, list[tuple[str, int]]] = collections.defaultdict(list)
    p = os.path.join(LX, "by_term.tsv")
    with open(p, encoding="utf-8") as f:
        for raw in f:
            line = raw.rstrip("\n")
            if not line.strip() or line.lstrip().startswith("#"):
                continue
            c = line.split("\t")
            if len(c) >= 3:
                idx[c[0].strip()].append((c[1].strip(), int(c[2])))
    return dict(idx)


def load_by_head2() -> dict[str, list[dict]]:
    idx: dict[str, list[dict]] = collections.defaultdict(list)
    p = os.path.join(LX, "by_head2.tsv")
    with open(p, encoding="utf-8") as f:
        for raw in f:
            line = raw.rstrip("\n")
            if not line.strip() or line.lstrip().startswith("#"):
                continue
            c = line.split("\t")
            if len(c) < 2:
                continue
            head2, entries = c[0].strip(), c[1]
            for ent in entries.split(";"):
                if not ent:
                    continue
                parts = ent.split("|")
                parts += ["", "", "", ""]
                idx[head2].append({"term": parts[0].strip(),
                                   "pinyin": parts[1].strip(),
                                   "source": parts[2].strip(),
                                   "line": parts[3].strip()})
    return dict(idx)


def load_by_source() -> dict[str, list[str]]:
    idx: dict[str, list[str]] = {}
    p = os.path.join(LX, "by_source.tsv")
    with open(p, encoding="utf-8") as f:
        for raw in f:
            line = raw.rstrip("\n")
            if not line.strip() or line.lstrip().startswith("#"):
                continue
            c = line.split("\t")
            if len(c) >= 3:
                idx[c[0].strip()] = [x for x in c[2].split(",") if x]
    return idx


def load_polysemy() -> dict[str, list[str]]:
    out: dict[str, list[str]] = {}
    p = os.path.join(LX, "allusion_polysemy.tsv")
    if not os.path.exists(p):
        return out
    with open(p, encoding="utf-8") as f:
        for raw in f:
            line = raw.rstrip("\n")
            if not line.strip() or line.lstrip().startswith("#"):
                continue
            c = line.split("\t")
            if len(c) >= 2:
                out[c[0].strip()] = [t for t in c[1].split("；") if t]
    return out


# --------------------------------------------------------------------------- #
# 判据
# --------------------------------------------------------------------------- #

def lcs_len(a: str, b: str) -> int:
    """最长公共子串长度（连续）；候选排序用，纯标准库。"""
    if not a or not b:
        return 0
    prev = [0] * (len(b) + 1)
    best = 0
    for i in range(1, len(a) + 1):
        cur = [0] * (len(b) + 1)
        for j in range(1, len(b) + 1):
            if a[i - 1] == b[j - 1]:
                cur[j] = prev[j - 1] + 1
                best = max(best, cur[j])
        prev = cur
    return best


def classify(row: dict, src: dict, head2: dict, poly: dict) -> tuple[str, list[str]]:
    """返回 (主桶, 附加信号 flags)。首条命中优先，桶间互斥。"""
    subj = row["subject"]
    flags: list[str] = []
    # 1. 格式异常：清单行自身不合规
    if not subj or re.search(r"[\t\r\n]", subj):
        return "format_anomaly", ["empty_or_control_subject"]
    suffix = row["id"].split("-", 2)[-1] if row["id"].startswith("allusion-legacy-") else ""
    if suffix != subj:
        return "format_anomaly", ["id_subject_mismatch"]

    hits = src["by_term"].get(subj, [])
    rec = hits[0] if hits else None

    # 命中行结构校验（有命中才查；无命中进 source_absent）
    if rec is not None:
        if len(rec["cols"]) != 5:
            return "format_anomaly", [f"cols_{len(rec['cols'])}"]
        if not rec["term"] or not rec["defn"] or not rec["source"] or not rec["conf"]:
            return "format_anomaly", ["empty_struct_field"]
        if rec["conf"] not in CONF_VALID:
            return "format_anomaly", [f"conf_bad_{rec['conf']}"]
        if not rec["pinyin"]:
            flags.append("pinyin_empty")

    # 2. 源文无该条目：正文与三份索引都定位不到对应记录
    if rec is None:
        in_head2 = any(e["term"] == subj for lst in head2.values() for e in lst)
        if not in_head2:
            return "source_absent", ["no_index_record"]

    # 3. 条目名歧义多重命中：同 head2 桶内挂出 ≥1 竞争词形（异体/同音/近形）。
    #    polysemy 成组只作旁证标记，不单独抬成歧义桶，避免近义组词误判为竞争锚点。
    variants: list[str] = []
    if len(subj) >= 2:
        for e in head2.get(subj[:2], []):
            t = e["term"]
            if t != subj and (subj in t or t in subj
                              or difflib.SequenceMatcher(None, subj, t).ratio() > 0.8):
                variants.append(t)
    poly_hit = any(subj in terms for terms in poly.values())
    if poly_hit:
        flags.append("polysemy_group")
    if len(hits) > 1 or variants:
        return "ambiguous_multi", [f"variants={len(variants)}"] + flags

    # 4. 正文截断：释义起于收束标点、止于开放标点，或极短且无句读收束。
    d = rec["defn"]
    truncated = (d[:1] in CLOSE_PUNCT or d[-1:] in OPEN_PUNCT
                 or (len(d) <= 4 and d[-1:] not in TERMINAL))
    if truncated:
        return "body_truncated", ["definition_cut"]
    if d and d[-1:] not in TERMINAL:
        flags.append("missing_terminal")

    # 5. 余量：有条目、结构正、唯一、不截断，仅缺出处锚句。
    return "present_no_anchor", flags


# 回填三态（仅对 present_no_anchor）
def backfill(subj: str, src: dict, by_term: dict, head2: dict) -> dict:
    candidates: dict[str, dict] = {}
    for rec in src["by_term"].get(subj, []):
        candidates[rec["line"]] = rec
    for _aid, line in by_term.get(subj[:1], []):
        rec = src["by_line"].get(line)
        if rec and rec["term"] == subj:
            candidates[line] = rec
    for e in head2.get(subj[:2], []):
        if e["term"] == subj and e["line"].isdigit():
            rec = src["by_line"].get(int(e["line"]))
            if rec:
                candidates[rec["line"]] = rec

    n = len(candidates)
    if n == 1:
        state = "accepted"
        picked = next(iter(candidates.values()))
        al_id = f"al:{picked['line']:05d}"
        return {"state": state, "picked": al_id, "line": picked["line"],
                "candidates": [al_id], "alt": []}
    if n >= 2:
        ranked = sorted(candidates.values(),
                        key=lambda r: (-lcs_len(subj, r["term"]), r["line"]))
        picked = ranked[0]
        al_ids = [f"al:{r['line']:05d}" for r in ranked]
        return {"state": "multiHit", "picked": f"al:{picked['line']:05d}",
                "line": picked["line"], "candidates": al_ids,
                "alt": [f"al:{r['line']:05d} {r['term']}" for r in ranked[1:]]}
    return {"state": "exhausted", "picked": "", "line": 0,
            "candidates": [], "alt": []}


def main(argv: list[str]) -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--write-scratch", action="store_true",
                    help="把分类/回填中间稿写到本 scratch 目录（不碰成品）")
    args = ap.parse_args(argv)

    lost = load_lost()
    src = load_source()
    by_term = load_by_term()
    head2 = load_by_head2()
    by_source = load_by_source()
    poly = load_polysemy()

    causes: dict[str, list[dict]] = collections.defaultdict(list)
    decisions: list[dict] = []
    for row in lost:
        bucket, flags = classify(row, src, head2, poly)
        causes[bucket].append(row)
        dec = {"id": row["id"], "subject": row["subject"], "cause": bucket,
               "flags": [x for x in flags if x]}
        if bucket == "present_no_anchor":
            bf = backfill(row["subject"], src, by_term, head2)
            dec.update(bf)
        else:
            dec.update({"state": "not_eligible", "picked": "", "line": 0,
                        "candidates": [], "alt": []})
        decisions.append(dec)

    print(f"入口条数：{len(lost)}")
    cause_order = ["format_anomaly", "source_absent", "ambiguous_multi",
                   "body_truncated", "present_no_anchor"]
    total_check = 0
    for b in cause_order:
        print(f"  {b}: {len(causes[b])}")
        total_check += len(causes[b])
    print(f"分桶合计：{total_check}（应等于入口 {len(lost)}）")

    state_count = collections.Counter(d["state"] for d in decisions)
    print("回填三态：", dict(state_count))

    if args.write_scratch:
        out_dir = os.path.dirname(os.path.abspath(__file__))
        with open(os.path.join(out_dir, "decisions.json"), "w", encoding="utf-8") as f:
            json.dump({"decisions": decisions}, f, ensure_ascii=False, indent=1)
        # 成因样例
        with open(os.path.join(out_dir, "causes.tsv"), "w", encoding="utf-8") as f:
            f.write("# 失锚成因分类（D20 离线收敛；首条命中优先，互斥闭合）\n")
            f.write("cause\tcount\tsample_ids\n")
            for b in cause_order:
                samples = ";".join(r["id"] for r in causes[b][:5])
                f.write(f"{b}\t{len(causes[b])}\t{samples}\n")
        print("scratch 中间稿已写：decisions.json / causes.tsv")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
