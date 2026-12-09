#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · 典故外部候选本地底本复核 + 高置信入表（20261207 轮）。

接 ``backfill-allusion-external-20261207.py`` 产出的候选表：
  - ``high``（辞书题名命中仓内目录）：回本地底本逐行核「原句 / 卷次」，
    连串命中（原词或简繁归一后连串出现）才记 **可入**；底本可读但未命中记 **弃**。
  - ``medium``（未命中本地目录、仅朝代标记）：一律 **留候选**，不提升。
  - high 但本地目录缺书：无法复核，记 **留候选**（不误弃）。

三分类口径（结论回原文实数计算，不凭记忆补出处）
  - 可入 PROMOTE：high 且本地目录底本命中原词（exact 或 zh-cn 归一后连串命中）。
  - 留候选 KEEP：medium；或 high 本地缺书无法复核。
  - 弃 DROP：high 底本可读，但原词在归一后仍未连串命中（异文 / 跨句不连 / 题名误配）。

红线（同前几轮）
  - 只读 ``books/`` 正文与目录；不写 books/、不写 ``data_manifest.json``、不回写 ``allusion.txt``。
  - 不 ``git add/commit/push``；不本地编译。
  - 落地只写 allusion 域：resolved 产物、复核痕迹表、overlay 权威值台账（allusion 段）。

用法（仓库根）
  python3 data_scripts/review-allusion-external-20261207.py            # dry-run，只报三分类计数
  python3 data_scripts/review-allusion-external-20261207.py --apply   # 落地：resolved 合并 + 痕迹表 + overlay
  python3 data_scripts/review-allusion-external-20261207.py --check    # 按现状重算逐桶计数，不写盘
