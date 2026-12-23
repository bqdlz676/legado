#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""汇总 200 条样本的四源探测判决，落审计 TSV（不回填产品坐标、不改台账行数）。

判决口径
  - stats-dir：本地统计局 2023 名录镜像，code/核心名/上级链核对结果。
  - mca：民政部平台索引抽样（仅前 20 条跑了名称命中；其余记 n/a）。
  - tianditu：地名搜索 V2.0 接口抽样（仅前 20 条；门户演示 token 浏览器端，
    服务端调用 301012；其余记 n/a）。
  - geonames：第一源现状复核，候选 gid 数；不构成独立第二源。
  - final：本轮无任何可入包的合规第二坐标源，全部保留未解台账；
    不做坐标回填，不销账。
"""

from __future__ import annotations

import csv
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent.parent.parent
CACHE = ROOT / "data_scripts" / "_cache"
PROBE = CACHE / "source-probe-20261205"


def main() -> int:
    stats_rows = list(csv.DictReader(
        (PROBE / "sample200-stats-dir.tsv").open(encoding="utf-8"), delimiter="\t"))
    mca = {r["code"]: r for r in csv.DictReader(
        (CACHE / "mca-platform-20261205/sample20.tsv").open(encoding="utf-8"),
        delimiter="\t")}
    tdt = {r["ledger_code"]: r for r in csv.DictReader(
        (CACHE / "tianditu-20261205/sample20.tsv").open(encoding="utf-8"),
        delimiter="\t")}

    out = PROBE / "sample200-second-source-verdict.tsv"
    cols = ["code", "name", "level", "gn_candidates", "stats_dir",
            "mca_index", "tianditu_api", "final_verdict", "note"]
    with out.open("w", encoding="utf-8", newline="") as f:
        w = csv.DictWriter(f, fieldnames=cols, delimiter="\t", lineterminator="\n")
        w.writeheader()
        for r in stats_rows:
            gids = [g for g in r["gn"].split(";") if g]
            mca_row = mca.get(r["code"])
            mca_v = (f"hit={mca_row['compatible']}" if mca_row else "n/a")
            tdt_row = tdt.get(r["code"])
            tdt_v = (f"blocked-{tdt_row['infocode']}" if tdt_row else "n/a")
            w.writerow({
                "code": r["code"], "name": r["name"], "level": r["level"],
                "gn_candidates": len(gids),
                "stats_dir": r["verdict"],
                "mca_index": mca_v,
                "tianditu_api": tdt_v,
                "final_verdict": "unresolved-no-2nd-coord",
                "note": "名录身份+链在表但无第二测量坐标；四源均不满足入包第二坐标源，保留台账",
            })

    # 汇总计数。
    n = len(stats_rows)
    ok = sum(1 for r in stats_rows if r["verdict"] == "dir-name-parent-ok")
    print(f"CONSOLIDATE: {n} 条样本；名录身份+链全过 {ok}；"
          f"final=unresolved-no-2nd-coord {n}；坐标回填 0 条")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
