#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""只读核验：按最终 resolver 列出 src/vol 拟落表条目，落盘 inspect-plan.tsv。"""
import importlib.util
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
spec = importlib.util.spec_from_file_location("bf", ROOT / "scratch/allusion-backfill-20261203/backfill.py")
bf = importlib.util.module_from_spec(spec)
spec.loader.exec_module(bf)

rows, _ = bf.load_main()
pymap = bf.decode_ldic(bf.PY_BIN.read_bytes())
seeds = bf.load_seeds()
resolved = bf.load_resolved()
sk, gaps = bf.load_skeleton()
f2t, t2f = bf.load_catalog()
channel = bf.load_channel_l()
anchor = bf.BookAnchor(t2f, sk, gaps)

py_pool, src_pool, vol_pool, prec = [], [], [], set()
for r in rows:
    cat, _ = bf.py_audit(r["py"])
    if cat in ("hard", "untoned"):
        py_pool.append(r)
    if not r["src"].strip() or r["src"].strip() == "待考":
        src_pool.append(r)
    else:
        prec.add(r["src"].split("·", 1)[0].strip())
        if "·" not in r["src"]:
            vol_pool.append(r)

gh: dict[str, list[dict]] = {}
cache = ROOT / "scratch/allusion-backfill-20261203/global_hits.tsv"
for raw in cache.read_text(encoding="utf-8").splitlines()[1:]:
    c = raw.split("\t")
    gh.setdefault(c[0], []).append({"title": c[1], "file": c[2],
                                    "line": int(c[3]), "text": c[4]})

out = ROOT / "scratch/allusion-backfill-20261203/inspect-plan.tsv"
with open(out, "w", encoding="utf-8") as fh:
    fh.write("# batch\tline\tword\told\tnew\tbasis\tanchor\tevidence\n")
    for r in src_pool[:500]:
        res = bf.resolve_src(r, seeds, channel, anchor, gh, prec)
        if res:
            fh.write("\t".join(["src", str(r["line"]), r["word"], r["src"],
                                res["src"], res["basis"], res["anchor"], res["evidence"]]) + "\n")
    for r in vol_pool[:500]:
        res = bf.resolve_vol(r, channel, anchor, resolved)
        if res:
            fh.write("\t".join(["vol", str(r["line"]), r["word"], r["src"],
                                res["src"], res["basis"], res["anchor"], res["evidence"]]) + "\n")
print("written", out)
