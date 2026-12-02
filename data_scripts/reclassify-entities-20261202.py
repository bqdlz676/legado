#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""名物表归类纠错 + 单字降级迁移脚本（2026-12-02）。

只做三件事：
  1 按 gloss 关键词规则重判 kind（域内白名单优先，规则顺序见 RULES）；
  2 kind 落 other 的行搬入对应 *_unresolved.tsv，主表删除；
  3 单字名且 gloss 仅「某也」式互训、无任何域内语义关键词的，同样搬入
    unresolved，reason = single-char-interlinear。

不改 gloss / book / line / alias / confidence，不新增名物条目。
默认 dry-run 只打印统计；加 --apply 才写表。写表前自动备份到
data_scripts/_backup/reclassify-20261202/。
"""
import argparse
import os
import shutil
from collections import Counter

from entity_kind_rules import DOMAIN, classify, is_interlinear

REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ENTITY_DIR = os.path.join(REPO, "app/src/main/assets/entity")
BACKUP_DIR = os.path.join(REPO, "data_scripts", "_backup", "reclassify-20261202")

TABLES = ["implement", "food", "architecture", "astro_object"]


def load_main(path):
    rows = []
    header = None
    with open(path, encoding="utf-8") as f:
        for raw in f:
            raw = raw.rstrip("\n")
            if raw.startswith("#"):
                header = raw
                continue
            if not raw.strip():
                continue
            rows.append(raw.split("\t"))
    return header, rows


def load_unresolved(path):
    entries = []
    seen = set()
    header = None
    if not os.path.isfile(path):
        return "# name\tkind\treason\tbooks_seen", entries, seen
    with open(path, encoding="utf-8") as f:
        for raw in f:
            raw = raw.rstrip("\n")
            if raw.startswith("#"):
                header = raw
                continue
            if not raw.strip():
                continue
            p = raw.split("\t")
            entries.append(p)
            if len(p) == 4:
                seen.add((p[0], p[3]))
    return header, entries, seen


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--apply", action="store_true", help="写表（默认 dry-run）")
    args = ap.parse_args()

    report = {}
    moved_total = Counter()

    if args.apply:
        os.makedirs(BACKUP_DIR, exist_ok=True)

    for tbl in TABLES:
        main_path = os.path.join(ENTITY_DIR, tbl + ".tsv")
        unres_path = os.path.join(ENTITY_DIR, tbl + "_unresolved.tsv")
        header, rows = load_main(main_path)
        _, unres_entries, unres_seen = load_unresolved(unres_path)

        before = Counter(r[2] for r in rows)
        kept, moved = [], []
        after = Counter()
        rejudged = 0

        for r in rows:
            name, alias, kind, gloss, book, line, conf = r
            new, kw = classify(tbl, gloss)
            if new == "other":
                reason = ("single-char-interlinear" if is_interlinear(name, gloss)
                          else "unmatched-gloss-other")
                moved.append((name, kind, reason, "%s:%s" % (book, line)))
            else:
                if new != kind:
                    rejudged += 1
                r[2] = new
                kept.append(r)
                after[new] += 1

        # 去重后追加到 unresolved
        appended = []
        for name, kind, reason, src in moved:
            if (name, src) in unres_seen:
                continue
            unres_seen.add((name, src))
            appended.append([name, kind, reason, src])

        report[tbl] = {
            "before_total": len(rows),
            "after_total": len(kept),
            "before_dist": dict(before),
            "after_dist": dict(after),
            "moved_other": sum(1 for m in moved if m[2] == "unmatched-gloss-other"),
            "moved_interlinear": sum(1 for m in moved if m[2] == "single-char-interlinear"),
            "appended": len(appended),
            "rejudged_kept": rejudged,
        }
        moved_total["other"] += report[tbl]["moved_other"]
        moved_total["interlinear"] += report[tbl]["moved_interlinear"]

        if args.apply:
            shutil.copy2(main_path, os.path.join(BACKUP_DIR, tbl + ".tsv"))
            shutil.copy2(unres_path, os.path.join(BACKUP_DIR, tbl + "_unresolved.tsv"))
            with open(main_path, "w", encoding="utf-8") as f:
                f.write(header + "\n")
                for r in kept:
                    f.write("\t".join(r) + "\n")
            with open(unres_path, "a", encoding="utf-8") as f:
                for p in appended:
                    f.write("\t".join(p) + "\n")

    for tbl in TABLES:
        s = report[tbl]
        print("== %s ==" % tbl)
        print("  主表行数: %d -> %d（搬离 %d，其中互训 %d）" % (
            s["before_total"], s["after_total"],
            s["moved_other"] + s["moved_interlinear"], s["moved_interlinear"]))
        print("  改判后保留中 kind 变更: %d" % s["rejudged_kept"])
        print("  before: %s" % s["before_dist"])
        print("  after : %s" % s["after_dist"])
        print("  新追加 unresolved: %d（已去重）" % s["appended"])
    print("合计搬离: other=%d interlinear=%d" % (moved_total["other"], moved_total["interlinear"]))
    if not args.apply:
        print("dry-run，未写表；加 --apply 执行迁移。")


if __name__ == "__main__":
    main()
