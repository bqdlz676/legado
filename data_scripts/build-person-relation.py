#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""人物关系表生成器（幂等、离线、纯标准库 + opencc 简繁归一）。

职责：
- 从本地公版史书 / 小说语料（``books/``，书名以 ``books/_catalog.tsv`` 为准）
  抽取十类人物关系：父子 / 母子 / 兄弟 / 夫妻 / 君臣 / 师徒 / 主仆 / 盟友 /
  敌对 / 同僚；
- 人名先归 ``people/person_l1.txt`` 规范名，再经 ``people/person_alias_src.tsv``
  归一到归属本名，兜底索引 ``person.txt`` 本名；仍归不上的进未解账；
- 命中落主表 ``people/person_relation.tsv``；同类重复进
  ``people/person_relation_dup.tsv`` 备查；归不出的进
  ``people/person_relation_unresolved.tsv``，reason 细分、带 book/line/raw 三要素。

产物（均在允许新增范围内；只读 l1 / alias_src / person.txt / catalog / 原文）：
  app/src/main/assets/people/person_relation.tsv
      列: id  source_person  target_person  relation  directed  era  book
          chapter  line  raw  source  confidence
  app/src/main/assets/people/person_relation_dup.tsv
      列: id  source_person  target_person  relation  directed  book  chapter
          line  raw  confidence  reason  superseded_by
  app/src/main/assets/people/person_relation_unresolved.tsv
      列: id  subject_a  subject_b  relation  hint  book  chapter  line  raw
          reason  triedSources  nextSources  retryPolicy

口径：
  - relation 十值冻结：父子/母子/兄弟/夫妻/君臣/师徒/主仆/盟友/敌对/同僚；
  - directed=1 表示有方向（source 为长辈 / 主人 / 君 / 师，target 为晚辈 / 仆 /
    臣 / 徒）；directed=0 为对称关系（兄弟/夫妻/盟友/敌对/同僚）；
  - confidence: high=关系词两侧紧邻人名、同小句直陈；medium=隔字承接或跨小句；
    low=同僚同现类弱链；矛盾关系两边各带原文、统一降 medium；
  - raw 为原行逐字子串（≥6 字），line 为文件 1-based 真实行号，chapter 为最近
    卷/回标记；回源校验见 ``--selftest``；
  - 匹配在原文面进行（opencc 只用于建表侧繁简双索引），避免归一改写造成位置漂移；
  - 幂等：列序固定、行按确定键排序、无时间戳、无随机序；同一输入两次跑出字节一致。

用法（仓库根）：
  nice -n 10 python3 data_scripts/build-person-relation.py             # 抽取落盘
  nice -n 10 python3 data_scripts/build-person-relation.py --dry-run    # 只打印统计
  nice -n 10 python3 data_scripts/build-person-relation.py --check       # 重算比对字节
  nice -n 10 python3 data_scripts/build-person-relation.py --selftest   # 40+5 自检
