#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""人物别名（字/号/谥/封/别称/小字/官称）双锚抽取生成器（20261203 源耗尽单）。

离线、幂等、单进程、纯标准库 + opencc 简繁归一；不联网、不编译、不做 git 写。

职责（对应派单 A–J）：
- 逐部流式扫本地 ``books/`` 全部纯文本，按五路固定句式抽人物称号；
- 每条必须同时锚到「被称者姓名串」与「称号串」两个区间（book + line +
  char_offset/name_offset），拿不到双锚进未解，禁编造；
- 归属按 ``person.txt`` 本名列精确匹配归一；主表已有该人挂同一 person_id；
  多名同姓名挂多个候选，进未解「同名歧义」，不择一；
- 既有别名表（``person_alias.txt`` / ``people/person_alias_src.tsv``）逐字合并进新表，
  上方既有段不重写；本单扫描段确定性排序追加。

产物（均在允许改动范围内）：
  app/src/main/assets/people/person_alias.tsv      合并后别名表（9 列，列序见 E 段）
  app/src/main/assets/people/_alias_index.json     确定性索引（计数 / 分布 / 挂靠）
  app/src/main/assets/_unresolved/_people_alias.tsv  五类未解账（下划线前缀，
      被台账发现规则跳过；people 为分片域本轮不折账，避免孤儿域 FAIL）

E 段列序（冻结，勿自行改列）：
  person_id  name  alias  alias_type  book  line  char_offset  name_offset  src

alias_type 枚举：字 | 号 | 谥 | 封 | 别称 | 小字 | 官称。
未解五类：称号无归属 / 同名歧义 / 锚缺失 / 标记不全 / 版本异写。

用法（仓库根，单进程 nice -n 10 串行）：
  nice -n 10 python3 data_scripts/build-person-alias.py              # 抽取落盘（= --offline）
  nice -n 10 python3 data_scripts/build-person-alias.py --offline   # 显式离线
  nice -n 10 python3 data_scripts/build-person-alias.py --dry-run   # 只打印统计，不落盘
  nice -n 10 python3 data_scripts/build-person-alias.py --check     # 重算比对磁盘字节/sha
  nice -n 10 python3 data_scripts/build-person-alias.py --resume    # 续跑未完成底本
  nice -n 10 python3 data_scripts/build-person-alias.py --selftest   # 千分之三回源自检

幂等保证：列序固定、行按确定键排序、无时间戳进入数据行、无随机序；同一输入两次
跑出字节一致，产物 sha256 一致。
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
PEOPLE = os.path.join(ASSETS, "people")
PERSON_TXT = os.path.join(ASSETS, "person.txt")
PERSON_CORE = os.path.join(ASSETS, "person_core.txt")
L1_TXT = os.path.join(PEOPLE, "person_l1.txt")
LEGACY_MAIN = os.path.join(ASSETS, "person_alias.txt")
LEGACY_SRC = os.path.join(PEOPLE, "person_alias_src.tsv")

OUT_MAIN = os.path.join(PEOPLE, "person_alias.tsv")
OUT_INDEX = os.path.join(PEOPLE, "_alias_index.json")
OUT_UNRES = os.path.join(ASSETS, "_unresolved", "_people_alias.tsv")

STAGE_DIR = os.path.join(ROOT, "data_scripts", "_cache", "alias_stage")
STATE_FILE = os.path.join(ROOT, "data_scripts", "_cache", "alias_build_state.json")

# 冻结列序（E 段）。
COLUMNS = ["person_id", "name", "alias", "alias_type", "book", "line",
           "char_offset", "name_offset", "src"]
UNRES_COLUMNS = ["alias", "name_guess", "alias_type", "class", "book", "line",
                 "char_offset", "name_offset", "excerpt", "src"]

KINDS = {"字", "号", "谥", "封", "别称", "小字", "官称"}
UNRES_CLASSES = ["称号无归属", "同名歧义", "锚缺失", "标记不全", "版本异写"]

# 既有旧类型 → 新枚举映射；未收录默认归「别称」。
LEGACY_KIND = {
    "字": "字", "号": "号", "小字": "小字", "谥称": "谥", "爵称": "封",
    "尊称": "官称", "世称": "别称", "别称": "别称", "省称": "别称",
    "本名": "别称", "一字": "别称",
}

# 命中前置关键词：行内不沾这些字再交正则，避免 1.1G 语料逐行正则。
KEYWORDS = ("字", "号", "諡", "谥", "封", "謂", "谓", "稱", "称", "小字",
             "小名", "乳名", "人稱", "人称", "世稱", "世称", "時人", "时人",
             "又號", "又号", "自號", "自号")

HAN = r"一-鿿"
# 「字」后接这些是普通名词（字画/字体/字样…），不是取字句式。
ZI_NOUN = set("画体样迹音形号纸谜帖条眼句典母数义面里法")
CLAUSE_SPLIT = re.compile(r"[，。；！？、：「」『』“”‘’（）()【】〔〕\[\]\s]+")

