#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""地方志批次地名剖数实测（只读，不写库表）。

口径（对应 docs/数据-地方志入库-20261202.md §4）：
- 语料 = 本单入库的 191 部地方志（catalog 来源列含 ``史藏/地理/``）。
- ① 聚落后缀候选：村/庄/寨/堡/屯/集/墟/铺/里/都/图 结尾的 CJK 名；
  给候选出现条数与去重后条数（候选层，未做专名消歧，含人名/通名噪声，报告中如实标注）。
- ② 方位里程句：``距县(治)…X里`` 与 ``在县东/西/南/北…X里`` 两类句式命中条数。
- ③ 与 ``map/ancient/ancient_places.tsv`` place 列同名对齐条数（去重名交集）。
- ④ 行政区划层级标题：短行尾字为 省/府/州/县 的标题条数，分层级计数。

每类保留 5 条样证（书名 + 行号 + 原句）。结果写 ``_cache/difangzhi-profile-20261202.json``。
"""
import json
import os
import re

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
BOOKS = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "books")
CATALOG = os.path.join(BOOKS, "_catalog.tsv")
PLACES = os.path.join(REPO_ROOT, "app", "src", "main", "assets",
                      "map", "ancient", "ancient_places.tsv")
PROFILE = os.path.join(REPO_ROOT, "data_scripts", "_cache",
                       "difangzhi-profile-20261202.json")

# ① 聚落后缀：2–6 个 CJK 字 + 聚落通名后缀。
RE_VILLAGE = re.compile(r"[一-龥]{2,6}(?:村|庄|寨|堡|屯|集|墟|铺|里|都|图)")
# ② 方位里程：距县(治)…里；在县东/西/南/北…里。
RE_DIST_A = re.compile(r"距县(?:治)?[东西南北]?[一二三四五六七八九十百千零两〇\d]+(?:余|数)?里")
RE_DIST_B = re.compile(r"在县[东西南北][一二三四五六七八九十百千零两〇\d]+(?:余|数)?里")
# ④ 层级标题：短行整行为 通名 + 层级字。
RE_LEVEL = {
    "省": re.compile(r"^[一-龥]{2,6}省$"),
    "府": re.compile(r"^[一-龥]{2,6}府$"),
    "州": re.compile(r"^[一-龥]{2,6}州$"),
    "县": re.compile(r"^[一-龥]{2,6}县$"),
}
# 保守口径：聚落专名作为独立词元出现（前后为标点/空白/句读/行首行尾），
# 剔除里程数词尾的「里」、官制「都」、通名「图/集」等高频噪声后缀。
RE_VILLAGE_STRICT = re.compile(
    r"(?:^|[，。、；：　\s（）()《》“”])([一-龥]{2,6}(?:村|庄|寨|堡|屯|墟|铺))"
    r"(?:$|[，。、；：　\s（）()《》“”])")
MAX_SAMPLE = 5


def load_batch_files():
    files = []
    with open(CATALOG, encoding="utf-8") as f:
        for ln in f:
            if ln.startswith("file\t"):
                continue
            c = ln.rstrip("\n").split("\t")
            if len(c) >= 10 and "史藏/地理/" in c[9]:
                files.append(c[0])
    return sorted(files)


def load_ancient_places():
    names = set()
    with open(PLACES, encoding="utf-8") as f:
        for ln in f:
            if ln.startswith("#") or ln.startswith("id\t"):
                continue
            c = ln.rstrip("\n").split("\t")
            if len(c) >= 5 and c[4]:
                names.add(c[4].strip())
    return names


def main():
    files = load_batch_files()
    ancient = load_ancient_places()

    village_hits = 0
    village_names = set()
    strict_hits = 0
    strict_names = set()
    dist_hits = 0
    level_hits = {"省": 0, "府": 0, "州": 0, "县": 0}
    level_names = set()
    samples = {"village": [], "distance": [], "level": []}

    for name in files:
        path = os.path.join(BOOKS, name)
        with open(path, encoding="utf-8", errors="ignore") as f:
            lines = f.read().splitlines()
        for i, line in enumerate(lines, 1):
            if RE_VILLAGE.search(line):
                hits = RE_VILLAGE.findall(line)
                village_hits += len(hits)
                for h in hits:
                    village_names.add(h)
                if len(samples["village"]) < MAX_SAMPLE:
                    samples["village"].append(
                        {"book": name, "line": i, "text": line.strip()[:60]})
            for m in RE_VILLAGE_STRICT.finditer(line):
                strict_hits += 1
                strict_names.add(m.group(1))
            if RE_DIST_A.search(line) or RE_DIST_B.search(line):
                dist_hits += 1
                if len(samples["distance"]) < MAX_SAMPLE:
                    samples["distance"].append(
                        {"book": name, "line": i, "text": line.strip()[:60]})
            for lvl, pat in RE_LEVEL.items():
                if pat.match(line.strip()):
                    level_hits[lvl] += 1
                    level_names.add(line.strip())
                    if lvl == "县" and len(samples["level"]) < MAX_SAMPLE:
                        samples["level"].append(
                            {"book": name, "line": i, "text": line.strip()[:60]})

    aligned_village = sorted(n for n in village_names if n in ancient)
    aligned_level = sorted(n for n in level_names if n in ancient)
    result = {
        "batch_file_count": len(files),
        "ancient_places_rows": len(ancient),
        "village_candidate_hits": village_hits,
        "village_candidate_unique": len(village_names),
        "village_strict_hits": strict_hits,
        "village_strict_unique": len(strict_names),
        "distance_sentence_hits": dist_hits,
        "level_heading_hits": level_hits,
        "level_name_unique": len(level_names),
        "aligned_village_with_ancient": len(aligned_village),
        "aligned_level_with_ancient": len(aligned_level),
        "aligned_level_sample": aligned_level[:20],
        "samples": samples,
        "regex": {
            "village": r"[一-龥]{2,6}(?:村|庄|寨|堡|屯|集|墟|铺|里|都|图)",
            "village_strict": r'(?:^|[，。、；：　\s（）()《》“”])([一-龥]{2,6}(?:村|庄|寨|堡|屯|墟|铺))(?:$|[，。、；：　\s（）()《》“”])',
            "distance": r"距县(治)?[东西南北]?<数词>里 ｜ 在县[东西南北]<数词>里",
            "level": r"^<2–6 CJK 字>(省|府|州|县)$",
        },
    }
    with open(PROFILE, "w", encoding="utf-8") as f:
        json.dump(result, f, ensure_ascii=False, indent=2, sort_keys=True)

    print("剖数完成：语料 %d 部" % len(files))
    print("① 聚落候选 出现 %d / 去重 %d；保守口径 出现 %d / 去重 %d" % (
        village_hits, len(village_names), strict_hits, len(strict_names)))
    print("② 方位里程句 %d" % dist_hits)
    print("③ 聚落名∩古地名表 %d；府州县标题名∩古地名表 %d（去重名交集）" % (
        len(aligned_village), len(aligned_level)))
    print("④ 层级标题 省%d 府%d 州%d 县%d（标题名去重 %d）" % (
        level_hits["省"], level_hits["府"], level_hits["州"], level_hits["县"],
        len(level_names)))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