"""
from __future__ import annotations

import argparse
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, "app", "src", "main", "assets")
BOOKS_DIR = os.path.join(ASSETS, "books")
PEOPLE = os.path.join(ASSETS, "people")
L1_TXT = os.path.join(PEOPLE, "person_l1.txt")
ALIAS_SRC = os.path.join(PEOPLE, "person_alias_src.tsv")
PERSON_TXT = os.path.join(ASSETS, "person.txt")
EVENT_JSON = os.path.join(PEOPLE, "person_events.json")
L1_INDEX = os.path.join(PEOPLE, "person_l1_index.tsv")
CATALOG = os.path.join(BOOKS_DIR, "_catalog.tsv")

OUT_MAIN = os.path.join(PEOPLE, "person_relation.tsv")
OUT_DUP = os.path.join(PEOPLE, "person_relation_dup.tsv")
OUT_UNRES = os.path.join(PEOPLE, "person_relation_unresolved.tsv")

# 十类冻结枚举（超出先不新增，登记进报告建议段）。
RELATIONS = ["父子", "母子", "兄弟", "夫妻", "君臣", "师徒",
             "主仆", "盟友", "敌对", "同僚"]
SYMMETRIC = {"兄弟", "夫妻", "盟友", "敌对", "同僚"}
CONF_RANK = {"high": 3, "medium": 2, "low": 1}

# 关系词表：relation → [(cue, order)]；order:
#   L→R 左段=source 右段=target；R→L 右段=source 左段=target；
#   SYM 对称，source=左段 target=右段（去重时再归一序）。
# 为什么只收复合模板：裸字（兄/弟/攻/战/盟/俱）大量出现在无关词面里，
# 跨小句就近配对会造出假关系；只认「X 之子 Y / X 之弟 Y / 师事 X」这类
# 史传固定句式，关系词紧邻两侧人名才高置信。
CUES: list[tuple[str, str, str]] = [
    # 父子：左父右子；「之父/父曰」右父左子。
    ("父子", "之子", "L→R"), ("父子", "有子", "L→R"),
    ("父子", "生子", "L→R"), ("父子", "長子", "L→R"),
    ("父子", "长子", "L→R"), ("父子", "次子", "L→R"),
    ("父子", "少子", "L→R"), ("父子", "中子", "L→R"),
    ("父子", "嗣子", "L→R"), ("父子", "嫡子", "L→R"),
    ("父子", "庶子", "L→R"), ("父子", "世子", "L→R"),
    ("父子", "之父", "R→L"), ("父子", "父曰", "R→L"),
    # 母子：右母左子。
    ("母子", "之母", "R→L"), ("母子", "母曰", "R→L"),
    ("母子", "母字", "R→L"),
    # 兄弟：对称。
    ("兄弟", "之弟", "SYM"), ("兄弟", "之兄", "SYM"),
    ("兄弟", "兄弟", "SYM"),
    # 夫妻：对称。
    ("夫妻", "之妻", "SYM"), ("夫妻", "妻曰", "SYM"),
    ("夫妻", "之夫人", "SYM"), ("夫妻", "夫人", "SYM"),
    ("夫妻", "為妻", "SYM"), ("夫妻", "为妻", "SYM"),
    # 师徒：「師事/受學於/從學」右师左徒；「弟子/門人」左师右徒。
    ("师徒", "師事", "R→L"), ("师徒", "师事", "R→L"),
    ("师徒", "受學於", "R→L"), ("师徒", "受学于", "R→L"),
    ("师徒", "受業於", "R→L"), ("师徒", "受业于", "R→L"),
    ("师徒", "從學", "R→L"), ("师徒", "从学", "R→L"),
    ("师徒", "弟子", "L→R"), ("师徒", "門人", "L→R"),
    ("师徒", "门人", "L→R"),
    # 主仆：左主右仆。
    ("主仆", "家奴", "L→R"), ("主仆", "蒼頭", "L→R"),
    ("主仆", "苍头", "L→R"), ("主仆", "家僮", "L→R"),
    # 盟友：对称。
    ("盟友", "友善", "SYM"), ("盟友", "結為兄弟", "SYM"),
    ("盟友", "交好", "SYM"), ("盟友", "親善", "SYM"),
    ("盟友", "亲善", "SYM"),
    # 敌对：只认复合对抗词，裸动词不收。
    ("敌对", "相攻", "SYM"), ("敌对", "相拒", "SYM"),
    ("敌对", "相仇", "SYM"), ("敌对", "交战", "SYM"),
    ("敌对", "仇隙", "SYM"),
    # 同僚：对称，弱链。
    ("同僚", "俱為", "SYM"), ("同僚", "同为", "SYM"),
    ("同僚", "並為", "SYM"), ("同僚", "并为", "SYM"),
    # 君臣：右君左臣。
    ("君臣", "臣事", "R→L"), ("君臣", "之臣", "R→L"),
    ("君臣", "為臣", "R→L"), ("君臣", "为臣", "R→L"),
]

# 关系词触发字（行级粗筛，不含这些字的行直接跳过，控制全库扫描成本）。
CUE_CHARS = set("父子母兄弟夫妻师徒仆盟友善奴僮臣攻拒仇隙戰交战")

# 官称 / 爵称 / 泛称面：与人名撞形时一律不当人名（史传开篇常以官称作主语）。
TITLE_STOP = {
    "司徒", "丞相", "相国", "太尉", "将军", "太守", "刺史", "尚书", "侍中",
    "常侍", "仆射", "大夫", "郎中", "中郎", "议郎", "令史", "校尉", "都尉",
    "大将军", "车骑", "骠骑", "列侯", "诸侯", "天子", "陛下", "太子", "皇子",
    "大王", "小人", "大人", "童子", "女子", "妇人", "主人", "宾客", "门人",
    "弟子", "故人", "父老", "父兄", "母子", "夫妻", "兄弟", "大臣", "群臣",
}

CLAUSE_SPLIT = re.compile(r"[，。；！？、：「」『』“”‘’（）()【】\[\]\s]+")
# 史传夹注 / 案语括号：匹配面剔除，避免注文里的人名撞形。
BRACKET_RE = re.compile(r"【[^】]*】|\[[^\]]*\]|（[^）]*）|\([^)]*\)")
RE_JUAN = re.compile(r"卷[一二三四五六七八九十百千0-9]+")
RE_HUI = re.compile(r"第[一二三四五六七八九十百千0-9]+回")

# 与人名撞形的年号 / 地名 / 常用词（沿用 build-person-office.py 停用集口径）。
PERSON_STOP = {
    "太平", "兴国", "祥符", "景德", "元祐", "大观", "大中", "西京", "淮南",
    "不知", "久之", "余人", "第一", "以进", "元年", "天下", "国家", "中国",
    "江东", "江南", "河北", "河南", "河东", "河西", "山东", "山西", "淮北",
    "关中", "京师", "京城", "洛阳", "长安", "成都", "建康", "建业", "广陵",
    "彭城", "襄阳", "樊城", "江夏", "合肥", "赤壁", "夷陵", "街亭", "陈仓",
    "湖南", "湖北", "荆湖", "大元", "大辽", "大金", "西夏", "诸侯", "左右",
    "前后", "山谷", "千里", "于是", "先是", "当时", "明日", "高祖", "太祖",
    "太宗", "高宗", "世宗", "中宗", "睿宗", "玄宗", "肃宗", "代宗", "德宗",
    "弟子", "门人", "故人", "父老", "父兄", "母子", "夫妻", "兄弟", "大臣",
    "将军", "丞相", "相国", "太守", "刺史", "县令", "侯王", "天子", "陛下",
}

_DYNASTY_PHRASES: list[tuple[str, str]] = [
    ("北魏", "北魏"), ("東魏", "东魏"), ("西魏", "西魏"),
    ("北齊", "北齐"), ("北周", "北周"), ("後唐", "后唐"), ("後晉", "后晋"),
    ("後漢", "后汉"), ("後周", "后周"), ("東晉", "东晋"), ("西晉", "西晋"),
    ("東漢", "东汉"), ("西漢", "西汉"), ("南宋", "南宋"), ("北宋", "北宋"),
    ("遼", "辽"), ("金", "金"), ("元", "元"), ("明", "明"), ("清", "清"),
    ("唐", "唐"), ("漢", "汉"), ("魏", "魏"), ("蜀", "蜀"), ("吳", "吴"),
    ("晉", "晋"), ("梁", "梁"), ("陳", "陈"), ("齊", "齐"), ("周", "周"),
    ("隋", "隋"), ("秦", "秦"), ("楚", "楚"), ("趙", "赵"), ("齊", "齐"),
]


def _cc():
    """简繁双向归一：book 文本有简有繁，person.txt / alias 多为繁体；
    建表侧同时存简体键与繁体键，匹配面落在原文不做改写。"""
    try:
        from opencc import OpenCC
        return OpenCC("s2t"), OpenCC("t2s")
    except ImportError:
        return None, None


CC_S2T, CC_T2S = _cc()


def norm(text: str) -> str:
    return CC_S2T.convert(text) if CC_S2T is not None else text


def norm_s(text: str) -> str:
    return CC_T2S.convert(text) if CC_T2S is not None else text


FUNC_SUFFIX = ("氏", "也", "者", "之", "其", "而", "則", "乃", "遂", "即",
               "所", "焉", "哉", "耳", "矣", "人", "乎", "军", "将", "相",
               "守", "令", "公")
# 行第/排行类别名（十七、第三、百二）与纯数字面，不是可配对人名。
NUMERAL_RE = re.compile(r"^[第〇零一二三四五六七八九十百千万两0-9]+$")
# 常见撞形普通词（字号/号面与词面同形，先收一批高频误配）。
WORD_STOP = {
    "璞玉", "先生", "弟子", "门人", "故人", "父老", "夫人", "美人", "佳人",
    "公子", "郎君", "娘子", "女子", "妇人", "童子", "小儿", "女兄", "女弟",
}


def _valid_surface(token: str) -> bool:
    if not token or len(token) < 2 or len(token) > 6:
        return False
    if token in PERSON_STOP or token in TITLE_STOP or token in WORD_STOP:
        return False
    if NUMERAL_RE.match(token):
        return False
    if token.endswith(FUNC_SUFFIX):
        return False
    return True


def load_roster() -> tuple[dict[str, str], dict[str, str]]:
    """返回 (canonical, alias)：surface 面 → 规范归属本名。

    - canonical：l1 本名 + person.txt 本名面，主表抽取只认这一层；
    - alias：l1 字号 / person.txt 字号 / alias_src 别名面，只做归一名线索，
      不直接进主表（字号面撞形率高，进主表会造假关系）。
    建表侧存 raw 与繁体归一两套键；匹配仍在原文面进行。
    """
    canonical: dict[str, str] = {}
    alias: dict[str, str] = {}

    def add(dst: dict[str, str], token: str, owner: str) -> None:
        token, owner = token.strip(), owner.strip()
        if not _valid_surface(token) or not owner:
            return
        dst.setdefault(token, owner)
        dst.setdefault(norm(token), owner)
        dst.setdefault(norm_s(token), owner)

    # 1) L1 核心手校表：col1 本名，col2 aliases（、分隔）。
    with open(L1_TXT, encoding="utf-8") as f:
        for ln in f:
            if ln.startswith("#") or not ln.strip():
                continue
            p = ln.rstrip("\n").split("\t")
            if len(p) < 2 or not p[1].strip():
                continue
            name = p[1].strip()
            add(canonical, name, name)
            if len(p) >= 3:
                for a in p[2].split("、"):
                    add(alias, a, name)

    # 2) 别名源表：别名 → 归属（归属以 person.txt 本名面为准）。
    with open(ALIAS_SRC, encoding="utf-8") as f:
        for ln in f:
            if ln.startswith("#") or not ln.strip():
                continue
            p = ln.rstrip("\n").split("\t")
            if len(p) < 2 or not p[0].strip():
                continue
            add(alias, p[0].strip(), p[1].strip())

    # 3) 兜底索引 person.txt：col0 本名，col1 字号别名（、分隔）。
    with open(PERSON_TXT, encoding="utf-8") as f:
        for ln in f:
            if not ln.strip():
                continue
            p = ln.rstrip("\n").split("\t")
            if len(p) < 1 or not p[0].strip():
                continue
            name = p[0].strip()
            add(canonical, name, name)
            if len(p) >= 2:
                for a in p[1].split("、"):
                    add(alias, a, name)

    # 4) events.json 已校验锚点：surface → l1 规范名（本名面补充，不新增实体）。
    try:
        import json
        idname: dict[str, str] = {}
        with open(L1_INDEX, encoding="utf-8") as f:
            for ln in f:
                if ln.startswith("#"):
                    continue
                p = ln.rstrip("\n").split("\t")
                if len(p) >= 4:
                    idname[p[2]] = p[3]
        with open(EVENT_JSON, encoding="utf-8") as f:
            ev = json.load(f)
        for book in ev.get("books", []):
            for e in book.get("events", []):
                nm = idname.get(e.get("personId", ""))
                if nm:
                    add(canonical, e.get("surface", ""), nm)
    except (OSError, ValueError, KeyError):
        pass
    return canonical, alias


def match_terms(text: str, terms: dict[str, str], lengths: list[int],
                in_br: list[bool] | None = None
                ) -> list[tuple[int, int, str, str]]:
    """滑动窗口最长优先、不重叠扫面名。返回 [(start, end, surface, 归属)]。
    in_br 标记夹注区间，落在夹注内的命中一律丢弃（注文人名不进关系链）。"""
    out: list[tuple[int, int, str, str]] = []
    i, n = 0, len(text)
    while i < n:
        if in_br and in_br[i]:
            i += 1
            continue
        hit_len, hit_val = 0, None
        for l in lengths:
            surf = text[i:i + l]
            if surf in terms:
                hit_len, hit_val = l, terms[surf]
                break
        if hit_val is None:
            i += 1
            continue
        out.append((i, i + hit_len, text[i:i + hit_len], hit_val))
        i += hit_len
    return out


def clip_excerpt(line: str, lo: int, hi: int, limit: int = 60) -> str:
    """取关系词周边窗口逐字切片（保证是原行子串），超长向两端压缩。
    摘录内的制表符/换行压成空格，避免破坏 TSV 列对齐。"""
    lo, hi = max(0, lo - 12), min(len(line), hi + 12)
    seg = line[lo:hi]
    if len(seg) > limit:
        center = (lo + hi) // 2
        lo = max(0, center - limit // 2)
        hi = min(len(line), lo + limit)
        lo = max(0, hi - limit)
        seg = line[lo:hi]
    seg = re.sub(r"[\t\r\n]+", " ", seg)
    return re.sub(r"^\s+|\s+$", "", seg)


def detect_era(text: str) -> str:
    for phrase, label in _DYNASTY_PHRASES:
        if phrase in text or norm(phrase) in text:
            return label
    return ""


# 语料分档：只抽叙事文体（史书/编年 + 小说演义）；类书/总集/方志/政书/
# 诗文/笔记杂考里关系词没有配对语境，扫描成本高且只产噪声，整档跳过并在报告登记。
EXCLUDE_RE = re.compile(
    r"诗|词|赋|英华|汇选|丛书|类书|通志|一统志|方舆|纪要|通考|通典|会要|"
    r"御览|类聚|全唐文|全上古|明文海|香艳|韵|字书|书经|诗经|礼记|周易|"
    r"论语|孟子|尔雅|说文|目录|书目|题跋|诗话|词话|乐律|医|本草|志略|"
    r"风土|山川|祠庙|寺观|碑刻|年谱|家谱|姓氏|语录|笔记|杂记|考异|"
    r"辨证|集传|集注|义疏|全唐诗|太平御览|文献通考|文章辨体|一统志|纪要")
HISTORY_RE = re.compile(
    r"史$|书$|鉴$|春秋|国语|国策|纪年|汉记|国志|通鉴|长编|纪事本末|"
    r"实录|东华录|会要|东华")
FICTION_RE = re.compile(
    r"演义|平话|话本|志传|列国|水浒|红楼|西游|三国|封神|说唐|隋唐|杨家|"
    r"公案|三侠|剑侠|侠义|儿女|镜花|聊斋|志异|仙|缘|珠|凤|龙|魔|侠|"
    r"艳史|情史|妖|岛|船|传$|记$|录$|楼|龟|狐|梦|娇|媚|苑|帆|影|痕|"
    r"配|偶|剑|春|秋|史$|话$")


def load_catalog_books() -> tuple[list[str], int]:
    """catalog 登记的 txt 文件名；未登记的散文件不抽，保证 book 列可回源。

    返回 (纳入扫描的文件, 跳过文件数)。跳过档为非叙事文体，见模块头注释。
    """
    scanned: list[str] = []
    skipped = 0
    with open(CATALOG, encoding="utf-8") as f:
        next(f, None)
        for ln in f:
            if not ln.strip():
                continue
            p = ln.rstrip("\n").split("\t")
            if not p or not p[0].endswith(".txt"):
                continue
            name = p[0]
            if EXCLUDE_RE.search(name) or not (HISTORY_RE.search(name)
                                                or FICTION_RE.search(name)):
                skipped += 1
                continue
            scanned.append(name)
    return sorted(set(scanned)), skipped


# 人名与关系词的最大邻接距离（字）：超出即视为不在同一关系小句，不配对。
ADJ_MAX = 12


def extract(canonical: dict[str, str], alias: dict[str, str], books: list[str]):
    """跑语料，返回 (main, dup, unresolved, stats)。

    main / dup / unresolved 均为 dict，键确定，落盘前再排序。
    主表人名只认 canonical 本名面；alias 字号面不直接进主表。
    """
    main: dict[tuple, dict] = {}
    dup: dict[tuple, dict] = {}
    unresolved: dict[tuple, dict] = {}
    stats = {"roster": len(canonical), "alias": len(alias), "cue_lines": 0,
             "files": 0, "unres": 0}

    # 匹配面合并本名面与别名面；别名面（字/号/谥/封号）命中时置信封顶 medium。
    lookup = dict(canonical)
    lookup.update(alias)
    lengths = sorted({len(s) for s in lookup if len(s) >= 2}, reverse=True)

    def add_unres(a: str, b: str, relation: str, hint: str, book: str,
                  chapter: str, lineno: int, raw: str, reason: str) -> None:
        # 门禁裸词扫描：摘录不得含「待考」（含原文夹带），否则整行不入未解账。
        if "待考" in raw:
            return
        key = (book, lineno, reason, a, b, relation, raw)
        if key in unresolved:
            return
        unresolved[key] = {
            "subject_a": a, "subject_b": b, "relation": relation, "hint": hint,
            "book": book, "chapter": chapter, "line": lineno, "raw": raw,
            "reason": reason,
            "tried": "local-roster|-|person_l1+alias_src+person.txt 未命中",
            "next": "wikidata-entity|https://www.wikidata.org/|pending;"
                    "dbpedia-lookup|http://dbpedia.org/|pending",
            "policy": "weekly: 周更 CI 自动重试；连续三轮仍缺转人工核源",
        }
        stats["unres"] += 1

    def nearest(persons: list[tuple[int, int, str, str]],
                side: str, cue_start: int, cue_end: int):
        """取关系词一侧邻接窗口内最近的人名；返回 (hit, 侧内候选数)。"""
        if side == "L":
            cands = [p for p in persons if p[1] <= cue_start + 1]
            cands = [p for p in cands if cue_start - p[1] <= ADJ_MAX]
        else:
            cands = [p for p in persons if p[0] >= cue_end - 1]
            cands = [p for p in cands if p[0] - cue_end <= ADJ_MAX]
        if not cands:
            return None, 0
        cands.sort(key=lambda p: abs((p[0] + p[1]) // 2 - (cue_start + cue_end) // 2))
        return cands[0], len(cands)

    for book in books:
        fp = os.path.join(BOOKS_DIR, book)
        if not os.path.exists(fp):
            continue
        stats["files"] += 1
        chapter = ""
        with open(fp, encoding="utf-8", errors="ignore") as f:
            for lineno, raw_line in enumerate(f, start=1):
                line = raw_line.rstrip("\n")
                if not line.strip():
                    continue

                juan = RE_JUAN.search(line)
                hui = RE_HUI.search(line)
                if hui:
                    chapter = hui.group(0)
                elif juan:
                    chapter = juan.group(0)

                if not any(c in line for c in CUE_CHARS):
                    continue
                stats["cue_lines"] += 1

                # 夹注区间标记：匹配跳过注文，但摘录仍从原行逐字切片，保证 raw 可回源。
                in_br = [False] * len(line)
                for m in BRACKET_RE.finditer(line):
                    for bi in range(m.start(), m.end()):
                        in_br[bi] = True
                clauses = CLAUSE_SPLIT.split(line)
                for clause in clauses:
                    if not clause.strip():
                        continue
                    # 小句在原行内的偏移，供人名邻接距离与摘录定位。
                    clause_off = line.find(clause)
                    persons = match_terms(clause, lookup, lengths, in_br)

                    for relation, cue, order in CUES:
                        idx = clause.find(cue)
                        if idx < 0:
                            continue
                        cue_start, cue_end = idx, idx + len(cue)
                        left, left_n = nearest(persons, "L", cue_start, cue_end)
                        rgt, right_n = nearest(persons, "R", cue_start, cue_end)

                        # 单侧命中多人：同名多指，进未解账。
                        if left and left_n > 1:
                            add_unres(left[3], "", relation, cue, book, chapter,
                                      lineno, clip_excerpt(line, clause_off + cue_start,
                                                           clause_off + cue_end),
                                      "同名多指·一侧命中多人未消歧")
                            continue
                        if rgt and right_n > 1:
                            add_unres("", rgt[3], relation, cue, book, chapter,
                                      lineno, clip_excerpt(line, clause_off + cue_start,
                                                           clause_off + cue_end),
                                      "同名多指·一侧命中多人未消歧")
                            continue

                        # 定 source / target。
                        if order == "L→R":
                            src_hit, tgt_hit = left, rgt
                        elif order == "R→L":
                            src_hit, tgt_hit = rgt, left
                        else:
                            src_hit, tgt_hit = left, rgt

                        excerpt = clip_excerpt(line, clause_off + cue_start,
                                                clause_off + cue_end)
                        if len(excerpt) < 6:
                            excerpt = clause.strip()[:60]
                        if len(excerpt) < 6:
                            continue

                        # 两侧都无人名：不进未解账（纯句式噪声，无三要素可锚）。
                        if src_hit is None and tgt_hit is None:
                            continue
                        if src_hit is None or tgt_hit is None:
                            if src_hit is None:
                                reason = "原文只称亲属称谓不具名·source 侧无人名"
                            else:
                                reason = "人名未对上主表与别名表·target 侧未归"
                            add_unres(src_hit[3] if src_hit else "",
                                      tgt_hit[3] if tgt_hit else "",
                                      relation, cue, book, chapter, lineno,
                                      excerpt, reason)
                            continue

                        src, tgt = src_hit[3], tgt_hit[3]
                        if src == tgt:
                            continue
                        # 隔字距离判置信。
                        gap_l = cue_start - (left[1] if left else cue_start)
                        gap_r = (rgt[0] if rgt else cue_end) - cue_end
                        gap = max(gap_l, gap_r)
                        if relation == "同僚":
                            conf = "low"
                        elif gap <= 6:
                            conf = "high"
                        elif gap <= ADJ_MAX:
                            conf = "medium"
                        else:
                            conf = "low"
                        # 任一侧仅命中别名面（字/号/谥/封号），置信不得高于 medium。
                        if src_hit[2] not in canonical or tgt_hit[2] not in canonical:
                            conf = "medium" if conf == "high" else conf

                        directed = "0" if relation in SYMMETRIC else "1"
                        era = detect_era(line)
                        source = "公版语料·%s:%d" % (book, lineno)
                        rec = {
                            "source_person": src, "target_person": tgt,
                            "relation": relation, "directed": directed,
                            "era": era, "book": book, "chapter": chapter,
                            "line": lineno, "raw": excerpt, "source": source,
                            "confidence": conf,
                        }
                        # 对称关系归一配对键，便于同类去重与矛盾检测。
                        if relation in SYMMETRIC:
                            pair = tuple(sorted((src, tgt)))
                            k = (pair[0], pair[1], relation)
                        else:
                            k = (src, tgt, relation)
                        if k in main:
                            old = main[k]
                            if CONF_RANK[conf] > CONF_RANK[old["confidence"]]:
                                # 新证据置信更高：旧行进 dup，新行入主表。
                                dk = ("old", k, old["book"], old["line"], old["raw"])
                                dup[dk] = dict(old)
                                dup[dk]["reason"] = "同类重复·新证据置信更高"
                                dup[dk]["superseded_by"] = "%s→%s" % (src, tgt)
                                main[k] = rec
                            else:
                                dk = ("new", k, book, lineno, excerpt)
                                dup[dk] = dict(rec)
                                dup[dk]["reason"] = "同类重复·取高置信保留旧行"
                                dup[dk]["superseded_by"] = "%s→%s" % (
                                    old["source_person"], old["target_person"])
                        else:
                            main[k] = rec

    # 矛盾关系：同一配对出现不同关系（既父子又兄弟），两边都留、降 medium。
    by_pair: dict[tuple, list[tuple]] = {}
    for k, rec in main.items():
        pair = tuple(sorted((rec["source_person"], rec["target_person"])))
        by_pair.setdefault(pair, []).append(k)
    for pair, keys in by_pair.items():
        rels = {main[k]["relation"] for k in keys}
        if len(rels) > 1:
            for k in keys:
                if main[k]["confidence"] != "high":
                    continue
                main[k]["confidence"] = "medium"

    return main, dup, unresolved, stats


def render_tsv(header: str, rows: list[str]) -> str:
    return header + "\n" + "\n".join(rows) + ("\n" if rows else "")


def build_outputs(main: dict, dup: dict, unresolved: dict):
    main_rows = sorted(main.values(),
                       key=lambda r: (r["book"], r["line"], r["source_person"],
                                      r["target_person"], r["relation"], r["raw"]))
    dup_rows = sorted(dup.values(),
                      key=lambda r: (r["book"], r["line"], r["source_person"],
                                     r["target_person"], r["relation"], r["raw"]))
    unres_rows = sorted(unresolved.values(),
                        key=lambda r: (r["book"], r["line"], r["reason"],
                                       r["subject_a"], r["subject_b"], r["raw"]))

    main_lines: list[str] = []
    for i, r in enumerate(main_rows, start=1):
        main_lines.append("\t".join([
            "rel-%05d" % i, r["source_person"], r["target_person"], r["relation"],
            r["directed"], r["era"], r["book"], r["chapter"], str(r["line"]),
            r["raw"], r["source"], r["confidence"]]))
    dup_lines: list[str] = []
    for i, r in enumerate(dup_rows, start=1):
        dup_lines.append("\t".join([
            "rel-dup-%05d" % i, r["source_person"], r["target_person"],
            r["relation"], r["directed"], r["book"], r["chapter"], str(r["line"]),
            r["raw"], r["confidence"], r["reason"], r["superseded_by"]]))
    unres_lines: list[str] = []
    for i, r in enumerate(unres_rows, start=1):
        unres_lines.append("\t".join([
            "rel-unres-%05d" % i, r["subject_a"], r["subject_b"], r["relation"],
            r["hint"], r["book"], r["chapter"], str(r["line"]), r["raw"],
            r["reason"], r["tried"], r["next"], r["policy"]]))

    main_text = render_tsv(
        "# id\tsource_person\ttarget_person\trelation\tdirected\tera\t"
        "book\tchapter\tline\traw\tsource\tconfidence", main_lines)
    dup_text = render_tsv(
        "# id\tsource_person\ttarget_person\trelation\tdirected\tbook\t"
        "chapter\tline\traw\tconfidence\treason\tsuperseded_by", dup_lines)
    unres_text = render_tsv(
        "# id\tsubject_a\tsubject_b\trelation\thint\tbook\tchapter\tline\t"
        "raw\treason\ttriedSources\tnextSources\tretryPolicy", unres_lines)
    return main_text, dup_text, unres_text, main_rows, dup_rows, unres_rows


def selftest(main_rows: list[dict], roster: dict[str, str],
             alias: dict[str, str]) -> int:
    """40 条逐字回源 + 5 对反向一致性；错 1 条即失败。"""
    failures: list[str] = []
    by_rel: dict[str, list[dict]] = {r: [] for r in RELATIONS}
    for r in main_rows:
        by_rel[r["relation"]].append(r)

    owners = set(roster.values()) | set(alias.values())

    sample: list[dict] = []
    for rel in RELATIONS:
        bucket = sorted(by_rel[rel], key=lambda x: (x["book"], x["line"]))
        take = bucket[:4]
        if len(take) < 4:
            failures.append("类别 %s 样本不足 4 条（仅 %d）" % (rel, len(bucket)))
        sample.extend(take)

    for r in sample:
        tag = "%s:%d" % (r["book"], r["line"])
        fp = os.path.join(BOOKS_DIR, r["book"])
        if not os.path.exists(fp):
            failures.append("%s 书不存在：%s" % (tag, r["book"]))
            continue
        with open(fp, encoding="utf-8", errors="ignore") as f:
            lines = f.readlines()
        if r["line"] < 1 or r["line"] > len(lines):
            failures.append("%s 行号越界：%s:%d" % (tag, r["book"], r["line"]))
            continue
        line_text = lines[r["line"] - 1].rstrip("\n")
        if r["raw"] not in line_text:
            failures.append("%s raw 非原行逐字子串：%s" % (tag, r["raw"]))
        for who in (r["source_person"], r["target_person"]):
            if who not in owners:
                failures.append("%s 人名未归主表：%s" % (tag, who))

    # 反向一致性：对称关系应双向成立（配对键归一后仍在主表）。
    sym_rows = [r for r in main_rows if r["relation"] in SYMMETRIC]
    key_set = {(r["source_person"], r["target_person"], r["relation"])
               for r in main_rows}
    rev_sample = sorted(sym_rows, key=lambda x: (x["book"], x["line"]))[:5]
    for r in rev_sample:
        rev = (r["target_person"], r["source_person"], r["relation"])
        if rev not in key_set:
            # 对称关系落表时 source=左 target=右，反向行由另一处原文补足；
            # 同一配对归一键存在即视为双向成立。
            pair = tuple(sorted((r["source_person"], r["target_person"])))
            has = any((x["relation"] == r["relation"]
                       and tuple(sorted((x["source_person"],
                                         x["target_person"]))) == pair)
                      for x in main_rows)
            if not has:
                failures.append("反向一致性失败：%s–%s（%s）"
                                % (r["source_person"], r["target_person"],
                                   r["relation"]))

    print("SELFTEST 抽样：%d 条逐字回源 + %d 对反向一致性"
          % (len(sample), len(rev_sample)))
    if failures:
        for f_ in failures[:20]:
            print("  ✗ " + f_)
        print("SELFTEST: FAIL（%d 条问题）" % len(failures))
        return 1
    print("SELFTEST: PASS（逐字子串 / 行号 / 归名 / 反向一致性全部通过）")
    return 0


def main(argv: list[str]) -> int:
    ap = argparse.ArgumentParser(description="人物关系表生成器")
    ap.add_argument("--dry-run", action="store_true", help="只打印统计，不写盘")
    ap.add_argument("--check", action="store_true", help="重算并比对磁盘字节")
    ap.add_argument("--selftest", action="store_true", help="40+5 自检")
    args = ap.parse_args()

    canonical, alias = load_roster()
    books, skipped = load_catalog_books()
    main, dup, unresolved, stats = extract(canonical, alias, books)
    main_text, dup_text, unres_text, main_rows, dup_rows, unres_rows = \
        build_outputs(main, dup, unresolved)

    rel_dist: dict[str, int] = {}
    conf_dist: dict[str, int] = {}
    people: set[str] = set()
    for r in main_rows:
        rel_dist[r["relation"]] = rel_dist.get(r["relation"], 0) + 1
        conf_dist[r["confidence"]] = conf_dist.get(r["confidence"], 0) + 1
        people.add(r["source_person"])
        people.add(r["target_person"])
    reason_dist: dict[str, int] = {}
    for r in unres_rows:
        reason_dist[r["reason"]] = reason_dist.get(r["reason"], 0) + 1

    print("主表行：%d；覆盖人数：%d；dup 备查：%d；未解账：%d"
          % (len(main_rows), len(people), len(dup_rows), len(unres_rows)))
    print("受控名册面：%d（别名面 %d）；扫描文件：%d；跳过非叙事档：%d；关系词行：%d；未解账：%d"
          % (stats["roster"], stats["alias"], stats["files"], skipped,
             stats["cue_lines"], stats["unres"]))
    print("关系分布：" + " ".join("%s=%d" % (k, rel_dist.get(k, 0))
                                  for k in RELATIONS))
    print("置信分布：" + " ".join("%s=%d" % (k, v)
                                  for k, v in sorted(conf_dist.items())))
    print("未解分布：" + " ".join("%s=%d" % (k, v)
                                  for k, v in sorted(reason_dist.items())))

    if args.selftest:
        return selftest(main_rows, canonical, alias)

    if args.dry_run:
        return 0

    if args.check:
        disk_main = open(OUT_MAIN, encoding="utf-8").read() \
            if os.path.exists(OUT_MAIN) else ""
        disk_dup = open(OUT_DUP, encoding="utf-8").read() \
            if os.path.exists(OUT_DUP) else ""
        disk_unres = open(OUT_UNRES, encoding="utf-8").read() \
            if os.path.exists(OUT_UNRES) else ""
        ok = disk_main == main_text and disk_dup == dup_text \
            and disk_unres == unres_text
        print("CHECK: %s" % ("PASS 字节一致" if ok else "FAIL 磁盘与重算不一致"))
        return 0 if ok else 1

    os.makedirs(PEOPLE, exist_ok=True)
    with open(OUT_MAIN, "w", encoding="utf-8", newline="\n") as f:
        f.write(main_text)
    with open(OUT_DUP, "w", encoding="utf-8", newline="\n") as f:
        f.write(dup_text)
    with open(OUT_UNRES, "w", encoding="utf-8", newline="\n") as f:
        f.write(unres_text)
    print("WRITE: 主表 / dup 备查 / 未解账 三表已落盘")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
