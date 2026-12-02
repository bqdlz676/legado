#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""人物官历表生成器（幂等、离线、纯标准库 + opencc 简繁归一）。

职责：
- 从廿五史 + 资治通鉴系语料，把「人 — 官 — 动作 — 纪年 — 书 — 行」串成履历链；
- 人名须对上 ``person.txt``（本名/字号别名列）或 ``person_alias.txt``（别名→归属），
  别名归一到归属本名；官职须命中 ``entity/office.tsv`` 名集合；
- 命中落主表 ``people/person_office.tsv``；对不上的分流到未解账
  ``people/person_office_unresolved.tsv``，reason 细分，禁止「待人工」；
- 反向聚合 ``people/office_holders.tsv``：按官职列持有人与出处书样本。

产物（均在允许新增范围内，只读 person.txt / person_alias.txt / office.tsv / era.json）：
  app/src/main/assets/people/person_office.tsv
      列: person  office  act  year  book  line  excerpt  confidence
  app/src/main/assets/people/office_holders.tsv
      列: office  holder_count  holders  book_samples
  app/src/main/assets/people/person_office_unresolved.tsv
      列: person  office  act  year  book  line  reason  excerpt

口径：
  - act 十三值: 拜 除 迁 授 贬 免 兼 领 判 知 行 卒官（本脚本只认这十三个动作）；
  - year: 原文年号可经 era.json 折算到公元则填整数（公元前为负），取不到留空；
    年号重名且按年数仍跨 ≥2 朝 → 纪年歧义，进未解账；
  - confidence: high=同小句直陈人+动作+官；medium=跨小句/跨句承接主语；
    low=人官同现但动作与官职隔字，仅官职串推断；
  - excerpt 为原行逐字子串（≤60 字），回源校验见 verify-person-office.py；
  - 匹配在原文面进行（opencc 只用于建表侧繁简双索引），避免归一改写造成位置漂移；
  - 幂等：列序固定、行按确定键排序、无时间戳、无随机序；同一输入两次跑出字节一致。

用法（仓库根）：
  python3 data_scripts/build-person-office.py            # 抽取并落盘
  python3 data_scripts/build-person-office.py --dry-run  # 只打印统计，不写盘
  python3 data_scripts/build-person-office.py --check    # 重算并比对磁盘，字节一致才 0
