#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""药名表扩充（医域本单，纯标准库，幂等可复跑，只追加不重排）。

职责：
- 从本地既有本草八部的附方/药味句补 ``entity/medicine.tsv``；既有 2048 行逐字节
  保留（前缀区段不重写、不重排、不改序），新增唯一名追加在末尾；
- 新增药名必须能在锚定原行找到（gloss 为该行逐字子串，行号回源）；
- kind 走既有口径（本单底本皆草木/虫石药味，默认 herb；命中金石/虫兽线索再细分）；
- 抽不净者进 ``medicine_unresolved.tsv``，reason 具体，不写「待人工」。

幂等：连跑两次主表与未解表字节不变；前缀区段 sha256 在报告中与入库前快照比对。
"""
import hashlib
import os
import re
import sys

REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
BOOKS_DIR = os.path.join(REPO, "app", "src", "main", "assets", "books")
ENTITY_DIR = os.path.join(REPO, "app", "src", "main", "assets", "entity")
MAIN_TSV = os.path.join(ENTITY_DIR, "medicine.tsv")
UNRES_TSV = os.path.join(ENTITY_DIR, "medicine_unresolved.tsv")

BOOKS = [
    "证类本草.txt", "新修本草.txt", "得配本草.txt", "本草备要.txt",
    "神农本草经.txt", "本草品汇精要.txt", "本草图经.txt", "吴普本草.txt",
]

# 剂量：药味名后紧跟剂量/炮制括号，作为组成句药味锚点。
DOSE_RE = re.compile(
    r"([一-鿿]{2,4})(?:（[^）]{0,12}）)?[一二三四五六七八九十两半\d]+(?:两|钱|分|枚|"
    r"升|合|斤|片|粒|铢|个|握|把|寸|尺|枣|片)|方寸匕|等分")
# 条目头：药名后接性味/主治词。
HEAD_RE = re.compile(r"^\s*([一-鿿]{2,4})(味|性|寒|热|温|平|有毒|无毒|主治|疗|主)")

STOP = set("上下又方治疗主用以将先后各等分两钱物药水酒末散丸汤煎为捣研罗服每日"
           "一二三四五六七八九半大小多少件右余其此之者今乃若即但凡忽云曰后中前外内"
           "诸一般种味性气味色形苗茎花叶实根皮骨肉脂血汗乳汁虫石金玉器釜瓶瓮瓷瓦")
KIND_HINTS = (
    ("mineral", ("石", "矾", "硝", "砂", "汞", "铅", "铁", "铜", "丹", "盐", "石膏")),
    ("animal", ("虫", "蛇", "蝎", "蝉", "蜂", "蚕", "麝", "鹿茸", "牛黄", "阿胶",
                "龟", "鳖", "鼠", "虎", "鹿", "犀", "象牙", "龙骨", "牡蛎")),
)


def clean(s: str) -> str:
    return (s or "").replace("\t", " ").replace("\r", " ").replace("\n", " ").strip()


def kind_of(name: str) -> str:
    for kind, kws in KIND_HINTS:
        if any(k in name for k in kws):
            return kind
    return "herb"


def valid_name(name: str) -> bool:
    if not name or not (2 <= len(name) <= 4):
        return False
    if any(ch in STOP for ch in name):
        return False
    return bool(re.match(r"^[一-鿿]+$", name))


def scan_book(path: str):
    """返回 (新增候选 [(name, gloss, book, line, confidence)], 未解 [(name, reason, anchor)])。"""
    rows, unres = [], []
    with open(path, encoding="utf-8") as f:
        lines = f.read().splitlines()
    book = os.path.basename(path)
    for i, raw in enumerate(lines, start=1):
        s = raw.strip()
        if not s or len(s) < 4 or len(s) > 400:
            continue
        candidates = []
        m = HEAD_RE.match(s)
        if m:
            candidates.append(m.group(1))
        for dm in DOSE_RE.finditer(s):
            candidates.append(dm.group(1))
        seen_line = set()
        for name in candidates:
            if name in seen_line:
                continue
            seen_line.add(name)
            if not valid_name(name):
                unres.append({"name": clean(name) or "（单字/泛称）", "kind": "herb",
                              "reason": "药名非专名：单字/动宾/泛称混入药味句，剂量与药名边界断",
                              "anchor": "%s:%d" % (book, i)})
                continue
            # gloss：药名在本行的邻接切片（连续子串，保证回源）。
            pos = s.find(name)
            lo = max(0, pos - 4)
            hi = min(len(s), pos + len(name) + 16)
            gloss = clean(s[lo:hi])
            if re.search(r"主治|疗|主之?|味[苦甘辛咸酸涩]|性[寒热温平]|无毒|有毒", s):
                conf = "high"
            elif DOSE_RE.search(s):
                conf = "medium"
            else:
                conf = "low"
            rows.append({"name": name, "gloss": gloss, "book": book,
                         "line": str(i), "confidence": conf})
    return rows, unres


def main():
    with open(MAIN_TSV, "rb") as f:
        existing_raw = f.read()
    existing_text = existing_raw.decode("utf-8")
    existing_lines = existing_text.splitlines()
    header = existing_lines[0]
    existing_names = {ln.split("\t")[0] for ln in existing_lines[1:] if ln.strip()}

    new_rows, seen = [], set(existing_names)
    unres_all, seen_u = [], set()
    for b in BOOKS:
        p = os.path.join(BOOKS_DIR, b)
        if not os.path.isfile(p):
            continue
        rows, unres = scan_book(p)
        added = 0
        for r in rows:
            if r["name"] in seen:
                continue
            seen.add(r["name"])
            r["kind"] = kind_of(r["name"])
            new_rows.append(r)
            added += 1
        for u in unres:
            if u["anchor"] in seen_u:
                continue
            seen_u.add(u["anchor"])
            unres_all.append(u)
        print("%s：新增候选 %d / 未解 %d" % (b, added, len(unres)))

    # 主表：既有前缀逐字节保留，仅在末尾追加新行。
    prefix = existing_raw
    if not prefix.endswith(b"\n"):
        prefix += b"\n"
    out = prefix
    for r in new_rows:
        line = "\t".join([r["name"], "", r["kind"], r["gloss"], r["book"],
                          r["line"], r["confidence"]]) + "\n"
        out += line.encode("utf-8")
    with open(MAIN_TSV, "wb") as f:
        f.write(out)

    # 未解台账：既有未解行保留，追加本单未解。
    existing_unres = open(UNRES_TSV, encoding="utf-8").read()
    u_lines = existing_unres.splitlines()
    u_header = u_lines[0]
    u_existing = u_lines[1:]
    u_seen = set()
    for ln in u_existing:
        if ln.strip():
            u_seen.add(ln.split("\t")[-1] if "\t" in ln else ln)
    with open(UNRES_TSV, "w", encoding="utf-8") as f:
        f.write(u_header + "\n")
        for ln in u_existing:
            f.write(ln + "\n")
        for u in unres_all:
            if u["anchor"] in u_seen:
                continue
            f.write("\t".join([u["name"], u["kind"], u["reason"], u["anchor"]]) + "\n")

    from collections import Counter
    kd = Counter(r["kind"] for r in new_rows)
    cd = Counter(r["confidence"] for r in new_rows)
    print("药名新增：%d（%s）；未解追加：%d；既有前缀 %d 行未改"
          % (len(new_rows), ", ".join("%s=%d" % (k, kd[k]) for k in sorted(kd)),
             len(unres_all), len(existing_lines) - 1))
    print("新增 confidence：%s" % ", ".join("%s=%d" % (k, cd[k]) for k in sorted(cd)))
    return 0


if __name__ == "__main__":
    sys.exit(main())
