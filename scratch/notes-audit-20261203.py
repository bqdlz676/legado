#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""三查只读分析：现有注本条数/五类分布/未解现状；扫描 books/ 有注本可采未采之书。"""
import csv, collections, glob, os, re, sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
NOTES = os.path.join(ROOT, "app", "src", "main", "assets", "reading", "notes")
BOOKS = os.path.join(ROOT, "app", "src", "main", "assets", "books")


def read_tsv(path):
    with open(path, encoding="utf-8", errors="ignore") as fh:
        header = [h.strip().lstrip("#").strip() for h in
                  fh.readline().rstrip("\n").split("\t")]
        for raw in fh:
            if not raw.strip() or raw.lstrip().startswith("#"):
                continue
            cells = raw.rstrip("\n").split("\t")
            yield dict(zip(header, cells))


def part1():
    idx = {r["id"]: r for r in read_tsv(os.path.join(NOTES, "notes_index.tsv"))}
    tot = 0
    typecnt = collections.Counter()
    per = []
    for f in sorted(glob.glob(os.path.join(NOTES, "nt0*.tsv"))):
        nid = os.path.basename(f)[:-4]
        n = 0
        tc = collections.Counter()
        for r in read_tsv(f):
            n += 1
            tc[r["type"]] += 1
            typecnt[r["type"]] += 1
        per.append((nid, idx.get(nid, {}).get("book", "?"), n, dict(tc)))
        tot += n
    print("== 现有注本 ==")
    print("注本数:", len(per), "总条目:", tot)
    print("五类分布:", dict(typecnt))
    for nid, b, n, tc in per:
        print(nid, b, n, tc)
    return idx


def part_unresolved():
    print("\n== 未解现状 ==")
    reasons = collections.Counter()
    rows = []
    for r in read_tsv(os.path.join(NOTES, "notes_unresolved.tsv")):
        reasons[r["reason"].split("：")[0].split(":")[0]] += 1
        rows.append(r)
    print("未解条数:", len(rows))
    for k, v in reasons.most_common():
        print(" ", v, k)
    return rows


if __name__ == "__main__":
    part1()
    part_unresolved()