"""
from __future__ import annotations

import argparse
import json
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, "app", "src", "main", "assets")
BOOKS_DIR = os.path.join(ASSETS, "books")
PEOPLE = os.path.join(ASSETS, "people")
PERSON_TXT = os.path.join(ASSETS, "person.txt")
ALIAS_TXT = os.path.join(ASSETS, "person_alias.txt")
OFFICE_TSV = os.path.join(ASSETS, "entity", "office.tsv")
ERA_JSON = os.path.join(ASSETS, "era.json")

OUT_MAIN = os.path.join(PEOPLE, "person_office.tsv")
OUT_HOLDERS = os.path.join(PEOPLE, "office_holders.tsv")
OUT_UNRES = os.path.join(PEOPLE, "person_office_unresolved.tsv")

# 语料口径：廿五史 + 通鉴系 + 四部政书（行号即回源锚，与 books/ 目录文件名一致）。
BOOKS = [
    "史记.txt", "汉书.txt", "后汉书.txt", "三国志.txt", "晋书.txt",
    "宋书.txt", "南齐书.txt", "梁书.txt", "陈书.txt", "魏书.txt",
    "北齐书.txt", "周书.txt", "隋书.txt", "南史.txt", "北史.txt",
    "旧唐书.txt", "新唐书.txt", "旧五代史.txt", "新五代史.txt", "宋史.txt",
    "辽史.txt", "金史.txt", "元史.txt", "明史.txt", "清史稿.txt",
    "资治通鉴.txt", "续资治通鉴.txt", "续资治通鉴长编.txt",
    "通典.txt", "唐会要.txt", "宋会要辑稿.txt", "明会典.txt",
]

# 十三个官历动作值（契约枚举，勿增删）。
ACTS = ["拜", "除", "迁", "授", "贬", "免", "兼", "领", "判", "知", "行"]
ACT_ZUGUAN = "卒官"

# 同义词 → 规范动作值：史传同义词归一到十三值之一；摘录仍保留原字。
# 为什么映射：擢/升/进/改/转/调/出/入 均属迁转类 → 迁；加官 → 兼；起复 → 拜。
SYN_ACT = {"擢": "迁", "升": "迁", "進": "迁", "进": "迁", "改": "迁",
           "轉": "迁", "转": "迁", "調": "迁", "调": "迁", "出": "迁",
           "入": "迁", "加": "兼", "起": "拜", "復": "拜", "复": "拜",
           "为": "授", "赠": "授", "攝": "行", "摄": "行", "權": "行", "权": "行"}
# 任命类提示字：用于「动作词缺」判定——小句有人有官且带任命语境才记未解。
CUE_CHARS = set("为封改转擢加进出入起复调升迁拜除授兼领判知行贬免")

# 官职名收尾字/词：「官职未命中」猜测词须像官称，滤掉虚字与普通词。
TITLE_SUFFIX = ("大夫", "將軍", "将军", "從事", "从事", "參軍", "参军", "學士", "学士",
                "庶子", "贊善", "赞善", "諭德", "谕德", "侍讀", "侍讲", "舍人",
                "給事", "推官", "判官", "主事", "評事", "评事", "錄事", "录事",
                "知院", "宣慰", "安撫", "安扶", "布政", "巡檢", "巡检", "鹽課", "盐课",
                "衛", "卫", "所", "倉", "仓", "庫", "库", "局", "署", "監", "监",
                "司", "使", "守", "令", "卿", "史", "相", "尉", "丞", "郎", "尹",
                "牧", "侯", "軍", "簿", "長", "长", "宰", "掾", "屬", "属", "帥")
TITLE_INIT_BAD = set("之於于以其而則乃遂即所者也矣焉哉人言事宮朝台")


def looks_like_title(token: str) -> bool:
    """猜测词是否像官称：长度合规、首字非虚字、收尾沾官称后缀。"""
    if not token or not (2 <= len(token) <= 8):
        return False
    if token[0] in TITLE_INIT_BAD:
        return False
    return any(token.endswith(s) for s in TITLE_SUFFIX)

# 小句切分：句读与括号都切开，便于就近取主语。
CLAUSE_SPLIT = re.compile(r"[，。；！？、：「」『』“”‘’（）()\s]+")
# 卒官句式：卒於官 / 卒于官 / 卒官 / 官卒。
RE_ZUGUAN = re.compile(r"卒[於于]官|卒官|官卒")
# 年号 + 年（元 / 数词年）。
RE_ERA_YEAR = re.compile(r"([一-鿿]{2,4})(元|[0-9]{1,3}|[一二三四五六七八九十百]{1,4})年")
NUM_RE = re.compile(r"^[〇零一二三四五六七八九十百千0-9]+(年|月|日)?$")
# 段内上下文线索：亲属称谓 / 籍贯地望 / 字号。用于二字人名撞形过滤。
KIN_RE = re.compile(r"[父母兄弟子女儿孫孙妻姪侄甥舅伯叔姊妹婿]|從[父祖兄弟]")
PLACE_RE = re.compile(r"[郡縣县州府][一-鿿]{0,4}[人籍]|籍貫|籍贯|本貫|本贯")
STYLE_RE = re.compile(r"[字號号][一-鿿]{1,4}")

CN_DIGIT = {"元": 1, "一": 1, "二": 2, "三": 3, "四": 4, "五": 5,
            "六": 6, "七": 7, "八": 8, "九": 9, "十": 10, "百": 100}

# 与人名撞形的年号/地名/常用词（R1 停用集同口径，按史传样本补）。
PERSON_STOP = {
    "太平", "兴国", "祥符", "景德", "元祐", "大观", "大中", "西京", "淮南",
    "不知", "久之", "余人", "第一", "以进", "元年", "天下", "国家", "中国",
    "江东", "江南", "河北", "河南", "河东", "河西", "山东", "山西", "淮北",
    "关中", "京师", "京城", "洛阳", "长安", "成都", "建康", "建业", "广陵",
    "彭城", "襄阳", "樊城", "江夏", "合肥", "赤壁", "夷陵", "街亭", "陈仓",
    "湖南", "湖北", "荆湖", "大元", "大辽", "大金", "西夏", "诸侯", "左右",
    "前后", "山谷", "千里", "于是", "先是", "当时", "明日", "高祖", "太祖",
    "太宗", "高宗", "世宗", "中宗", "睿宗", "玄宗", "肃宗", "代宗", "德宗",
}


def _cc():
    """简繁归一：book 文本有简有繁，person.txt / office.tsv 多为繁体；建表侧双索引。"""
    try:
        from opencc import OpenCC
        return OpenCC("s2t")
    except ImportError:
        return None


CC = _cc()


def norm(text: str) -> str:
    if CC is not None:
        return CC.convert(text)
    return text


def cn2int(token: str) -> int | None:
    """中文数词 → 整数；只支持纪年常见的 元/十/百 组合，解析不出返回 None。"""
    if token == "元":
        return 1
    if token.isdigit():
        return int(token)
    total, section, digit = 0, 0, 0
    for ch in token:
        v = CN_DIGIT.get(ch)
        if v is None:
            return None
        if v == 100:
            section = (digit or 1) * 100
            digit = 0
        elif v == 10:
            section += (digit or 1) * 10
            digit = 0
        else:
            digit = v
    return total + section + digit


def _valid_person_surface(token: str) -> bool:
    if not token or len(token) < 2:
        return False
    if token in PERSON_STOP or NUM_RE.match(token):
        return False
    if token.endswith("氏"):
        return False
    return True


def load_person_roster() -> tuple[dict[str, str], set[str], set[str]]:
    """加载受控名册。

    返回 (surface, canonical, alias_surf)：
      - surface: 人名面 → 归一归属本名（raw 与繁体两套键，匹配在原文面进行）；
      - canonical: person.txt col0 本名集合（有独立条目者）；
      - alias_surf: 仅经别名/字号面进入、底表无独立条目者。

    person.txt col0 本名 / col1 字号别名（、分隔）；person_alias.txt col0 别名 → col1 归属。
    归属若本身又是别名词面，再反查一层。
    """
    surface: dict[str, str] = {}
    canonical: dict[str, str] = {}
    alias_surf: set[str] = set()

    def add(token: str, owner: str, via_alias: bool) -> None:
        token = token.strip()
        if not _valid_person_surface(token):
            return
        if via_alias and len(token) < 2:
            return
        surface.setdefault(token, owner)
        surface.setdefault(norm(token), owner)
        if via_alias:
            alias_surf.add(token)
            alias_surf.add(norm(token))

    with open(PERSON_TXT, encoding="utf-8") as f:
        for ln in f:
            if ln.startswith("#") or not ln.strip():
                continue
            p = ln.rstrip("\n").split("\t")
            if len(p) < 1 or not p[0].strip():
                continue
            name = p[0].strip()
            canonical[name] = name
            canonical.setdefault(norm(name), name)
            add(name, name, False)
            if len(p) >= 2:
                for a in p[1].split("、"):
                    add(a, name, True)
    with open(ALIAS_TXT, encoding="utf-8") as f:
        for ln in f:
            if ln.startswith("#") or not ln.strip():
                continue
            p = ln.rstrip("\n").split("\t")
            if len(p) < 2 or not p[0].strip():
                continue
            alias, owner = p[0].strip(), p[1].strip()
            owner = canonical.get(owner, owner)
            add(alias, owner, True)
    return surface, set(canonical.values()), alias_surf


def load_person() -> dict[str, str]:
    """兼容旧调用：只取人名面字典。"""
    return load_person_roster()[0]


def load_office() -> set[str]:
    """官职名集合（raw + 繁体归一）；office.tsv 只读，不改。"""
    names: set[str] = set()
    with open(OFFICE_TSV, encoding="utf-8") as f:
        f.readline()
        for ln in f:
            if not ln.strip():
                continue
            p = ln.rstrip("\n").split("\t")
            if p and p[0].strip():
                names.add(p[0].strip())
                names.add(norm(p[0].strip()))
    return names


def load_eras() -> dict[str, list[tuple[int, int, str]]]:
    """era.json → 年号 → [(起公元, 止公元, 朝代)]；只读。"""
    groups: dict[str, list[tuple[int, int, str]]] = {}
    with open(ERA_JSON, encoding="utf-8") as f:
        for e in json.load(f):
            groups.setdefault(e["n"], []).append((e["a"], e["b"], e.get("d", "")))
    return groups


# 朝名短语 → era.json 朝代标签集合；长名优先匹配，避免「魏」先吃掉「北魏」。
_DYNASTY_PHRASES: list[tuple[str, set[str]]] = [
    ("北魏", {"北魏"}), ("東魏", {"东魏"}), ("西魏", {"西魏"}),
    ("北齊", {"北齐"}), ("北周", {"北周"}),
    ("後唐", {"后唐"}), ("後晉", {"后晋"}), ("後漢", {"后汉"}), ("後周", {"后周"}),
    ("東晉", {"东晋"}), ("西晉", {"西晋"}), ("東漢", {"东汉"}), ("西漢", {"西汉"}),
    ("南宋", {"南宋"}), ("北宋", {"北宋"}),
    ("遼", {"辽"}), ("金", {"金"}), ("元", {"元"}), ("明", {"明"}), ("清", {"清"}),
    ("唐", {"唐"}), ("宋", {"宋", "北宋", "南宋"}), ("漢", {"西汉", "东汉"}),
    ("魏", {"魏"}), ("蜀", {"蜀"}), ("吳", {"吴"}), ("晉", {"西晋", "东晋"}),
    ("梁", {"梁"}), ("陳", {"陈"}), ("齊", {"齐"}), ("周", {"周"}), ("隋", {"隋"}),
]


def detect_dynasty(text: str) -> set[str]:
    """从段内帝号/朝名短语推断可接受的朝代标签集合；推断不出返回空集。"""
    out: set[str] = set()
    for phrase, labels in _DYNASTY_PHRASES:
        if phrase in text or norm(phrase) in text:
            out |= labels
    return out


def parse_year(text: str, eras: dict[str, list[tuple[int, int, str]]],
               dynasty: set[str] | None = None):
    """从句内文本折算公元年。返回 (year|None, reason)。

    reason: "" 成功/无纪年；"纪年歧义" 段内有朝名仍跨 ≥2 朝；"缺朝代上下文" 无朝名且跨朝重名。
    年号重名时先按年数落在起讫窗口消歧，再按段内朝代过滤；取不到返回 (None, "")。
    """
    for m in RE_ERA_YEAR.finditer(text):
        era_name, num_token = m.group(1), m.group(2)
        candidates = eras.get(era_name) or eras.get(norm(era_name))
        if not candidates:
            continue
        n = cn2int(num_token)
        if n is None or n < 1:
            continue
        if dynasty:
            candidates = [c for c in candidates if c[2] in dynasty]
        hits: list[int] = []
        for start, end, _d in candidates:
            year = start + n - 1
            if start <= year <= end:
                hits.append(year)
        if len(hits) == 1:
            return hits[0], ""
        if len(hits) >= 2:
            return None, "缺朝代上下文" if not dynasty else "纪年歧义"
    return None, ""


def match_terms(text: str, terms: dict[str, str] | set[str],
                lengths: list[int]) -> list[tuple[int, int, str, str]]:
    """滑动窗口最长优先、不重叠扫面名。返回 [(start, end, surface, 归一值)]。"""
    out: list[tuple[int, int, str, str]] = []
    i, n = 0, len(text)
    while i < n:
        hit_len, hit_val = 0, None
        for l in lengths:
            surf = text[i:i + l]
            if surf in terms:
                hit_len = l
                hit_val = terms[surf] if isinstance(terms, dict) else surf
                break
        if hit_val is None:
            i += 1
            continue
        out.append((i, i + hit_len, text[i:i + hit_len], hit_val))
        i += hit_len
    return out


def office_at(text: str, pos: int, office_names: set[str],
              office_lengths: list[int]) -> tuple[int, int, str] | None:
    """从 pos 起尝试官职前缀命中（最长优先）；命中返回 (start, end, name)。"""
    tail = text[pos:]
    for l in office_lengths:
        cand = tail[:l]
        if cand in office_names:
            return pos, pos + l, cand
    return None


def clip_excerpt(line: str, vstart: int, vend: int, limit: int = 60) -> str:
    """取动作/官职周边窗口，逐字切片（保证是原行子串），超长向两端压缩。"""
    lo = max(0, vstart - 12)
    hi = min(len(line), vend + 12)
    seg = line[lo:hi]
    if len(seg) > limit:
        center = (vstart + vend) // 2
        lo = max(0, center - limit // 2)
        hi = min(len(line), lo + limit)
        lo = max(0, hi - limit)
        seg = line[lo:hi]
    return re.sub(r"^\s+|\s+$", "", seg)


def extract(person_surf: dict[str, str], canonical: set[str],
            office_names: set[str], eras: dict):
    """跑全部语料，返回 (main, unresolved, stats) 三组结构化结果。

    stats 记录受控名册条数、二字面降档条数、二字面搬出条数，供报告对账。
    """
    main: dict[tuple, dict] = {}
    unresolved: dict[tuple, dict] = {}
    stats = {"roster": len(person_surf), "downgrade": 0, "moved": 0}

    person_lengths = sorted({len(s) for s in person_surf if len(s) >= 2}, reverse=True)
    office_lengths = sorted({len(s) for s in office_names if len(s) >= 2}, reverse=True)

    def add_main(person, office, act, year, book, lineno, excerpt, conf, context=True):
        # 二字人名撞形过滤：无段内上下文支撑者，底表有独立条目降 low，别名面搬出未解账。
        if len(person) == 2 and not context:
            if person in canonical:
                conf = "low"
                stats["downgrade"] += 1
            else:
                add_unres(person, office, act, year, book, lineno,
                          "二字面撞形无上下文", excerpt)
                stats["moved"] += 1
                return
        key = (book, lineno, person, office, act, excerpt)
        if key in main:
            return
        main[key] = {"person": person, "office": office, "act": act,
                     "year": year, "book": book, "line": lineno,
                     "excerpt": excerpt, "confidence": conf}

    def add_unres(person, office, act, year, book, lineno, reason, excerpt):
        key = (book, lineno, reason, person, office, excerpt)
        if key in unresolved:
            return
        unresolved[key] = {"person": person or "", "office": office or "",
                           "act": act or "", "year": year if year is not None else "",
                           "book": book, "line": lineno, "reason": reason,
                           "excerpt": excerpt}

    for book in BOOKS:
        fp = os.path.join(BOOKS_DIR, book)
        if not os.path.exists(fp):
            continue
        with open(fp, encoding="utf-8", errors="ignore") as f:
            for lineno, raw in enumerate(f, start=1):
                line = raw.rstrip("\n")
                if not line.strip():
                    continue

                # 段级上下文：本行亲属/籍贯/字号线索；官职线索以本小句为准；段内朝代供年号消歧。
                line_cues = bool(KIN_RE.search(line)) or bool(PLACE_RE.search(line)) \
                    or bool(STYLE_RE.search(line))
                dynasty = detect_dynasty(line)

                clauses: list[str] = []
                last = 0
                for m in CLAUSE_SPLIT.finditer(line):
                    if m.start() > last:
                        clauses.append(line[last:m.start()])
                    last = m.end()
                if last < len(line):
                    clauses.append(line[last:])

                prev_clause = ""
                for clause in clauses:
                    if not clause.strip():
                        continue
                    persons = match_terms(clause, person_surf, person_lengths)
                    offices = match_terms(clause, office_names, office_lengths)
                    # 官职本身是被配对对象，不算旁证；旁证只认亲属/籍贯/字号。
                    clause_context = line_cues

                    # ---- 动作 + 官职 配对 ----
                    pairs: list[dict] = []
                    act_chars = ACTS + list(SYN_ACT.keys())
                    for act in act_chars:
                        start = 0
                        while True:
                            i = clause.find(act, start)
                            if i < 0:
                                break
                            start = i + 1
                            off_hit = None
                            skip = 1
                            while skip <= 2:  # 允许一个虚字间隔：於/于/以/之
                                off_hit = office_at(clause, i + skip, office_names,
                                                    office_lengths)
                                if off_hit:
                                    break
                                skip += 1
                            if off_hit:
                                canonical_act = SYN_ACT.get(act, act)
                                pairs.append({"act": canonical_act, "vstart": i,
                                              "vend": off_hit[1], "office": off_hit[2],
                                              "adjacent": skip == 1,
                                              "synonym": act in SYN_ACT})

                    # ---- 卒官 ----
                    zg = RE_ZUGUAN.search(clause)
                    if zg:
                        office = offices[0][2] if offices else ""
                        pairs.append({"act": ACT_ZUGUAN, "vstart": zg.start(),
                                      "vend": zg.end(), "office": office,
                                      "adjacent": True, "synonym": False})

                    for pair in pairs:
                        before = [p for p in persons if p[1] <= pair["vstart"] + 1]
                        owner = before[-1] if before else None
                        owner_raw = owner[3] if owner else None

                        year, year_reason = parse_year(clause, eras, dynasty)
                        if year is None and not year_reason:
                            year, year_reason = parse_year(prev_clause, eras, dynasty)

                        excerpt = clip_excerpt(line, pair["vstart"], pair["vend"])

                        if year_reason:
                            add_unres(owner_raw or "", pair["office"], pair["act"],
                                      "", book, lineno, year_reason, excerpt)
                            continue

                        if owner_raw is not None:
                            if pair["office"]:
                                conf = "high" if (pair["adjacent"] and owner
                                                  and not pair["synonym"]) else "low"
                                add_main(owner_raw, pair["office"], pair["act"], year,
                                         book, lineno, excerpt, conf, clause_context)
                            else:
                                add_unres(owner_raw, "", pair["act"], year, book,
                                          lineno, "官职未命中", excerpt)
                            continue

                        # 人不在本小句：承前一小句找人。
                        prev_persons = match_terms(prev_clause, person_surf,
                                                   person_lengths) if prev_clause else []
                        if len(prev_persons) == 1:
                            owner_raw = prev_persons[0][3]
                            if pair["office"]:
                                add_main(owner_raw, pair["office"], pair["act"], year,
                                         book, lineno, excerpt, "medium", clause_context)
                            else:
                                add_unres(owner_raw or "", "", pair["act"], year,
                                          book, lineno, "官职未命中", excerpt)
                        elif len(prev_persons) >= 2:
                            add_unres("", pair["office"], pair["act"], year, book,
                                      lineno, "跨句指代不明", excerpt)
                        elif pair["adjacent"]:
                            # 仅收动作紧邻官职的弱链；隔字搭配不记未解，避免噪声账。
                            add_unres("", pair["office"], pair["act"], year, book,
                                      lineno, "人名未对上", excerpt)

                    # ---- 动作词缺：人官相邻且带任命语境，小句内无动作紧邻官职 ----
                    if persons and offices and not pairs and any(c in CUE_CHARS for c in clause):
                        best = None
                        for p in persons:
                            for o in offices:
                                d = o[0] - p[1] if o[0] >= p[1] else p[0] - o[1]
                                if best is None or d < best[0]:
                                    best = (d, p, o)
                        if best and best[0] <= 10:
                            _d, owner, off = best
                            owner_raw = owner[3]
                            year, _ = parse_year(clause, eras, dynasty)
                            excerpt = clip_excerpt(line, off[0], off[1])
                            add_unres(owner_raw or "", off[2], "", year, book,
                                      lineno, "动作词缺", excerpt)

                    # ---- 官职未命中：有人名 + 动作，动作后词面不像官称/不在官职集 ----
                    if persons and not offices:
                        owner = persons[-1]
                        owner_raw = owner[3]
                        for act in ACTS + list(SYN_ACT.keys()):
                            i = clause.find(act)
                            if i < 0:
                                continue
                            guess = re.split(r"[，。；！？、：「」『』“”‘’（）()\s]",
                                             clause[i + 1:])[0][:8]
                            if looks_like_title(guess):
                                excerpt = clip_excerpt(line, i, i + 1 + len(guess))
                                add_unres(owner_raw or "", guess, SYN_ACT.get(act, act),
                                          None, book, lineno, "官职未命中", excerpt)
                            break

                    prev_clause = clause

    return main, unresolved, stats


def build_holders(main_rows: list[dict]) -> list[dict]:
    """按官职聚合：持有人去重排序（前 20），出处书样本三处。"""
    agg: dict[str, dict[str, set]] = {}
    for r in main_rows:
        bucket = agg.setdefault(r["office"], {"holders": set(), "books": set()})
        bucket["holders"].add(r["person"])
        bucket["books"].add(r["book"])
    out: list[dict] = []
    for office, bucket in agg.items():
        holders = sorted(bucket["holders"])
        books = sorted(bucket["books"])
        out.append({"office": office, "holder_count": len(holders),
                    "holders": "；".join(holders[:20]),
                    "book_samples": "；".join(books[:3])})
    return out


def render_tsv(header: str, rows: list[str]) -> str:
    return header + "\n" + "\n".join(rows) + ("\n" if rows else "")


def main(argv: list[str]) -> int:
    ap = argparse.ArgumentParser(description="人物官历表生成器")
    ap.add_argument("--dry-run", action="store_true")
    ap.add_argument("--check", action="store_true")
    args = ap.parse_args()

    person_surf, canonical, _alias_surf = load_person_roster()
    office_names = load_office()
    eras = load_eras()
    main, unresolved, stats = extract(person_surf, canonical, office_names, eras)

    main_rows = sorted(main.values(), key=lambda r: (r["book"], r["line"],
                                                     r["person"], r["office"], r["act"]))
    unres_rows = sorted(unresolved.values(), key=lambda r: (r["book"], r["line"],
                                                            r["reason"], r["person"],
                                                            r["office"]))
    holders = build_holders(main_rows)
    holders.sort(key=lambda r: r["office"])

    main_lines = ["\t".join([r["person"], r["office"], r["act"],
                             str(r["year"]) if r["year"] is not None else "",
                             r["book"], str(r["line"]), r["excerpt"], r["confidence"]])
                  for r in main_rows]
    holder_lines = ["\t".join([r["office"], str(r["holder_count"]),
                               r["holders"], r["book_samples"]]) for r in holders]
    unres_lines = ["\t".join([r["person"], r["office"], r["act"],
                               str(r["year"]) if r["year"] != "" else "",
                               r["book"], str(r["line"]), r["reason"], r["excerpt"]])
                    for r in unres_rows]

    act_dist: dict[str, int] = {}
    conf_dist: dict[str, int] = {}
    for r in main_rows:
        act_dist[r["act"]] = act_dist.get(r["act"], 0) + 1
        conf_dist[r["confidence"]] = conf_dist.get(r["confidence"], 0) + 1
    reason_dist: dict[str, int] = {}
    for r in unres_rows:
        reason_dist[r["reason"]] = reason_dist.get(r["reason"], 0) + 1

    print("主表行：%d；官职覆盖：%d；持有人聚合行：%d；未解账：%d" %
          (len(main_lines), len(holders), len(holder_lines), len(unres_lines)))
    print("受控名册面：%d；二字面降档：%d；二字面搬出：%d" %
          (stats["roster"], stats["downgrade"], stats["moved"]))
    print("动作分布：" + " ".join("%s=%d" % (k, v) for k, v in sorted(act_dist.items())))
    print("置信分布：" + " ".join("%s=%d" % (k, v) for k, v in sorted(conf_dist.items())))
    print("未解分布：" + " ".join("%s=%d" % (k, v) for k, v in sorted(reason_dist.items())))

    if args.dry_run:
        return 0

    main_text = render_tsv("# person\toffice\tact\tyear\tbook\tline\texcerpt\tconfidence",
                           main_lines)
    holder_text = render_tsv("# office\tholder_count\tholders\tbook_samples", holder_lines)
    unres_text = render_tsv("# person\toffice\tact\tyear\tbook\tline\treason\texcerpt",
                            unres_lines)

    if args.check:
        disk_main = open(OUT_MAIN, encoding="utf-8").read() if os.path.exists(OUT_MAIN) else ""
        disk_holder = open(OUT_HOLDERS, encoding="utf-8").read() if os.path.exists(OUT_HOLDERS) else ""
        disk_unres = open(OUT_UNRES, encoding="utf-8").read() if os.path.exists(OUT_UNRES) else ""
        ok = disk_main == main_text and disk_holder == holder_text and disk_unres == unres_text
        print("CHECK: %s" % ("PASS 字节一致" if ok else "FAIL 磁盘与重算不一致"))
        return 0 if ok else 1

    os.makedirs(PEOPLE, exist_ok=True)
    with open(OUT_MAIN, "w", encoding="utf-8", newline="\n") as f:
        f.write(main_text)
    with open(OUT_HOLDERS, "w", encoding="utf-8", newline="\n") as f:
        f.write(holder_text)
    with open(OUT_UNRES, "w", encoding="utf-8", newline="\n") as f:
        f.write(unres_text)
    print("WRITE: 主表 / 持有人聚合 / 未解账 三表已落盘")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
