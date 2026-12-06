#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""殆知阁快照公版古籍批量入库（2026-12-06 批次）。

口径（沿用 import-wenzongji / import-qu 既有幂等流程）：
- 源：``data_scripts/_cache/dz-sparse/`` 已检出的公版古籍 txt；按经史子集文学优先
  （集藏→诗藏→史藏→子藏→儒藏→易藏→艺藏→医藏→道藏→佛藏）排序取件。
- 体检：UTF-8 严格解码、非空、正文非空白字符 ≥20；不满足记 skipped，不入库。
- 落盘：字节直拷 ``app/src/main/assets/books/<basename>``；作者/版本/许可/体量复用
  ``build-books.measure`` 抽取；``来源`` 回填快照相对路径 + 源仓 URL。
- 登记：幂等重建 ``_catalog.tsv``（已在册 basename 跳过，不覆盖既有行字段）；
  刷新 ``build-books.py`` 的 EXPECTED_TOTAL；续 SOURCES.md 批量小节。
- 铁律：不联网、不编译、不做 git 写；不手改产物；产物只经本脚本落 catalog/清单。

用法：
  python3 data_scripts/import-dz-bulk-20261206.py --dry-run
  python3 data_scripts/import-dz-bulk-20261206.py --limit 500
  python3 data_scripts/import-dz-bulk-20261206.py --only 集藏