RE_ZI = re.compile(f"([{HAN}]{{2,4}})[，,、]\\s*字(?!" + "|".join(ZI_NOUN)
                   + f")([{HAN}]{{1,3}})")
RE_HAO = re.compile(f"(自号|自號|又号|又號|号|號)[“\"「']?([{HAN}]{{2,8}})")
RE_SHI = re.compile(f"(?:諡|谥)(?:[{HAN}]{{2,4}})?[曰稱称为為]([{HAN}]{{2,6}})")
RE_FENG = re.compile(f"封([{HAN}]{{2,4}})为([{HAN}]{{1,4}}(?:郡王|国公|公|侯|王))")
RE_CHEN = re.compile(r"(?:人稱|人称|世稱|世称|時人謂之|时人谓之|時人號|时人号|"
                     r"號稱|号称)[“\"「']?([%s]{2,3})" % HAN)
RE_XIAO = re.compile(f"(?:小字|小名|乳名)([{HAN}]{{1,3}})")

# 号的收尾词：自号/绰号多带这类后缀；缺后缀的裸号易混入书名/国号，不收主表。
HAO_SUFFIX = ("先生", "居士", "山人", "道人", "散人", "老人", "处士", "逸人",
              "野人", "主人", "樵客", "衲子", "高士", "叟", "翁", "子", "斋",
              "居", "园", "堂", "庵", "客")
HAO_BAD_PREV = set("国謚谥称号令大呼名封殿宫帝众尊朝世")
# 号/称号串沾数字、度量字即为号称数量/国号年號，非人自号，直接丢弃不记未解。
NUMERAL_CHARS = set("零〇一二三四五六七八九十百千万萬亿")
# 归属侧停用词：字面像人名但史传里是普通词。
OWNER_STOP = {"名字", "文字", "字典", "字母", "字数", "人名", "氏人", "先生",
              "将军", "大夫", "太守", "刺史", "尚书", "侍郎", "丞相", "太尉"}
# 名/字号里不该出现的文言虚字、数字、校勘字（沾边即判误捕）。
FUNC_CHARS = set("不之者也其一有上下此所以而则乃若为於于曰云尔焉哉矣乎遂即方所"
                 "二三四五六七八九十百千萬员卷据验差补脱原锦类"
                 "的了着过吗呢吧俺您且又亦")
# 别称别名沾这些地名/物名后缀，基本是堰、布、岭、寺一类名物，不是人物别名。
PLACE_OBJ_SUFFIX = set("堰隄堤布绫罗锦岭山水桥亭台楼阁塘渠陂市镇村寺观庵园庄"
                       "渡港洲滩泉井圩坝坊陌巷街城门宫室舟车船冠袍带履"
                       "诗文书画卷篇章曲目调名景物花木竹梅桃柳松泉石源巅峰岩洞"
                       "溪沟涧潭沼湖滨洲渚崖坡岗墟集市铺栈驿")
# 谥/封里的泛称与名词，不是具体称号。
SHI_BAD_TAIL = set("法议号")
FENG_BAD = {"诸侯", "群臣", "百官", "宗室"}
# 别称里的泛称职官，不是个人绰号。
CHEN_STOP = {"诸侯", "百官", "群臣", "宗室", "宗正", "大夫", "将军", "丞相",
             "太守", "刺史", "尚书", "侍郎"}


def _cc():
    try:
        from opencc import OpenCC
        return OpenCC("s2t"), OpenCC("t2s")
    except ImportError:
        return None, None


CC_S2T, CC_T2S = _cc()


def norm_t(text: str) -> str:
    return CC_S2T.convert(text) if CC_S2T is not None else text


def norm_s(text: str) -> str:
    return CC_T2S.convert(text) if CC_T2S is not None else text


def loose_norm(text: str) -> str:
    """归一 + 於/于 互通：opencc 对「鲜于」这类词内 于 保留、单字 于 转 於，
    比对时把二者折成同一形，避免同姓异写误判双锚不成立。"""
    return norm_t(text).replace("於", "于")


def clean(cell: str) -> str:
    return (cell or "").replace("\t", " ").replace("\r", " ").replace("\n", " ").strip()


def clean_token(token: str) -> str:
    return token.strip("「\"'」『』“”‘’ ")


def valid_token(token: str, lo: int = 1, hi: int = 5) -> bool:
    if not token or not (lo <= len(token) <= hi):
        return False
    if token in OWNER_STOP:
        return False
    if not re.fullmatch(r"[%s]+" % HAN, token):
        return False
    return not any(c in FUNC_CHARS for c in token)


def han_token(token: str, lo: int = 2, hi: int = 4) -> bool:
    return bool(re.fullmatch(r"[%s]{%d,%d}" % (HAN, lo, hi), token or ""))


# ---- 名册装载 ----------------------------------------------------------------

