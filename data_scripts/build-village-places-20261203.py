#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""村落级首发底表生成器（map/ancient/village_places.tsv）。

语料：catalog 来源列含 ``史藏/地理/`` 的全部地方志与地理杂记（第一批次志类
191 部 + 第二批记类 49 部）。

口径（对应 docs/数据-村落层底表-20261202.md）：
- 保守聚落候选：词元边界成词，后缀 村/庄/寨/堡/屯/墟/铺；前后为标点/空白/
  句读/行首行尾，剔除里程数词尾「里」、官制「都」、通名「集/图」。
- 上级绑定：标题栈推断县（优先）/府/州/省；行内「在/属 XX 县」可当场绑定。
  绑不上上级的候选进 ``village_unresolved.tsv``，reason 写具体原因，不写「待人工」。
- 里程：``距县(治)…X 里`` / ``在县…X 里`` / ``去/距…X 里``；中文数字折里，
  按 1 古里 = 0.42 km 折算 distance_km；折算失败入未解。
- 去重：name+region 作键，同名同 region 取行号最小者，其余计入 collapsed 计数；
  同名异地（同 name 不同 region）拆开保留。

回源锚：line 为原著物理行号（1 起，含空行）；excerpt 必须逐字出现在锚行，
回源失败数必须为 0，否则脚本非零退出。

