#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · 典故域「allusion 本地回扫候选」只读回扫脚本（20261207 轮）。

背景
  ``_unresolved/allusion.tsv`` 中，铁律前遗留条目在 ``note`` 里登记了
  ``回扫候选：<书名>.txt:<行号>;<书名>.txt:<行号>;…`` 形式的本地底本锚点。
  上一轮《未解构成深挖-20261207》按旧正则（未排除全宽 ``：；``）统计为
  「本地有文件 3,745 / 候选全缺 1,014」；本轮修正候选书名提取后复核：
  note 带候选共 **4,759 条**，逐条比对本地 ``books/`` 后，每条都至少有
  一个候选底本在库（仅 吕望兴周.txt / 宋刑统.txt / 顺治本.txt 三个书名未收，
  且均与其他本地候选并列）。本脚本把这 4,759 条做实为可复核候选清单：
  逐条在本地底本定位原词，输出「key → 出处文件 → 命中行号 → 命中原文 →
  置信度」，供外部 zdic.net 回填收尾后合并入主表。

红线（与本轮派单一致）
  - **只读**：``books/`` 正文、``allusion.tsv``、既有 resolved/review 表均只读取用；
    不写 ``allusion_resolved.tsv`` / ``allusion_external_review.tsv`` / 任何主表数据，
    不碰 ``data_manifest.json``，不联网、不编译、不执行 git add/commit/push。
  - 本脚本唯一落盘产物是 ``--out`` 指定的候选清单 TSV（默认落在仓外 artifacts 目录）；
    另在 stdout 打印实数统计，不写仓内任何文件。
  - 证据必须是底本行内逐字子串；行号 1-based；不猜出处、不补释义、不把后世用例
    当作典源。高置信仅表示「原词在登记行逐字出现」，典源归属仍需流水线/人工复核。

置信分层（确定性规则，可复跑）
  high       note 登记的本地底本指定行内逐字含 subject（行号锚定）。
  medium-window  指定行未命中，但同书 ±5 行窗口内命中 subject（行号待复核）。
  medium-file    指定行与窗口均未命中，但同书他处命中 subject（行号待复核）。
  low        本地有此书，但全书未检索到 subject 字面（仅书目存在性，不提升）。
  no-file    note 登记的候选书本地 ``books/`` 均未收录。
  no-candidate note 未登记任何 ``*.txt`` 回扫候选（对账留痕，不属本批 A 档）。

用法（仓库根）
  python3 data_scripts/backfill-allusion-local-20261207.py
  python3 data_scripts/backfill-allusion-local-20261207.py --out /path/to/候选.tsv
  python3 data_scripts/backfill-allusion-local-20261207.py --limit 500