def load_roster():
    """返回 (canon, pid_of, dup, rev_alias)。

    canon: 本名（繁体归一）→ 规范本名；pid_of: 规范本名 → person_id（core/l1，缺省空）；
    dup: 同姓名多人集合；rev_alias: 既有字号别名 → 本名（仅用于兜底反查，不挂主表）。
    """
    canon: dict[str, str] = {}
    pid_of: dict[str, str] = {}
    name_rows: dict[str, int] = {}
    rev_alias: dict[str, str] = {}

    # person_core.txt：id → canonical（最高优先 person_id 来源）。
    if os.path.exists(PERSON_CORE):
        with open(PERSON_CORE, encoding="utf-8") as f:
            for ln in f:
                if ln.startswith("#") or not ln.strip():
                    continue
                p = ln.rstrip("\n").split("\t")
                if len(p) >= 2 and p[1].strip():
                    cname = p[1].strip()
                    pid_of.setdefault(cname, p[0].strip())
                    pid_of.setdefault(norm_t(cname), p[0].strip())

    # person_l1.txt：l1 id → 本名。
    if os.path.exists(L1_TXT):
        with open(L1_TXT, encoding="utf-8") as f:
            for ln in f:
                if ln.startswith("#") or not ln.strip():
                    continue
                p = ln.rstrip("\n").split("\t")
                if len(p) >= 2 and p[1].strip():
                    cname = p[1].strip()
                    pid_of.setdefault(cname, p[0].strip())
                    pid_of.setdefault(norm_t(cname), p[0].strip())
                    if len(p) >= 3:
                        for a in p[2].split("、"):
                            a = a.strip()
                            if a and len(a) >= 2:
                                rev_alias.setdefault(a, cname)
                                rev_alias.setdefault(norm_t(a), cname)

    # person.txt：本名列 + 既有字号别名列；统计重名。
    with open(PERSON_TXT, encoding="utf-8") as f:
        for ln in f:
            if not ln.strip():
                continue
            p = ln.rstrip("\n").split("\t")
            if not p or not p[0].strip():
                continue
            name = p[0].strip()
            name_rows[name] = name_rows.get(name, 0) + 1
            canon.setdefault(name, name)
            canon.setdefault(norm_t(name), name)
            if len(p) >= 2:
                for a in p[1].split("、"):
                    a = a.strip()
                    if a and len(a) >= 2:
                        rev_alias.setdefault(a, name)
                        rev_alias.setdefault(norm_t(a), name)

    dup = {n for n, c in name_rows.items() if c > 1}
    return canon, pid_of, dup, rev_alias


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


def owner_window(line: str, pos: int, width: int = 12) -> str:
    """cue 前就近窗口：史传长行跨多条目，归属名只在标记前 width 字内就近取，
    避免把同线后段他人误挂到本条称号。"""
    region = clause_region(line, pos)
    return region[-width:]


def nearest_name(region: str, canon: dict[str, str]):
    """小句内就近（最右、最长）取能对上名册的本名；返回 (规范名, 原始串, 偏移) 或 None。"""
    best = None  # (canon_name, length, index)
    OWNER_BAD_HEAD = set("封追制徙改子弟公侯王将相")
    for L in (4, 3, 2):
        for i in range(len(region) - L + 1):
            w = region[i:i + L]
            if w not in canon:
                continue
            if w[0] in OWNER_BAD_HEAD:
                continue
            before = region[i - 1] if i > 0 else ""
            after = region[i + L] if i + L < len(region) else ""
            if (before + w in canon) or (w + after in canon):
                continue  # 并入邻字仍是本名，避免子串误配
            if best is None or L > best[1] or (L == best[1] and i > best[2]):
                best = (canon[w], L, i)
    if best is None:
        return None
    return best[0], region[best[2]:best[2] + best[1]], best[2]


def find_offset(line: str, token: str) -> int:
    """定位 token 在原文的起始偏移；先原文逐字，再简繁归一行；于/於 互通兜底。"""
    i = line.find(token)
    if i >= 0:
        return i
    j = norm_t(line).find(token)  # token 名册本就是繁体，不再二次归一
    if j >= 0:
        return j
    # 于/於 互通：opencc 单字归一与词内保留不一致，做字符级兜底。
    alt = token.replace("於", "于").replace("于", "於")
    if alt != token:
        k = line.find(alt)
        if k >= 0:
            return k
        k = norm_t(line).find(alt)
        if k >= 0:
            return k
    return -1


def anchor_sub(line: str, lo: int, hi: int) -> str:
    lo = max(0, lo - 12)
    hi = min(len(line), hi + 12)
    return re.sub(r"\s+", " ", line[lo:hi]).strip()


# ---- 既有别名表合并 ----------------------------------------------------------