幂等：输入固定时排序确定、无时间戳，连跑两次字节不变。
纯标准库；只读原著与 catalog，只写 map/ancient/village_*.tsv 与本单 profile 缓存。
"""
from __future__ import annotations

import hashlib
import json
import os
import re
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(REPO_ROOT, "app", "src", "main", "assets")
BOOKS = os.path.join(ASSETS, "books")
CATALOG = os.path.join(BOOKS, "_catalog.tsv")
ANCIENT_DIR = os.path.join(ASSETS, "map", "ancient")
PLACES_TSV = os.path.join(ANCIENT_DIR, "village_places.tsv")
UNRES_TSV = os.path.join(ANCIENT_DIR, "village_unresolved.tsv")
PROFILE = os.path.join(REPO_ROOT, "data_scripts", "_cache",
                       "village-places-profile-20261203.json")
BASELINE_PROFILE = os.path.join(REPO_ROOT, "data_scripts", "_cache",
                                 "difangzhi-profile-20261202.json")

KM_PER_LI = 0.42

# 中文数字 → 里（整数）；余/多/半 只留在里程原文，折算取整数部分。
_CN_DIGIT = {"零": 0, "〇": 0, "○": 0, "一": 1, "二": 2, "两": 2,
             "三": 3, "四": 4, "五": 5, "六": 6, "七": 7, "八": 8, "九": 9}
_CN_UNIT = {"十": 10, "百": 100, "千": 1000}
_NUM = r"[〇零一二三四五六七八九十百千两\d]+(?:余|多|半)?"
_DIR = r"东南|西南|东北|西北|东|西|南|北"

# 保守聚落词元：边界成词，后缀七类。
RE_VILLAGE = re.compile(
    r"(?:^|[，。、；：　\s（）()《》“”\"'])([一-龥]{2,6}(?:村|庄|寨|堡|屯|墟|铺))"
    r"(?:$|[，。、；：　\s（）()《》“”\"'])")

# 里程句式三类。
RE_DIST_A = re.compile(r"距县(?:治)?(?:%s)?(?P<num>%s)\s*里" % (_DIR, _NUM))
RE_DIST_B = re.compile(r"在县(?:%s)(?P<num>%s)\s*里" % (_DIR, _NUM))
RE_DIST_C = re.compile(r"(?:去|距)[^，。；,;（）]{0,8}?(?P<num>%s)\s*里" % _NUM)
RE_COUNTY_HEADING = re.compile(r"^[一-龥]{2,6}县$")
RE_REGION_HEADING = re.compile(r"^[一-龥]{2,6}(?:府|州|省)$")
RE_INLINE_COUNTY = re.compile(r"(?:在|属)([一-龥]{2,5}县)")
RE_REGION_TOKEN = re.compile(r"[一-龥]{2,4}(?:府|州)")

# 通名/套语噪声：专名部分不成地名，直接入未解，不进主表。
NOISE_NAMES = {"村庄", "村落", "村乡", "庄屯", "屯堡", "寨堡", "铺村",
               "村聚", "屯村", "寨村"}

# 被误判为政区标题的军事/建制专名（万户府等），不进上级栈。
REGION_HEADING_STOP = {"万户府", "万戸府", "千户府", "千戸府", "都督府",
                       "中都督府", "下都督府", "元帅府", "军民府",
                       "安抚司", "宣慰司"}

# 聚落专名首字为虚字/方位/动词的，多为散文截取噪声，不进主表。
_TOKEN_LEAD_BAD = set("一二三四五六七八九十在故今旧迁有为与自至入出上下前后")

MAIN_COLS = ["name", "region", "distance_text", "distance_km",
             "book", "line", "excerpt", "confidence"]
UNRES_COLS = ["name", "region", "reason", "book", "line", "excerpt"]


def cn_mileage(token: str) -> int | None:
    raw = token
    token = token.replace("〇", "零").replace("○", "零").rstrip("余多半")
    if not token:
        return None
    if token.isdigit():
        return int(token)
    total = cur = 0
    for ch in token:
        if ch in _CN_DIGIT:
            cur = _CN_DIGIT[ch]
        elif ch in _CN_UNIT:
            if cur == 0:
                cur = 1
            total += cur * _CN_UNIT[ch]
            cur = 0
        else:
            return None
    total += cur
    return total if total > 0 else None


def tsv_escape(v) -> str:
    return str(v).replace("\t", " ").replace("\n", " ").strip()


def excerpt_window(line: str, tok: str, width: int = 60) -> str:
    """取含 tok 的 ≤width 字子串；tok 落在行尾时回退到行首窗口。"""
    idx = line.find(tok)
    if idx < 0:
        return line.strip()[:width]
    start = max(0, idx - (width - len(tok)) // 2)
    end = min(len(line), start + width)
    start = max(0, end - width)
    return line[start:end].strip()


def load_corpus():
    """返回 [(book_file, is_ji)]；志类与记类分开计数供涨幅对照。"""
    corpus = []
    with open(CATALOG, encoding="utf-8") as f:
        for ln in f:
            if ln.startswith("file\t"):
                continue
            c = ln.rstrip("\n").split("\t")
            if len(c) >= 11 and "史藏/地理/" in c[9]:
                name = c[0]
                corpus.append((name, "志" not in name))
    return sorted(corpus)


def parse_distance(line: str):
    """返回 (里程原文, 折里数 or None)；无里程返回 ("", None)。"""
    for pat in (RE_DIST_A, RE_DIST_B, RE_DIST_C):
        m = pat.search(line)
        if m and m.group("num"):
            miles = cn_mileage(m.group("num"))
            return m.group(0).strip(), miles
    return "", None


def main() -> int:
    os.makedirs(ANCIENT_DIR, exist_ok=True)
    corpus = load_corpus()

    main_rows: list[dict] = []
    unres_rows: list[dict] = []
    anchor_fail = 0
    samples = {"village": [], "unresolved": []}

    strict_hits = 0
    strict_names: set[str] = set()
    ji_files = zhi_files = 0

    for book, is_ji in corpus:
        path = os.path.join(BOOKS, book)
        if not os.path.exists(path):
            continue
        if is_ji:
            ji_files += 1
        else:
            zhi_files += 1
        with open(path, encoding="utf-8", errors="ignore") as f:
            lines = f.read().splitlines()

        county, region = "", ""
        for lineno, line in enumerate(lines, 1):
            stripped = line.strip("　 \t")
            if RE_COUNTY_HEADING.match(stripped):
                county = stripped
                continue
            if RE_REGION_HEADING.match(stripped) and stripped not in REGION_HEADING_STOP:
                region = stripped
                county = ""
                continue

            tokens = [m.group(1) for m in RE_VILLAGE.finditer(line)]
            dist_text, miles = parse_distance(line)

            # 无聚落词元的山川/亭驿定位句不属村落候选，不进村落未解表。
            if not tokens:
                continue

            inline = RE_INLINE_COUNTY.search(line)
            bind_county = inline.group(1) if inline else county
            bind_region = bind_county or region

            region_tokens = {t for t in RE_REGION_TOKEN.findall(line)}
            ambiguous = len(region_tokens) >= 2 and not bind_county

            for tok in tokens:
                strict_hits += 1
                strict_names.add(tok)
                excerpt = excerpt_window(line, tok)
                if tok not in excerpt:
                    anchor_fail += 1
                    continue

                if tok in NOISE_NAMES:
                    unres_rows.append({
                        "name": tok, "region": bind_region,
                        "reason": "专名噪声：通名/套语组合，非具体聚落",
                        "book": book, "line": lineno, "excerpt": excerpt})
                    continue
                if tok[0] in _TOKEN_LEAD_BAD:
                    unres_rows.append({
                        "name": tok, "region": bind_region,
                        "reason": "专名噪声：首字为虚字/方位/动词，散文截取不成地名",
                        "book": book, "line": lineno, "excerpt": excerpt})
                    continue
                if ambiguous:
                    unres_rows.append({
                        "name": tok, "region": "",
                        "reason": "跨府歧义：句中并列两个以上府州名，上级归属不能唯一判定",
                        "book": book, "line": lineno, "excerpt": excerpt})
                    continue
                if not bind_region:
                    unres_rows.append({
                        "name": tok, "region": "",
                        "reason": "缺上级政区绑定：标题栈与行内均无县/府/州可挂靠",
                        "book": book, "line": lineno, "excerpt": excerpt})
                    continue

                if dist_text and miles is None:
                    unres_rows.append({
                        "name": tok, "region": bind_region,
                        "reason": "里程折算失败：里程中文数字无法解析为里数",
                        "book": book, "line": lineno, "excerpt": excerpt})
                    continue

                km = "" if miles is None else round(miles * KM_PER_LI, 2)
                conf = "high" if miles is not None else "medium"
                row = {
                    "name": tok, "region": bind_region,
                    "distance_text": dist_text, "distance_km": km,
                    "book": book, "line": lineno,
                    "excerpt": excerpt, "confidence": conf,
                }
                main_rows.append(row)
                if len(samples["village"]) < 5:
                    samples["village"].append(
                        {"book": book, "line": lineno, "name": tok,
                         "region": bind_region, "excerpt": excerpt})
                if len(samples["unresolved"]) < 5 and unres_rows:
                    samples["unresolved"].append(unres_rows[-1])

    # 回源校验：excerpt 必须逐字含 name（主表 name 非空时）。
    for r in main_rows:
        if r["name"] not in r["excerpt"]:
            anchor_fail += 1
    if anchor_fail:
        print("VILLAGE: 回源失败 %d 条，中止" % anchor_fail)
        return 1

    # 去重：name+region 作键，取行号最小者；同名异地拆开保留。
    dedup: dict[tuple[str, str], dict] = {}
    collapsed = 0
    for r in sorted(main_rows, key=lambda x: (x["book"], x["line"], x["name"])):
        key = (r["name"], r["region"])
        if key in dedup:
            collapsed += 1
            continue
        dedup[key] = r
    main_rows = sorted(dedup.values(),
                       key=lambda r: (r["region"], r["name"], r["book"], r["line"]))

    name_regions: dict[str, set[str]] = {}
    for r in main_rows:
        name_regions.setdefault(r["name"], set()).add(r["region"])
    same_name_diff_region = sum(1 for n, rs in name_regions.items() if len(rs) > 1)

    # 未解去重：name|region|reason|book|line。
    unres_dedup: dict[tuple, dict] = {}
    for r in unres_rows:
        key = (r["name"], r["region"], r["reason"], r["book"], r["line"])
        unres_dedup.setdefault(key, r)
    unres_rows = sorted(unres_dedup.values(),
                        key=lambda r: (r["book"], r["line"], r["reason"], r["name"]))

    # 未解原因分布。
    reason_dist: dict[str, int] = {}
    for r in unres_rows:
        reason_dist[r["reason"].split("：", 1)[0]] = \
            reason_dist.get(r["reason"].split("：", 1)[0], 0) + 1

    # -- 落盘 -------------------------------------------------------------
    with open(PLACES_TSV, "w", encoding="utf-8", newline="\n") as f:
        f.write("# " + "\t".join(MAIN_COLS) + "\n")
        for r in main_rows:
            f.write("\t".join(tsv_escape(r[c]) for c in MAIN_COLS) + "\n")

    with open(UNRES_TSV, "w", encoding="utf-8", newline="\n") as f:
        f.write("# " + "\t".join(UNRES_COLS) + "\n")
        for r in unres_rows:
            f.write("\t".join(tsv_escape(r[c]) for c in UNRES_COLS) + "\n")

    # 基线对照（第一批次 191 部剖面），记类入库后的涨幅。
    baseline_strict = None
    if os.path.exists(BASELINE_PROFILE):
        base = json.load(open(BASELINE_PROFILE, encoding="utf-8"))
        baseline_strict = base.get("village_strict_unique")

    def sha256_file(path: str) -> str:
        h = hashlib.sha256()
        with open(path, "rb") as f:
            for chunk in iter(lambda: f.read(1 << 16), b""):
                h.update(chunk)
        return h.hexdigest()

    profile = {
        "corpus_books": len(corpus),
        "zhi_books": zhi_files,
        "ji_books": ji_files,
        "strict_token_hits": strict_hits,
        "strict_token_unique": len(strict_names),
        "main_rows": len(main_rows),
        "main_region_bound": sum(1 for r in main_rows if r["region"]),
        "main_with_distance": sum(1 for r in main_rows if r["distance_text"]),
        "unresolved_rows": len(unres_rows),
        "collapsed_same_key": collapsed,
        "same_name_diff_region": same_name_diff_region,
        "anchor_failures": anchor_fail,
        "reason_distribution": reason_dist,
        "baseline_191_strict_unique": baseline_strict,
        "lift_unique_vs_baseline": (len(strict_names) - baseline_strict)
                                    if baseline_strict is not None else None,
        "km_per_li": KM_PER_LI,
        "samples": samples,
        "regex": {
            "village_strict": r'(?:^|[，。、；：　\s（）()《》“”])([一-龥]{2,6}(?:村|庄|寨|堡|屯|墟|铺))(?:$|[，。、；：　\s（）()《》“”])',
            "distance": "距县(治)?[方位]<数词>里 ｜ 在县[方位]<数词>里 ｜ 去/距…<数词>里",
        },
        "files": {
            "village_places.tsv": {"rows": len(main_rows),
                                   "bytes": os.path.getsize(PLACES_TSV),
                                   "sha256": sha256_file(PLACES_TSV)},
            "village_unresolved.tsv": {"rows": len(unres_rows),
                                       "bytes": os.path.getsize(UNRES_TSV),
                                       "sha256": sha256_file(UNRES_TSV)},
        },
    }
    with open(PROFILE, "w", encoding="utf-8", newline="\n") as f:
        json.dump(profile, f, ensure_ascii=False, indent=2, sort_keys=True)
        f.write("\n")

    print("VILLAGE: 主表 %d 条 / 未解 %d 条 / 回源失败 %d"
          % (len(main_rows), len(unres_rows), anchor_fail))
    print("  语料 志 %d + 记 %d = %d；上级绑定 %d；带里程 %d"
          % (zhi_files, ji_files, len(corpus),
             profile["main_region_bound"], profile["main_with_distance"]))
    print("  同键折叠 %d；同名异地拆分 %d；未解原因 %s"
          % (collapsed, same_name_diff_region, reason_dist))
    return 0


if __name__ == "__main__":
    sys.exit(main())
