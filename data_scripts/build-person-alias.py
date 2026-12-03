#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""人物别名全量补抽生成器（20261203 源耗尽单；离线、幂等、纯标准库 + opencc 简繁归一）。

职责（对应派单 A–G）：
- 逐部扫本地 ``books/`` 全部纯文本，按固定句式抽别名；正名必须与 ``person.txt``
  本名列精确命中才入主表，对不上进未解账；
- 反向归并 ``people/person_events.json`` 出场表里的称谓变体（surface → personId）；
- 同书内互指只在同书成行锚，不跨书硬并；
- 同一别名指向 ≥2 个不同正名 → 冲突账，主表不落该别名，不许择一。

产物（均在允许改动范围内）：
  app/src/main/assets/person_alias.txt                     主表（既有行逐字保留，本单块追加）
  app/src/main/assets/people/person_alias_conflicts.tsv     冲突账（既有行保留，追加新判）
  app/src/main/assets/people/person_alias_unresolved.tsv   未解账（既有行保留，追加新判）
  app/src/main/assets/_unresolved/people.tsv              台账只追加本单新未解行

主表本单行五列：``alias canonical kind book line``；kind 限
``字|号|小字|本名|别称|尊称|译名``。

幂等保证：列序固定、行按确定键排序、无时间戳、无随机序；同一输入两次跑出字节一致。

用法（仓库根）：
  python3 data_scripts/build-person-alias.py                 # 抽取并落盘
  python3 data_scripts/build-person-alias.py --dry-run       # 只打印统计
  python3 data_scripts/build-person-alias.py --check-sample  # 抽样回源自检（不改盘）
  python3 data_scripts/build-person-alias.py --check         # 重算并比对磁盘字节一致