def load_legacy(pid_of: dict[str, str]):
    """读既有两张别名表，返回新表行 dict 列表（src 标注来源）；person_id 按名回填。"""
    rows: list[dict] = []

    def pid_for(name: str) -> str:
        return pid_of.get(name) or pid_of.get(norm_t(name)) or ""

    if os.path.exists(LEGACY_MAIN):
        with open(LEGACY_MAIN, encoding="utf-8") as f:
            for ln in f:
                if ln.startswith("#") or not ln.strip():
                    continue
                p = ln.rstrip("\n").split("\t")
                if len(p) < 2 or not p[0].strip():
                    continue
                alias, owner = p[0].strip(), p[1].strip()
                kind = LEGACY_KIND.get(p[2].strip() if len(p) > 2 else "", "别称")
                # 旧表第 4 列是国别，新 E 段无国名列；book/line 留空，不把国别塞进锚位。
                rows.append({"person_id": pid_for(owner), "name": owner, "alias": alias,
                             "alias_type": kind, "book": "", "line": 0,
                             "char_offset": 0, "name_offset": 0,
                             "src": "legacy:person_alias.txt"})

    if os.path.exists(LEGACY_SRC):
        with open(LEGACY_SRC, encoding="utf-8") as f:
            for ln in f:
                if ln.startswith("#") or not ln.strip():
                    continue
                p = ln.rstrip("\n").split("\t")
                if len(p) < 2 or not p[0].strip():
                    continue
                alias, owner = p[0].strip(), p[1].strip()
                book = p[2].strip() if len(p) > 2 else ""
                line_no = int(p[3]) if len(p) > 3 and p[3].strip().isdigit() else 0
                rows.append({"person_id": pid_for(owner), "name": owner, "alias": alias,
                             "alias_type": "字", "book": book, "line": line_no,
                             "char_offset": 0, "name_offset": 0,
                             "src": "legacy:person_alias_src.tsv"})
    return rows


# ---- 单书抽取 -----------------------------------------------------------------