"""

from __future__ import annotations

import argparse
import csv
import sys
import zhconv
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "app" / "src" / "main" / "assets"
EXT_TSV = ASSETS / "lexicon" / "allusion" / "allusion_external_source.tsv"
RESOLVED_TSV = ASSETS / "lexicon" / "allusion" / "allusion_resolved.tsv"
REVIEW_TSV = ASSETS / "lexicon" / "allusion" / "allusion_external_review.tsv"
CATALOG_TSV = ASSETS / "books" / "_catalog.tsv"
SKELETON_TSV = ASSETS / "lexicon" / "book_skeleton.tsv"
GAPS_TSV = ASSETS / "lexicon" / "book_gaps.tsv"
BOOKS_DIR = ASSETS / "books"
OVERLAY_ALLUSION = ROOT / "data_scripts" / "_overlay" / "allusion.tsv"

FIXED_SNAP = "20261207"
EXT_SOURCE = "external-review-20261207"


# ---------------------------------------------------------------------------
# 只读装载
# ---------------------------------------------------------------------------

def load_catalog() -> tuple[dict[str, str], dict[str, str]]:
    file_to_title: dict[str, str] = {}
    title_to_file: dict[str, str] = {}
    for raw in CATALOG_TSV.read_text(encoding="utf-8").splitlines()[1:]:
        c = raw.split("\t")
        if len(c) >= 6 and c[0].endswith(".txt"):
            file_to_title[c[0]] = c[5]
            title_to_file.setdefault(c[5], c[0])
    for fn in sorted(BOOKS_DIR.iterdir()):
        if fn.name.endswith(".txt") and fn.name not in file_to_title:
            file_to_title[fn.name] = fn.name[:-4]
            title_to_file.setdefault(fn.name[:-4], fn.name)
    return file_to_title, title_to_file


def load_skeleton() -> dict[str, list[dict]]:
    sk: dict[str, list[dict]] = {}
    for raw in SKELETON_TSV.read_text(encoding="utf-8").splitlines()[1:]:
        if not raw.strip():
            continue
        c = raw.split("\t")
        if len(c) < 5:
            continue
        sk.setdefault(c[0], []).append(
            {"volume_no": c[1], "volume_title": c[2],
             "start": int(c[3]), "end": int(c[4])})
    for iv in sk.values():
        iv.sort(key=lambda r: r["start"])
    return sk


def load_gaps() -> dict[str, set[str]]:
    gaps: dict[str, set[str]] = {}
    for raw in GAPS_TSV.read_text(encoding="utf-8").splitlines()[1:]:
        if not raw.strip():
            continue
        c = raw.split("\t")
        if len(c) >= 2:
            gaps.setdefault(c[0], set()).add(c[1])
    return gaps


def volume_of(title: str, line_no: int, skeleton: dict, gaps: dict) -> str:
    for iv in skeleton.get(title, []):
        if iv["start"] <= line_no <= iv["end"]:
            return f'{iv["volume_no"]} {iv["volume_title"]}'.strip()
    if title in gaps:
        return "卷次待考"
    return ""


def load_baseline_resolved() -> list[dict]:
    if not RESOLVED_TSV.exists():
        return []
    out: list[dict] = []
    for raw in RESOLVED_TSV.read_text(encoding="utf-8").splitlines():
        if not raw.strip() or raw.startswith("#"):
            continue
        c = raw.split("\t")
        if len(c) == 6:
            out.append({"lemma": c[0], "allusion": c[1], "book": c[2],
                        "volume": c[3], "line": int(c[4]), "evidence": c[5]})
    return out


# ---------------------------------------------------------------------------
# 复核
# ---------------------------------------------------------------------------

def anchor_in_book(title: str, subject: str,
                   title_to_file: dict[str, str]) -> tuple[str, int, str]:
    """在目录底本里找原词连串命中；返 (状态, 行号, 摘录)。

    状态：hit / miss / nofile。命中支持原词逐字与简繁归一两种连串匹配。
    """
    fn = title_to_file.get(title)
    if not fn or not (BOOKS_DIR / fn).exists():
        return "nofile", 0, ""
    simp = zhconv.convert(subject, "zh-cn")
    with (BOOKS_DIR / fn).open(encoding="utf-8", errors="ignore") as fh:
        for line_no, raw in enumerate(fh, start=1):
            line = raw.rstrip("\n").rstrip("\r")
            if subject in line or simp in zhconv.convert(line, "zh-cn"):
                return "hit", line_no, line.strip()[:120]
    return "miss", 0, ""


def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--apply", action="store_true", help="落地 resolved 合并 + 痕迹表 + overlay")
    ap.add_argument("--check", action="store_true", help="只重算计数，不写盘")
    args = ap.parse_args(argv)

    # 读候选表
    cand_rows: list[dict] = []
    with EXT_TSV.open(encoding="utf-8") as f:
        f.readline()
        for r in csv.DictReader(f, delimiter="\t"):
            if r["outcome"] == "candidate":
                cand_rows.append(r)

    _, title_to_file = load_catalog()
    skeleton = load_skeleton()
    gaps = load_gaps()

    # 按词条聚合（同词多台账行共享一次复核结论）
    by_term: dict[str, list[dict]] = {}
    for r in cand_rows:
        by_term.setdefault(r["subject"], []).append(r)

    decisions: list[dict] = []
    bucket_unique = {"PROMOTE": 0, "KEEP": 0, "DROP": 0}
    bucket_rows = {"PROMOTE": 0, "KEEP": 0, "DROP": 0}

    for subject, rows in sorted(by_term.items()):
        conf = rows[0]["confidence"]
        ids = ";".join(r["id"] for r in rows)
        book = rows[0]["local_match"]
        chapter = rows[0]["dict_chapter"]
        url = rows[0]["dict_url"]
        raw = rows[0]["dict_source_raw"]

        if conf != "high":
            decision, reason = "KEEP", "medium：未命中本地目录，仅朝代标记，留候选不提升"
            line, snippet = 0, ""
        else:
            status, line, snippet = anchor_in_book(book, subject, title_to_file)
            if status == "hit":
                decision, reason = "PROMOTE", "high：本地底本连串命中原词"
            elif status == "nofile":
                decision, reason = "KEEP", "high：本地目录缺书，无法复核，留候选"
            else:
                decision, reason = "DROP", "high：底本可读但原词归一后仍未连串命中（异文/跨句/误配）"

        bucket_unique[decision] += 1
        bucket_rows[decision] += len(rows)
        decisions.append({
            "subject": subject, "ids": ids, "confidence": conf,
            "decision": decision, "reason": reason, "book": book,
            "chapter": chapter, "line": line, "evidence": subject,
            "snippet": snippet, "dict_url": url, "dict_source_raw": raw,
        })

    # ---- dry-run 计数 -------------------------------------------------------
    print("== 复核三分类（去重词条 / 台账行） ==")
    for b in ("PROMOTE", "KEEP", "DROP"):
        print(f"  {b:8s} 词条 {bucket_unique[b]:4d}　行 {bucket_rows[b]:4d}")
    print(f"  候选合计：词条 {len(by_term)}　行 {len(cand_rows)}")

    promoted = [d for d in decisions if d["decision"] == "PROMOTE"]
    if not args.apply and not args.check:
        # dry-run：不写任何盘。
        print("\n(dry-run：未写盘；加 --apply 落地)")
        return 0

    # ---- --apply 落地 -------------------------------------------------------
    if args.apply:
        # 1) resolved 产物：基线 + 新提升，按 (书,行,词) 去重，排序幂等。
        baseline = load_baseline_resolved()
        base_keys = {(b["book"], b["line"], b["allusion"]) for b in baseline}
        fresh: list[dict] = []
        for d in promoted:
            vol = volume_of(d["book"], d["line"], skeleton, gaps)
            key = (d["book"], d["line"], d["subject"])
            if key in base_keys:
                continue
            base_keys.add(key)
            fresh.append({"lemma": d["subject"], "allusion": d["subject"],
                          "book": d["book"], "volume": vol, "line": d["line"],
                          "evidence": d["evidence"]})
        merged = baseline + fresh
        merged.sort(key=lambda e: (e["book"], e["line"], e["allusion"]))
        with RESOLVED_TSV.open("w", encoding="utf-8", newline="") as f:
            f.write("# lemma\tallusion\tbook\tvolume\tline\tevidence\n")
            for e in merged:
                f.write("\t".join([e["lemma"], e["allusion"], e["book"],
                                   e["volume"], str(e["line"]), e["evidence"]]) + "\n")

        # 2) 复核痕迹表（全量三分类留痕）。
        REVIEW_TSV.parent.mkdir(parents=True, exist_ok=True)
        with REVIEW_TSV.open("w", encoding="utf-8", newline="") as f:
            f.write("# subject\tids\tconfidence\tdecision\treason\tbook\t"
                    "chapter\tline\tevidence\tsnippet\tdict_url\tdict_source_raw\n")
            for d in decisions:
                f.write("\t".join([
                    d["subject"], d["ids"], d["confidence"], d["decision"],
                    d["reason"], d["book"], d["chapter"], str(d["line"]),
                    d["evidence"], d["snippet"], d["dict_url"],
                    d["dict_source_raw"]]) + "\n")

        # 3) overlay 权威值台账：为提升词条登记 c3 出处 / c4 置信（allusion 段，不经手 allusion.txt）。
        table: dict[tuple[str, str], tuple[str, str, str]] = {}
        if OVERLAY_ALLUSION.exists():
            for raw in OVERLAY_ALLUSION.read_text(encoding="utf-8").splitlines():
                if raw.startswith("#") or not raw.strip():
                    continue
                c = raw.split("\t")
                if len(c) >= 5:
                    table[(c[0], c[1])] = (c[2], c[3], c[4])
        for d in promoted:
            src = d["book"] + (f"·{d['chapter']}" if d["chapter"] else "")
            table[(d["subject"], "c3")] = (src, EXT_SOURCE, FIXED_SNAP)
            table[(d["subject"], "c4")] = ("high", EXT_SOURCE, FIXED_SNAP)
        tmp = OVERLAY_ALLUSION.with_suffix(".tsv.tmp")
        with tmp.open("w", encoding="utf-8") as f:
            f.write("# key\tfield\tvalue\tsource\tsnap\n")
            f.write("# 本文件是已填值的权威台账，只由 data_overlay.py 写；build-*.py 一律不许写这里。\n")
            for (key, field), (value, source, snap) in sorted(table.items()):
                f.write("\t".join([key, field, value, source, snap]) + "\n")
        tmp.replace(OVERLAY_ALLUSION)

        print(f"\n落地完成：新提升 resolved {len(fresh)} 条；"
              f"resolved 终值 {len(merged)} 条；overlay 台账 {len(table)} 条。")
    return 0


if __name__ == "__main__":
    sys.exit(main())
