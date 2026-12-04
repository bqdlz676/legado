#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · 黄河顶点河工专书抬档 / 补锚（20261202）。

为什么是这段
  黄河汉唐清三版顶点表有 8 条 low（han 广宗、章武入海；qing 中卫、银川、
  临河、包头、托克托、河曲），旧锚只落「志总论兜底」。本单从四书锚本
  （河防通议 / 行水金鉴 / 直隶河渠志 / 禹贡锥指，含略例，快照见
  ``_cache/hegong-20261202/``）逐条检索专名原句：找到则在 ``srcNote`` 末段
  补 ``河工书：「<原句>」｜book=<file> line=<n>`` 并升 medium；找不到保留
  low 并标注「四书均无专名记载」。

口径
  - 只改顶点表 ``srcNote`` / ``confidence`` 两列；七列表头、坐标、三版
    geojson、paleo_lakes、shuijingzhu.tsv、books/、.kt 一律不动。
  - 每条新锚必须可回源：脚本加载缓存底本，逐句断言原句存在于登记行号；
    断言失败计入「回源失败」，非零即中止不写盘（纪律：回源失败必须 0）。
  - 幂等：重跑先剥离本单既往追加的河工书段与兜底标注，再按映射重建，
    连跑两次表内字节一致；无时间戳、无随机序。
  - 纯标准库；不联网、不本地编译、不写 git、不跑 data-manifest.py。

用法（仓库根）
  python3 data_scripts/upgrade-huanghe-hegong-20261202.py
"""
from __future__ import annotations

import csv
import hashlib
import os
import re
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
TSV = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "map",
                   "water", "huanghe", "huanghe_vertices.tsv")
CACHE = os.path.join(REPO_ROOT, "data_scripts", "_cache", "hegong-20261202")

HEADER = ["version", "序号", "lon", "lat", "name", "srcNote", "confidence"]

# 抬档映射：键 (version, 序号)；phrase 必须逐字出现在 book 的登记行号上。
# conf 仅升 medium：四书多为舆地沿革 / 水经注转述，未直接系于当代大河正流
# 行迹，不冒 high（纪律：章题地名可考而细节待底本回填者降 medium/low）。
ANCHORS: dict[tuple[str, str], dict[str, object]] = {
    ("han", "10"): {
        "book": "禹贡锥指.txt", "line": 1086,
        "phrase": "平乡广宗至钜鹿县【并属顺徳府】大陆泽在焉此即禹河北过降水至于大陆之故道也",
        "gloss": "", "conf": "medium",
    },
    ("han", "12"): {
        "book": "禹贡锥指.txt", "line": 1132,
        "phrase": "大河自宿胥口徙流至成平合漳水复归禹河故道又东北厯浮阳参户平舒至章武入海也",
        "gloss": "", "conf": "medium",
    },
    ("qing", "2"): {
        "book": "行水金鉴.txt", "line": 630,
        "phrase": "又东北迳宁夏中卫南",
        "gloss": "黄河去卫十五里，地势稍平，河流益盛",
        "conf": "medium",
    },
    ("qing", "3"): {
        "book": "行水金鉴.txt", "line": 630,
        "phrase": "折而北迳宁夏卫东南",
        "gloss": "宋为怀远镇，景祐中元昊升为兴庆府，黄河去卫四十里",
        "conf": "medium",
    },
    ("qing", "4"): {
        "book": "禹贡锥指.txt", "line": 1012,
        "phrase": "又东迳临河县故城北【城在今榆林卫西北】",
        "gloss": "", "conf": "medium",
    },
    ("qing", "6"): {
        "book": "行水金鉴.txt", "line": 630,
        "phrase": "辽自河西移置胜州于此曰东胜州其故城在今卫西北",
        "gloss": "东胜州故城即今托克托县治",
        "conf": "medium",
    },
    ("qing", "7"): {
        "book": "禹贡锥指.txt", "line": 1012,
        "phrase": "又南迳府谷县东其东岸则河曲县保徳州",
        "gloss": "河曲在山西太原府西北五百二十八里，黄河在县西北",
        "conf": "medium",
    },
}

# 四书均无专名记载的顶点：保留 low，只落兜底标注。
NO_ANCHOR: dict[tuple[str, str], str] = {
    ("qing", "5"): "四书均无专名记载",
}

# 既往本单追加段（幂等剥离用）：河工书段到下一个 ｜ 前；兜底标注段。
_RE_HEGONG = re.compile(r"｜河工书：.*?(?=｜水经注|$)")
_RE_FALLBACK_CLAUSE = "河渠志未专载此名，取志总论；"
_RE_NOANCHOR = re.compile(r"｜四书均无专名记载")


def load_cache_lines() -> dict[str, list[str]]:
    lines: dict[str, list[str]] = {}
    for book in {a["book"] for a in ANCHORS.values()}:
        path = os.path.join(CACHE, book)
        with open(path, encoding="utf-8") as f:
            lines[book] = f.read().splitlines()
    return lines


def main() -> int:
    cache = load_cache_lines()
    source_fail: list[str] = []

    with open(TSV, encoding="utf-8", newline="") as f:
        rows = list(csv.reader(f, delimiter="\t"))
    header, body = rows[0], [r for r in rows[1:] if any(c.strip() for c in r)]
    if header != HEADER:
        print(f"FATAL: 表头漂移：{header}")
        return 1

    book_hits: dict[str, int] = {}
    upgraded = 0
    still_low = 0

    for row in body:
        version, seq, _lon, _lat, _name, note, conf = row
        key = (version, seq)
        # 幂等：剥离上一轮追加的河工书段 / 兜底标注。
        note = _RE_HEGONG.sub("", note)
        note = _RE_NOANCHOR.sub("", note)

        if key in ANCHORS:
            a = ANCHORS[key]
            book, line = str(a["book"]), int(a["line"])
            phrase = str(a["phrase"])
            cached = cache[book]
            if line < 1 or line > len(cached) or phrase not in cached[line - 1]:
                source_fail.append(f"{version}/{_name} {book}:{line} 回源失败")
                continue
            book_hits[book] = book_hits.get(book, 0) + 1
            # 有了专名锚，清掉旧「未专载此名，取志总论」兜底措辞；
            # 连带去掉残留的「：旧述：」叠冒号，只留「旧述：」。
            note = note.replace(_RE_FALLBACK_CLAUSE, "").replace("：旧述：", "旧述：")
            gloss = str(a["gloss"])
            tail = f"（{gloss}）" if gloss else ""
            note = f"{note}｜河工书：「{phrase}」{tail}｜book={book} line={line}"
            if conf != str(a["conf"]):
                upgraded += 1
            row[5], row[6] = note, str(a["conf"])
        elif key in NO_ANCHOR:
            note = f"{note}｜{NO_ANCHOR[key]}"
            row[5] = note
            still_low += 1
        else:
            if conf == "low":
                still_low += 1

    if source_fail:
        print("回源失败：")
        for s in source_fail:
            print("  -", s)
        return 1

    with open(TSV, "w", encoding="utf-8", newline="") as f:
        w = csv.writer(f, delimiter="\t", lineterminator="\n")
        w.writerow(header)
        w.writerows(body)

    print(f"  抬档条数（low→medium/high）：{upgraded}")
    print(f"  仍为 low：{still_low}")
    print(f"  回源失败：{len(source_fail)}")
    print("  四书取用次数：")
    for book in sorted(book_hits):
        print(f"    {book}：{book_hits[book]}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