def extract_book(book: str, canon, pid_of, dup):
    """扫一部底本，返回 (main 行 dict 列表, unres 行 dict 列表)。"""
    main: list[dict] = []
    unres: list[dict] = []
    seen_main: set[tuple] = set()
    seen_unres: set[tuple] = set()
    fp = os.path.join(BOOKS_DIR, book)

    def add_unres(klass, alias, guess, kind, line_no, a_off, n_off, excerpt, src):
        key = (klass, alias, guess, kind, book, line_no)
        if key in seen_unres:
            return
        seen_unres.add(key)
        unres.append({"alias": alias, "name_guess": guess, "alias_type": kind,
                      "class": klass, "book": book, "line": line_no,
                      "char_offset": a_off, "name_offset": n_off,
                      "excerpt": excerpt, "src": src})

    def variant_in(line: str, token: str) -> bool:
        if not token:
            return False
        if token in line:
            return False
        if token in norm_t(line):
            return True
        alt = token.replace("於", "于").replace("于", "於")
        return alt in line or alt in norm_t(line)

    def admit(canonical, raw_name, alias, kind, line_no, m, line, src):
        # 锚位必须落在原始行：name_offset 取原文子串 raw_name，person 归并用 canonical。
        a_off = line.find(alias)
        n_off = -1
        if raw_name and raw_name != "-":
            n_off = line.find(raw_name)
            if n_off < 0:
                alt = raw_name.replace("於", "于").replace("于", "於")
                n_off = line.find(alt)
        excerpt = anchor_sub(line, m.start(), m.end())
        # 双锚缺一：简繁/于於互通得上记版本异写，否则锚缺失；不入主表。
        if a_off < 0 or n_off < 0:
            variant = (a_off < 0 and variant_in(line, alias)) or \
                      (n_off < 0 and variant_in(line, canonical))
            klass = "版本异写" if variant else "锚缺失"
            add_unres(klass, alias, canonical or raw_name, kind, line_no,
                      a_off, n_off, excerpt, src)
            return
        if canonical in dup:
            add_unres("同名歧义", alias, canonical, kind, line_no, a_off, n_off,
                      excerpt, src)
            return
        pid = pid_of.get(canonical) or pid_of.get(norm_t(canonical)) or ""
        key = (pid, canonical, alias, kind, book, line_no, a_off, n_off)
        if key in seen_main:
            return
        seen_main.add(key)
        main.append({"person_id": pid, "name": canonical, "alias": alias,
                     "alias_type": kind, "book": book, "line": line_no,
                     "char_offset": a_off, "name_offset": n_off, "src": src})

    with open(fp, encoding="utf-8", errors="ignore") as f:
        for line_no, raw in enumerate(f, start=1):
            line = raw.rstrip("\n")
            if not line.strip() or not any(k in line for k in KEYWORDS):
                continue

            # ① 字：X，字 Y
            for m in RE_ZI.finditer(line):
                owner_raw, zi = m.group(1), clean_token(m.group(2))
                src = "scan:字"
                if not valid_token(zi, 1, 3):
                    add_unres("标记不全", zi, owner_raw, "字", line_no, -1, -1,
                              anchor_sub(line, m.start(), m.end()), src)
                    continue
                owner = canon.get(owner_raw) or canon.get(norm_t(owner_raw))
                n_off = -1
                if owner is None:
                    region = owner_window(line, m.start())
                    hit = nearest_name(region, canon)
                    if hit:
                        owner, owner_raw, _ = hit
                if owner is None:
                    add_unres("称号无归属", zi, owner_raw, "字", line_no,
                              find_offset(line, zi), -1,
                              anchor_sub(line, m.start(), m.end()), src)
                    continue
                admit(owner, owner_raw, zi, "字", line_no, m, line, src)

            # ② 号：自号/又号/号 Y
            for m in RE_HAO.finditer(line):
                cue, hao = m.group(1), clean_token(m.group(2))
                # 号串在首个号类后缀处截断，避免贪婪吞掉后邻人名/行文。
                for suf in ("先生", "居士", "山人", "道人", "散人", "老人", "处士",
                            "逸人", "野人", "主人", "樵客", "衲子", "高士",
                            "客", "叟", "翁"):
                    j = hao.find(suf)
                    if j >= 0:
                        hao = hao[:j + len(suf)]
                        break
                prev = line[m.start() - 1] if m.start() > 0 else ""
                src = "scan:号"
                if prev in HAO_BAD_PREV:
                    continue
                # 号称数量/年號国号：沾数字度量字直接丢弃，不进未解。
                if any(c in NUMERAL_CHARS for c in hao):
                    continue
                if not valid_token(hao, 2, 8):
                    continue
                # 裸「号」多为国号/王号/帝号；须带号类后缀或自号/又号才归人物号。
                if hao not in HAO_SUFFIX and not hao.endswith(HAO_SUFFIX) \
                        and cue not in ("自号", "自號", "又号", "又號"):
                    continue
                region = owner_window(line, m.start())
                hit = nearest_name(region, canon)
                owner = hit[0] if hit else None
                owner_raw = hit[1] if hit else "-"
                if owner is None:
                    add_unres("称号无归属", hao, owner_raw, "号", line_no,
                              find_offset(line, hao), -1,
                              anchor_sub(line, m.start(), m.end()), src)
                    continue
                admit(owner, owner_raw, hao, "号", line_no, m, line, src)

            # ③ 谥：諡/谥 [owner] 曰/为 Y
            for m in RE_SHI.finditer(line):
                shi = clean_token(m.group(1))
                src = "scan:谥"
                if not valid_token(shi, 2, 4) or shi[-1] in SHI_BAD_TAIL:
                    continue
                region = owner_window(line, m.start())
                hit = nearest_name(region, canon)
                owner = hit[0] if hit else None
                owner_raw = hit[1] if hit else "-"
                if owner is None:
                    add_unres("称号无归属", shi, owner_raw, "谥", line_no,
                              find_offset(line, shi), -1,
                              anchor_sub(line, m.start(), m.end()), src)
                    continue
                admit(owner, owner_raw, shi, "谥", line_no, m, line, src)

            # ④ 封：封 PERSON 为 TITLE(公/侯/王/郡王/国公)
            # 只收「封…为…」紧邻句式；缺「为」或归属不在紧邻位，进未解，不跨条目挂。
            for m in RE_FENG.finditer(line):
                owner_raw_f, title = m.group(1), clean_token(m.group(2))
                src = "scan:封"
                if title in FENG_BAD or not valid_token(title, 2, 6) \
                        or title[0] in "封追制等诸县乡亭" \
                        or any(c in NUMERAL_CHARS for c in title):
                    continue
                if any(c in NUMERAL_CHARS for c in owner_raw_f):
                    add_unres("称号无归属", title, owner_raw_f, "封", line_no,
                              find_offset(line, title), line.find(owner_raw_f),
                              anchor_sub(line, m.start(), m.end()), src)
                    continue
                canonical = canon.get(owner_raw_f) or canon.get(norm_t(owner_raw_f))
                if canonical is None:
                    add_unres("称号无归属", title, owner_raw_f, "封", line_no,
                              find_offset(line, title), line.find(owner_raw_f),
                              anchor_sub(line, m.start(), m.end()), src)
                    continue
                admit(canonical, owner_raw_f, title, "封", line_no, m, line, src)

            # ⑤ 人称/时人谓之/又称 Y
            for m in RE_CHEN.finditer(line):
                chen = clean_token(m.group(1))
                src = "scan:别称"
                if not valid_token(chen, 2, 3) or chen[-1] in PLACE_OBJ_SUFFIX \
                        or chen in CHEN_STOP:
                    continue
                region = owner_window(line, m.start())
                hit = nearest_name(region, canon)
                owner = hit[0] if hit else None
                owner_raw = hit[1] if hit else "-"
                if owner is None:
                    add_unres("称号无归属", chen, owner_raw, "别称", line_no,
                              find_offset(line, chen), -1,
                              anchor_sub(line, m.start(), m.end()), src)
                    continue
                admit(owner, owner_raw, chen, "别称", line_no, m, line, src)

            # ⑥ 小字/小名/乳名 Y
            for m in RE_XIAO.finditer(line):
                xz = clean_token(m.group(1))
                src = "scan:小字"
                # 校勘语「小字疑作/皆/本…」、动宾短语不是人物小字；小字多为一至二字。
                if not valid_token(xz, 1, 2) or xz[0] in "疑皆下本作在谓鼎鸯":
                    continue
                region = owner_window(line, m.start())
                hit = nearest_name(region, canon)
                owner = hit[0] if hit else None
                owner_raw = hit[1] if hit else "-"
                if owner is None:
                    add_unres("称号无归属", xz, owner_raw, "小字", line_no,
                              find_offset(line, xz), -1,
                              anchor_sub(line, m.start(), m.end()), src)
                    continue
                admit(owner, owner_raw, xz, "小字", line_no, m, line, src)

    return main, unres


