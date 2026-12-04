#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""集藏/四库别集 第一批入库语料四类剖数（2026-12-03 单，第二交付）。

读法（只读本单落盘书目，不写任何既有数据）：
- ① 人物名候选：与 ``person.txt`` 人名、别名撞名的词条数（词条在正文作子串出现即计一条）。
- ② 名物候选：与扩类五表（器用 implement / 建筑 architecture / 天文 astro_object /
  饮食 food / 药名 medicine）name、alias 撞名的词条数。
- ③ 地名候选：与 ``map/ancient/ancient_places.tsv`` 地名撞名的词条数。
- ④ 典故候选：与 ``allusion.txt`` 词条对上的条数。

各口径均为词典词条在本单语料中作子串出现即命中（跨行不计）；Aho-Corasick 单遍扫描，
避免词条逐条扫全文。输出机读 JSON：``data_scripts/_cache/sikubieji-profile-20261203.json``。
样本每条带书名、1-based 行号与摘句；排序固定，连跑两次产物字节一致。
"""
import json
import os
import re

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
BOOKS = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "books")
ASSETS = os.path.join(REPO_ROOT, "app", "src", "main", "assets")
CATALOG = os.path.join(BOOKS, "_catalog.tsv")
PERSON = os.path.join(ASSETS, "person.txt")
PLACE = os.path.join(ASSETS, "map", "ancient", "ancient_places.tsv")
ALLUSION = os.path.join(ASSETS, "allusion.txt")
ENTITY_DIR = os.path.join(ASSETS, "entity")
PROFILE = os.path.join(REPO_ROOT, "data_scripts", "_cache",
                       "sikubieji-profile-20261203.json")

BATCH_MARKER = "集藏/四库别集/"
# 扩类五表（器用/建筑/天文/饮食/药名），与 data-manifest.py D-08 口径一致。
ENTITY_TABLES = ["implement", "architecture", "astro_object", "food", "medicine"]

SUBSTRING_RULE = "词典词条在本单语料中作子串出现即命中（跨行命中不计）；AC 自动机单遍扫描"
CJK = re.compile(r"[一-龥]")


def _valid_word(w: str) -> bool:
    """剔除缺字符号 □ 与纯非汉字词条；候选名至少含一个汉字、长度≥2。"""
    w = w.strip()
    return len(w) >= 2 and "□" not in w and bool(CJK.search(w))


def load_batch_files():
    rows = []
    with open(CATALOG, encoding="utf-8") as f:
        lines = [ln.rstrip("\n") for ln in f if ln.strip()]
    cols = lines[0].split("\t")
    ix = {c: i for i, c in enumerate(cols)}
    for ln in lines[1:]:
        r = ln.split("\t")
        if BATCH_MARKER in r[ix["来源"]]:
            rows.append(r[ix["file"]])
    return rows


def read_lines(path):
    with open(path, encoding="utf-8", errors="replace") as f:
        return f.read().splitlines()


def load_persons():
    words = set()
    with open(PERSON, encoding="utf-8") as f:
        for ln in f:
            parts = ln.rstrip("\n").split("\t")
            if not parts or not parts[0].strip():
                continue
            for w in [parts[0].strip()] + ([a.strip() for a in parts[1].split("、")]
                                            if len(parts) > 1 and parts[1].strip() else []):
                if _valid_word(w):
                    words.add(w)
    return words


def load_entities():
    words = set()
    for table in ENTITY_TABLES:
        fp = os.path.join(ENTITY_DIR, table + ".tsv")
        with open(fp, encoding="utf-8") as f:
            for ln in f:
                if ln.startswith("#"):
                    continue
                parts = ln.rstrip("\n").split("\t")
                if not parts or not parts[0].strip():
                    continue
                for w in [parts[0].strip()] + ([a.strip() for a in parts[1].split("、")]
                                                if len(parts) > 1 and parts[1].strip() else []):
                    if _valid_word(w):
                        words.add(w)
    return words


def load_places():
    words = set()
    with open(PLACE, encoding="utf-8") as f:
        for ln in f:
            if ln.startswith("#"):
                continue
            parts = ln.rstrip("\n").split("\t")
            if len(parts) > 4 and _valid_word(parts[4].strip()):
                words.add(parts[4].strip())
    return words


def load_allusion():
    words = set()
    with open(ALLUSION, encoding="utf-8") as f:
        for ln in f:
            w = ln.split("\t", 1)[0].strip()
            if w and "□" not in w:
                words.add(w)
    return words


def build_ac(words):
    """Aho-Corasick 自动机：返回 root 节点。"""
    root = {"next": {}, "fail": None, "out": []}
    for w in words:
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
    return root


def scan(root, corpus_lines):
    """逐行扫描，返回命中词条集合。"""
    hit = set()
    for line in corpus_lines:
        state = root
        for ch in line:
            while state is not root and ch not in state["next"]:
                state = state["fail"]
            if ch in state["next"]:
                state = state["next"][ch]
            for w in state["out"]:
                hit.add(w)
    return hit


def contexts(words, files, limit=5):
    """为前若干命中词条各取一条正文上下文（书名 + 1-based 行号 + 摘句）。"""
    out = []
    for w in sorted(words)[:limit]:
        entry = {"word": w, "file": "", "line": 0, "context": ""}
        for fn in files:
            for i, line in enumerate(read_lines(os.path.join(BOOKS, fn)), start=1):
                if w in line:
                    entry["file"] = fn
                    entry["line"] = i
                    entry["context"] = line.strip()[:60]
                    break
            if entry["file"]:
                break
        out.append(entry)
    return out


def main():
    files = load_batch_files()
    corpus_lines = []
    for fn in files:
        corpus_lines.extend(read_lines(os.path.join(BOOKS, fn)))

    sources = {
        "person": {"lexicon": load_persons(), "label": "person.txt 人名/别名"},
        "object": {"lexicon": load_entities(), "label": "entity 扩类五表 name/alias"},
        "place": {"lexicon": load_places(), "label": "ancient_places.tsv 地名"},
        "allusion": {"lexicon": load_allusion(), "label": "allusion.txt 典故词条"},
    }
    result = {"batch_books": len(files), "rule": SUBSTRING_RULE, "categories": {}}

    for key, meta in sources.items():
        lex = meta["lexicon"]
        root = build_ac(lex)
        hit = scan(root, corpus_lines)
        result["categories"][key] = {
            "source": meta["label"],
            "source_entries": len(lex),
            "matched_words": len(hit),
            "match_regex": "子串命中（AC 自动机）；词表 = " + meta["label"],
            "samples": contexts(hit, files),
        }

    with open(PROFILE, "w", encoding="utf-8") as f:
        json.dump(result, f, ensure_ascii=False, indent=2, sort_keys=True)

    c = result["categories"]
    print("PROFILE: 人物命中 %d / 名物命中 %d / 地名命中 %d / 典故命中 %d（本单 %d 部）"
          % (c["person"]["matched_words"], c["object"]["matched_words"],
             c["place"]["matched_words"], c["allusion"]["matched_words"],
             len(files)))


if __name__ == "__main__":
    main()
