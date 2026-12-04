#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""sync-ledger 后清理：剔除被退役的 allusion 行；刷新 flat 索引元数据；删空单体留痕。

背景：allusion/dict 为 NO_RETIRE 预留域，sync-ledger 不按源表销账；被我们判退役的
legacy 行可能被对账重新带回台账，这里按退役留痕集合二次剔除。world 源表已同步过滤。
只读判定逻辑，不改 data_scripts。
"""
from __future__ import annotations

import hashlib
import json
import os
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
ASSETS = os.path.join(ROOT, "app", "src", "main", "assets")
UNRES = os.path.join(ASSETS, "_unresolved")
INDEX_FILE = os.path.join(UNRES, "_index.json")
RETIRED_DIR = os.path.join(UNRES, "_retired")
RETIRED_MONO = os.path.join(UNRES, "_retired.tsv")
ALLUSION = os.path.join(UNRES, "allusion.tsv")

LEDGER_COLS = ["id", "domain", "subject", "missingFields", "triedSources",
               "nextSources", "retryPolicy", "attempts", "lastAttemptUtc",
               "status", "note"]


def sha256_file(path: str) -> str:
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 16), b""):
            h.update(chunk)
    return h.hexdigest()


def count_rows(path: str) -> int:
    n = 0
    with open(path, encoding="utf-8", errors="ignore") as f:
        for raw in f:
            line = raw.rstrip("\n")
            if not line.strip() or line.lstrip().startswith("#"):
                continue
            if line.split("\t")[0] in ("id", "字头"):
                continue
            n += 1
    return n


def load_retired_ids() -> set[str]:
    ids: set[str] = set()
    for name in sorted(os.listdir(RETIRED_DIR)):
        if not name.endswith(".tsv"):
            continue
        with open(os.path.join(RETIRED_DIR, name), encoding="utf-8") as f:
            for raw in f:
                line = raw.rstrip("\n")
                if not line.strip() or line.lstrip().startswith("#"):
                    continue
                c = line.split("\t")
                if c[0] == "id":
                    continue
                ids.add(c[0])
    return ids


def filter_allusion(retired: set[str]) -> int:
    kept: list[str] = []
    dropped = 0
    header: list[str] = []
    with open(ALLUSION, encoding="utf-8") as f:
        for raw in f:
            line = raw.rstrip("\n")
            if not line.strip() or line.lstrip().startswith("#"):
                header.append(line)
                continue
            c = line.split("\t")
            if c[0] == "id":
                header.append(line)
                continue
            if c[0] in retired:
                dropped += 1
                continue
            kept.append(line)
    tmp = ALLUSION + ".tmp"
    with open(tmp, "w", encoding="utf-8", newline="") as f:
        f.write("\n".join(header) + "\n")
        f.write("\n".join(kept) + "\n")
    os.replace(tmp, ALLUSION)
    return dropped


def refresh_index() -> None:
    with open(INDEX_FILE, encoding="utf-8") as f:
        index = json.load(f)
    domains = index.setdefault("domains", {})
    for dom in ("world", "allusion", "dict"):
        flat = os.path.join(UNRES, dom + ".tsv")
        if os.path.exists(flat):
            domains[dom] = {
                "form": "flat",
                "rows": count_rows(flat),
                "bytes": os.path.getsize(flat),
                "sha256": sha256_file(flat),
                "shards": None,
            }
    index["totals"] = {
        "domains": len(domains),
        "rows": sum(v.get("rows", 0) for v in domains.values()),
    }
    tmp = INDEX_FILE + ".tmp"
    with open(tmp, "w", encoding="utf-8") as f:
        json.dump(index, f, ensure_ascii=False, indent=2)
        f.write("\n")
    os.replace(tmp, INDEX_FILE)


def main() -> int:
    retired = load_retired_ids()
    print("retired ids:", len(retired))
    dropped = filter_allusion(retired)
    print("allusion 二次剔除:", dropped)
    refresh_index()
    if os.path.exists(RETIRED_MONO):
        os.remove(RETIRED_MONO)
        print("删除空单体 _retired.tsv")
    return 0


if __name__ == "__main__":
    sys.exit(main())