"""
import argparse
import hashlib
import importlib.util
import os
import re
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CACHE = os.path.join(REPO_ROOT, "data_scripts", "_cache", "dz-sparse")
BOOKS = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "books")
CATALOG = os.path.join(BOOKS, "_catalog.tsv")
SOURCES = os.path.join(BOOKS, "SOURCES.md")
BUILD_PY = os.path.join(REPO_ROOT, "data_scripts", "build-books.py")

SOURCE_URL = "https://github.com/garychowcmu/daizhigev20"
EDITION = "殆知阁古代文献库快照 20261202·公版古籍整理本"
LICENSE = "公版（汉文古籍/古典小说，作者与注家卒年超期）"
FETCH_TS = "2026-12-06 CST"
COLUMNS = ["file", "bytes", "chars", "lines", "sha256", "title",
           "author", "底本(版本)", "许可", "来源", "status"]

# 文学/经史子集优先；宗教/方技殿后。
PRIORITY = ["集藏", "诗藏", "史藏", "子藏", "儒藏", "易藏", "艺藏",
            "医藏", "道藏", "佛藏"]
PRIORITY_RANK = {c: i for i, c in enumerate(PRIORITY)}
MIN_CHARS = 20
BATCH_SECTION = "## 十五、殆知阁快照批量公版古籍（20261206）"


def _load_build_books():
    spec = importlib.util.spec_from_file_location("build_books", BUILD_PY)
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    return mod


def tsv_escape(v) -> str:
    return str(v).replace("\t", " ").replace("\n", " ").strip()


def sha256_bytes(raw: bytes) -> str:
    return hashlib.sha256(raw).hexdigest()


def snapshot_candidates(only: str | None, includes: list[str] | None = None) -> list[dict]:
    """按 basename 去重，优先高优先级分类；返回待入库候选。

    includes：快照相对路径前缀白名单（二级类目级，如 ``史藏/传记``）；给定后仅命中者入库。
    """
    by_base: dict[str, dict] = {}
    for dirpath, _dirs, filenames in os.walk(CACHE):
        for name in filenames:
            if not name.lower().endswith(".txt"):
                continue
            full = os.path.join(dirpath, name)
            rel = os.path.relpath(full, CACHE)
            category = rel.split(os.sep, 1)[0]
            if only and category != only:
                continue
            if includes and not any(rel.startswith(p) for p in includes):
                continue
            rank = PRIORITY_RANK.get(category, 99)
            base = name
            prev = by_base.get(base)
            if prev is None or rank < prev["rank"]:
                by_base[base] = {"rel": rel, "full": full, "rank": rank,
                                  "category": category}
    return sorted(by_base.values(), key=lambda c: (c["rank"], c["rel"]))


def _snapshot_map() -> dict[str, str]:
    """basename → 快照相对路径（用于孤儿/入库行回填出处）。"""
    out: dict[str, str] = {}
    for dirpath, _dirs, filenames in os.walk(CACHE):
        for name in filenames:
            if name.lower().endswith(".txt") and name not in out:
                out[name] = os.path.relpath(os.path.join(dirpath, name), CACHE)
    return out


def reconcile(bb, snap: dict[str, str]) -> int:
    """按磁盘实况统一重生 catalog：重测体量/sha，保留既有出处，补登记孤儿。"""
    with open(CATALOG, encoding="utf-8") as fh:
        raw = [ln.rstrip("\n") for ln in fh if ln.strip()]
    old = {}
    for ln in raw[1:]:
        cols = ln.split("\t")
        if len(cols) == len(COLUMNS):
            old[cols[0]] = dict(zip(COLUMNS, cols))

    disk = sorted(n for n in os.listdir(BOOKS) if n.endswith(".txt"))
    rows: list[list[str]] = []
    refreshed = orphan = 0
    for name in disk:
        full = os.path.join(BOOKS, name)
        m = bb.measure(full, name)
        prev = old.get(name)
        if prev is None:
            orphan += 1
            rel = snap.get(name)
            source = (f"殆知阁 sparse 克隆 · {rel} · {SOURCE_URL}" if rel
                      else "早期公版 etext（整理/译本层权利待法务复核）")
            author = m["author"] if m["author"] != "待核" else "佚名（待考）"
            rows.append([name, str(m["bytes"]), str(m["chars"]), str(m["lines"]),
                         m["sha256"], os.path.splitext(name)[0], author,
                         EDITION, m["许可"], source, m["status"]])
        else:
            refreshed += 1
            rows.append([
                name, str(m["bytes"]), str(m["chars"]), str(m["lines"]),
                m["sha256"], prev["title"] or os.path.splitext(name)[0],
                prev["author"] or m["author"], prev["底本(版本)"] or EDITION,
                prev["许可"] or m["许可"], prev["来源"] or m["来源"],
                prev["status"] or m["status"],
            ])

    rows.sort(key=lambda r: r[0])
    with open(CATALOG, "w", encoding="utf-8") as fh:
        fh.write("\t".join(COLUMNS) + "\n")
        for r in rows:
            fh.write("\t".join(tsv_escape(x) for x in r) + "\n")

    total = len(disk)
    with open(BUILD_PY, encoding="utf-8") as fh:
        bp = fh.read()
    bp = re.sub(r"EXPECTED_TOTAL = \d+", "EXPECTED_TOTAL = %d" % total, bp, count=1)
    with open(BUILD_PY, "w", encoding="utf-8") as fh:
        fh.write(bp)
    print(f"RECONCILE: 重测 {refreshed} / 补登记孤儿 {orphan} / 磁盘总数 {total}")
    return 0


def main() -> int:
    ap = argparse.ArgumentParser(description="殆知阁快照公版古籍批量入库")
    ap.add_argument("--limit", type=int, default=0, help="本批最多入库部数（0=不限）")
    ap.add_argument("--only", help="仅取指定顶层分类")
    ap.add_argument("--include", action="append", default=[],
                    help="二级类目前缀白名单（可重复，如 史藏/传记）")
    ap.add_argument("--dry-run", action="store_true", help="只统计不落盘")
    ap.add_argument("--reconcile", action="store_true",
                    help="按磁盘实况统一重生 catalog 后退出（不灌新件）")
    args = ap.parse_args()

    bb = _load_build_books()
    if args.reconcile:
        return reconcile(bb, _snapshot_map())

    # 既有目录在册 basename。
    with open(CATALOG, encoding="utf-8") as fh:
        raw = [ln.rstrip("\n") for ln in fh if ln.strip()]
    header = raw[0].split("\t")
    assert header == COLUMNS, "catalog 表头漂移：%s" % header
    old_rows = [ln.split("\t") for ln in raw[1:]]
    registered = {r[0] for r in old_rows}

    candidates = snapshot_candidates(args.only, args.include or None)
    pending, skipped = [], []
    for c in candidates:
        if c["rel"].split(os.sep, 1)[-1] and c["rel"].split(os.sep, 1)[-1] in registered:
            continue
        if c["full"] and os.path.basename(c["full"]) in registered:
            continue
        try:
            raw_bytes = open(c["full"], "rb").read()
            text = raw_bytes.decode("utf-8")
        except (UnicodeDecodeError, OSError) as e:
            skipped.append((c["rel"], f"解码/读取失败: {e}"))
            continue
        body_chars = sum(1 for ch in text if not ch.isspace())
        if body_chars < MIN_CHARS:
            skipped.append((c["rel"], f"正文非空白字符 {body_chars} < {MIN_CHARS}"))
            continue
        c["raw"] = raw_bytes
        c["chars"] = body_chars
        pending.append(c)

    pending.sort(key=lambda c: (c["rank"], c["rel"]))
    if args.limit > 0:
        pending = pending[:args.limit]

    print(f"候选 {len(candidates)} / 待入库 {len(pending)} / 跳过 {len(skipped)}")
    if args.dry_run:
        for c in pending[:20]:
            print("  将入", c["rel"])
        if skipped:
            print("跳过样例：")
            for rel, why in skipped[:10]:
                print("  ✗", rel, why)
        return 0

    new_rows: list[list[str]] = []
    for c in pending:
        name = os.path.basename(c["full"])
        dest = os.path.join(BOOKS, name)
        if not os.path.exists(dest) or open(dest, "rb").read() != c["raw"]:
            with open(dest, "wb") as fh:
                fh.write(c["raw"])
        m = bb.measure(dest, name)
        author = m["author"]
        if author == "待核":
            author = "佚名（待考）"
        source = f"殆知阁 sparse 克隆 · {c['rel']} · {SOURCE_URL}"
        row = [
            name, str(len(c["raw"])), str(c["chars"]),
            str(m["lines"]), sha256_bytes(c["raw"]),
            os.path.splitext(name)[0], author, EDITION, LICENSE, source,
            m["status"],
        ]
        new_rows.append(row)
        registered.add(name)

    # 幂等重建目录：保留既有行，追入本批新行。
    all_rows = sorted(old_rows + new_rows, key=lambda r: r[0])
    with open(CATALOG, "w", encoding="utf-8") as fh:
        fh.write("\t".join(COLUMNS) + "\n")
        for r in all_rows:
            fh.write("\t".join(tsv_escape(x) for x in r) + "\n")

    # 刷新 EXPECTED_TOTAL 为磁盘实测 txt 数。
    total_on_disk = len([n for n in os.listdir(BOOKS) if n.endswith(".txt")])
    with open(BUILD_PY, encoding="utf-8") as fh:
        bp = fh.read()
    bp = re.sub(r"EXPECTED_TOTAL = \d+",
                "EXPECTED_TOTAL = %d" % total_on_disk, bp, count=1)
    with open(BUILD_PY, "w", encoding="utf-8") as fh:
        fh.write(bp)

    # 续 SOURCES.md 批量小节（幂等：剥旧节重写）。
    with open(SOURCES, encoding="utf-8") as fh:
        md = fh.read()
    sec = md.find(BATCH_SECTION)
    if sec >= 0:
        md = md[:sec].rstrip() + "\n"
    md += f"\n{BATCH_SECTION}\n\n"
    md += (f"本批自殆知阁 sparse 克隆 git 工作树直取公版古籍 {len(new_rows)} 部"
           f"（源仓 {SOURCE_URL}，公版古籍整理本，整理层无现代版权声明）；"
           f"取件 {FETCH_TS}。作者/版本未从文首核到者记「佚名（待考）/待核」，"
           "留待别本复核。\n\n")
    by_cat: dict[str, int] = {}
    for c in pending:
        by_cat[c["category"]] = by_cat.get(c["category"], 0) + 1
    for cat in PRIORITY:
        if by_cat.get(cat):
            md += f"- {cat}：{by_cat[cat]} 部\n"
    md += "\n"
    with open(SOURCES, "w", encoding="utf-8") as fh:
        fh.write(md)

    print(f"BULK-IMPORT: 新入 {len(new_rows)} 部 / 磁盘总数 {total_on_disk} / 跳过 {len(skipped)}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
