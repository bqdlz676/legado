#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · 典故本地回扫候选 → SOLVED-CANDIDATE 待复核中间态（20261207 轮）。

背景
  上一轮 ``backfill-allusion-local-20261207.py`` 在本地 ``books/`` 回扫出
  high/medium 候选；外部 zdic.net 第二批回填收尾停轮后，按深挖报告 §7 步骤把
  本地候选合并到**待复核中间态**。本脚本只做过滤、两级去重、schema 映射与挂牌，
  **不直接写** ``allusion_resolved.tsv`` 主表，也不碰 review / manifest / books 正文。

步骤（对齐报告 §7）
  1. 过滤：仅取 high / medium-window / medium-file；low 全部留池不提升。
  2. 两级去重：
       - 主体级：subject 已在 ``allusion_resolved.tsv``，或已在
         ``allusion_external_review.tsv``（不论 PROMOTE/KEEP/DROP）裁决过，整词跳过；
       - 行级键：``subject + book + line``，与既有 resolved 及本批内部重复均跳过。
  3. schema 映射：``lemma/allusion/book/volume/line/evidence``；book 取
     ``books/_catalog.tsv`` 目录题名（去 ``.txt``）；volume 留空（骨架未复核不编卷）；
     evidence 为底本行内逐字子串。
  4. 多典挂牌：同一 subject 在 ≥2 部不同底本锚定的，不硬选，写入多典挂牌表交裁决；
     挂牌为机械 ≥2 出处判定，不等于确认多典源（可能是平行版本/字面用例），需裁决。

红线
  - 只读仓内台账、底本、既有 resolved/review/catalog；不回写任何主表数据文件；
    不碰 ``data_manifest.json``、``books/`` 正文；不联网、不编译、不 git 操作。
  - 产物默认落仓外 artifacts 目录（``--out-dir`` 可改），状态统一标
    ``SOLVED-CANDIDATE``，经 L1/人工复核后才许并入主表。

用法（仓库根）
  python3 data_scripts/merge-allusion-local-candidates-20261207.py
  python3 data_scripts/merge-allusion-local-candidates-20261207.py --out-dir <目录>
