#!/usr/bin/env python3
# -*- coding: utf-8 -*-
# 一次性诊断扫描：仅书名出处的条目，按仓内 books/ 结构可定位性分桶（不写任何产物）。
import re, collections
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / "app/src/main/assets"
BOOKS = ASSETS / "books"

# 保守别名表：仅 1:1 明确对应（与 build-allusion.py BOOK_ALIAS 同源扩充，未核定不映）。
ALIAS = {
    "庄子": "庄子集释", "左传": "春秋左传", "春秋左传": "春秋左传",
    "诗": "诗经", "诗经": "诗经", "论语": "论语集注",
    "老子": "老子道德经王弼注", "楚辞": "楚辞补注", "孟子": "孟子集注",
    "书": "尚书", "易": "周易", "礼记": "礼记", "列子": "列子",
    "孙子": "孙子兵法", "吕氏春秋": "吕氏春秋", "颜氏家训": "颜氏家训",
    "国语": "国语", "战国策": "战国策", "淮南子": "淮南子", "荀子": "荀子",
    "论衡": "论衡", "人物志": "人物志", "仪礼": "仪礼", "尔雅": "尔雅",
    "荆楚岁时记": "荆楚岁时记", "文心雕龙": "文心雕龙", "风俗通义": "风俗通义",
}

# 卷题正则：捕获卷次与篇名尾。
RE_JUAN = [
    re.compile(r"^\s*#{0,2}\s*卷([0-9一二三四五六七八九十百千]+)(上|下|中)?\s+(.+?)\s*$"),
    re.compile(r"^前汉书卷([0-9一二三四五六七八九十百千]+)(上|下|中)?\s*$"),
]
#  inline：`宋史卷四百七十一　列传第二百二十九佞幸`
RE_INLINE = re.compile(r"卷([0-9一二三四五六七八九十百千]+)\s*(列传|本纪|志|表|列传第[一二三四五六七八九十百千]+|[一-龥]+)")
RE_PIAN = re.compile(r"^\s*[　 ]*([一-龥]{2,10}第[一二三四五六七八九十]+)\s*$")


def load_catalog():
    title_file = {}
    for line in (BOOKS / "_catalog.tsv").read_text(encoding="utf-8").splitlines()[1:]:
        c = line.split("\t")
        if len(c) >= 6:
            title_file[c[5]] = c[0]
    return title_file


def headers_of(lines):
    """返回 [(line_no, juan, pian)]；只认可捕获篇名尾的行。"""
    out = []
    for i, l in enumerate(lines, 1):
        for rx in RE_JUAN:
            m = rx.match(l)
            if m:
                tail = m.group(3) if m.lastindex >= 3 else ""
                out.append((i, m.group(1), tail.strip()))
                break
        else:
            m = RE_PIAN.match(l)
            if m:
                out.append((i, "", m.group(1)))
    return out


def main():
    catalog = load_catalog()
    rows = []
    for i, line in enumerate((ASSETS / "allusion.txt").read_text(encoding="utf-8").splitlines(), 1):
        f = line.split("\t")
        rows.append((i, f[0], f[3].strip(), f[4]))

    daikao = [r for r in rows if r[2] in ("", "待考")]
    dotted = [r for r in rows if "·" in r[2]]
    nodot = [r for r in rows if r[2] not in ("", "待考") and "·" not in r[2]]

    resolved, unresolved = [], []
    for r in nodot:
        book = r[2]
        target = ALIAS.get(book, book)
        if target in catalog:
            resolved.append((r, target, catalog[target]))
        else:
            unresolved.append(r)

    # 桶：B1 书内有可解析卷/篇结构；B3 书内无结构头；B2 书名对不上（异名/未收/篇名误作书名）。
    b1, b3 = [], []
    cache = {}
    for r, title, fname in resolved:
        if fname not in cache:
            lines = (BOOKS / fname).read_text(encoding="utf-8", errors="ignore").splitlines()
            cache[fname] = (lines, headers_of(lines))
        lines, hdrs = cache[fname]
        (b1 if hdrs else b3).append((r, title, fname, len(hdrs)))

    print(f"总行数 {len(rows)}；待考/空 {len(daikao)}；已有层级 {len(dotted)}；仅书名 {len(nodot)}")
    print(f"仅书名 → 对上仓内文件 {len(resolved)}；对不上 {len(unresolved)}")
    print(f"  B1 书内可定位卷/篇（结构头存在）: {len(b1)}")
    print(f"  B3 对上文件但无结构头（小说/无篇目底本）: {len(b3)}")

    # B1 里逐词统计唯一命中 + 可挂篇名的候选
    cand = []
    for r, title, fname, nhdr in b1:
        lines, hdrs = cache[fname]
        term = r[1]
        hit = [i for i, l in enumerate(lines, 1) if term in l]
        if len(hit) == 1:
            ln = hit[0]
            cur = next((h for h in reversed(hdrs) if h[0] <= ln), None)
            if cur and cur[2]:
                cand.append((r[0], term, title, fname, ln, cur))
    print(f"  B1 内唯一命中且挂得上结构头的候选: {len(cand)}")
    for c in cand:
        print("   ", c[0], c[1], "|", c[2], "|", c[4], c[5])

    # B3 按书名归并
    b3books = collections.Counter(r[0][2] for r in b3)
    print("  B3 书名 top20:", b3books.most_common(20))

    # 对不上的细分：篇名/文名误作书名（含书/赋/论/序/记/传/志/铭/歌/行/疏/书 尾字且非书名）
    pianish = []
    other = collections.Counter()
    for r in unresolved:
        b = r[2]
        if re.search(r"(书|赋|论|序|记|传|志|铭|歌|行|疏|表|说|篇|碑|颂|箴|檄|表)$", b) and len(b) <= 10:
            pianish.append(r)
        else:
            other[b] += 1
    print(f"  B2 对不上 {len(unresolved)}；其中疑似篇名/文名误作书名 {len(pianish)}；其余未收典籍 {sum(other.values())}")
    print("  B2 未收 top25:", other.most_common(25))


if __name__ == "__main__":
    main()