"""
from __future__ import annotations

import argparse
import csv
import glob
import os
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "app" / "src" / "main" / "assets"
LEDGER = ASSETS / "_unresolved" / "allusion.tsv"
BOOKS_DIR = ASSETS / "books"
RESOLVED_TSV = ASSETS / "lexicon" / "allusion" / "allusion_resolved.tsv"
REVIEW_TSV = ASSETS / "lexicon" / "allusion" / "allusion_external_review.tsv"

DEFAULT_OUT = (
    Path("/home/user/Doubao/chats/38458572629539842/artifacts")
    / "allusion本地回扫候选-20261207.tsv"
)

_FILE_CACHE: dict[str, list[str]] = {}


def _load_lines(path: Path) -> list[str]:
    key = str(path)
    if key not in _FILE_CACHE:
        _FILE_CACHE[key] = path.read_text(encoding="utf-8",
                                          errors="replace").splitlines()
    return _FILE_CACHE[key]


CANDIDATE_RE = re.compile(r"([^：:《》\s;；]+\.txt):(\d+)")
WINDOW = 5                 # medium-window 邻近行数（上下各 5 行）
EVIDENCE_MAX = 300         # 证据行原文截断字符数
# 台账 11 列（见 _unresolved/README.md）
LEDGER_COLS = ["id", "domain", "subject", "missingFields", "triedSources",
               "nextSources", "retryPolicy", "attempts", "lastAttemptUtc",
               "status", "note"]
OUT_COLS = ["id", "subject", "status", "missingFields", "confidence",
            "match_scope", "local_file", "line", "evidence",
            "all_candidates", "in_resolved", "in_review", "review_decision",
            "ledger_note"]


# ---------------------------------------------------------------------------
# 只读装载
# ---------------------------------------------------------------------------

def load_ledger() -> list[dict]:
    rows: list[dict] = []
    with LEDGER.open(encoding="utf-8") as f:
        f.readline()  # 注释头
        for r in csv.DictReader(f, delimiter="\t"):
            rows.append(r)
    return rows


def load_existing_keys() -> tuple[set[str], dict[str, str]]:
    """只读预览既有产物的去重键（不回写）。

    返回 (resolved 中已有 allusion 集合, review {subject: decision})。
    既有表表头为 ``#`` 注释行自带列名，故按列位置解析。
    """
    resolved: set[str] = set()
    if RESOLVED_TSV.exists():
        for line in RESOLVED_TSV.open(encoding="utf-8"):
            if line.startswith("#") or not line.strip():
                continue
            p = line.rstrip("\n").split("\t")
            if len(p) > 1 and p[1]:
                resolved.add(p[1])
    review: dict[str, str] = {}
    if REVIEW_TSV.exists():
        for line in REVIEW_TSV.open(encoding="utf-8"):
            if line.startswith("#") or not line.strip():
                continue
            p = line.rstrip("\n").split("\t")
            if p:
                review[p[0]] = p[3] if len(p) > 3 else ""
    return resolved, review


def parse_candidates(note: str) -> list[tuple[str, int]]:
    """从 note 抽取 ``(书名.txt, 行号)``，保持 note 内顺序。"""
    return [(fn, int(n)) for fn, n in CANDIDATE_RE.findall(note or "")]


def clean_text(s: str) -> str:
    """折叠空白，去除制表符/换行，便于 TSV 落盘。"""
    return re.sub(r"\s+", " ", s).strip()


def anchor_snippet(text: str, subject: str, span: int = 60) -> str:
    """原词在行内命中时，围绕命中位置取上下文窗口，保证锚点可见。"""
    text = clean_text(text)
    i = text.find(subject)
    if i < 0:
        return text[:EVIDENCE_MAX]
    start = max(0, i - span)
    end = min(len(text), i + len(subject) + span)
    snippet = text[start:end]
    if start > 0:
        snippet = "…" + snippet
    if end < len(text):
        snippet = snippet + "…"
    return snippet[:EVIDENCE_MAX]


def probe_file(path: Path, subject: str, line_no: int,
               book_name: str) -> dict:
    """在单个候选底本内定位 subject，返回命中结果字典。

    优先级：登记行逐字 → 邻近窗口 → 全书首现行；均未命中记 file-only。
    """
    result = {"confidence": "low", "scope": "file-only",
              "file": book_name, "line": str(line_no), "evidence": ""}
    try:
        lines = _load_lines(path)
    except OSError:
        result["confidence"] = "no-file"
        return result
    total = len(lines)
    idx = line_no - 1
    if 0 <= idx < total and subject in lines[idx]:
        result.update(confidence="high", scope="exact-line", line=line_no,
                     evidence=anchor_snippet(lines[idx], subject))
        return result
    lo = max(0, idx - WINDOW)
    hi = min(total, idx + WINDOW + 1)
    for j in range(lo, hi):
        if subject in lines[j]:
            result.update(confidence="medium-window", scope="nearby-window",
                          line=j + 1, evidence=anchor_snippet(lines[j], subject))
            return result
    for j, text in enumerate(lines):
        if subject in text:
            result.update(confidence="medium-file", scope="elsewhere-in-book",
                          line=j + 1, evidence=anchor_snippet(text, subject))
            return result
    return result


def scan_row(row: dict, local_books: dict[str, Path]) -> dict:
    subject = (row.get("subject") or "").strip()
    cands = parse_candidates(row.get("note", ""))
    if not cands:
        return {"confidence": "no-candidate", "scope": "no-candidate",
                "file": "", "line": "", "evidence": "", "all_candidates": ""}

    local_cands = [(fn, n) for fn, n in cands if fn in local_books]
    if not local_cands:
        return {"confidence": "no-file", "scope": "no-local-file",
                "file": "", "line": "", "evidence": "",
                "all_candidates": ";".join(f"{fn}:{n}" for fn, n in cands)}

    best: dict | None = None
    for fn, n in local_cands:
        hit = probe_file(local_books[fn], subject, n, fn)
        if hit["confidence"] == "high":
            best = hit
            break
        if best is None or hit["confidence"].startswith("medium"):
            best = hit
    best["all_candidates"] = ";".join(f"{fn}:{n}" for fn, n in cands)
    return best


def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser(description="allusion 本地回扫候选只读回扫")
    ap.add_argument("--out", default=str(DEFAULT_OUT), help="候选清单 TSV 落盘路径")
    ap.add_argument("--limit", type=int, default=0, help="最多处理条目（0=全量）")
    args = ap.parse_args(argv)

    ledger = load_ledger()
    resolved_keys, review_map = load_existing_keys()
    local_books = {os.path.basename(p): Path(p)
                   for p in glob.glob(str(BOOKS_DIR / "*.txt"))}

    out_path = Path(args.out)
    out_path.parent.mkdir(parents=True, exist_ok=True)

    tally: dict[str, int] = {}
    rows_out: list[dict] = []
    for row in ledger:
        if args.limit and len(rows_out) >= args.limit:
            break
        subject = (row.get("subject") or "").strip()
        hit = scan_row(row, local_books)
        decision = review_map.get(subject, "")
        rec = {
            "id": row.get("id", ""),
            "subject": subject,
            "status": row.get("status", ""),
            "missingFields": row.get("missingFields", ""),
            "confidence": hit["confidence"],
            "match_scope": hit["scope"],
            "local_file": hit["file"],
            "line": hit["line"],
            "evidence": hit["evidence"],
            "all_candidates": hit.get("all_candidates", ""),
            "in_resolved": "yes" if subject in resolved_keys else "no",
            "in_review": "yes" if subject in review_map else "no",
            "review_decision": decision or "-",
            "ledger_note": clean_text(row.get("note", "")),
        }
        rows_out.append(rec)
        tally[hit["confidence"]] = tally.get(hit["confidence"], 0) + 1

    with out_path.open("w", encoding="utf-8", newline="") as f:
        f.write("# allusion 本地回扫候选（20261207 轮；只读回扫，未回写主表；证据为底本行内逐字子串）\n")
        w = csv.DictWriter(f, delimiter="\t", fieldnames=OUT_COLS,
                           lineterminator="\n")
        w.writeheader()
        for rec in sorted(rows_out, key=lambda x: x["id"]):
            w.writerow(rec)

    # stdout 实数统计（不落仓内文件）
    local_pop = [r for r in rows_out if r["confidence"] not in
                 ("no-candidate", "no-file")]
    print(f"台账总条目：{len(rows_out)}")
    print(f"候选清单落盘：{out_path}")
    print("置信分层（全台账口径）：")
    for k in ("high", "medium-window", "medium-file", "low", "no-file",
              "no-candidate"):
        if tally.get(k):
            print(f"  {k:14s}: {tally[k]}")
    print(f"本地底本候选（high+medium+low）：{len(local_pop)}")
    overlap_res = sum(1 for r in local_pop if r["in_resolved"] == "yes")
    overlap_rev = sum(1 for r in local_pop if r["in_review"] == "yes")
    print(f"  其中已在 allusion_resolved.tsv：{overlap_res}")
    print(f"  其中已在 allusion_external_review.tsv：{overlap_rev}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