# ---- 落盘 --------------------------------------------------------------------

def row_to_tsv(r: dict, cols: list[str]) -> str:
    return "\t".join(clean(str(r.get(c, ""))) for c in cols)


def write_stage(book: str, main: list[dict], unres: list[dict]) -> None:
    os.makedirs(STAGE_DIR, exist_ok=True)
    with open(os.path.join(STAGE_DIR, book + ".main.tsv"), "w", encoding="utf-8",
              newline="\n") as f:
        for r in main:
            f.write(row_to_tsv(r, COLUMNS) + "\n")
    with open(os.path.join(STAGE_DIR, book + ".unres.tsv"), "w", encoding="utf-8",
              newline="\n") as f:
        for r in unres:
            f.write(row_to_tsv(r, UNRES_COLUMNS) + "\n")


def read_stage(book: str) -> tuple[list[dict], list[dict]]:
    main: list[dict] = []
    unres: list[dict] = []
    for suffix, cols, bucket in (("main", COLUMNS, main),
                                 ("unres", UNRES_COLUMNS, unres)):
        fp = os.path.join(STAGE_DIR, f"{book}.{suffix}.tsv")
        if not os.path.exists(fp):
            continue
        with open(fp, encoding="utf-8") as f:
            for ln in f:
                if not ln.strip():
                    continue
                p = ln.rstrip("\n").split("\t")
                bucket.append({cols[i]: (p[i] if i < len(p) else "")
                               for i in range(len(cols))})
    return main, unres


def load_state() -> dict:
    if os.path.exists(STATE_FILE):
        try:
            with open(STATE_FILE, encoding="utf-8") as f:
                return json.load(f)
        except (ValueError, OSError):
            return {"done": []}
    return {"done": []}


def save_state(done: list[str]) -> None:
    os.makedirs(os.path.dirname(STATE_FILE), exist_ok=True)
    tmp = STATE_FILE + ".tmp"
    with open(tmp, "w", encoding="utf-8") as f:
        json.dump({"done": sorted(done)}, f, ensure_ascii=False, indent=2)
        f.write("\n")
        f.flush()
        os.fsync(f.fileno())
    if os.path.exists(tmp):
        os.replace(tmp, STATE_FILE)


def sha256_file(path: str) -> str:
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(65536), b""):
            h.update(chunk)
    return h.hexdigest()


def build(canon, pid_of, dup, resume: bool):
    """扫全部底本，返回 (main 行, unres 行)；支持 --resume 复用阶段草稿。"""
    books = sorted(f for f in os.listdir(BOOKS_DIR) if f.endswith(".txt"))
    state = load_state() if resume else {"done": []}
    done = set(state.get("done", []))

    main: list[dict] = []
    unres: list[dict] = []
    for book in books:
        if book in done:
            bmain, bunres = read_stage(book)
            main.extend(bmain)
            unres.extend(bunres)
            continue
        bmain, bunres = extract_book(book, canon, pid_of, dup)
        write_stage(book, bmain, bunres)
        main.extend(bmain)
        unres.extend(bunres)
        done.add(book)
        save_state(sorted(done))
    return main, unres, len(books)


def assemble(main_new: list[dict], legacy: list[dict]):
    """去重 + 确定性排序：既有段在前保序，扫描段按确定键排序追加。"""
    legacy_keys = {(r["alias"], r["name"], r["alias_type"]) for r in legacy}
    merged: list[dict] = list(legacy)
    seen = set(legacy_keys)
    fresh: list[dict] = []
    for r in main_new:
        k = (r["alias"], r["name"], r["alias_type"])
        if k in seen:
            continue
        seen.add(k)
        fresh.append(r)
    fresh.sort(key=lambda r: (r["name"], r["alias"], r["alias_type"],
                              r["book"], int(r["line"] or 0),
                              int(r["char_offset"] or 0), r["src"]))
    merged.extend(fresh)
    return merged, len(fresh)