"""
from __future__ import annotations

import argparse
import csv
import glob
import os
import re
import sys
from collections import Counter
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "app" / "src" / "main" / "assets"
BOOKS_DIR = ASSETS / "books"
CATALOG_TSV = BOOKS_DIR / "_catalog.tsv"
RESOLVED_TSV = ASSETS / "lexicon" / "allusion" / "allusion_resolved.tsv"
REVIEW_TSV = ASSETS / "lexicon" / "allusion" / "allusion_external_review.tsv"

DEFAULT_LOCAL_TSV = (
    Path("/home/user/Doubao/chats/38458572629539842/artifacts")
    / "allusion本地回扫候选-20261207.tsv"
)
DEFAULT_OUT_DIR = Path(
    "/home/user/Doubao/chats/38458572629539842/artifacts")

CAND_RE = re.compile(r"([^：:《》\s;；]+\.txt):(\d+)")
WINDOW = 5
EVIDENCE_MAX = 300

_FILE_CACHE: dict[str, list[str]] = {}


def _lines(path: Path) -> list[str]:
    key = str(path)
    if key not in _FILE_CACHE:
        _FILE_CACHE[key] = path.read_text(encoding="utf-8",
                                          errors="replace").splitlines()
    return _FILE_CACHE[key]


def clean(s: str) -> str:
    return re.sub(r"\s+", " ", s or "").strip()


def snippet(text: str, subject: str, span: int = 60) -> str:
    text = clean(text)
    i = text.find(subject)
    if i < 0:
        return text[:EVIDENCE_MAX]
    lo = max(0, i - span)
    hi = min(len(text), i + len(subject) + span)
    out = text[lo:hi]
    if lo > 0:
        out = "…" + out
    if hi < len(text):
        out = out + "…"
    return out[:EVIDENCE_MAX]


def load_catalog() -> dict[str, str]:
    cat: dict[str, str] = {}
    for line in CATALOG_TSV.open(encoding="utf-8"):
        if line.startswith("#") or not line.strip():
            continue
        p = line.rstrip("\n").split("\t")
        if len(p) >= 6 and p[0]:
            cat[p[0]] = p[5]
    return cat


def load_resolved() -> tuple[set[str], set[tuple[str, str, str]]]:
    subjects: set[str] = set()
    keys: set[tuple[str, str, str]] = set()
    for line in RESOLVED_TSV.open(encoding="utf-8"):
        if line.startswith("#") or not line.strip():
            continue
        p = line.rstrip("\n").split("\t")
        if len(p) >= 5:
            subjects.add(p[1])
            keys.add((p[1], p[2], p[4]))
    return subjects, keys


def load_review() -> dict[str, str]:
    rev: dict[str, str] = {}
    for line in REVIEW_TSV.open(encoding="utf-8"):
        if line.startswith("#") or not line.strip():
            continue
        p = line.rstrip("\n").split("\t")
        if p:
            rev[p[0]] = p[3] if len(p) > 3 else ""
    return rev


def probe_book(path: Path, subject: str, line_no: int) -> dict | None:
    """在单个底本内定位 subject；返回锚点字典或 None。"""
    try:
        lines = _lines(path)
    except OSError:
        return None
    total = len(lines)
    idx = line_no - 1
    if 0 <= idx < total and subject in lines[idx]:
        return {"line": line_no, "scope": "exact-line",
                "confidence": "high", "evidence": snippet(lines[idx], subject)}
    lo, hi = max(0, idx - WINDOW), min(total, idx + WINDOW + 1)
    for j in range(lo, hi):
        if subject in lines[j]:
            return {"line": j + 1, "scope": "nearby-window",
                    "confidence": "medium", "evidence": snippet(lines[j], subject)}
    for j, text in enumerate(lines):
        if subject in text:
            return {"line": j + 1, "scope": "elsewhere-in-book",
                    "confidence": "medium", "evidence": snippet(text, subject)}
    return None


def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser(description="本地典故候选 → 待复核中间态")
    ap.add_argument("--local-tsv", default=str(DEFAULT_LOCAL_TSV))
    ap.add_argument("--out-dir", default=str(DEFAULT_OUT_DIR))
    args = ap.parse_args(argv)

    catalog = load_catalog()
    res_subj, res_keys = load_resolved()
    review = load_review()
    local_books = {os.path.basename(p): Path(p)
                   for p in glob.glob(str(BOOKS_DIR / "*.txt"))}

    def title_of(fn: str) -> str:
        return catalog.get(fn, fn[:-4] if fn.endswith(".txt") else fn)

    with open(args.local_tsv, encoding="utf-8") as f:
        f.readline()
        local_rows = list(csv.DictReader(f, delimiter="\t"))

    pool = [r for r in local_rows
            if r["confidence"] in ("high", "medium-window", "medium-file")]

    skip_resolved: list[dict] = []
    skip_review: list[dict] = []
    remain: list[dict] = []
    for r in pool:
        subj = r["subject"].strip()
        if subj in res_subj:
            skip_resolved.append(r)
        elif subj in review:
            skip_review.append(r)
        else:
            remain.append(r)

    # 逐词收集锚点：主锚取本地回扫清单已定级的最优锚；其余候选书补探次锚。
    anchors: dict[str, dict] = {}
    row_dups = 0
    batch_keys: set[tuple[str, str, str]] = set()
    for r in remain:
        subj = r["subject"].strip()
        cands = CAND_RE.findall(r["all_candidates"] or r["ledger_note"])
        primary = {"book": title_of(r["local_file"]), "line": int(r["line"]),
                   "scope": r["match_scope"], "confidence": r["confidence"],
                   "evidence": r["evidence"]}
        prim_key = (subj, primary["book"], str(primary["line"]))
        if prim_key in res_keys or prim_key in batch_keys:
            row_dups += 1
            continue
        batch_keys.add(prim_key)
        others: list[dict] = []
        for fn, ln in cands:
            if fn not in local_books:
                continue
            book = title_of(fn)
            if book == primary["book"] and int(ln) == primary["line"]:
                continue
            hit = probe_book(local_books[fn], subj, int(ln))
            if not hit:
                continue
            key = (subj, book, str(hit["line"]))
            if key in res_keys or key in batch_keys:
                row_dups += 1
                continue
            batch_keys.add(key)
            others.append({"book": book, **hit})
        all_books = {primary["book"]} | {o["book"] for o in others}
        anchors[subj] = {"primary": primary, "others": others,
                         "books": sorted(all_books), "ledger_id": r["id"]}

    polysemy = {s: v for s, v in anchors.items() if len(v["books"]) >= 2}
    singles = {s: v for s, v in anchors.items() if len(v["books"]) == 1}

    out_dir = Path(args.out_dir)
    out_dir.mkdir(parents=True, exist_ok=True)
    cand_path = out_dir / "allusion本地待复核候选-20261207.tsv"
    poly_path = out_dir / "allusion本地多典挂牌-20261207.tsv"

    cand_cols = ["lemma", "allusion", "book", "volume", "line", "evidence",
                 "source", "confidence", "match_scope", "other_anchors",
                 "anchor_book_count", "polysemy_flag", "evidence_anchored",
                 "ledger_id", "status", "note"]
    with cand_path.open("w", encoding="utf-8", newline="") as f:
        f.write("# 典故本地回扫 · SOLVED-CANDIDATE 待复核中间态（20261207；未并入主表；证据为底本行内逐字子串）\n")
        w = csv.DictWriter(f, delimiter="\t", fieldnames=cand_cols,
                           lineterminator="\n")
        w.writeheader()
        for subj, a in sorted(anchors.items()):
            p = a["primary"]
            others = "；".join(f"{o['book']}:{o['line']}({o['scope']})"
                              for o in a["others"])
            anchored = "yes" if subj in clean(p["evidence"]) else "no"
            w.writerow({
                "lemma": subj, "allusion": subj, "book": p["book"],
                "volume": "", "line": p["line"], "evidence": p["evidence"],
                "source": "local-books", "confidence": p["confidence"],
                "match_scope": p["scope"], "other_anchors": others,
                "anchor_book_count": len(a["books"]),
                "polysemy_flag": "yes" if subj in polysemy else "no",
                "evidence_anchored": anchored,
                "ledger_id": a["ledger_id"], "status": "SOLVED-CANDIDATE",
                "note": "本地底本锚点，待 L1/人工复核典源归属、是否成词用例与卷次；多典条目未硬选",
            })

    poly_cols = ["lemma", "allusion", "candidates", "note"]
    with poly_path.open("w", encoding="utf-8", newline="") as f:
        f.write("# 典故本地多典挂牌（20261207；同词条 ≥2 出处，未硬选，交上下文裁决）\n")
        w = csv.DictWriter(f, delimiter="\t", fieldnames=poly_cols,
                           lineterminator="\n")
        w.writeheader()
        for subj, a in sorted(polysemy.items()):
            allhits = [f"{o['book']}:{o['line']}" for o in a["others"]]
            allhits.insert(0, f"{a['primary']['book']}:{a['primary']['line']}")
            w.writerow({
                "lemma": subj, "allusion": subj,
                "candidates": "；".join(allhits),
                "note": f"同词条挂 {len(a['books'])} 部出处："
                        + "、".join(a["books"])
                        + "；机械 ≥2 出处挂牌，含平行版本/字面用例可能，待裁决主典源",
            })

    print(f"high/medium 候选池：{len(pool)}")
    print(f"主体级跳过（resolved 已在册）：{len(skip_resolved)}")
    print(f"主体级跳过（review 已裁决）：{len(skip_review)}"
          f"（{dict(Counter(review[r['subject'].strip()] for r in skip_review))}）")
    print(f"主体级去重后：{len(remain)}")
    print(f"行级重复跳过：{row_dups}")
    print(f"最终待复核词条：{len(anchors)}（单锚 {len(singles)} / 多典 {len(polysemy)}）")
    print(f"多典挂牌词条：{len(polysemy)}")
    print(f"候选清单：{cand_path}")
    print(f"多典挂牌：{poly_path}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
