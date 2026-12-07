#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · 典故 DROP 词条异体/通假归一二次复核（20261207 v2 轮）。

背景
  第一棒外部回源产出 307 词条 / 614 行候选；第一棒本地复核：
  PROMOTE 115、KEEP 158、DROP 34。本轮只重判第一棒判 DROP 的 34 个 high 词条：
  扩充保守异体 / 通假字组后，回同一本地底本做归一连串复核；
  二次命中者 **补入** ``allusion_resolved.tsv``，仍不命中者维持弃用并留痕。

二次归一口径（从严）
  - 仅做字级异体 / 通假替换 + 简繁归一；不接受连词「而」插入、
    不同语素替换、语序颠倒、方言同音别写、近形误字、私有区残字。
  - 命中要求：归一后的词条在底本行内 **连串** 出现，取最早行号。
  - 底本缺书无法复核者留候选（本轮 34 条均有书，不涉及）。

红线（同前几轮）
  - 只读 ``books/`` 正文与目录；不写 books/、不写 ``data_manifest.json``、不回写 ``allusion.txt``。
  - 不 ``git add/commit/push``；不本地编译。
  - 落地只写 allusion 域：resolved 产物、复核痕迹表、overlay 权威值台账（allusion 段）。

用法（仓库根）
  python3 data_scripts/review-allusion-external-v2-20261207.py            # dry-run，只报二次计数与逐条判定
  python3 data_scripts/review-allusion-external-v2-20261207.py --apply   # 落地：resolved 合并 + 痕迹表 + overlay
  python3 data_scripts/review-allusion-external-v2-20261207.py --check   # 按现状重算，不写盘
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
EXT_SOURCE_V2 = "external-review-20261207-v2"

# 保守异体 / 通假字组（双向）。仅收录字级异体或经典通假，不收方言同音别写、近形误字。
V2_VARIANTS: dict[str, str] = {
    "薰": "熏", "熏": "薰",      # 三熏三沐 / 三沐三薰（本地词表两存）
    "掠": "略", "略": "掠",      # 攻城略地
    "厉": "历", "历": "厉",      # 激贪历俗
    "著": "着", "着": "著",      # 十捉九著
    "懐": "怀", "怀": "懐",      # 懐材抱器（懐 为懷之异体）
    "迭": "叠", "叠": "迭",      # 规重矩叠
    "凋": "雕", "雕": "凋",      # 霜雕夏绿
    "沓": "遝", "遝": "沓",      # 遝冈复岭
    "彊": "强", "强": "彊",      # 扶弱抑彊（彊 为强之古异体）
    "龙": "垄", "垄": "龙",      # 垄断可登（龙通垄）
}


# ---------------------------------------------------------------------------
# 只读装载
# ---------------------------------------------------------------------------

def load_catalog() -> dict[str, str]:
    title_to_file: dict[str, str] = {}
    for raw in CATALOG_TSV.read_text(encoding="utf-8").splitlines()[1:]:
        c = raw.split("\t")
        if len(c) >= 6 and c[0].endswith(".txt"):
            title_to_file.setdefault(c[5], c[0])
    for fn in sorted(BOOKS_DIR.iterdir()):
        if fn.name.endswith(".txt"):
            title_to_file.setdefault(fn.name[:-4], fn.name)
    return title_to_file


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
    out: list[dict] = []
    if RESOLVED_TSV.exists():
        for raw in RESOLVED_TSV.read_text(encoding="utf-8").splitlines():
            if not raw.strip() or raw.startswith("#"):
                continue
            c = raw.split("\t")
            if len(c) == 6:
                out.append({"lemma": c[0], "allusion": c[1], "book": c[2],
                            "volume": c[3], "line": int(c[4]), "evidence": c[5]})
    return out


def variant_forms(word: str) -> set[str]:
    """词条归一形集合：原词、zh-cn 简繁归一、逐字异体/通假替换形。"""
    forms = {word, zhconv.convert(word, "zh-cn")}
    for ch, alt in V2_VARIANTS.items():
        if ch in word:
            forms.add(zhconv.convert(word.replace(ch, alt), "zh-cn"))
    return {f for f in forms if f}


def anchor_v2(title: str, subject: str,
              title_to_file: dict[str, str]) -> tuple[str, int, str, str]:
    """在目录底本里做异体/通假归一连串命中。

    返 (状态, 行号, 命中底本形, 摘录)；状态 hit / miss / nofile。
    """
    fn = title_to_file.get(title)
    if not fn or not (BOOKS_DIR / fn).exists():
        return "nofile", 0, "", ""
    forms = variant_forms(subject)
    with (BOOKS_DIR / fn).open(encoding="utf-8", errors="ignore") as fh:
        for line_no, raw in enumerate(fh, start=1):
            line = raw.rstrip("\n").rstrip("\r")
            norm_line = zhconv.convert(line, "zh-cn")
            for fm in forms:
                if fm in norm_line:
                    return "hit", line_no, fm, line.strip()[:120]
    return "miss", 0, "", ""


# ---------------------------------------------------------------------------
# 主流程
# ---------------------------------------------------------------------------