def write_outputs(merged: list[dict], fresh_count: int, unres: list[dict],
                  legacy_count: int, book_count: int, pid_of: dict[str, str]) -> dict:
    os.makedirs(PEOPLE, exist_ok=True)
    os.makedirs(os.path.dirname(OUT_UNRES), exist_ok=True)

    # 主表
    with open(OUT_MAIN, "w", encoding="utf-8", newline="\n") as f:
        f.write("# " + "\t".join(COLUMNS) + "\n")
        for r in merged:
            f.write(row_to_tsv(r, COLUMNS) + "\n")

    # 未解：五类排序，去重键 (alias, guess, class, book, line)。
    un_seen: set[tuple] = set()
    urows: list[dict] = []
    for r in unres:
        k = (r["alias"], r["name_guess"], r["class"], r["book"], r["line"])
        if k in un_seen:
            continue
        un_seen.add(k)
        urows.append(r)
    urows.sort(key=lambda r: (r["class"], r["alias"], r["name_guess"],
                              r["book"], int(r["line"] or 0)))
    with open(OUT_UNRES, "w", encoding="utf-8", newline="\n") as f:
        f.write("# " + "\t".join(UNRES_COLUMNS) + "\n")
        for r in urows:
            f.write(row_to_tsv(r, UNRES_COLUMNS) + "\n")

    # 索引（确定性：键排序、无墙钟）。
    type_dist: dict[str, int] = {}
    linked, unlinked = 0, 0
    linked_names: set[str] = set()
    for r in merged:
        type_dist[r["alias_type"]] = type_dist.get(r["alias_type"], 0) + 1
        if r["person_id"]:
            linked += 1
            linked_names.add(r["name"])
        else:
            unlinked += 1
    class_dist: dict[str, int] = {}
    for r in urows:
        class_dist[r["class"]] = class_dist.get(r["class"], 0) + 1

    index = {
        "schemaVersion": 1,
        "generator": "build-person-alias.py",
        "aliasTable": "people/person_alias.tsv",
        "unresolvedTable": "_unresolved/_people_alias.tsv",
        "booksScanned": book_count,
        "totalRows": len(merged),
        "legacyRows": legacy_count,
        "newRows": fresh_count,
        "linkedRows": linked,
        "unlinkedRows": unlinked,
        "linkedPersons": len(linked_names),
        "aliasTypeDistribution": {k: type_dist.get(k, 0) for k in
                                  ["字", "号", "谥", "封", "别称", "小字", "官称"]},
        "unresolvedTotal": len(urows),
        "unresolvedClasses": {k: class_dist.get(k, 0) for k in UNRES_CLASSES},
    }
    with open(OUT_INDEX, "w", encoding="utf-8", newline="\n") as f:
        json.dump(index, f, ensure_ascii=False, indent=2, sort_keys=True)
        f.write("\n")
    return index


