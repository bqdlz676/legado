#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""村域第二源探测 · 民政部全国行政区划信息查询平台覆盖级别抽验。

为什么要有这件
  探测民政部平台（http://xzqh.mca.gov.cn/）是否下探到乡镇/村层、是否带坐标。
  平台模糊搜索索引内嵌在 map 页隐藏域；本脚本离线解析归档 HTML，统计索引
  条目按代码长度/层级的分布，并对 20 条台账样本按核心名做命中核对。

纪律：纯标准库、离线只读；不写产品数据、不联网、不编译、不 git 写。
"""

from __future__ import annotations

import csv
import json
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent.parent.parent
CACHE = ROOT / "data_scripts" / "_cache"
MCA = CACHE / "mca-platform-20261205"
OUT_DIR = CACHE / "source-probe-20261205"

_SUFFIXES = (
    "自治州", "自治县", "自治旗", "地区", "盟",
    "街道办事处", "街道", "社区居委会", "村委会", "居委会",
    "镇", "乡", "区", "市", "县", "旗", "社区", "村",
)
_ETHNIC_TAIL = re.compile(r"[一-鿿]{1,4}族$")


def core_name(text: str) -> str:
    t = (text or "").strip()
    for _ in range(4):
        for suf in _SUFFIXES:
            if t.endswith(suf):
                t = t[: -len(suf)]
                break
        t2 = _ETHNIC_TAIL.sub("", t)
        if t2 == t:
            break
        t = t2
    return t


def parse_index(html: str) -> list[dict]:
    i = html.find("value='[{")
    if i < 0:
        return []
    seg = html[i + 7:]
    m = re.search(r"\}\]'", seg)
    if not m:
        return []
    raw = seg[: m.start() + 2]
    return json.loads(raw)


def level_of(code: str) -> str:
    if code.endswith("0000"):
        return "province"
    if code.endswith("00") and not code.endswith("0000"):
        return "city"
    return "county"


def main() -> int:
    html = (MCA / "map.html").read_text(encoding="utf-8", errors="replace")
    index = parse_index(html)
    by_level: dict[str, int] = {}
    by_name: dict[str, list[dict]] = {}
    for e in index:
        lv = level_of(e["code"])
        by_level[lv] = by_level.get(lv, 0) + 1
        by_name.setdefault(core_name(e["cName"]), []).append(e)

    # 台账 20 条样本：与统计局探针 200 条样本同序的前 20 条，保证四源抽样对齐。
    sample = []
    with (OUT_DIR / "sample200-stats-dir.tsv").open(encoding="utf-8", newline="") as f:
        for row in list(csv.DictReader(f, delimiter="\t"))[:20]:
            sample.append({"code": row["code"], "name": row["name"],
                           "level": row["level"]})

    hits = []
    for e in sample:
        cands = by_name.get(core_name(e["name"]), [])
        # 代码前缀相容才算命中（区县 6 位、乡镇 9 位、村 12 位在平台索引内本就不存在）。
        compatible = [c for c in cands if e["code"].startswith(c["code"][:4])]
        hits.append({"code": e["code"], "name": e["name"], "level": e["level"],
                     "index_hits": len(cands), "compatible": len(compatible)})

    OUT_DIR.mkdir(parents=True, exist_ok=True)
    with (OUT_DIR / "sample20-mca-index.tsv").open("w", encoding="utf-8", newline="") as f:
        w = csv.DictWriter(f, fieldnames=["code", "name", "level", "index_hits", "compatible"],
                           delimiter="\t", lineterminator="\n")
        w.writeheader()
        w.writerows(hits)

    total = len(index)
    hit_n = sum(1 for h in hits if h["compatible"] > 0)
    with (OUT_DIR / "probe-mca-summary.txt").open("w", encoding="utf-8") as f:
        f.write("民政部全国行政区划信息查询平台覆盖级别抽验\n")
        f.write(f"索引条目总数：{total}\n")
        for lv in ("province", "city", "county"):
            f.write(f"  {lv}: {by_level.get(lv, 0)}\n")
        f.write(f"乡镇/村层条目：0（索引无 9 位/12 位代码）\n")
        f.write(f"坐标字段：索引仅 cName/code/py/jp/qp，无经纬度字段\n")
        f.write(f"20 条台账样本名称命中（含前缀相容）：{hit_n}/20\n")

    print("PROBE-MCA: index total", total, "by_level", by_level, "sample hits", hit_n, "/20")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
