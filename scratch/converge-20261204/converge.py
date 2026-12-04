#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""三域未解台账分类收敛（world / allusion / dict）。

口径（沿用 collect-unresolved.py 留痕 schema，不改 data_scripts 判定逻辑）：
- 源已耗尽：已下结论、仓内可及源均未得 → 退役，reason 进 note，原行关键字段留痕。
- 抽取噪声：空主体 / 重复 id / 混抽 —— 本批三域扫描为 0。
- 真待办：仍有可走候选源 → 保留；nextSources 收敛为单一可执行项。

退役记录列：id / domain / subject / retiredFromSource / retiredAtUtc / note。
幂等：固定轮次戳；既有 retired id 不重复追加。
用法：
  python3 scratch/converge-20261204/converge.py --plan    # 只打印分桶计数
  python3 scratch/converge-20261204/converge.py --apply   # 落盘
"""
from __future__ import annotations

import argparse
import hashlib
import json
import os
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
ASSETS = os.path.join(ROOT, "app", "src", "main", "assets")
UNRES = os.path.join(ASSETS, "_unresolved")
WORLD_LEDGER = os.path.join(UNRES, "world.tsv")
ALLUSION_LEDGER = os.path.join(UNRES, "allusion.tsv")
DICT_LEDGER = os.path.join(UNRES, "dict.tsv")
WORLD_SRC = os.path.join(ASSETS, "map", "world", "world_unresolved.tsv")
ALLUSION_TXT = os.path.join(ASSETS, "allusion.txt")
RETIRED_MONO = os.path.join(UNRES, "_retired.tsv")
RETIRED_DIR = os.path.join(UNRES, "_retired")
RETIRED_RECOVERED = os.path.join(ROOT, "scratch", "converge-20261204",
                                  "backup", "_retired_head.tsv")
INDEX_FILE = os.path.join(UNRES, "_index.json")
MANIFEST = os.path.join(ASSETS, "data_manifest.json")
HITS_TSV = os.path.join(ROOT, "scratch", "converge-20261204", "allusion_book_hits.tsv")

FIXED_TS = "2026-12-04T00:00:00Z"
LEDGER_COLS = ["id", "domain", "subject", "missingFields", "triedSources",
               "nextSources", "retryPolicy", "attempts", "lastAttemptUtc",
               "status", "note"]
RETIRED_COLS = ["id", "domain", "subject", "retiredFromSource",
                "retiredAtUtc", "note"]

R_NO_ZH = "source_exhausted:no_zh_translation"
R_NO_ORIGIN = "source_exhausted:no_origin_in_books"
R_NO_GLOSS = "source_exhausted:no_gloss_in_sources"
R_BACKFILL = "resolved:origin_backfilled"


def clean(cell: str) -> str:
    return (cell or "").replace("\t", " ").replace("\r", " ").replace("\n", " ").strip()


def sha256_file(path: str) -> str:
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 16), b""):
            h.update(chunk)
    return h.hexdigest()


def read_ledger(path: str) -> tuple[list[str], list[dict]]:
    header: list[str] = []
    rows: list[dict] = []
    with open(path, encoding="utf-8") as f:
        for raw in f:
            line = raw.rstrip("\n")
            if not line.strip() or line.lstrip().startswith("#"):
                header.append(line)
                continue
            c = line.split("\t")
            if c[0] == "id":
                header.append(line)
                continue
            row = {LEDGER_COLS[i]: (c[i] if i < len(c) else "")
                   for i in range(len(LEDGER_COLS))}
            rows.append(row)
    return header, rows


def _parse_retired_line(line: str) -> dict[str, str]:
    c = line.split("\t")
    padded = (c + [""] * len(RETIRED_COLS))[:len(RETIRED_COLS)]
    return dict(zip(RETIRED_COLS, padded))


def load_retired_existing() -> dict[str, dict]:
    """既有退役留痕：优先单体文件；单体已拆片则从分片回读。"""
    out: dict[str, dict] = {}
    sources = [RETIRED_MONO]
    if os.path.isdir(RETIRED_DIR):
        for name in sorted(os.listdir(RETIRED_DIR)):
            if name.endswith(".tsv"):
                sources.append(os.path.join(RETIRED_DIR, name))
    if os.path.exists(RETIRED_RECOVERED):
        sources.append(RETIRED_RECOVERED)
    for path in sources:
        if not os.path.exists(path):
            continue
        with open(path, encoding="utf-8", errors="ignore") as f:
            for raw in f:
                line = raw.rstrip("\n")
                if not line.strip() or line.lstrip().startswith("#"):
                    continue
                rec = _parse_retired_line(line)
                if rec["id"] == "id":
                    continue
                out.setdefault(rec["id"], rec)
    return out


# --------------------------------------------------------------------------- #
# world
# --------------------------------------------------------------------------- #

def classify_world(rows: list[dict]):
    retired: list[dict] = []
    kept: list[dict] = []
    for row in rows:
        if row["missingFields"] == "语区本就无中译":
            retired.append((row, R_NO_ZH))
        else:
            # nextSources 收敛为单一可执行项：保留原候选源名，URL 占位，结果 pending。
            old_next = row["nextSources"] or "离线双语地名底表"
            row["nextSources"] = f"{clean(old_next)}|-|pending"
            kept.append(row)
    return kept, retired


# --------------------------------------------------------------------------- #
# allusion
# --------------------------------------------------------------------------- #

def load_txt_source() -> dict[str, list[str]]:
    src: dict[str, list[str]] = {}
    line_no: dict[str, int] = {}
    with open(ALLUSION_TXT, encoding="utf-8") as f:
        for ln, raw in enumerate(f, 1):
            if not raw.strip() or raw.lstrip().startswith("#"):
                continue
            c = raw.rstrip("\n").split("\t")
            src[c[0].strip()] = c
            line_no[c[0].strip()] = ln
    return src, line_no


def load_book_hits() -> dict[str, tuple[int, str]]:
    hits: dict[str, tuple[int, str]] = {}
    if not os.path.exists(HITS_TSV):
        return hits
    with open(HITS_TSV, encoding="utf-8") as f:
        for line in f:
            t, _i, n, books = line.rstrip("\n").split("\t")
            hits[t] = (int(n), books)
    return hits


def classify_allusion(rows: list[dict]):
    src, line_no = load_txt_source()
    hits = load_book_hits()
    retired: list[dict] = []
    kept: list[dict] = []
    legacy_total = 0
    for row in rows:
        if not row["id"].startswith("allusion-legacy-"):
            kept.append(row)
            continue
        legacy_total += 1
        term = row["subject"]
        txt_row = src.get(term)
        if txt_row and len(txt_row) >= 4 and txt_row[3].strip() != "待考":
            retired.append((row, R_BACKFILL, f"allusion.txt:{line_no.get(term, '-')}"))
            continue
        hit_n, hit_books = hits.get(term, (0, ""))
        if hit_n == 0:
            retired.append((row, R_NO_ORIGIN, "books/全量目录回扫零命中"))
        else:
            # 单书命中为候选锚点、多书命中为歧义挂牌；未经共现复核不销账，留待办并记证据。
            cand = f"回扫候选：{hit_books}"
            row["note"] = (row["note"] + "；" + cand).strip("；")
            kept.append(row)
    return kept, retired, legacy_total


# --------------------------------------------------------------------------- #
# dict
# --------------------------------------------------------------------------- #

def classify_dict(rows: list[dict]):
    # 本批 triedSources 六源皆未收/占位，但 nextSources 仍有未试公版远程源
    # （集韻/類篇 PD 校注本、Unihan latest 等），属真待办；不按源耗尽退役。
    # nextSources 收敛为单一可执行项：优先 PD 龍龕/五音篇海全文扫描。
    kept: list[dict] = []
    for row in rows:
        row["nextSources"] = ("龍龕手鑑·五音篇海全文扫描(國立故宮博物院籍庫/"
                              "漢籍リポジトリ kanji.zinbun.kyoto-u.ac.jp)|-|pending")
        kept.append(row)
    return kept, []


# --------------------------------------------------------------------------- #
# 落盘
# --------------------------------------------------------------------------- #

def render_ledger(header: list[str], rows: list[dict]) -> str:
    out = list(header)
    for row in sorted(rows, key=lambda r: r["id"]):
        out.append("\t".join(clean(row.get(c, "")) for c in LEDGER_COLS))
    return "\n".join(out) + "\n"


def retired_record(row: dict, reason: str, source: str) -> dict:
    note = (f"reason={reason}; 原行: missingFields={row['missingFields']}; "
            f"triedSources={row['triedSources']}; nextSources={row['nextSources']}; "
            f"status={row['status']}")
    return {
        "id": row["id"], "domain": row["domain"], "subject": row["subject"],
        "retiredFromSource": source, "retiredAtUtc": FIXED_TS, "note": note,
    }


def write_world_source(kept_ids: set[str]) -> None:
    tmp = WORLD_SRC + ".tmp"
    with open(WORLD_SRC, encoding="utf-8") as f:
        lines = f.readlines()
    with open(tmp, "w", encoding="utf-8", newline="") as f:
        for raw in lines:
            if not raw.strip() or raw.lstrip().startswith("#"):
                f.write(raw)
                continue
            c = raw.rstrip("\n").split("\t")
            if c[0] == "id":
                f.write(raw)
                continue
            if c[0].strip() in kept_ids:
                f.write(raw)
    os.replace(tmp, WORLD_SRC)


def shard_retired(existing: dict[str, dict], additions: list[dict]) -> dict:
    combined: dict[str, dict] = dict(existing)
    os.makedirs(RETIRED_DIR, exist_ok=True)
    enriched = 0
    for rec in additions:
        old = combined.get(rec["id"])
        if old is None:
            combined[rec["id"]] = rec
            continue
        # 既有留痕：保留原退役时间戳；note 补记本轮 reason 与原行字段（不覆盖已有结论）。
        old_note = old.get("note", "")
        if rec["note"] not in old_note:
            old["note"] = (old_note + "；" + rec["note"]).strip("；")
            enriched += 1
    ordered = [combined[k] for k in sorted(combined)]
    shards: list[dict] = []
    part = 0
    buf: list[str] = []
    buf_bytes = 0
    SHARD_MAX = 40 * 1024 * 1024

    def flush(buf: list[str], part: int) -> dict:
        name = f"part-{part:03d}.tsv"
        path = os.path.join(RETIRED_DIR, name)
        header = ["# _retired 分片（分类收敛留痕；schema 见 README.md 退役列）",
                  "\t".join(RETIRED_COLS)]
        with open(path, "w", encoding="utf-8", newline="") as f:
            f.write("\n".join(header) + "\n")
            f.write("\n".join(buf) + "\n")
        return {"part": name, "rows": len(buf),
                "bytes": os.path.getsize(path), "sha256": sha256_file(path)}

    for rec in ordered:
        line = "\t".join(clean(rec.get(c, "")) for c in RETIRED_COLS)
        size = len(line.encode("utf-8")) + 1
        if buf and buf_bytes + size > SHARD_MAX:
            shards.append(flush(buf, part))
            part += 1
            buf, buf_bytes = [], 0
        buf.append(line)
        buf_bytes += size
    if buf:
        shards.append(flush(buf, part))
    return {"form": "sharded", "dir": "_retired",
            "shardCount": len(shards), "totalRows": len(ordered),
            "shards": shards, "enriched": enriched}


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--plan", action="store_true")
    ap.add_argument("--apply", action="store_true")
    args = ap.parse_args()

    w_header, w_rows = read_ledger(WORLD_LEDGER)
    a_header, a_rows = read_ledger(ALLUSION_LEDGER)
    d_header, d_rows = read_ledger(DICT_LEDGER)

    w_kept, w_ret = classify_world(w_rows)
    a_kept, a_ret, legacy_total = classify_allusion(a_rows)
    d_kept, d_ret = classify_dict(d_rows)

    print(f"world 原有 {len(w_rows)}｜耗尽退役 {len(w_ret)}｜噪声退役 0｜保留 {len(w_kept)}")
    print(f"allusion 原有 {len(a_rows)}｜legacy {legacy_total}｜"
          f"耗尽退役 {sum(1 for r in a_ret if r[1] == R_NO_ORIGIN)}｜"
          f"回填销账 {sum(1 for r in a_ret if r[1] == R_BACKFILL)}｜"
          f"噪声退役 0｜保留 {len(a_kept)}")
    print(f"dict 原有 {len(d_rows)}｜耗尽退役 {len(d_ret)}｜噪声退役 0｜保留 {len(d_kept)}")

    if not args.apply:
        print("PLAN（未写盘）")
        return 0

    # 1) 保留台账落盘
    with open(WORLD_LEDGER, "w", encoding="utf-8", newline="") as f:
        f.write(render_ledger(w_header, w_kept))
    with open(ALLUSION_LEDGER, "w", encoding="utf-8", newline="") as f:
        f.write(render_ledger(a_header, a_kept))
    with open(DICT_LEDGER, "w", encoding="utf-8", newline="") as f:
        f.write(render_ledger(d_header, d_kept))

    # 2) world 源未解表同步过滤，保持对账一致
    write_world_source({r["id"][6:] for r in w_kept})

    # 3) 退役留痕分片
    existing = load_retired_existing()
    additions: list[dict] = []
    for row, reason in w_ret:
        additions.append(retired_record(row, reason,
                                        f"map/world/world_unresolved.tsv:{row['id'][6:]}"))
    for item in a_ret:
        row, reason, source = item
        additions.append(retired_record(row, reason, source))
    retired_index = shard_retired(existing, additions)

    # 4) _index.json 登记退役分片（不动其它域登记；flat 条目由 sync-ledger 刷新）
    with open(INDEX_FILE, encoding="utf-8") as f:
        index = json.load(f)
    index["retired"] = retired_index
    tmp = INDEX_FILE + ".tmp"
    with open(tmp, "w", encoding="utf-8") as f:
        json.dump(index, f, ensure_ascii=False, indent=2)
        f.write("\n")
    os.replace(tmp, INDEX_FILE)

    # 5) 清掉退役单体文件（内容已入分片）
    if os.path.exists(RETIRED_MONO):
        os.remove(RETIRED_MONO)

    print("APPLY 完成")
    return 0


if __name__ == "__main__":
    sys.exit(main())