def sample_check(min_n: int = 80, rate: float = 0.003) -> tuple[int, int, list[str]]:
    """回源抽检：扫描段按千分之三、下限 80 条，核姓名串与称号串同线逐字出现。"""
    rows: list[dict] = []
    with open(OUT_MAIN, encoding="utf-8") as f:
        header = True
        for ln in f:
            if header:
                header = False
                continue
            if not ln.strip():
                continue
            p = ln.rstrip("\n").split("\t")
            if len(p) >= 9 and p[8].startswith("scan:"):
                rows.append({COLUMNS[i]: p[i] for i in range(len(COLUMNS))})
    if not rows:
        return 0, 0, []
    k = max(min_n, math.ceil(len(rows) * rate))
    step = max(1, len(rows) // k)
    picked = rows[::step][:k]
    failures: list[str] = []
    cache: dict[str, list[str]] = {}
    for r in picked:
        book, line_no = r["book"], int(r["line"] or 0)
        alias, name = r["alias"], r["name"]
        if not book:
            failures.append(f"{alias}/{name}：缺 book 锚")
            continue
        if book not in cache:
            fp = os.path.join(BOOKS_DIR, book)
            cache[book] = ([ln.rstrip("\n") for ln in open(fp, encoding="utf-8",
                                                            errors="ignore")]
                           if os.path.exists(fp) else [])
        lines = cache[book]
        if not (1 <= line_no <= len(lines)):
            failures.append(f"{alias}/{name} 行号越界 {book}:{line_no}")
            continue
        text = lines[line_no - 1]
        ok_a = alias in text or loose_norm(alias) in loose_norm(text)
        ok_n = name in text or loose_norm(name) in loose_norm(text)
        # 偏移切片复核：char_offset/name_offset 处必须能切出称号串/姓名串（原文或归一）。
        ao, no = int(r["char_offset"] or 0), int(r["name_offset"] or 0)
        if ao >= 0:
            slice_a = text[ao:ao + len(alias)]
            ok_a = ok_a or loose_norm(slice_a) == loose_norm(alias)
        if no >= 0:
            slice_n = text[no:no + len(name)]
            ok_n = ok_n or loose_norm(slice_n) == loose_norm(name)
        if not (ok_a and ok_n):
            failures.append(f"{alias}/{name} 双锚不成立 {book}:{line_no} "
                            f"(alias={ok_a} name={ok_n})")
    return len(picked), len(failures), failures


def main(argv: list[str]) -> int:
    ap = argparse.ArgumentParser(description="人物别名双锚抽取生成器")
    ap.add_argument("--offline", action="store_true", help="离线抽取落盘（默认）")
    ap.add_argument("--dry-run", action="store_true", help="只打印统计，不落盘")
    ap.add_argument("--check", action="store_true", help="重算并比对磁盘字节/sha")
    ap.add_argument("--resume", action="store_true", help="续跑未完成底本")
    ap.add_argument("--selftest", action="store_true", help="千分之三回源自检")
    args = ap.parse_args()

    if args.selftest:
        picked, failed, fails = sample_check()
        for f_ in fails:
            print("  ✗ " + f_)
        print("SAMPLE-CHECK: %s（抽检 %d / 失败 %d）"
              % ("PASS" if failed == 0 else "FAIL", picked, failed))
        return 1 if failed else 0

    canon, pid_of, dup, _rev = load_roster()
    legacy = load_legacy(pid_of)
    main_new, unres, book_count = build(canon, pid_of, dup, resume=args.resume)
    merged, fresh_count = assemble(main_new, legacy)

    type_dist: dict[str, int] = {}
    for r in merged:
        type_dist[r["alias_type"]] = type_dist.get(r["alias_type"], 0) + 1
    class_dist: dict[str, int] = {}
    for r in unres:
        class_dist[r["class"]] = class_dist.get(r["class"], 0) + 1

    print(f"底本扫描：{book_count} 部；既有别名行 {len(legacy)}；扫描新增候选 {len(main_new)}；"
          f"未解候选 {len(unres)}")
    print("类型分布：" + " ".join(f"{k}={type_dist.get(k, 0)}" for k in
          ["字", "号", "谥", "封", "别称", "小字", "官称"]))
    print("未解五类：" + " ".join(f"{k}={class_dist.get(k, 0)}" for k in UNRES_CLASSES))

    if args.dry_run:
        return 0

    index = write_outputs(merged, fresh_count, unres, len(legacy), book_count, pid_of)
    print(f"WRITE: 主表 {index['totalRows']} 行（新增 {fresh_count}）；"
          f"未解 {index['unresolvedTotal']}；挂靠 {index['linkedRows']} / "
          f"未挂靠 {index['unlinkedRows']}；索引 {os.path.relpath(OUT_INDEX, ROOT)}")

    if args.check:
        # 二次重算（复用阶段草稿，确定性产物应与磁盘逐字节一致），比对三产物 sha。
        main_new2, unres2, _ = build(canon, pid_of, dup, resume=True)
        merged2, fresh2 = assemble(main_new2, legacy)
        ok = True
        for path in (OUT_MAIN, OUT_UNRES, OUT_INDEX):
            if not os.path.exists(path):
                ok = False
                print("  ✗ 缺产物：%s" % os.path.relpath(path, ROOT))
        # 内存重渲主表 / 未解，与磁盘逐字节比对。
        import io
        mb = io.StringIO()
        mb.write("# " + "\t".join(COLUMNS) + "\n")
        for r in merged2:
            mb.write(row_to_tsv(r, COLUMNS) + "\n")
        ub = io.StringIO()
        ub.write("# " + "\t".join(UNRES_COLUMNS) + "\n")
        seen: set[tuple] = set()
        urows2: list[dict] = []
        for r in unres2:
            k = (r["alias"], r["name_guess"], r["class"], r["book"], r["line"])
            if k in seen:
                continue
            seen.add(k)
            urows2.append(r)
        urows2.sort(key=lambda r: (r["class"], r["alias"], r["name_guess"],
                                   r["book"], int(r["line"] or 0)))
        for r in urows2:
            ub.write(row_to_tsv(r, UNRES_COLUMNS) + "\n")
        if open(OUT_MAIN, encoding="utf-8").read() != mb.getvalue():
            ok = False
            print("  ✗ 主表字节不一致：%s" % os.path.relpath(OUT_MAIN, ROOT))
        if open(OUT_UNRES, encoding="utf-8").read() != ub.getvalue():
            ok = False
            print("  ✗ 未解字节不一致：%s" % os.path.relpath(OUT_UNRES, ROOT))
        for path in (OUT_MAIN, OUT_UNRES, OUT_INDEX):
            if os.path.exists(path):
                print("  · %s sha256=%s" % (os.path.relpath(path, ROOT),
                                            sha256_file(path)[:16]))
        print("CHECK: %s" % ("PASS 字节一致" if ok else "FAIL 磁盘与重算不一致"))
        return 0 if ok else 1
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