def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--apply", action="store_true", help="落地 resolved 合并 + 痕迹表 + overlay")
    ap.add_argument("--check", action="store_true", help="只重算计数，不写盘")
    args = ap.parse_args(argv)

    # 第一棒候选源表（取 ids / url / raw / chapter / local_match）
    cand_by_term: dict[str, list[dict]] = {}
    with EXT_TSV.open(encoding="utf-8") as f:
        f.readline()
        for r in csv.DictReader(f, delimiter="\t"):
            if r["outcome"] == "candidate":
                cand_by_term.setdefault(r["subject"], []).append(r)

    title_to_file = load_catalog()
    skeleton = load_skeleton()
    gaps = load_gaps()

    decisions: list[dict] = []
    v2_promote: list[dict] = []
    bucket_unique = {"PROMOTE": 0, "KEEP": 0, "DROP": 0}
    bucket_rows = {"PROMOTE": 0, "KEEP": 0, "DROP": 0}

    for subject in sorted(cand_by_term):
        rows = cand_by_term[subject]
        conf = rows[0]["confidence"]
        ids = ";".join(r["id"] for r in rows)
        book = rows[0]["local_match"]
        chapter = rows[0]["dict_chapter"]
        url = rows[0]["dict_url"]
        raw = rows[0]["dict_source_raw"]
        n_rows = len(rows)

        if conf != "high":
            decision, reason = "KEEP", "medium：未命中本地目录，仅朝代标记，留候选不提升"
            line, evidence, snippet = 0, subject, ""
        else:
            status, line, hit_form, snippet = anchor_v2(book, subject, title_to_file)
            if status == "hit":
                decision = "PROMOTE"
                # 命中形既非原词也非简繁归一形 → 本轮靠异体/通假补入。
                base_form = zhconv.convert(subject, "zh-cn")
                via_variant = hit_form not in (subject, base_form)
                reason = ("二次复核：异体/通假归一后底本连串命中" if via_variant
                          else "本地底本连串命中原词")
                evidence = hit_form
                if via_variant:
                    v2_promote.append({"subject": subject, "book": book,
                                       "chapter": chapter, "line": line,
                                       "evidence": hit_form})
            elif status == "nofile":
                decision, reason = "KEEP", "high：本地目录缺书，无法复核，留候选"
                line, evidence, snippet = 0, subject, ""
            else:
                decision = "DROP"
                reason = "归一后仍未连串命中（异文/跨句/误配/残字）"
                evidence = subject

        bucket_unique[decision] += 1
        bucket_rows[decision] += n_rows
        decisions.append({
            "subject": subject, "ids": ids, "confidence": conf,
            "decision": decision, "reason": reason, "book": book,
            "chapter": chapter, "line": line, "evidence": evidence,
            "snippet": snippet, "dict_url": url, "dict_source_raw": raw,
        })

    print("== v2 复核全量三分类（去重词条 / 台账行） ==")
    for b in ("PROMOTE", "KEEP", "DROP"):
        print(f"  {b:8s} 词条 {bucket_unique[b]:4d}　行 {bucket_rows[b]:4d}")
    print(f"  其中本轮异体/通假二次补入：词条 {len(v2_promote)}")

    if not args.apply and not args.check:
        print("\n(dry-run：未写盘；加 --apply 落地)")
        return 0

    if not args.apply:
        return 0

    # ---- --apply 落地 -------------------------------------------------------
    # 1) resolved：基线（当前表）+ 本轮补入，按 (书,行,词) 去重，排序幂等。
    baseline = load_baseline_resolved()
    base_keys = {(b["book"], b["line"], b["allusion"]) for b in baseline}
    fresh: list[dict] = []
    for d in v2_promote:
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

    # 2) 复核痕迹表：全量三分类留痕重建。
    with REVIEW_TSV.open("w", encoding="utf-8", newline="") as f:
        f.write("# subject\tids\tconfidence\tdecision\treason\tbook\t"
                "chapter\tline\tevidence\tsnippet\tdict_url\tdict_source_raw\n")
        for d in decisions:
            f.write("\t".join([
                d["subject"], d["ids"], d["confidence"], d["decision"],
                d["reason"], d["book"], d["chapter"], str(d["line"]),
                d["evidence"], d["snippet"], d["dict_url"],
                d["dict_source_raw"]]) + "\n")

    # 3) overlay 权威值台账：为本轮补入词条登记 c3 出处 / c4 high（保留既有行）。
    table: dict[tuple[str, str], tuple[str, str, str]] = {}
    if OVERLAY_ALLUSION.exists():
        for raw in OVERLAY_ALLUSION.read_text(encoding="utf-8").splitlines():
            if raw.startswith("#") or not raw.strip():
                continue
            c = raw.split("\t")
            if len(c) >= 5:
                table[(c[0], c[1])] = (c[2], c[3], c[4])
    for d in v2_promote:
        src = d["book"] + (f"·{d['chapter']}" if d["chapter"] else "")
        table[(d["subject"], "c3")] = (src, EXT_SOURCE_V2, FIXED_SNAP)
        table[(d["subject"], "c4")] = ("high", EXT_SOURCE_V2, FIXED_SNAP)
    tmp = OVERLAY_ALLUSION.with_suffix(".tsv.tmp")
    with tmp.open("w", encoding="utf-8") as f:
        f.write("# key\tfield\tvalue\tsource\tsnap\n")
        f.write("# 本文件是已填值的权威台账，只由 data_overlay.py 写；build-*.py 一律不许写这里。\n")
        for (key, field), (value, source, snap) in sorted(table.items()):
            f.write("\t".join([key, field, value, source, snap]) + "\n")
    tmp.replace(OVERLAY_ALLUSION)

    print(f"\n落地完成：二次补入 resolved {len(fresh)} 条；"
          f"resolved 终值 {len(merged)} 条；overlay 台账 {len(table)} 条。")
    return 0


if __name__ == "__main__":
    sys.exit(main())
