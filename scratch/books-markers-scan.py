#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""流式扫描 books/：登记本地注文标记密度；输出已采/已登记未解之外的候选注本。

只读 books/_catalog.tsv 与各 .txt；不回写。单进程，正则预编译。
"""
import csv, collections, os, re, sys, json

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
BOOKS = os.path.join(ROOT, "app", "src", "main", "assets", "books")
NOTES = os.path.join(ROOT, "app", "src", "main", "assets", "reading", "notes")

BRACKET_RE = re.compile(r"【([^】]*)】|〔([^〕]*)〕")
NOTE_PARTICLE = re.compile(r"也|曰|谓|言|犹|貌|反|音|注|云|者|如|焉|矣|哉")
LABEL_RE = re.compile(r"【(注|疏|笺|集解|正義|正义|传|笺注|注疏)】|(?:传|笺|注|疏)曰|(?:笺|注|疏)云")
YIN_RE = re.compile(r"[一-龥]{1,2}(反|切)|音[一-龥]|叶音?[一-龥]")
YIWEN_RE = re.compile(r"一本作|或作|亦作|原作|本作|通作|石本|薛本|郑本")
TILI_RE = re.compile(r"凡例|例言|例略|注例|序例|释例|解题|凡例|体例|注例|发例")
FRONT_RE = re.compile(r"谨案|总纂|总校|纪昀|陆锡熊|孙士毅|费墀|四库全书|御制读|提要|目録|目录")


def load_index():
    covered, deferred = set(), set()
    with open(os.path.join(NOTES, "notes_index.tsv"), encoding="utf-8") as fh:
        for raw in fh:
            if raw.startswith("#"):
                continue
            cells = raw.rstrip("\n").split("\t")
            if len(cells) > 1:
                covered.add(cells[1])
    with open(os.path.join(NOTES, "notes_unresolved.tsv"), encoding="utf-8") as fh:
        for raw in fh:
            if raw.startswith("#"):
                continue
            cells = raw.rstrip("\n").split("\t")
            if cells and cells[0]:
                deferred.add(cells[0])
    return covered, deferred


def scan_file(path):
    stat = {"lines": 0, "brackets": 0, "note_brackets": 0, "labels": 0,
            "yin": 0, "yiwen": 0, "tili": 0, "samples": []}
    with open(path, encoding="utf-8", errors="ignore") as fh:
        for lineno, raw in enumerate(fh, start=1):
            s = raw.rstrip("\r\n")
            if not s.strip():
                continue
            stat["lines"] += 1
            if FRONT_RE.search(s):
                continue
            for m in BRACKET_RE.finditer(s):
                stat["brackets"] += 1
                inner = m.group(1) or m.group(2) or ""
                if NOTE_PARTICLE.search(inner):
                    stat["note_brackets"] += 1
            if LABEL_RE.search(s):
                stat["labels"] += 1
            if YIN_RE.search(s):
                stat["yin"] += 1
            if YIWEN_RE.search(s):
                stat["yiwen"] += 1
            if TILI_RE.search(s) and len(s) < 40:
                stat["tili"] += 1
            if len(stat["samples"]) < 3 and (LABEL_RE.search(s) or YIWEN_RE.search(s)):
                stat["samples"].append((lineno, s[:80]))
    return stat


JING = re.compile(r"周易|易经|尚书|书经|诗经|诗经|周礼|仪礼|礼记|春秋|左传|公羊|谷梁|论语|孝经|尔雅|孟子|大学|中庸|四书|毛诗|诗传|书传|考工记")
SHI = re.compile(r"史记|汉书|后汉书|三国志|晋书|宋书|南齐|梁书|陈书|魏书|北齐|周书|隋书|南史|北史|唐书|五代史|宋史|辽史|金史|元史|明史|通鉴|通典|通考|会要|开元礼|水经|地理|志|纲目|史|纪|载记|国别|国语|战国策|吴越|越绝")
JI = re.compile(r"庄子|荀子|墨子|管子|韩非|商君|慎子|尹文|尸子|鹖冠|公孙龙|鬼谷子|孙子|吴子|六韬|三略|司马法|尉缭|黄石公|列子|文子|关尹|吕氏|淮南|颜氏|家训|论衡|潜夫|申鉴|中论|人物志|刘劭|论|杂家|兵家|法家|农家|医|农|释|道|术数|类书|初学记|书钞|御览|类聚|白虎|繁露|深察|焦氏|易林|太玄|法言|中说|抱朴|神仙|养生|相|宅|葬|梦|梦占|星|历|算|数|术|墨|名|纵横|杂")
JIJI = re.compile(r"楚辞|文选|文评|诗话|词话|文集|诗集|集|赋|诗|词|曲|文|论|小说|话本|演义|纪事|古文|苑|吊|祭|颂|赞|箴|铭|书|启|表|奏|议|碑|志|传|记|序|跋")


def section(title, src):
    if JING.search(title):
        return "经"
    if SHI.search(title):
        return "史"
    if JI.search(title):
        return "子"
    if JIJI.search(title):
        return "集"
    m = re.search(r"·\s*([经史子集]藏)/", src)
    if m:
        return {"经藏": "经", "史藏": "史", "子藏": "子", "集藏": "集"}[m.group(1)]
    return "集"


def main():
    covered, deferred = load_index()
    rows = []
    with open(os.path.join(BOOKS, "_catalog.tsv"), encoding="utf-8") as fh:
        catalog = list(csv.DictReader(fh, delimiter="\t"))
    for i, r in enumerate(catalog):
        fname = r["file"]
        if not fname.endswith(".txt"):
            continue
        path = os.path.join(BOOKS, fname)
        if not os.path.exists(path):
            continue
        if fname in covered or fname in deferred:
            continue
        st = scan_file(path)
        # 候选门槛：有括注注文 或 标签注 或 异文/音注密度可观 或 体例行
        score = st["note_brackets"] + st["labels"] + st["yiwen"]
        if score >= 3 or st["tili"] >= 1:
            rows.append({"file": fname, "title": r.get("title", ""),
                         "section": section(r.get("title", ""), r.get("来源", "")),
                         "source": r.get("来源", "")[:60], **st})
        if i % 200 == 0:
            print("…%d/%d" % (i, len(catalog)), file=sys.stderr)
    rows.sort(key=lambda x: (-x["note_brackets"] - x["labels"] - x["yiwen"]))
    out = os.path.join(ROOT, "scratch", "books-candidates-20261203.json")
    with open(out, "w", encoding="utf-8") as fh:
        json.dump(rows, fh, ensure_ascii=False, indent=1)
    print("候选 %d 部 → %s" % (len(rows), out))
    by_sec = collections.Counter(x["section"] for x in rows)
    print("四部分布:", dict(by_sec))
    for x in rows[:60]:
        print(x["section"], x["file"], "括注", x["note_brackets"], "标签", x["labels"],
              "音", x["yin"], "异文", x["yiwen"], "体例", x["tili"], "行", x["lines"])


if __name__ == "__main__":
    main()
