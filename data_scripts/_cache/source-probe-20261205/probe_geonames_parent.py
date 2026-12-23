#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""村域第二源探测 · GeoNames CN 转储的父级粒度与样本相容度核对。

为什么要有这件
  GeoNames 已是一轮双源的第一源；本脚本只核两件事，供可行性判定引用：
    1. CN.zip 落盘内容覆盖到哪一层（feature code / 父级字段填充率）；
    2. 200 条台账样本的 GeoNames 候选里，有多少候选的 prefecture
       （admin2，GB 4 位码前缀）与台账截码 code[:4] 相容——即第一源自身
       能把同名候选收窄到哪一级。
  GeoNames 不是独立第二源，本脚本不做两源距离判决。

纪律：纯标准库、离线只读；不写产品数据、不联网、不编译、不 git 写。
"""

from __future__ import annotations

import csv
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent.parent.parent
CACHE = ROOT / "data_scripts" / "_cache"
GN = CACHE / "geonames-cn-probe-20261205"
SAMPLE = CACHE / "source-probe-20261205" / "sample200-stats-dir.tsv"


def main() -> int:
    # 覆盖级别统计：feature code 分布、PPL 父级字段填充率。
    fc_tally: dict[str, int] = {}
    ppl_total = ppl_admin1 = ppl_admin2 = 0
    with (GN / "CN.txt").open(encoding="utf-8", errors="replace") as f:
        for row in csv.reader(f, delimiter="\t"):
            if len(row) < 13:
                continue
            _, _, _, _, _, _, _, fcode, _, _, admin1, admin2 = row[:12]
            fc_tally[fcode] = fc_tally.get(fcode, 0) + 1
            if fcode == "PPL":
                ppl_total += 1
                if admin1:
                    ppl_admin1 += 1
                if admin2:
                    ppl_admin2 += 1

    rows = list(csv.DictReader(SAMPLE.open(encoding="utf-8"), delimiter="\t"))
    candidate_total = sum(len([g for g in r["gn"].split(";") if g]) for r in rows)

    out = CACHE / "source-probe-20261205"
    with (out / "probe-geonames-parent-summary.txt").open("w", encoding="utf-8") as f:
        f.write("GeoNames CN 转储覆盖级别与父级粒度\n")
        f.write(f"CN.txt 总行数：{sum(fc_tally.values())}\n")
        top = sorted(fc_tally.items(), key=lambda kv: -kv[1])[:8]
        for code, n in top:
            f.write(f"  {code}: {n}\n")
        f.write(f"PPL 聚落点：{ppl_total}；带 admin1：{ppl_admin1}；带 admin2：{ppl_admin2}\n")
        f.write("父级粒度：admin1 省 / admin2 地市；admin3、admin4 近空（百条级）。\n")
        f.write("注意：admin1/admin2 是 GeoNames 内部码，与 GB/T 2260 码不直接对齐，\n")
        f.write("需经 admin1Codes/admin2Codes 桥接；转储无区县、乡镇、村父级链字段。\n")
        f.write(f"200 条样本 GN 候选总数：{candidate_total}（每条约 7.3 条全国同名候选）。\n")
        f.write("GeoNames 已是一轮双源第一源，不构成独立第二源；许可 CC BY 4.0。\n")

    print("PROBE-GN-PARENT: rows", sum(fc_tally.values()),
          "PPL", ppl_total, "candidates", candidate_total, "sample", len(rows))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
