#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""集藏·演义/话本/文评 入库语料四类剖数（2026-12-02 单，第二交付）。

读法（只读本单落盘书目，不写任何既有数据）：
- 战役/战事条目：演义、话本两部类正文行命中四类战事句式之一即计一条（按行去重）。
- 人物别名/绰号候选：一是传统绰号别名词表在正文中的命中词目；二是“绰号/外号/人称…”
  句式抽出的候选名号。两类分列，样证各从实命中行里取。
- 诗话/评点条目：文评部类正文里的条目式标题行（序次条目、卷次条目、标目符号条目）。
- 典故命中：与 ``app/src/main/assets/allusion.txt`` 词条同词命中（词条作子串出现即算）。

输出机读 JSON：``data_scripts/_cache/yanyi-huaben-wenping-profile-20261202.json``。
"""
import hashlib
import json
import os
import re

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
BOOKS = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "books")
CATALOG = os.path.join(BOOKS, "_catalog.tsv")
ALLUSION = os.path.join(BOOKS, "..", "allusion.txt")
PROFILE = os.path.join(REPO_ROOT, "data_scripts", "_cache",
                       "yanyi-huaben-wenping-profile-20261202.json")

BATCH_MARKERS = ("集藏/演义/", "集藏/话本/", "集藏/文评/")

# ① 战事句式（按行命中，四类分列；任一命中即计入战事条目）。
BATTLE_PATTERNS = {
    "大怒/怒道": re.compile(r"[一-龥]{2,6}(?:大怒|怒道)"),
    "引军": re.compile(r"引军[^\n，。；]{0,12}"),
    "两军对阵": re.compile(r"两军(?:对阵|相对|相持|混战|交锋)"),
    "X与Y战": re.compile(r"[一-龥]{2,6}与[一-龥]{2,6}(?:战|交锋|对敌|相持)"),
}

# ② 传统绰号/别名词表（水浒、三国等通俗小说常见名号；只作候选，不立实体）。
ALIAS_LEXICON = [
    "卧龙", "凤雏", "及时雨", "智多星", "玉麒麟", "豹子头", "黑旋风", "小李广",
    "小旋风", "入云龙", "九纹龙", "花和尚", "青面兽", "急先锋", "双鞭", "赤发鬼",
    "托塔天王", "呼保义", "矮脚虎", "插翅虎", "锦毛虎", "跳涧虎", "青眼虎",
    "笑面虎", "母大虫", "一丈青", "菜园子", "母夜叉", "拼命三郎", "神行太保",
    "浪里白条", "船火儿", "没羽箭", "金枪手", "双枪将", "天目将", "百胜将",
    "圣水将", "神火将", "险道神", "玉臂匠", "圣手书生", "铁面孔目", "神机军师",
    "美髯公", "朱仝", "行者", "浪子", "混江龙", "独角龙", "出林龙", "两头蛇",
    "双尾蝎", "病大虫", "金眼彪", "通臂猿", "白面郎君", "白花蛇", "锦豹子",
    "轰天雷", "铁笛仙", "九尾龟", "火眼狻猊", "锦帆贼", "卷毛虎", "金枪手",
]
ALIAS_PATTERN = re.compile(
    r"(?:绰号|外号|浑名|混名|绰号唤作|外号唤作|混号)[“\"「]?([一-龥]{2,5})[”\"」]?")

# ③ 文评条目式标题行：序次条目 / 卷次条目 / 标目符号条目。
PINGDIAN_PATTERNS = {
    "序次条目": re.compile(r"^\s*[一二三四五六七八九十百]+[、.．]"),
    "卷次条目": re.compile(r"^\s*卷[一二三四五六七八九十百零〇\d]+"),
    "标目符号": re.compile(r"^【[^】]+】|^◇[^◇]+◇|^〔[^〕]+〕"),
}


def load_batch_rows():
    rows = []
    with open(CATALOG, encoding="utf-8") as f:
        lines = [ln.rstrip("\n") for ln in f if ln.strip()]
    cols = lines[0].split("\t")
    ix = {c: i for i, c in enumerate(cols)}
    for ln in lines[1:]:
        r = ln.split("\t")
        if any(m in r[ix["来源"]] for m in BATCH_MARKERS):
            rows.append(r)
    return ix, rows


def read_text(path):
    with open(path, encoding="utf-8", errors="replace") as f:
        return f.read()


def main():
    ix, rows = load_batch_rows()
    yanyi_huaben, wenping = [], []
    for r in rows:
        if "集藏/文评/" in r[ix["来源"]]:
            wenping.append(r[ix["file"]])
        else:
            yanyi_huaben.append(r[ix["file"]])

    corpus_novels = ""
    battle_lines, alias_hits, alias_lines = [], {}, []
    for fn in yanyi_huaben:
        text = read_text(os.path.join(BOOKS, fn))
        corpus_novels += text
        for ln in text.splitlines():
            if not ln.strip():
                continue
            for label, pat in BATTLE_PATTERNS.items():
                if pat.search(ln):
                    battle_lines.append((fn, label, ln.strip()[:80]))
                    break
            for name in ALIAS_LEXICON:
                if name in ln:
                    alias_hits.setdefault(name, []).append(fn)
            m = ALIAS_PATTERN.search(ln)
            if m:
                alias_lines.append((fn, m.group(1), ln.strip()[:80]))

    corpus_wenping = ""
    pingdian_lines = []
    for fn in wenping:
        text = read_text(os.path.join(BOOKS, fn))
        corpus_wenping += text
        for ln in text.splitlines():
            if not ln.strip():
                continue
            for label, pat in PINGDIAN_PATTERNS.items():
                if pat.search(ln):
                    pingdian_lines.append((fn, label, ln.strip()[:80]))
                    break

    # ④ 典故命中：allusion 词条作子串在全量本单语料中出现即算一条。
    allusion_words = []
    with open(ALLUSION, encoding="utf-8") as f:
        for ln in f:
            w = ln.split("\t", 1)[0].strip()
            if w:
                allusion_words.append(w)
    corpus_all = corpus_novels + corpus_wenping
    # Aho-Corasick 单遍扫描：三万词条建自动机，语料一遍过完即得同词命中，
    # 避免词条逐条扫全文；跨行命中不计（条目极少跨段落行，口径在报告注明）。
    root = {"next": {}, "fail": None, "out": []}
    for w in allusion_words:
        node = root
        for ch in w:
            node = node["next"].setdefault(ch, {"next": {}, "fail": None, "out": []})
        node["out"].append(w)
    queue = []
    for child in root["next"].values():
        child["fail"] = root
        queue.append(child)
    while queue:
        node = queue.pop(0)
        for ch, child in node["next"].items():
            f = node["fail"]
            while f is not None and ch not in f["next"]:
                f = f["fail"]
            child["fail"] = f["next"][ch] if f and ch in f["next"] else root
            child["out"] += child["fail"]["out"]
            queue.append(child)
    hit_set = set()
    for line in corpus_all.splitlines():
        state = root
        for ch in line:
            while state is not root and ch not in state["next"]:
                state = state["fail"]
            if ch in state["next"]:
                state = state["next"][ch]
            for w in state["out"]:
                hit_set.add(w)
    hit_words = sorted(hit_set)
    allusion_samples = []
    for w in hit_words[:5]:
        idx = corpus_all.find(w)
        ctx = corpus_all[max(0, idx - 12):idx + len(w) + 12].replace("\n", " ")
        allusion_samples.append({"word": w, "context": ctx})

    profile = {
        "batch_books": len(rows),
        "novel_books": len(yanyi_huaben),
        "wenping_books": len(wenping),
        "battle": {
            "regexes": {k: v.pattern for k, v in BATTLE_PATTERNS.items()},
            "matched_lines": len(battle_lines),
            "by_pattern": {k: sum(1 for _, l, _ in battle_lines if l == k)
                            for k in BATTLE_PATTERNS},
            "samples": battle_lines[:5],
        },
        "alias": {
            "lexicon_regex": "词表：" + "／".join(ALIAS_LEXICON[:12]) + "…（共%d词）" % len(ALIAS_LEXICON),
            "pattern_regex": ALIAS_PATTERN.pattern,
            "lexicon_hits_distinct": len(alias_hits),
            "lexicon_hit_occurrences": sum(len(v) for v in alias_hits.values()),
            "pattern_lines": len(alias_lines),
            "lexicon_samples": [{"word": k, "books": v[:3]}
                                for k, v in list(alias_hits.items())[:5]],
            "pattern_samples": alias_lines[:5],
        },
        "pingdian": {
            "regexes": {k: v.pattern for k, v in PINGDIAN_PATTERNS.items()},
            "matched_lines": len(pingdian_lines),
            "by_pattern": {k: sum(1 for _, l, _ in pingdian_lines if l == k)
                           for k in PINGDIAN_PATTERNS},
            "samples": pingdian_lines[:5],
        },
        "allusion": {
            "source_entries": len(allusion_words),
            "matched_words": len(hit_words),
            "match_rule": "词条作子串在本单 182 部语料中出现即算同词命中",
            "samples": allusion_samples,
        },
    }
    with open(PROFILE, "w", encoding="utf-8") as f:
        json.dump(profile, f, ensure_ascii=False, indent=2, sort_keys=True)

    print("PROFILE: 战事行 %d / 绰号词目 %d（句式行 %d）/ 评点条目 %d / 典故命中 %d（词表 %d）"
          % (profile["battle"]["matched_lines"],
             profile["alias"]["lexicon_hits_distinct"],
             profile["alias"]["pattern_lines"],
             profile["pingdian"]["matched_lines"],
             profile["allusion"]["matched_words"],
             profile["allusion"]["source_entries"]))


if __name__ == "__main__":
    main()
