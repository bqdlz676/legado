#!/usr/bin/env python3
# -*- coding: utf-8 -*-
import hashlib, os, sys

B = "app/src/main/assets/books"
rows = [l.rstrip("\n").split("\t") for l in open(B + "/_catalog.tsv", encoding="utf-8") if l.strip()]
hdr = rows[0]
ix = {c: i for i, c in enumerate(hdr)}
mine = [r for r in rows[1:] if "集藏/小说/" in r[ix["来源"]]]
problems = []
for r in mine:
    fp = os.path.join(B, r[ix["file"]])
    if not os.path.isfile(fp):
        problems.append((r[ix["file"]], "磁盘缺失")); continue
    raw = open(fp, "rb").read()
    sha = hashlib.sha256(raw).hexdigest()
    chars = sum(1 for c in raw.decode("utf-8", errors="replace") if not c.isspace())
    lines = len([x for x in raw.decode("utf-8", errors="replace").splitlines() if x.strip()])
    if int(r[ix["bytes"]]) != len(raw): problems.append((r[ix["file"]], "字节 %s/%s" % (r[ix["bytes"]], len(raw))))
    if r[ix["sha256"]] != sha: problems.append((r[ix["file"]], "sha 不符"))
    if int(r[ix["lines"]]) != lines: problems.append((r[ix["file"]], "行数 %s/%s" % (r[ix["lines"]], lines)))
print("my rows:", len(mine), "problems:", len(problems))
for p in problems[:20]: print("  ✗", p)
