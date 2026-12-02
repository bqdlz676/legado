#!/usr/bin/env python3
"""inventory-specs.py — 规格全量清点与数据源条文索引（只读）。

用法：
  python3 data_scripts/inventory-specs.py --spec-root /home/user/Doubao/chats/38454122521460994 \
      --slice-root docs/落文-规格切片 --out docs/规格-数据源全量索引-20261202.md

为什么要有这件：规格散在会话根目录 34 个 .md + 仓库切片 30 个 .md，合计两万余行，
靠人脑记「哪条数据源在哪」必然漏。本脚本只做三件不掺判断的事：
  ① 统计每个文件的行数与十个数据域的命中次数（字面计数，不做语义归纳）；
  ② 抽出含「数据源 / 许可 / schema / confidence」等锚词的原行，带 `文件:行号`；
  ③ 汇总总账，供派单按域取原文，避免子代理自行摘要。

适用条件：规格文件在仓外（会话目录）时用 --spec-root；只读，不写任何数据文件。
"""

import argparse
import glob
import os
import re
from pathlib import Path

# 十个数据域及其字面锚词：词表即口径，改词表等于改统计，故写死并注释。
DOMAINS = {
    "数据契约": ["schema", "字段", "confidence", "source"],
    "字典词库": ["康熙", "Unihan", "zh_ci", "字头", "词库", "CC-CEDICT", "说文"],
    "人物": ["CBDB", "人物", "生卒", "别名", "关系"],
    "地名疆域": ["CHGIS", "谭其骧", "地名", "疆域", "城池", "势力"],
    "河流地形": ["高程", "DEM", "河流", "湖泊", "SRTM", "Natural Earth"],
    "天文星表": ["Tycho", "星表", "星官", "分野", "三垣", "二十八宿"],
    "名物十七类": ["名物", "草木", "鸟兽", "药名", "名剑", "名马", "名寺", "名琴"],
    "异象国学": ["异象", "荧惑", "客星", "彗孛", "国学", "神仙", "月令", "卦气"],
    "马克思党史": ["马克思", "恩格斯", "党史", "长征", "四渡赤水"],
    "许可": ["许可", "公版", "CC0", "CC BY", "ODbL", "非商用", "版权"],
}

# 抽原文的锚词：只要含这些词的行就连行号抄出来，供派单直接引用。
ANCHORS = ["数据源", "数据表", "schema", "confidence", "许可", "公版", "CBDB", "CHGIS",
           "Tycho", "Unihan", "康熙字典", "zh_ci", "Natural Earth", "Wikidata", "ctext"]
MAX_LINES_PER_FILE = 40


def scan(path: Path) -> dict:
    text = path.read_text(encoding="utf-8", errors="ignore")
    lines = text.splitlines()
    hits = {d: sum(text.count(k) for k in ks) for d, ks in DOMAINS.items()}
    anchors = []
    for i, ln in enumerate(lines, 1):
        s = ln.strip()
        if not s:
            continue
        if any(a in s for a in ANCHORS):
            anchors.append((i, s[:200]))
    return {"path": path, "lines": len(lines), "hits": hits, "anchors": anchors}


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--spec-root", default=".")
    ap.add_argument("--slice-root", default="docs/落文-规格切片")
    ap.add_argument("--out", default="docs/规格-数据源全量索引-20261202.md")
    ap.add_argument("--json", action="store_true")
    args = ap.parse_args()

    root = Path(args.spec_root)
    files = sorted(glob.glob(str(root / "*.md")))
    slice_dir = Path(args.slice_root)
    if slice_dir.is_dir():
        files += sorted(glob.glob(str(slice_dir / "*.md")))

    rows = [scan(Path(f)) for f in files]
    total_lines = sum(r["lines"] for r in rows)

    out = []
    out.append("# 规格 · 数据源全量索引（自动生成，勿手改）\n")
    out.append("> 生成命令：`python3 data_scripts/inventory-specs.py --spec-root %s`\n" % args.spec_root)
    out.append("> 口径：本文件只做字面统计与原文抄录，不含任何摘要或判断；域命中=文件内锚词出现次数之和。\n")
    out.append("\n## 一、总账\n")
    out.append("- 规格文件总数 %d 个，合计 %d 行。\n" % (len(rows), total_lines))
    out.append("- 仓外会话目录 `%s` 与仓库切片目录 `%s` 合并统计。\n" % (args.spec_root, args.slice_root))
    out.append("\n## 二、十域命中总表\n")
    for d in DOMAINS:
        fc = sum(1 for r in rows if r["hits"][d] > 0)
        hc = sum(r["hits"][d] for r in rows)
        out.append("- %s：%d 个文件命中，合计 %d 次。\n" % (d, fc, hc))
    out.append("\n## 三、逐文件行数与域命中\n")
    for r in sorted(rows, key=lambda x: -sum(x["hits"].values())):
        rel = os.path.relpath(r["path"], args.spec_root)
        top = sorted(r["hits"].items(), key=lambda kv: -kv[1])[:3]
        top_s = "、".join("%s %d" % (k, v) for k, v in top if v > 0) or "无"
        out.append("- `%s`：%d 行；主域 %s。\n" % (rel, r["lines"], top_s))
    out.append("\n## 四、数据源原文锚行（逐字，带行号）\n")
    out.append("> 派单直接引用本节，禁止转述。每文件最多 %d 行，超出部分回原文取。\n" % MAX_LINES_PER_FILE)
    for r in sorted(rows, key=lambda x: -sum(x["hits"].values())):
        if not r["anchors"]:
            continue
        rel = os.path.relpath(r["path"], args.spec_root)
        out.append("\n### %s\n" % rel)
        for i, s in r["anchors"][:MAX_LINES_PER_FILE]:
            out.append("- `%s:%d` %s\n" % (rel, i, s))
        if len(r["anchors"]) > MAX_LINES_PER_FILE:
            out.append("- ……另有 %d 行命中未抄录，回原文按行号取。\n" % (len(r["anchors"]) - MAX_LINES_PER_FILE))

    Path(args.out).write_text("".join(out), encoding="utf-8")
    print("SPEC-INVENTORY: OK（文件 %d / 行 %d / 锚行 %d → %s）"
          % (len(rows), total_lines, sum(len(r["anchors"]) for r in rows), args.out))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