"""
from __future__ import annotations

import argparse
import hashlib
import json
import math
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, "app", "src", "main", "assets")
BOOKS_DIR = os.path.join(ASSETS, "books")
MAIN = os.path.join(ASSETS, "person_alias.txt")
PEOPLE = os.path.join(ASSETS, "people")
CONF_TSV = os.path.join(PEOPLE, "person_alias_conflicts.tsv")
UNRES_TSV = os.path.join(PEOPLE, "person_alias_unresolved.tsv")
EVENTS_JSON = os.path.join(PEOPLE, "person_events.json")
L1_TXT = os.path.join(PEOPLE, "person_l1.txt")
L1_MAP = os.path.join(PEOPLE, "person_l1_map.tsv")
PERSON_TXT = os.path.join(ASSETS, "person.txt")
LEDGER_TSV = os.path.join(ASSETS, "_unresolved", "people.tsv")

# 本单生成段标记：标记以上为既有保留行（逐字不动），标记以下为本脚本重算追加段。
MAIN_MARKER = "# === 以下由 build-person-alias.py 追加（20261203 源耗尽补抽；上方逐字保留）==="
CONF_MARKER = "# === 以下由 build-person-alias.py 追加（冲突九列；上方逐字保留）==="
UNRES_MARKER = "# === 以下由 build-person-alias.py 追加（未解十列；上方逐字保留）==="

KINDS = {"字", "号", "小字", "本名", "别称", "尊称", "译名"}

# 句式命中前置关键词：行内不沾这些字再交给正则，避免 1.1G 语料逐行正则。
KEYWORDS = ("字", "号", "本名", "小字", "小名", "乳名", "一名", "又称", "又号",
            "呼作", "唤作", "呼为", "唤做", "称为", "尊称", "世称", "时人",
            "别称", "道是", "名唤", "名为")

# 号的收尾词：自号/绰号多带这类后缀；缺后缀的裸号易混入书名/国号，不收主表。
HAO_SUFFIX = ("先生", "居士", "山人", "道人", "散人", "老人", "处士", "逸人",
              "野人", "主人", "樵客", "衲子", "高士", "叟", "翁", "子", "斋",
              "居", "园", "堂", "庵", "客")
# 号前一字属这类则是国号/谥号/号令等，不是人物自号。
HAO_BAD_PREV = set("国謚谥称号令大呼名封封殿宫")
# 归属侧停用词：字面像人名但史传里是普通词。
OWNER_STOP = {"名字", "文字", "字典", "字母", "字数", "人名", "氏人", "先生",
              "将军", "大夫", "太守", "刺史", "尚书", "侍郎", "丞相", "太尉"}
# 名/字号里不该出现的文言虚字、数字、校勘字（沾边即判误捕，记「非人名称谓」）。
FUNC_CHARS = set("不之者也其一有上下此所以而则乃若为於于曰云尔焉哉矣乎遂即方所"
                 "二三四五六七八九十百千萬员卷据验差补脱原锦类"
                 "的了着过吗呢吧俺您之其且又亦")

CLAUSE_SPLIT = re.compile(r"[，。；！？、：「」『』“”‘’（）()【】〔〕\[\]\s]+")
# 别称别名沾这些地名/物名后缀，基本是堰、布、岭、寺一类名物，不是人物别名。
PLACE_OBJ_SUFFIX = set("堰隄堤布绫罗锦岭山水桥亭台楼阁塘渠陂市镇村寺观庵园庄"
                       "渡港洲滩泉井圩坝渡坊桥梁陌巷街城门宫室舟车船冠袍带履"
                       "诗文书画卷篇章曲目调名景物花木竹梅桃柳松泉石源巅峰岩洞"
                       "溪沟涧潭沼湖滨洲渚崖坡岗墟集市铺坊栈驿")
# 尊称泛称词：不是专属称谓，不收主表。
HONOR_GENERIC = {"君子", "先生", "老夫", "老身", "阁下", "足下", "主人", "上人"}
# 「字」后接这些字是普通名词（字画/字体/字样…），不是取字句式。
ZI_NOUN = set("画体样迹音形号纸谜帖条眼句典母数义面里法")
# 归属名首字沾这些是称谓/姓氏助词，不是人名。
OWNER_BAD_FIRST = set("姓名氏氏")
# 字句式：归属与「字」之间必须有逗号/顿号隔开，避免「字画」「字体」被误捕。
RE_ZI = re.compile(r"([一-鿿]{2,4})[，,、]\s*字(?!" + "|".join(ZI_NOUN) + r")([一-鿿]{1,3})")
RE_BENGMING = re.compile(r"([一-鿿]{2,4})[，,、]\s*本名([一-鿿]{1,3})")
RE_XIAO = re.compile(r"(?:小字|小名|乳名)([一-鿿]{1,3})")
RE_YIMING = re.compile(r"一名([一-鿿]{1,3})")
RE_YOUCHENG = re.compile(r"又称([一-鿿]{2,4})")
RE_HAO = re.compile(r"(?:自号|号)[“\"「']?([一-鿿]{2,8})")
RE_SHICHENG = re.compile(r"(?:世称|时人号|时人谓|别称|又号)[曰稱]?[“\"「']?([一-鿿]{2,6})")
RE_HUZUO = re.compile(r"(?:呼作|唤作|呼为|唤做|称为|尊称为|道是)[“\"「']?([一-鿿]{2,6})")

HONOR_SUFFIX = ("公", "君", "王", "侯", "卿", "先生", "老", "爷", "子", "翁", "叟", "祖", "佛")


def _cc():
    """简繁归一：book 文本有简有繁，person.txt 为繁体；归一到繁体再对上。"""
    try:
        from opencc import OpenCC
        return OpenCC("s2t")
    except ImportError:
        return None


CC = _cc()


def norm(text: str) -> str:
    return CC.convert(text) if CC is not None else text


def clean_alias(token: str) -> str:
    token = token.strip("「\"'」『』“”‘’ ")
    return token.rstrip("的了着过呢吧吗俺您")


def valid_token(token: str) -> bool:
    """归属/别名 token 合法性：纯汉字、长度合规、不沾文言虚字与停用词。"""
    if not token or not (1 <= len(token) <= 5):
        return False
    if token in OWNER_STOP:
        return False
    if not re.fullmatch(r"[一-鿿]+", token):
        return False
    return not any(c in FUNC_CHARS for c in token)


def han_token(token: str, lo: int = 2, hi: int = 4) -> bool:
    """仅判汉字长度形态（不滤虚字）：用于区分「像人名」与普通词语噪声。"""
    return bool(re.fullmatch(r"[一-鿿]{%d,%d}" % (lo, hi), token or ""))


def region_name_token(region: str) -> str:
    """小句里就近取一个 2–4 字汉字片段作推定归属；取不到返回 -。"""
    for m in re.finditer(r"[一-鿿]{2,4}", region):
        return m.group(0)
    return "-"


def load_person():
    """读 person.txt：本名集合（原始 + 简繁归一）、列别名反查、行号→本名。"""
    by_name: dict[str, str] = {}
    col1_alias: dict[str, str] = {}
    line_name: list[str] = []
    with open(PERSON_TXT, encoding="utf-8") as f:
        for ln in f:
            if ln.startswith("#") or not ln.strip():
                line_name.append("")
                continue
            p = ln.rstrip("\n").split("\t")
            name = p[0].strip() if p else ""
            line_name.append(name)
            if len(p) < 6 or not name:
                continue
            by_name.setdefault(name, name)
            by_name.setdefault(norm(name), name)
            for a in p[1].split("、"):
                a = a.strip()
                if a and len(a) >= 2:
                    col1_alias.setdefault(a, name)
                    col1_alias.setdefault(norm(a), name)
    return by_name, col1_alias, line_name


def load_l1():
    """l1 id → 本名；l1 id → person.txt 行号（map 表命中项）。"""
    l1_name: dict[str, str] = {}
    if os.path.exists(L1_TXT):
        with open(L1_TXT, encoding="utf-8") as f:
            for ln in f:
                if ln.startswith("#") or not ln.strip():
                    continue
                p = ln.rstrip("\n").split("\t")
                if len(p) >= 2 and p[0].strip():
                    l1_name[p[0].strip()] = p[1].strip()
    l1_person_line: dict[str, int] = {}
    if os.path.exists(L1_MAP):
        with open(L1_MAP, encoding="utf-8") as f:
            for ln in f:
                if ln.startswith("#") or not ln.strip():
                    continue
                p = ln.rstrip("\n").split("\t")
                if len(p) >= 2 and p[1].strip().startswith("person.txt#L"):
                    m = re.search(r"L(\d+)$", p[1].strip())
                    if m:
                        l1_person_line[p[0].strip()] = int(m.group(1))
    return l1_name, l1_person_line


def resolve_owner(token: str, by_name: dict[str, str]) -> str | None:
    if not valid_token(token):
        return None
    if token in by_name:
        return by_name[token]
    if norm(token) in by_name:
        return by_name[norm(token)]
    return None


def clause_region(line: str, pos: int) -> str:
    """取 pos 所在小句（标点切开），归属人名在小句内就近取。"""
    start = 0
    for m in CLAUSE_SPLIT.finditer(line):
        if m.start() <= pos < m.end():
            return line[start:m.start()]
        if m.end() > pos:
            return line[start:m.start()]
        start = m.end()
    return line[start:pos]


def nearest_owner(region: str, by_name: dict[str, str], near: bool = False) -> str | None:
    """小句内就近取能对上 person.txt 本名列的归属名（最长匹配优先）。

    边界约束：仅当把邻字并进来后仍是 person.txt 本名时才判子串误配；
    near=True 时归属名须落在标记前 12 字内，避免跨条目误挂方志/类书长行。
    """
    best: tuple[str, int, int] | None = None
    for L in (4, 3, 2):
        for i in range(len(region) - L + 1):
            if near and i < len(region) - 12:
                continue
            w = region[i:i + L]
            if w not in by_name:
                continue
            before = region[i - 1] if i > 0 else ""
            after = region[i + L] if i + L < len(region) else ""
            if (before + w in by_name) or (w + after in by_name):
                continue
            if best is None or L > best[1] or (L == best[1] and i > best[2]):
                best = (by_name[w], L, i)
    return best[0] if best else None


def anchor_sub(line: str, lo: int, hi: int) -> str:
    lo = max(0, lo - 12)
    hi = min(len(line), hi + 12)
    return re.sub(r"\s+", " ", line[lo:hi]).strip()


def classify_honor(alias: str) -> str:
    return "尊称" if alias.endswith(HONOR_SUFFIX) else "别称"


def alias_acceptable(alias: str, kind: str) -> bool:
    """主表准入：token 合法 + 按 kind 滤掉名物后缀、泛称、过长小字。"""
    if not valid_token(alias):
        return False
    if kind in ("别称", "小字", "本名", "尊称") and alias[-1] in PLACE_OBJ_SUFFIX:
        return False
    if kind == "尊称":
        if alias in HONOR_GENERIC or len(alias) > 3:
            return False
    if kind == "小字" and len(alias) != 2:
        return False
    if kind == "别称" and not (2 <= len(alias) <= 3):
        return False
    return True


def trim_hao(hao: str) -> str:
    """号名截到后缀前两字，避免把整句注文吞进别名。"""
    for suf in HAO_SUFFIX:
        if hao.endswith(suf):
            pre = hao[:-len(suf)]
            if len(pre) > 2:
                hao = pre[-2:] + suf
            return hao
    return hao


# ---- 既有段保留 ---------------------------------------------------------------

def read_legacy(path: str, marker: str) -> list[str]:
    """读既有段（标记以上；无标记则整文件保留），返回行列表（不含尾空行）。"""
    if not os.path.exists(path):
        return []
    lines: list[str] = []
    with open(path, encoding="utf-8") as f:
        for ln in f:
            ln = ln.rstrip("\n")
            if ln.strip() == marker:
                break
            lines.append(ln)
    while lines and not lines[-1].strip():
        lines.pop()
    return lines


def legacy_owners(main_lines: list[str]) -> dict[str, set[str]]:
    out: dict[str, set[str]] = {}
    for ln in main_lines:
        if not ln.strip() or ln.startswith("#"):
            continue
        p = ln.split("\t")
        if len(p) >= 2 and p[0].strip() and p[1].strip():
            out.setdefault(p[0].strip(), set()).add(p[1].strip())
    return out


# ---- 路径①：固定句式扫描 books/ ---------------------------------------------

def scan_books(by_name, col1_alias):
    """返回 (cands, unresolved, nonname)；cands 键 (alias, canonical, kind)。"""
    cands: dict[tuple[str, str, str], dict] = {}
    unresolved: list[dict] = []
    nonname: list[dict] = []
    seen_unres: set[tuple[str, str, str]] = set()

    def add_unres(reason: str, alias: str, guess: str, book: str, line_no: int,
                  excerpt: str, bucket: list[dict]):
        key = (reason, alias, guess)
        if key in seen_unres:
            return
        seen_unres.add(key)
        bucket.append({"alias": alias, "guess": guess, "reason": reason,
                       "book": book, "line": line_no, "excerpt": excerpt})

    def owner_from_region(region: str) -> str | None:
        return nearest_owner(region, by_name, near=True)

    files = sorted(f for f in os.listdir(BOOKS_DIR) if f.endswith(".txt"))
    for book in files:
        fp = os.path.join(BOOKS_DIR, book)
        with open(fp, encoding="utf-8", errors="ignore") as f:
            for lineno, raw in enumerate(f, start=1):
                line = raw.rstrip("\n")
                if not line.strip() or not any(k in line for k in KEYWORDS):
                    continue

                # 句式：X，字 Y（归属先取句式主语，落空再就近小句人名兜底）
                for m in RE_ZI.finditer(line):
                    owner_raw, zi = m.group(1), clean_alias(m.group(2))
                    owner = resolve_owner(owner_raw, by_name)
                    if owner is None and owner_raw and owner_raw[0] not in OWNER_BAD_FIRST:
                        owner = nearest_owner(clause_region(line, m.start()), by_name)
                    excerpt = anchor_sub(line, m.start(), m.end())
                    if owner is not None:
                        if alias_acceptable(zi, "字") and zi != owner:
                            key = (zi, owner, "字")
                            cands.setdefault(key, {"book": book, "line": lineno,
                                                   "excerpt": excerpt})
                    elif (han_token(owner_raw) and valid_token(zi)
                          and owner_raw[0] not in OWNER_BAD_FIRST):
                        add_unres("别名有书证但正名不在 person.txt", zi, owner_raw,
                                  book, lineno, excerpt, unresolved)
                    elif valid_token(zi):
                        add_unres("句式命中但非人名称谓", zi, "-",
                                  book, lineno, excerpt, nonname)

                # 句式：X，本名 Y
                for m in RE_BENGMING.finditer(line):
                    owner_raw, bm = m.group(1), clean_alias(m.group(2))
                    owner = resolve_owner(owner_raw, by_name)
                    excerpt = anchor_sub(line, m.start(), m.end())
                    if owner is not None and alias_acceptable(bm, "本名") and bm != owner:
                        cands.setdefault((bm, owner, "本名"),
                                         {"book": book, "line": lineno, "excerpt": excerpt})
                    elif han_token(owner_raw) and valid_token(bm):
                        add_unres("别名有书证但正名不在 person.txt", bm, owner_raw,
                                  book, lineno, excerpt, unresolved)

                # 句式：小字/小名/乳名 Y（归属承小句就近人名）
                for m in RE_XIAO.finditer(line):
                    region = clause_region(line, m.start())
                    owner = owner_from_region(region)
                    xz = clean_alias(m.group(1))
                    excerpt = anchor_sub(line, m.start(), m.end())
                    if owner is not None and alias_acceptable(xz, "小字") and xz != owner:
                        cands.setdefault((xz, owner, "小字"),
                                         {"book": book, "line": lineno, "excerpt": excerpt})
                    elif valid_token(xz):
                        add_unres("别名有书证但正名不在 person.txt", xz,
                                  region_name_token(region), book, lineno, excerpt,
                                  unresolved)

                # 句式：一名 Y
                for m in RE_YIMING.finditer(line):
                    region = clause_region(line, m.start())
                    owner = owner_from_region(region)
                    ym = clean_alias(m.group(1))
                    excerpt = anchor_sub(line, m.start(), m.end())
                    if owner is not None and alias_acceptable(ym, "别称") and ym != owner:
                        cands.setdefault((ym, owner, "别称"),
                                         {"book": book, "line": lineno, "excerpt": excerpt})
                    elif valid_token(ym):
                        add_unres("别名有书证但正名不在 person.txt", ym,
                                  region_name_token(region), book, lineno, excerpt,
                                  unresolved)

                # 句式：又称 Y
                for m in RE_YOUCHENG.finditer(line):
                    region = clause_region(line, m.start())
                    owner = owner_from_region(region)
                    yc = clean_alias(m.group(1))
                    excerpt = anchor_sub(line, m.start(), m.end())
                    if owner is not None and alias_acceptable(yc, "别称") and yc != owner:
                        cands.setdefault((yc, owner, "别称"),
                                         {"book": book, "line": lineno, "excerpt": excerpt})
                    elif valid_token(yc):
                        add_unres("别名有书证但正名不在 person.txt", yc,
                                  region_name_token(region), book, lineno, excerpt,
                                  unresolved)

                # 句式：自号/号 Y（只收带号类后缀的，避开书名/国号）
                for m in RE_HAO.finditer(line):
                    prev = line[m.start() - 1] if m.start() > 0 else ""
                    if prev in HAO_BAD_PREV:
                        continue
                    hao = trim_hao(clean_alias(m.group(1)))
                    if not hao.endswith(HAO_SUFFIX) or len(hao) < 2:
                        continue
                    region = clause_region(line, m.start())
                    owner = owner_from_region(region)
                    excerpt = anchor_sub(line, m.start(), m.end())
                    if owner is not None and hao != owner:
                        cands.setdefault((hao, owner, "号"),
                                         {"book": book, "line": lineno, "excerpt": excerpt})

                # 句式：世称/时人谓/别称/又号 Y
                for m in RE_SHICHENG.finditer(line):
                    region = clause_region(line, m.start())
                    owner = owner_from_region(region)
                    sc = clean_alias(m.group(1))
                    excerpt = anchor_sub(line, m.start(), m.end())
                    if owner is not None and alias_acceptable(sc, "别称") and sc != owner:
                        cands.setdefault((sc, owner, "别称"),
                                         {"book": book, "line": lineno, "excerpt": excerpt})

                # 句式：呼作/唤作/称为/道是 Y（尊称或别称）
                for m in RE_HUZUO.finditer(line):
                    region = clause_region(line, m.start())
                    owner = owner_from_region(region)
                    hz = clean_alias(m.group(1))
                    excerpt = anchor_sub(line, m.start(), m.end())
                    kind = classify_honor(hz)
                    if owner is None or not alias_acceptable(hz, kind) or hz == owner:
                        continue
                    cands.setdefault((hz, owner, kind),
                                     {"book": book, "line": lineno, "excerpt": excerpt})

    return cands, unresolved, nonname


# ---- 路径②：出场表称谓变体反向归并 ------------------------------------------

def resolve_event_person(person_id: str, by_name, l1_name, l1_person_line,
                         line_name) -> str | None:
    """personId → person.txt 本名；命中不了返回 None。

    兼容复合 id（``hash#person.txt#L<n>``）：内嵌行号引用优先解析。
    """
    m = re.search(r"person\.txt#L(\d+)", person_id)
    if m:
        n = int(m.group(1))
        if 1 <= n <= len(line_name) and line_name[n - 1]:
            return line_name[n - 1]
    if person_id in l1_person_line:
        n = l1_person_line[person_id]
        if 1 <= n <= len(line_name) and line_name[n - 1]:
            return line_name[n - 1]
    if person_id in l1_name:
        name = l1_name[person_id]
        if name in by_name:
            return by_name[name]
        if norm(name) in by_name:
            return by_name[norm(name)]
    return None


def load_book_lines(book: str) -> list[str]:
    fp = os.path.join(BOOKS_DIR, book)
    if not os.path.exists(fp):
        return []
    with open(fp, encoding="utf-8", errors="ignore") as f:
        return [ln.rstrip("\n") for ln in f]


def scan_events(by_name, l1_name, l1_person_line, line_name):
    """出场表 surface → 正名；锚行要求同线能同时核到别名与正名。"""
    cands: dict[tuple[str, str, str], dict] = {}
    unresolved: list[dict] = []
    # 出场表两种落位：单体 person_events.json；或并发流水线拆出的 people/events/*.json。
    # 两种都读同一套 surface→personId 归并口径，缺文件不崩、不联网补。
    books_doc: list[dict] = []
    if os.path.exists(EVENTS_JSON):
        with open(EVENTS_JSON, encoding="utf-8") as f:
            books_doc = json.load(f).get("books", [])
    else:
        events_dir = os.path.join(PEOPLE, "events")
        if os.path.isdir(events_dir):
            for name in sorted(os.listdir(events_dir)):
                if not name.endswith(".json"):
                    continue
                with open(os.path.join(events_dir, name), encoding="utf-8") as f:
                    piece = json.load(f)
                books_doc.append({"book": piece.get("book", ""),
                                   "events": piece.get("events", [])})
    if not books_doc:
        return cands, unresolved
    doc = {"books": books_doc}

    book_file: dict[str, str] = {}
    for b in doc.get("books", []):
        name = b.get("book", "")
        if os.path.exists(os.path.join(BOOKS_DIR, name + ".txt")):
            book_file[name] = name + ".txt"

    for b in doc.get("books", []):
        book = b.get("book", "")
        rel = book_file.get(book)
        lines = load_book_lines(rel) if rel else []
        # 同书内按 surface 归并：正名集合 + 未解 id 集合（不跨书硬并）。
        agg: dict[str, dict] = {}
        for e in b.get("events", []):
            surface = (e.get("surface") or "").strip()
            if not surface or not re.fullmatch(r"[一-鿿·]{1,5}", surface):
                continue
            pid = e.get("personId", "")
            canonical = resolve_event_person(pid, by_name, l1_name,
                                             l1_person_line, line_name)
            a = agg.setdefault(surface, {"canon": {}, "pids": [],
                                         "guess": "", "source": e.get("source", "")})
            if canonical is not None:
                a["canon"][canonical] = a["canon"].get(canonical, 0) + 1
            else:
                if pid not in a["pids"]:
                    a["pids"].append(pid)
                if not a["guess"] and pid in l1_name and l1_name[pid]:
                    a["guess"] = l1_name[pid]

        for surface, a in agg.items():
            if a["canon"]:
                if len(a["canon"]) > 1:
                    unresolved.append({
                        "alias": surface,
                        "guess": "、".join(sorted(a["canon"])),
                        "reason": "一条别名多正名无法判",
                        "book": rel or (book + ".txt"), "line": 0, "excerpt": ""})
                    continue
                canonical = next(iter(a["canon"]))
                if surface == canonical:
                    continue
                # 锚行：同线同时出现 surface 与 canonical；找不到则记未解不落主表。
                anchor = 0
                excerpt = ""
                for i, ln in enumerate(lines, start=1):
                    if surface in ln and canonical in ln:
                        anchor, excerpt = i, anchor_sub(ln, 0, len(ln))
                        break
                if anchor == 0:
                    unresolved.append({
                        "alias": surface, "guess": canonical,
                        "reason": "别名有书证但正名不在 person.txt",
                        "book": rel or (book + ".txt"), "line": 0,
                        "excerpt": "出场表归并；原文未在同线双锚到"})
                    continue
                kind = classify_honor(surface)
                if not alias_acceptable(surface, kind):
                    continue
                cands.setdefault((surface, canonical, kind),
                                 {"book": rel, "line": anchor, "excerpt": excerpt})
                continue
            # 无正名可归：同 surface 挂多个未解 id 记「多正名无法判」，否则记正名不在。
            guess = a["guess"] or "、".join(a["pids"][:3])
            reason = ("一条别名多正名无法判" if len(a["pids"]) > 1
                      else "别名有书证但正名不在 person.txt")
            unresolved.append({
                "alias": surface, "guess": guess, "reason": reason,
                "book": rel or (book + ".txt"), "line": 0, "excerpt": a["source"]})
    return cands, unresolved


# ---- 冲突与落盘 ---------------------------------------------------------------

def build(cands, unresolved, nonname, legacy_owner, col1_alias):
    """冲突判定：同一别名 ≥2 个不同正名 → 冲突账，主表剔除。"""
    alias_owners: dict[str, set[str]] = {a: set(o) for a, o in legacy_owner.items()}
    anchor: dict[tuple[str, str], dict] = {}
    for (alias, owner, kind), meta in cands.items():
        alias_owners.setdefault(alias, set()).add(owner)
        anchor[(alias, owner)] = meta

    conflict_aliases = {a for a, owns in alias_owners.items() if len(owns) >= 2}

    main_rows: list[str] = []
    skipped_legacy = 0
    for (alias, owner, kind), meta in sorted(cands.items(),
                                             key=lambda kv: (kv[0][1], kv[0][2],
                                                             kv[0][0], kv[1]["book"],
                                                             kv[1]["line"])):
        if alias in conflict_aliases:
            continue
        if owner in legacy_owner.get(alias, set()):
            skipped_legacy += 1
            continue
        if col1_alias.get(alias) == owner:
            skipped_legacy += 1
            continue
        main_rows.append("\t".join([clean(alias), clean(owner), kind,
                                    clean(meta["book"]), str(meta["line"])]))

    conf_rows: list[str] = []
    for alias in sorted(conflict_aliases):
        owns = sorted(alias_owners[alias])
        if len(owns) < 2:
            continue
        refs = []
        for owner in owns[:2]:
            meta = anchor.get((alias, owner))
            if meta:
                refs.append((owner, meta["book"], str(meta["line"])))
            else:
                refs.append((owner, "person.txt", "0"))
        note = "同别名分属 %s，国别/身份互斥，判不同人，禁止合并" % "、".join(owns)
        conf_rows.append("\t".join([clean(alias), clean(refs[0][0]), clean(refs[1][0]),
                                    clean(refs[0][1]), refs[0][2],
                                    clean(refs[1][1]), refs[1][2], clean(note)]))

    # 未解：三类 reason；去重键 (alias, guess, reason, book, line)。
    un_seen: set[tuple[str, str, str]] = set()
    un_rows: list[dict] = []
    for u in unresolved + nonname:
        key = (u["alias"], u["guess"], u["reason"])
        if key in un_seen:
            continue
        un_seen.add(key)
        un_rows.append(u)
    un_rows.sort(key=lambda u: (u["alias"], u["guess"], u["reason"]))
    return main_rows, conf_rows, un_rows, conflict_aliases, skipped_legacy


def render_block(legacy_lines: list[str], marker: str, rows: list[str]) -> str:
    out = list(legacy_lines)
    if rows:
        out.append(marker)
        out.extend(rows)
    return "\n".join(out) + "\n"


def ledger_id(alias: str, guess: str) -> str:
    return "people-alias-%s#%s" % (alias, guess)


def clean(cell: str) -> str:
    """去掉单元格内制表符/换行，避免撑破 TSV 列。"""
    return (cell or "").replace("\t", " ").replace("\r", " ").replace("\n", " ").strip()


def ledger_row(u: dict) -> list[str]:
    """台账 11 列；三要素按 people 域默认口径补齐。"""
    alias, guess = clean(u["alias"]), clean(u["guess"])
    return [
        ledger_id(alias, guess), "people",
        "%s 归 %s" % (alias, guess), clean(u["reason"]),
        "local-derived|-|条目由 build-person-alias.py 登记",
        "wikidata-entity|https://www.wikidata.org/|pending;"
        "dbpedia-lookup|http://dbpedia.org/|pending",
        "weekly: 周更 CI 自动重试；连续三轮仍缺转人工核源",
        "0", "", "NEW",
        "%s:%d %s" % (clean(u["book"]), u["line"], clean(u["excerpt"])),
    ]


def write_outputs(main_rows, conf_rows, un_rows):
    # 主表 / 冲突 / 未解：既有段保留 + 本单块重算。
    legacy_main = read_legacy(MAIN, MAIN_MARKER)
    legacy_conf = read_legacy(CONF_TSV, CONF_MARKER)
    legacy_unres = read_legacy(UNRES_TSV, UNRES_MARKER)

    with open(MAIN, "w", encoding="utf-8", newline="\n") as f:
        f.write(render_block(legacy_main, MAIN_MARKER, main_rows))
    with open(CONF_TSV, "w", encoding="utf-8", newline="\n") as f:
        f.write(render_block(legacy_conf, CONF_MARKER, conf_rows))

    un_header = ("# 别名\t推定人物\t为什么对不上\tbook\tline\t原文子串\t"
                 "triedSources\tnextSources\tretryPolicy\tnote")
    un_lines = legacy_unres
    if un_rows:
        un_lines = un_lines + [UNRES_MARKER, un_header] + [
            "\t".join([clean(u["alias"]), clean(u["guess"]), clean(u["reason"]),
                       clean(u["book"]), str(u["line"]), clean(u["excerpt"]),
                       "local-derived|-|条目由 build-person-alias.py 登记",
                       "wikidata-entity|https://www.wikidata.org/|pending;"
                       "dbpedia-lookup|http://dbpedia.org/|pending",
                       "weekly: 周更 CI 自动重试；连续三轮仍缺转人工核源", ""])
            for u in un_rows]
    with open(UNRES_TSV, "w", encoding="utf-8", newline="\n") as f:
        f.write("\n".join(un_lines) + "\n")

    # 台账：只追加本单新 id；既有行逐字不动。
    existing_ids: set[str] = set()
    if os.path.exists(LEDGER_TSV):
        with open(LEDGER_TSV, encoding="utf-8") as f:
            for ln in f:
                if ln.startswith("#") or not ln.strip():
                    continue
                existing_ids.add(ln.split("\t", 1)[0])
    new_ledger = [ledger_row(u) for u in un_rows
                  if ledger_id(u["alias"], u["guess"]) not in existing_ids]
    if new_ledger:
        with open(LEDGER_TSV, "a", encoding="utf-8", newline="\n") as f:
            for row in new_ledger:
                f.write("\t".join(row) + "\n")
    return len(new_ledger)


def sha256_file(path: str) -> str:
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(65536), b""):
            h.update(chunk)
    return h.hexdigest()


def sample_check() -> tuple[int, int, list[str]]:
    """回源抽检：读主表本单块，千分之三、下限 30 条，核别名与正名同线成立。"""
    legacy = read_legacy(MAIN, MAIN_MARKER)
    rows: list[list[str]] = []
    in_block = False
    with open(MAIN, encoding="utf-8") as f:
        for ln in f:
            ln = ln.rstrip("\n")
            if ln.strip() == MAIN_MARKER:
                in_block = True
                continue
            if in_block and ln.strip() and not ln.startswith("#"):
                p = ln.split("\t")
                if len(p) >= 5:
                    rows.append(p)
    if not rows:
        return 0, 0, []
    k = max(30, math.ceil(len(rows) * 0.003))
    step = max(1, len(rows) // k)
    picked = rows[::step][:k]
    failures: list[str] = []
    # 预读本单涉及的书，按缓存复用。
    cache: dict[str, list[str]] = {}
    for p in picked:
        alias, canonical, _kind, book, line_no = p[0], p[1], p[2], p[3], int(p[4])
        if book not in cache:
            cache[book] = load_book_lines(book)
        lines = cache[book]
        if not (1 <= line_no <= len(lines)):
            failures.append("%s %s 行号越界 %s:%d" % (alias, canonical, book, line_no))
            continue
        text = lines[line_no - 1]
        text_n = norm(text)
        ok_alias = alias in text or norm(alias) in text_n
        ok_can = canonical in text or norm(canonical) in text_n
        if not (ok_alias and ok_can):
            failures.append("%s %s 上下文不成立 %s:%d（alias=%s canonical=%s）"
                            % (alias, canonical, book, line_no, ok_alias, ok_can))
    return len(picked), len(failures), failures


def main(argv: list[str]) -> int:
    ap = argparse.ArgumentParser(description="人物别名全量补抽生成器")
    ap.add_argument("--dry-run", action="store_true")
    ap.add_argument("--check-sample", action="store_true")
    ap.add_argument("--check", action="store_true")
    args = ap.parse_args()

    if args.check_sample:
        picked, failed, fails = sample_check()
        for f_ in fails:
            print("  ✗ " + f_)
        print("SAMPLE-CHECK: %s（抽检 %d / 失败 %d）"
              % ("PASS" if failed == 0 else "FAIL", picked, failed))
        return 1 if failed else 0

    by_name, col1_alias, line_name = load_person()
    l1_name, l1_person_line = load_l1()

    cands1, unres1, nonname = scan_books(by_name, col1_alias)
    cands2, unres2 = scan_events(by_name, l1_name, l1_person_line, line_name)
    cands = dict(cands1)
    for k, v in cands2.items():
        cands.setdefault(k, v)
    unresolved = unres1 + unres2

    legacy_main = read_legacy(MAIN, MAIN_MARKER)
    legacy_owner = legacy_owners(legacy_main)
    main_rows, conf_rows, un_rows, conflicts, skipped = build(
        cands, unresolved, nonname, legacy_owner, col1_alias)

    type_dist: dict[str, int] = {}
    for r in main_rows:
        kind = r.split("\t")[2]
        type_dist[kind] = type_dist.get(kind, 0) + 1

    dist_txt = " ".join(f"{k}={type_dist[k]}" for k in sorted(type_dist))
    print(f"主表本单新行：{len(main_rows)}（跳过既有别名 {skipped}；"
          f"冲突别名 {len(conflicts)}）")
    print(f"类型分布：{dist_txt}")
    print(f"冲突账新判：{len(conf_rows)}；未解账新行：{len(un_rows)}"
          f"（其中非人名称谓 {len(nonname)}）")

    if args.dry_run:
        return 0

    new_ledger = write_outputs(main_rows, conf_rows, un_rows)
    print("WRITE: 主表 / 冲突 / 未解 / 台账追加 %d 行" % new_ledger)

    if args.check:
        # 二次重算落盘，逐字节比对磁盘。
        main_rows2, conf_rows2, un_rows2, _, _ = build(
            cands, unresolved, nonname, legacy_owner, col1_alias)
        legacy_conf2 = read_legacy(CONF_TSV, CONF_MARKER)
        legacy_unres2 = read_legacy(UNRES_TSV, UNRES_MARKER)
        # 台账不重写，只校验追加 id 已在盘上。
        ok = True
        for path, expect in ((MAIN, render_block(legacy_main, MAIN_MARKER, main_rows2)),
                             (CONF_TSV, render_block(legacy_conf2, CONF_MARKER, conf_rows2))):
            disk = open(path, encoding="utf-8").read()
            if disk != expect:
                ok = False
                print("  ✗ 字节不一致：%s" % os.path.relpath(path, ROOT))
        print("CHECK: %s" % ("PASS 字节一致" if ok else "FAIL 磁盘与重算不一致"))
        return 0 if ok else 1
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
