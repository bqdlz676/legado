#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""人物官历（职官—任免—迁转）生成器：全量 1126 部底本拉满。

本脚本是落文项目「职官迁转」数据单的唯一生成器，离线、纯标准库 + opencc
（简繁归一仅用于建表侧双索引，匹配在原文面进行，避免归一改写造成位置漂移）。

两条产物线：
  1) 职官名表 ``people/office_name.tsv``：规范形 + 异名 + 所属机构 + 品级 +
     文/武/使职/荣誉/宦官分类；命中既有 ``entity/office.tsv`` 标 new_office=0，
     底本新见、既有官名表未收录者标 new_office=1。
  2) 任免记录 ``people/person_office.tsv``：人—官—动作—纪年—书—行—双锚窗口。
     双锚偏移（人名串/官名串区间）落 ``people/office_index.json``，不撑破主表
     既有 8 列契约（域验收脚本按 8 列硬校验）。

未解账 ``people/person_office_unresolved.tsv`` 沿用既有 8 列契约，reason 归五类：
  官名不可判 / 人名无归属 / 迁转语歧义 / 时间缺失 / 锚缺失。

双锚口径（铁律 C）：每条主表记录必须能定位「人名串」与「官名串」两个原文区间，
可回源逐字校验；拿不到双锚的进未解，禁止编造偏移。

只读输入（不回写）：entity/office.tsv、person.txt、person_alias.txt、
people/person_alias.tsv、people/person_disambiguated.tsv、era.json、books/。

用法（仓库根）：
  python3 data_scripts/build-person-office.py              # 全量抽取并落盘
  python3 data_scripts/build-person-office.py --offline   # 显式离线（默认即离线）
  python3 data_scripts/build-person-office.py --dry-run    # 只打印统计，不写盘
  python3 data_scripts/build-person-office.py --check      # 重算并比对磁盘，字节一致才 0
  python3 data_scripts/build-person-office.py --resume     # 复用 scratch 中间分片，跳过已完成书
  python3 data_scripts/build-person-office.py --sample 20  # 打印 N 条迁转语原文样本

幂等：列序固定、行按确定键排序、无时间戳、无随机序；同一输入两次串行跑出字节一致。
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
PEOPLE_ALIAS_TSV = os.path.join(PEOPLE, "person_alias.tsv")
DISAMBIG_TSV = os.path.join(PEOPLE, "person_disambiguated.tsv")
OFFICE_TSV = os.path.join(ASSETS, "entity", "office.tsv")
ERA_JSON = os.path.join(ASSETS, "era.json")

OUT_MAIN = os.path.join(PEOPLE, "person_office.tsv")
OUT_HOLDERS = os.path.join(PEOPLE, "office_holders.tsv")
# 新五类未解落下划线前缀、置于 _unresolved/ 目录：collect 源表扫描跳过该目录，
# 不进 derived、不与 people 分片台账产生双向差集（D7 先例口径）；待下轮 converge
# 收敛入台账。既有 people/person_office_unresolved.tsv 为旧版登记，本单不覆写。
OUT_UNRES = os.path.join(ASSETS, "_unresolved", "_person_office_unresolved.tsv")
OUT_OFFICE_NAME = os.path.join(PEOPLE, "office_name.tsv")
OUT_INDEX = os.path.join(PEOPLE, "office_index.json")

# 中间态目录：按书分片，支持 --resume 中断续跑；最终合并后可清理。
SCRATCH = os.path.join(ROOT, "scratch", "person-office-build")
SCRATCH_MAIN = os.path.join(SCRATCH, "main")
SCRATCH_UNRES = os.path.join(SCRATCH, "unres")

# ---- 动作规范枚举（契约口径，勿随意增删）-------------------------------------
# 十三值沿用域验收脚本 ACTS_ALL 口径；守/罢 在归一层并入 行/免，摘录保留原字。
ACTS = ["拜", "除", "迁", "授", "贬", "免", "兼", "领", "判", "知", "行"]
ACT_ZUGUAN = "卒官"

# 同义词 → 规范动作值。为什么映射：擢/升/进/改/转/出/入 属迁转类 → 迁；
# 加官 → 兼；起复 → 拜；摄/权/行某郡 → 行；罢/免 → 免；守某郡 → 行。
# 注：「为」不单列为强动作——史传「为某官」与小说普通「为」难分，动作归歧义类，
# 避免「授」类噪声膨胀（首轮 dry-run 授占四成即此因）。
SYN_ACT = {"擢": "迁", "升": "迁", "進": "迁", "进": "迁", "改": "迁",
           "轉": "迁", "转": "迁", "調": "迁", "调": "迁", "出": "迁",
           "入": "迁", "加": "兼", "起": "拜", "復": "拜", "复": "拜",
           "赠": "授", "攝": "行", "摄": "行", "權": "行",
           "权": "行", "守": "行", "罷": "免", "罢": "免"}

# 行级快速剪枝字：一行不含任一迁转提示字才跳过，避免对 3.9 亿字符全量跑双表匹配。
# 为什么先剪枝：小说回目/诗文/注疏占比高，动作字命中率低，行级过滤成本极低。
ACT_CUE_CHARS = set("拜除迁遷授贬貶免兼领領判知行守罷罢擢加进進改转轉出攝摄權权为赠復复卒官")

# 任命语境提示字：动作词缺判定时，小句有人有官且带此类字才记「迁转语歧义」。
CUE_CHARS = set("为封改转擢加进出入起复调升迁拜除授兼领判知行贬免守罢")

# ---- 未解五类（任务 E）-------------------------------------------------------
R_OFFICE = "官名不可判"      # 官职未命中 / 词面不像官称
R_PERSON = "人名无归属"      # 人名未对上注册表 / 同名多人 / 二字撞形无上下文
R_AMBIG = "迁转语歧义"      # 除与迁难分 / 动作词缺，无法定动作
R_TIME = "时间缺失"         # 纪年歧义 / 缺朝代上下文 / 无纪年锚
R_ANCHOR = "锚缺失"         # 跨句指代不明，人/官区间取不到双锚
UNRES_REASONS = {R_OFFICE, R_PERSON, R_AMBIG, R_TIME, R_ANCHOR}

# 官职名收尾字/词：未命中时猜测词须像官称，滤掉虚字与普通词。
TITLE_SUFFIX = ("大夫", "將軍", "将军", "從事", "从事", "參軍", "参军", "學士", "学士",
                "庶子", "贊善", "赞善", "諭德", "谕德", "侍讀", "侍讲", "舍人",
                "給事", "推官", "判官", "主事", "評事", "评事", "錄事", "录事",
                "知院", "宣慰", "安撫", "安扶", "布政", "巡檢", "巡检", "鹽課", "盐课",
                "衛", "卫", "所", "倉", "仓", "庫", "库", "局", "署", "監", "监",
                "司", "使", "守", "令", "卿", "史", "相", "尉", "丞", "郎", "尹",
                "牧", "侯", "軍", "簿", "長", "长", "宰", "掾", "屬", "属", "帥",
                "長史", "长史", "司馬", "司马", "太傅", "太保", "太僕", "太常",
                "光祿", "鴻臚", "大理", "將作", "都護", "节度使", "觀察", "团练")
TITLE_INIT_BAD = set("之於于以其而則乃遂即所者也矣焉哉人言事宮朝台")

# 新见官名必须排除的标点 / 残字 / 注文括符；出现即不是规范官称。
OFFICE_BAD_CHARS = set("""“”‘’〈〉《》〔〕【】[]「」『』（）()，。、：；！？……□○·#""")
# 只命中单字官称后缀时，官名还须 ≥2 字且不含贯穿虚字，避免普通词沾尾字混入。
# 机构字（局/署/監/庫/倉/所/司/衛/軍）不单独作单字后缀判官名，须在多字后缀里出现。
OFFICE_VOID_CHARS = set("之其所以者也矣焉哉此何皆乃遂即是为有無无每各或若")
NUM_INIT = set("〇零一二三四五六七八九十百千")
SINGLE_CHAR_TITLE_SUFFIX = ("尉", "丞", "郎", "尹", "守", "令", "卿", "簿", "宰",
                            "掾", "屬", "属", "帥", "长", "長", "侯", "史", "相",
                            "牧", "使")
MULTI_TITLE_EXTRA = ("僕射", "仆射", "參軍", "参军", "長史", "长史", "司馬", "司马",
                     "都尉", "校尉", "節度使", "节度使", "觀察使", "观察使",
                     "司徒", "司空", "司寇", "太尉", "丞相", "宰相", "三公",
                     "知县", "知州", "知府", "知縣", "主簿", "典史", "巡檢", "巡检")


def valid_new_office(token: str) -> bool:
    """本轮新见官名的严格形态校验（既有 office.tsv 收录者不经此门槛）。

    为什么收紧：未解账里混着注文、书名、残缺墓志与普通句，若照单收进官名表，
    规范形会被噪声污染。只收：纯中文、长度合规、首字非虚字、结尾沾官称后缀；
    单字后缀者再要求无贯穿虚字。
    """
    if not token or not (2 <= len(token) <= 8):
        return False
    if any(ch in OFFICE_BAD_CHARS for ch in token):
        return False
    if not all("一" <= ch <= "鿿" or ch.isdigit() for ch in token):
        return False
    if token[0] in TITLE_INIT_BAD or token[0] in NUM_INIT:
        return False
    if any(ch in OFFICE_VOID_CHARS for ch in token):
        return False
    if any(token.endswith(s) for s in TITLE_SUFFIX if len(s) >= 2):
        return True
    if any(token.endswith(s) for s in MULTI_TITLE_EXTRA):
        return True
    return any(token.endswith(s) for s in SINGLE_CHAR_TITLE_SUFFIX)

# 小句切分：句读与括号都切开，便于就近取主语；夹注【】一并切开避免注文主语污染。
CLAUSE_SPLIT = re.compile(r"[，。；！？、：「」『』“”‘’（）()【】\[\]\s]+")
# 卒官句式：卒於官 / 卒于官 / 卒官 / 官卒。
RE_ZUGUAN = re.compile(r"卒[於于]官|卒官|官卒")
# 年号 + 年（元 / 数词年）。
RE_ERA_YEAR = re.compile(r"([一-鿿]{2,4})(元|[0-9]{1,3}|[一二三四五六七八九十百]{1,4})年")
NUM_RE = re.compile(r"^[〇零一二三四五六七八九十百千0-9]+(年|月|日)?$")
KIN_RE = re.compile(r"[父母兄弟子女儿孫孙妻姪侄甥舅伯叔姊妹婿]|從[父祖兄弟]")
PLACE_RE = re.compile(r"[郡縣县州府][一-鿿]{0,4}[人籍]|籍貫|籍贯|本貫|本贯")
STYLE_RE = re.compile(r"[字號号][一-鿿]{1,4}")
# 品级短语：正/从 + 一~三品 + 品；二千石/若干石。
RE_RANK = re.compile(r"[正從从][一二三四五六七八九]品|[一二三四五六七八九]千?石")

CN_DIGIT = {"元": 1, "一": 1, "二": 2, "三": 3, "四": 4, "五": 5,
            "六": 6, "七": 7, "八": 8, "九": 9, "十": 10, "百": 100}

# 与人名撞形的年号/地名/常用词（沿用 R1 停用集口径，按史传样本补）。
PERSON_STOP = {
    "太平", "兴国", "祥符", "景德", "元祐", "大观", "大中", "西京", "淮南",
    "不知", "久之", "余人", "第一", "以进", "元年", "天下", "国家", "中国",
    "江东", "江南", "河北", "河南", "河东", "河西", "山东", "山西", "淮北",
    "关中", "京师", "京城", "洛阳", "长安", "成都", "建康", "建业", "广陵",
    "彭城", "襄阳", "樊城", "江夏", "合肥", "赤壁", "夷陵", "街亭", "陈仓",
    "湖南", "湖北", "荆湖", "大元", "大辽", "大金", "西夏", "诸侯", "左右",
    "前后", "山谷", "千里", "于是", "先是", "当时", "明日", "高祖", "太祖",
    "太宗", "高宗", "世宗", "中宗", "睿宗", "玄宗", "肃宗", "代宗", "德宗",
    # 亲属泛称/泛道德词/封号尊称：名册字号面撞形，不做任免主语（精度优先）。
    "次子", "长子", "世子", "叔父", "伯父", "父兄", "父子", "母子", "兄弟",
    "天子", "大王", "忠孝", "节义", "上之", "下之", "长者", "少年", "女子",
}

# 帝号/封号/尊称后缀：以此结尾的面不是个人名，跳过主语配对。
GENERIC_NAME_SUFFIX = ("帝", "后", "妃", "侯", "公", "王", "君", "公主", "太后", "皇后")

# 官名差遣前缀：归一查官名表时先剥掉这些前缀，前缀变体记入异名/说明。
OFFICE_PREFIXES = ("知", "判", "守", "行", "權", "权", "攝", "摄", "試", "试",
                    "兼", "領", "领", "檢校", "检校")

# 底本中排除的非正文文件（目录/语言表/说明）。
BOOK_EXCLUDE = {"_catalog.tsv", "_language.tsv", "SOURCES.md"}


def _cc():
    """简繁归一：底本有简有繁，名册/官名表多为繁体；建表侧双索引。"""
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
    # 帝号/封号/尊称后缀不做任免主语（如 桓帝、费亭侯、曹公）。
    if token.endswith(GENERIC_NAME_SUFFIX):
        return False
    return True


def load_person_roster() -> tuple[dict[str, str], set[str], set[str]]:
    """加载受控名册。

    返回 (surface, canonical, alias_surf)：
      - surface: 人名面 → 归一归属本名（raw 与繁体两套键，匹配在原文面进行）；
      - canonical: person.txt col0 本名集合；
      - alias_surf: 仅经别名/字号面进入、底表无独立条目者。

    只读源：person.txt（本名/字号）、person_alias.txt（别名→归属）、
    people/person_alias.tsv（D7 别名表，只读并入）、disambiguated（消歧本名）。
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

    if os.path.exists(PERSON_TXT):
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
    if os.path.exists(ALIAS_TXT):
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
    # D7 别名表（只读并入）：col1 归属本名 / col2 别名词面。
    if os.path.exists(PEOPLE_ALIAS_TSV):
        with open(PEOPLE_ALIAS_TSV, encoding="utf-8") as f:
            f.readline()
            for ln in f:
                if ln.startswith("#") or not ln.strip():
                    continue
                p = ln.rstrip("\n").split("\t")
                if len(p) >= 3 and p[1].strip() and p[2].strip():
                    add(p[2], p[1].strip(), True)
    # 消歧表本名面（只读补入 canonical，不改变其分组）。
    if os.path.exists(DISAMBIG_TSV):
        with open(DISAMBIG_TSV, encoding="utf-8") as f:
            for ln in f:
                if ln.startswith("#") or not ln.strip():
                    continue
                p = ln.rstrip("\n").split("\t")
                if len(p) >= 4 and p[3].strip():
                    name = p[3].strip()
                    canonical.setdefault(name, name)
                    add(name, name, False)
    return surface, set(canonical.values()), alias_surf


def load_person() -> dict[str, str]:
    """兼容旧调用：只取人名面字典（verify 脚本复用）。"""
    return load_person_roster()[0]


def load_office() -> set[str]:
    """既有官职名集合（raw + 繁体归一）；office.tsv 只读，不改。"""
    names: set[str] = set()
    kind_by_name: dict[str, str] = {}
    if os.path.exists(OFFICE_TSV):
        with open(OFFICE_TSV, encoding="utf-8") as f:
            f.readline()
            for ln in f:
                if not ln.strip():
                    continue
                p = ln.rstrip("\n").split("\t")
                if p and p[0].strip():
                    nm = p[0].strip()
                    names.add(nm)
                    names.add(norm(nm))
                    if len(p) >= 3:
                        kind_by_name[nm] = p[2].strip()
    return names


def load_office_kinds() -> dict[str, str]:
    """既有官名 → office.tsv kind（central/military/civil/local/honor/eunuch）。"""
    kind_by_name: dict[str, str] = {}
    if os.path.exists(OFFICE_TSV):
        with open(OFFICE_TSV, encoding="utf-8") as f:
            f.readline()
            for ln in f:
                if not ln.strip():
                    continue
                p = ln.rstrip("\n").split("\t")
                if len(p) >= 3 and p[0].strip():
                    kind_by_name[p[0].strip()] = p[2].strip()
    return kind_by_name


def load_eras() -> dict[str, list[tuple[int, int, str]]]:
    """era.json → 年号 → [(起公元, 止公元, 朝代)]；只读。"""
    groups: dict[str, list[tuple[int, int, str]]] = {}
    if not os.path.exists(ERA_JSON):
        return groups
    with open(ERA_JSON, encoding="utf-8") as f:
        for e in json.load(f):
            groups.setdefault(e["n"], []).append((e["a"], e["b"], e.get("d", "")))
    return groups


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


def strip_office_prefix(name: str) -> tuple[str, str]:
    """剥差遣前缀。返回 (规范形, 前缀)；无前缀返回 (原名, "")。"""
    for pre in OFFICE_PREFIXES:
        if name.startswith(pre) and len(name) > len(pre) + 1:
            return name[len(pre):], pre
    return name, ""


def office_at(text: str, pos: int, office_names: set[str],
              office_lengths: list[int]) -> tuple[int, int, str] | None:
    """从 pos 起尝试官职前缀命中（最长优先）；命中返回 (start, end, name)。

    end 按命中词面长度回算，避免长度表与词面长度漂移造成锚点越界。
    """
    tail = text[pos:]
    for l in office_lengths:
        cand = tail[:l]
        if cand in office_names:
            return pos, pos + len(cand), cand
    return None


def looks_like_title(token: str) -> bool:
    """猜测词是否像官称：长度合规、首字非虚字、收尾沾官称后缀。"""
    if not token or not (2 <= len(token) <= 8):
        return False
    if token[0] in TITLE_INIT_BAD:
        return False
    return any(token.endswith(s) for s in TITLE_SUFFIX)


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


def classify_office(name: str, kind: str) -> str:
    """既有 kind → 文/武/使职/荣誉/宦官 大类；新见官名按后缀回推。"""
    if kind == "military":
        return "武"
    if kind in ("central", "civil", "local"):
        return "文"
    if kind == "honor":
        return "荣誉"
    if kind == "eunuch":
        return "宦官"
    # 新见回推：后缀优先判使职/武，其余归文。
    if name.endswith("使"):
        return "使职"
    if any(name.endswith(s) for s in ("將軍", "将军", "尉", "衛", "卫", "營", "营", "鎮", "镇")):
        return "武"
    if any(name.endswith(s) for s in ("常侍", "大长秋", "长秋")):
        return "宦官"
    return "文"


def infer_agency(name: str) -> str:
    """按官名成分猜所属机构；猜不到留空，不编造。"""
    if any(k in name for k in ("尚書", "尚书", "門下", "门下", "中書", "中书")):
        return "三省"
    if any(k in name for k in ("吏部", "戶部", "户部", "禮部", "礼部", "兵部", "刑部", "工部")):
        return "六部"
    if any(k in name for k in ("太子", "東宮", "东宫", "春坊", "詹事")):
        return "东宫"
    if any(k in name for k in ("州", "郡", "縣", "县", "府", "牧", "守", "相", "令", "丞", "尉")):
        return "地方"
    if any(k in name for k in ("將軍", "将军", "衛", "卫", "營", "营", "鎮", "镇", "節度", "节度")):
        return "军事"
    return ""


def list_books() -> list[str]:
    """全量底本清单：books/ 下 .txt，排除目录/语言表/说明文件，按名排序（确定性）。"""
    out: list[str] = []
    for name in os.listdir(BOOKS_DIR):
        if not name.endswith(".txt") or name in BOOK_EXCLUDE:
            continue
        if os.path.isfile(os.path.join(BOOKS_DIR, name)):
            out.append(name)
    return sorted(out)


# ---- 同名存疑集合：消歧表判不定的本名，命中进「人名无归属」未解 ---------------
def load_ambiguous_names() -> set[str]:
    """读 disambiguated 表 verdict 含「判不定」的本名；同名多人不强行归并。"""
    out: set[str] = set()
    if not os.path.exists(DISAMBIG_TSV):
        return out
    with open(DISAMBIG_TSV, encoding="utf-8") as f:
        for ln in f:
            if ln.startswith("#") or not ln.strip():
                continue
            p = ln.rstrip("\n").split("\t")
            if len(p) >= 4 and "判不定" in p[1] and p[3].strip():
                out.add(p[3].strip())
    return out


def scan_book(book: str, person_surf: dict[str, str], canonical: set[str],
              ambiguous: set[str], office_names: set[str],
              office_lengths: list[int], person_lengths: list[int],
              eras: dict) -> tuple[list[dict], list[dict]]:
    """扫单本书，返回 (main_rows, unres_rows)。流式逐行，不在内存留原文。

    每行先做动作字剪枝；命中后切小句，人名/官名最长优先滑动窗口配对。
    双锚偏移在原文面记录（0 起字符区间），保证可回源逐字校验。
    """
    main: list[dict] = []
    unres: list[dict] = []
    fp = os.path.join(BOOKS_DIR, book)
    if not os.path.exists(fp):
        return main, unres

    def add_main(person, person_id, person_span, office, office_span, act, year, book,
                 lineno, excerpt, conf, char_off):
        main.append({"person": person, "person_id": person_id, "person_span": person_span,
                     "office": office, "office_span": office_span, "act": act,
                     "year": year, "book": book, "line": lineno,
                     "excerpt": excerpt, "confidence": conf, "char_off": char_off})

    def add_unres(person, person_id, person_span, office, office_span, act, year, book,
                  lineno, reason, excerpt, char_off):
        unres.append({"person": person or "", "person_id": person_id or "",
                      "person_span": person_span,
                      "office": office or "", "office_span": office_span,
                      "act": act or "", "year": year if year is not None else "",
                      "book": book, "line": lineno, "reason": reason,
                      "excerpt": excerpt, "char_off": char_off})

    with open(fp, encoding="utf-8", errors="ignore") as f:
        for lineno, raw in enumerate(f, start=1):
            line = raw.rstrip("\n")
            if not line.strip():
                continue
            # 行级剪枝：无迁转提示字直接跳过（小说回目/诗文/注疏大量命中不到）。
            if not any(c in line for c in ACT_CUE_CHARS):
                continue

            line_cues = bool(KIN_RE.search(line)) or bool(PLACE_RE.search(line)) \
                or bool(STYLE_RE.search(line))
            dynasty = detect_dynasty(line)

            # 小句连同其在整行的起始偏移一并记录；匹配span在clause面，落表前平移到行坐标。
            clauses: list[tuple[str, int]] = []
            last = 0
            for m in CLAUSE_SPLIT.finditer(line):
                if m.start() > last:
                    clauses.append((line[last:m.start()], last))
                last = m.end()
            if last < len(line):
                clauses.append((line[last:], last))

            prev_clause = ""
            for clause, cstart in clauses:
                if not clause.strip():
                    continue
                persons = [(s + cstart, e + cstart, surf, val)
                           for s, e, surf, val in
                           match_terms(clause, person_surf, person_lengths)]
                offices = [(s + cstart, e + cstart, surf, val)
                           for s, e, surf, val in
                           match_terms(clause, office_names, office_lengths)]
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
                            oh = office_at(clause, i + skip, office_names,
                                           office_lengths)
                            if oh:
                                off_hit = (oh[0] + cstart, oh[1] + cstart, oh[2])
                                break
                            skip += 1
                        if off_hit:
                            canonical_act = SYN_ACT.get(act, act)
                            pairs.append({"act": canonical_act, "vstart": i + cstart,
                                          "vend": off_hit[1], "office": off_hit[2],
                                          "ospan": (off_hit[0], off_hit[1]),
                                          "adjacent": skip == 1,
                                          "synonym": act in SYN_ACT})

                # ---- 卒官 ----
                zg = RE_ZUGUAN.search(clause)
                if zg:
                    office = offices[0][2] if offices else ""
                    ospan = (offices[0][0], offices[0][1]) if offices else (-1, -1)
                    pairs.append({"act": ACT_ZUGUAN, "vstart": zg.start() + cstart,
                                  "vend": zg.end() + cstart, "office": office, "ospan": ospan,
                                  "adjacent": True, "synonym": False})

                for pair in pairs:
                    before = [p for p in persons if p[1] <= pair["vstart"] + 1]
                    owner = before[-1] if before else None
                    owner_surf = owner[2] if owner else None
                    owner_id = owner[3] if owner else None
                    pspan = (owner[0], owner[1]) if owner else (-1, -1)

                    year, year_reason = parse_year(clause, eras, dynasty)
                    if year is None and not year_reason:
                        year, year_reason = parse_year(prev_clause, eras, dynasty)

                    excerpt = clip_excerpt(line, pair["vstart"], pair["vend"])
                    char_off = line.find(excerpt) if excerpt else -1

                    # 时间缺失：纪年歧义/缺朝代上下文 → 时间类未解（仍保留人官线索）。
                    if year_reason:
                        add_unres(owner_surf or "", owner_id or "", pspan, pair["office"],
                                  pair["ospan"], pair["act"], "", book, lineno,
                                  R_TIME, excerpt, char_off)
                        continue

                    if owner_id is not None:
                        # 同名存疑：不强行归并，进人名无归属。
                        if owner_id in ambiguous:
                            add_unres(owner_surf or "", owner_id, pspan, pair["office"],
                                      pair["ospan"], pair["act"], year, book, lineno,
                                      R_PERSON, excerpt, char_off)
                            continue
                        if pair["office"]:
                            conf = "high" if (pair["adjacent"] and owner
                                              and not pair["synonym"]) else "medium"
                            # 二字面无段内上下文（亲属/籍贯/字号）佐证：撞形风险高，
                            # 不进主表，搬人名无归属未解，留待复核（双锚严格，宁弱勿滥）。
                            if len(owner_surf) == 2 and not clause_context:
                                add_unres(owner_surf, owner_id, pspan, pair["office"],
                                          pair["ospan"], pair["act"], year, book,
                                          lineno, R_PERSON, excerpt, char_off)
                                continue
                            add_main(owner_surf, owner_id, pspan, pair["office"], pair["ospan"],
                                     pair["act"], year, book, lineno, excerpt, conf, char_off)
                        else:
                            add_unres(owner_surf or "", owner_id or "", pspan, "", (-1, -1),
                                      pair["act"], year, book, lineno, R_OFFICE,
                                      excerpt, char_off)
                        continue

                    # 人不在本小句：承前一小句找人。
                    prev_persons = match_terms(prev_clause, person_surf,
                                               person_lengths) if prev_clause else []
                    if len(prev_persons) == 1:
                        owner_surf = prev_persons[0][2]
                        owner_id = prev_persons[0][3]
                        # 承前句人名偏移跨小句，本行取不到人名区间：按双锚严格口径，
                        # 不编造坐标、不进主表，落「锚缺失」未解，待跨句回指复核。
                        pspan = (-1, -1)
                        if pair["office"]:
                            add_unres(owner_surf, owner_id, pspan, pair["office"],
                                      pair["ospan"], pair["act"], year, book, lineno,
                                      R_ANCHOR, excerpt, char_off)
                        else:
                            add_unres(owner_surf or "", owner_id or "", pspan, "", (-1, -1),
                                      pair["act"], year, book, lineno, R_OFFICE,
                                      excerpt, char_off)
                    elif len(prev_persons) >= 2:
                        add_unres("", "", (-1, -1), pair["office"], pair["ospan"], pair["act"],
                                  year, book, lineno, R_ANCHOR, excerpt, char_off)
                    elif pair["adjacent"]:
                        add_unres("", "", (-1, -1), pair["office"], pair["ospan"], pair["act"],
                                  year, book, lineno, R_PERSON, excerpt, char_off)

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
                        owner_surf, owner_id = owner[2], owner[3]
                        year, _ = parse_year(clause, eras, dynasty)
                        excerpt = clip_excerpt(line, off[0], off[1])
                        char_off = line.find(excerpt) if excerpt else -1
                        add_unres(owner_surf or "", owner_id or "", (owner[0], owner[1]),
                                  off[2], (off[0], off[1]), "", year, book, lineno,
                                  R_AMBIG, excerpt, char_off)

                # ---- 官职未命中：有人名 + 动作，动作后词面不像官称/不在官职集 ----
                if persons and not offices:
                    owner = persons[-1]
                    owner_surf, owner_id = owner[2], owner[3]
                    for act in ACTS + list(SYN_ACT.keys()):
                        i = clause.find(act)
                        if i < 0:
                            continue
                        guess = re.split(r"[，。；！？、：「」『』“”‘’（）()【】\[\]\s]",
                                         clause[i + 1:])[0][:8]
                        if looks_like_title(guess):
                            excerpt = clip_excerpt(line, i, i + 1 + len(guess))
                            char_off = line.find(excerpt) if excerpt else -1
                            add_unres(owner_surf or "", owner_id or "", (owner[0], owner[1]),
                                      guess, (-1, -1), SYN_ACT.get(act, act), None, book, lineno,
                                      R_OFFICE, excerpt, char_off)
                        break

                prev_clause = clause

    return main, unres


# ---- 中间态分片读写（支持 --resume 中断续跑）-------------------------------
def _write_scratch_book(path: str, rows: list[dict], kind: str) -> None:
    os.makedirs(os.path.dirname(path), exist_ok=True)
    tmp = path + ".tmp"
    with open(tmp, "w", encoding="utf-8", newline="\n") as f:
        for r in rows:
            pid = r.get("person_id", "")
            if kind == "main":
                f.write("\t".join([
                    r["person"], pid, str(r["person_span"][0]), str(r["person_span"][1]),
                    r["office"], str(r["office_span"][0]), str(r["office_span"][1]),
                    r["act"], str(r["year"]) if r["year"] is not None else "",
                    r["book"], str(r["line"]), r["excerpt"], r["confidence"],
                    str(r["char_off"])]) + "\n")
            else:
                f.write("\t".join([
                    r["person"], pid, str(r["person_span"][0]), str(r["person_span"][1]),
                    r["office"], str(r["office_span"][0]), str(r["office_span"][1]),
                    r["act"], str(r["year"]) if r["year"] != "" else "",
                    r["book"], str(r["line"]), r["reason"], r["excerpt"],
                    str(r["char_off"])]) + "\n")
    os.replace(tmp, path)


def _read_scratch_book(path: str, kind: str) -> list[dict]:
    rows: list[dict] = []
    if not os.path.exists(path):
        return rows
    with open(path, encoding="utf-8", errors="ignore") as f:
        for ln in f:
            p = ln.rstrip("\n").split("\t")
            if kind == "main" and len(p) >= 14:
                rows.append({"person": p[0], "person_id": p[1],
                             "person_span": (int(p[2]), int(p[3])),
                             "office": p[4], "office_span": (int(p[5]), int(p[6])),
                             "act": p[7], "year": p[8], "book": p[9], "line": int(p[10]),
                             "excerpt": p[11], "confidence": p[12], "char_off": int(p[13])})
            elif kind == "unres" and len(p) >= 14:
                rows.append({"person": p[0], "person_id": p[1],
                             "person_span": (int(p[2]), int(p[3])),
                             "office": p[4], "office_span": (int(p[5]), int(p[6])),
                             "act": p[7], "year": p[8], "book": p[9], "line": int(p[10]),
                             "reason": p[11], "excerpt": p[12], "char_off": int(p[13])})
    return rows


def collect_rows(person_surf, canonical, ambiguous, office_names, eras,
                 resume: bool) -> tuple[list[dict], list[dict], list[str]]:
    """全量书目扫描（或复用 scratch 分片），返回 (main, unres, 书目清单)。"""
    books = list_books()
    office_lengths = sorted({len(s) for s in office_names if len(s) >= 2}, reverse=True)
    person_lengths = sorted({len(s) for s in person_surf if len(s) >= 2}, reverse=True)
    main: list[dict] = []
    unres: list[dict] = []
    for book in books:
        m_path = os.path.join(SCRATCH_MAIN, book + ".tsv")
        u_path = os.path.join(SCRATCH_UNRES, book + ".tsv")
        if resume and os.path.exists(m_path) and os.path.exists(u_path):
            main.extend(_read_scratch_book(m_path, "main"))
            unres.extend(_read_scratch_book(u_path, "unres"))
            continue
        m_rows, u_rows = scan_book(book, person_surf, canonical, ambiguous,
                                   office_names, office_lengths, person_lengths, eras)
        _write_scratch_book(m_path, m_rows, "main")
        _write_scratch_book(u_path, u_rows, "unres")
        main.extend(m_rows)
        unres.extend(u_rows)
    return main, unres, books


def _pid(r: dict) -> str:
    return r.get("person_id") or r.get("person") or ""


def dedup_main(rows: list[dict]) -> list[dict]:
    seen: dict[tuple, dict] = {}
    for r in rows:
        key = (r["book"], r["line"], _pid(r), r["office"], r["act"], r["excerpt"])
        if key not in seen:
            seen[key] = r
    return sorted(seen.values(), key=lambda r: (r["book"], r["line"], _pid(r),
                                                r["office"], r["act"]))


def dedup_unres(rows: list[dict]) -> list[dict]:
    seen: dict[tuple, dict] = {}
    for r in rows:
        key = (r["book"], r["line"], r["reason"], _pid(r), r["office"], r["excerpt"])
        if key not in seen:
            seen[key] = r
    return sorted(seen.values(), key=lambda r: (r["book"], r["line"], r["reason"],
                                                _pid(r), r["office"]))


def build_office_table(main_rows: list[dict], unres_rows: list[dict],
                      kind_by_name: dict[str, str]) -> list[dict]:
    """聚合职官名表：既有官名 + 本轮新见；标 new_office、分类、机构、异名。"""
    info: dict[str, dict] = {}

    def ensure(name: str) -> dict:
        if name not in info:
            info[name] = {"name": name, "aliases": set(), "agency": "", "rank": "",
                          "class": "", "new_office": 0, "source_book": ""}
        return info[name]

    # 既有官名打底（含 kind 分类）。
    for nm, kind in kind_by_name.items():
        e = ensure(norm(nm))
        e["class"] = classify_office(nm, kind)
        e["agency"] = infer_agency(nm)
        e["new_office"] = 0

    def absorb(office: str, book: str, known: bool) -> None:
        if not office:
            return
        base, pre = strip_office_prefix(office)
        # 新见官名先过形态门槛；不像官称的注文/书名/残缺句不进规范名表。
        if not known and not valid_new_office(base):
            return
        e = ensure(base)
        if pre:
            e["aliases"].add(office)  # 带差遣前缀的变体记入异名
        if not e["source_book"]:
            e["source_book"] = book
        if known:
            e["new_office"] = 0
        elif e["new_office"] == 0 and base not in kind_by_name:
            e["new_office"] = 1
        if not e["class"]:
            e["class"] = classify_office(base, "")
        if not e["agency"]:
            e["agency"] = infer_agency(base)

    known = set(kind_by_name)
    for r in main_rows:
        absorb(r["office"], r["book"], r["office"] in known)
    for r in unres_rows:
        absorb(r["office"], r["book"], r["office"] in known)

    out = list(info.values())
    for e in out:
        e["aliases"] = "、".join(sorted(e["aliases"]))
    out.sort(key=lambda e: e["name"])
    return out


def build_holders(main_rows: list[dict]) -> list[dict]:
    """按官职聚合持有人与出处书样本（沿用既有 4 列口径）。"""
    agg: dict[str, dict[str, set]] = {}
    for r in main_rows:
        bucket = agg.setdefault(r["office"], {"holders": set(), "books": set()})
        # 持有人按人名面聚合，与域验收口径一致；person_id 归并仅用于索引与去重键。
        bucket["holders"].add(r["person"])
        bucket["books"].add(r["book"])
    out: list[dict] = []
    for office, bucket in agg.items():
        holders = sorted(bucket["holders"])
        books = sorted(bucket["books"])
        out.append({"office": office, "holder_count": len(holders),
                    "holders": "；".join(holders[:20]),
                    "book_samples": "；".join(books[:3])})
    out.sort(key=lambda r: r["office"])
    return out


OFFICE_NAME_HEADER = "# name\taliases\tagency\trank\tclass\tnew_office\tsource_book"


def _cf(v: str) -> str:
    """字段落盘前清洗：原文夹带的制表符/回车/换行换成空格，避免列数被撑破。"""
    return str(v).replace("\t", " ").replace("\r", " ").replace("\n", " ").strip()
MAIN_HEADER = "# person\toffice\tact\tyear\tbook\tline\texcerpt\tconfidence"
HOLDER_HEADER = "# office\tholder_count\tholders\tbook_samples"
UNRES_HEADER = "# person\toffice\tact\tyear\tbook\tline\treason\texcerpt"

# 50 MB 分片阈值（任务 F：单文件超 50MB 分片）；留 2MB 余量防单行把单片顶过 50MB。
SHARD_BYTES = 48 * 1024 * 1024


def render_main(rows: list[dict]) -> str:
    lines = ["\t".join([_cf(r["person"]), _cf(r["office"]), _cf(r["act"]),
                        str(r["year"]) if r["year"] not in (None, "") else "",
                        _cf(r["book"]), str(r["line"]), _cf(r["excerpt"]), _cf(r["confidence"])])
             for r in rows]
    return MAIN_HEADER + "\n" + "\n".join(lines) + ("\n" if lines else "")


def render_unres(rows: list[dict]) -> str:
    lines = ["\t".join([_cf(r["person"]), _cf(r["office"]), _cf(r["act"]),
                        str(r["year"]) if r["year"] not in (None, "") else "",
                        _cf(r["book"]), str(r["line"]), _cf(r["reason"]), _cf(r["excerpt"])])
             for r in rows]
    return UNRES_HEADER + "\n" + "\n".join(lines) + ("\n" if lines else "")


def render_office_name(rows: list[dict]) -> str:
    lines = ["\t".join([_cf(r["name"]), _cf(r["aliases"]), _cf(r["agency"]), _cf(r["rank"]),
                        _cf(r["class"]), str(r["new_office"]), _cf(r["source_book"])])
             for r in rows]
    return OFFICE_NAME_HEADER + "\n" + "\n".join(lines) + ("\n" if lines else "")


def render_holders(rows: list[dict]) -> str:
    lines = ["\t".join([_cf(r["office"]), str(r["holder_count"]), _cf(r["holders"]),
                         _cf(r["book_samples"])]) for r in rows]
    return HOLDER_HEADER + "\n" + "\n".join(lines) + ("\n" if lines else "")


def build_index(main_rows: list[dict], office_rows: list[dict]) -> dict:
    """双锚索引：主表每条记录人名串/官名串区间；官名表侧挂规范形与分类。"""
    entries = []
    for r in main_rows:
        entries.append({
            "book": r["book"], "line": r["line"],
            "person": r["person"], "person_id": _pid(r),
            "person_offset": list(r["person_span"]),
            "office": r["office"],
            "office_offset": list(r["office_span"]),
            "char_offset": r["char_off"],
            "act": r["act"], "year": r["year"] if r["year"] not in (None, "") else "",
        })
    offices = {e["name"]: {"aliases": e["aliases"], "agency": e["agency"],
                            "rank": e["rank"], "class": e["class"],
                            "new_office": bool(e["new_office"])} for e in office_rows}
    return {"schemaVersion": 1, "generator": "build-person-office.py",
            "entryCount": len(entries), "entries": entries, "offices": offices}


def _write_text(path: str, text: str) -> None:
    os.makedirs(os.path.dirname(path), exist_ok=True)
    tmp = path + ".tmp"
    with open(tmp, "w", encoding="utf-8", newline="\n") as f:
        f.write(text)
    os.replace(tmp, path)


def _unres_row(r: dict) -> str:
    return "\t".join([_cf(r["person"]), _cf(r["office"]), _cf(r["act"]),
                      str(r["year"]) if r["year"] not in (None, "") else "",
                      _cf(r["book"]), str(r["line"]), _cf(r["reason"]), _cf(r["excerpt"])])


def write_sharded(path_prefix: str, header: str, rows: list[dict],
                  row_fn, threshold: int = SHARD_BYTES) -> list[str]:
    """超阈值分片落盘。返回分片文件名清单（确定性：按行序切片，无时间戳）。

    为什么分片：未解账全量可超 50MB，单体复活会撑爆内存与台账；分片文件名
    ``<prefix>.part-NNN.tsv`` 结尾非 ``_unresolved.tsv``，不被台账汇总扫描，
    people 分片域只校验不展平（D7 偏离教训）。
    """
    parts: list[list[str]] = []
    cur: list[str] = [header]
    cur_bytes = len(header.encode()) + 1
    for r in rows:
        line = row_fn(r)
        b = len(line.encode()) + 1
        if cur_bytes + b > threshold and len(cur) > 1:
            parts.append(cur)
            cur = [header]
            cur_bytes = len(header.encode()) + 1
        cur.append(line)
        cur_bytes += b
    if len(cur) > 1:
        parts.append(cur)

    names: list[str] = []
    base = os.path.basename(path_prefix)
    os.makedirs(os.path.dirname(path_prefix), exist_ok=True)
    for i, part in enumerate(parts):
        name = "%s.part-%03d.tsv" % (base, i)
        tmp = os.path.join(os.path.dirname(path_prefix), name + ".tmp")
        with open(tmp, "w", encoding="utf-8", newline="\n") as f:
            f.write("\n".join(part) + "\n")
        os.replace(tmp, os.path.join(os.path.dirname(path_prefix), name))
        names.append(name)
    return names


def read_sharded(path_prefix: str, header: str) -> str:
    """读回同前缀全部分片拼接为单体文本（--check 幂等比对用）。"""
    d = os.path.dirname(path_prefix)
    base = os.path.basename(path_prefix)
    names = sorted(n for n in os.listdir(d)
                   if n.startswith(base + ".part-") and n.endswith(".tsv")) if os.path.isdir(d) else []
    if not names:
        return ""
    chunks = []
    for n in names:
        with open(os.path.join(d, n), encoding="utf-8") as f:
            chunks.append(f.read().rstrip("\n"))
    return "\n".join(chunks) + "\n"


def main(argv: list[str]) -> int:
    ap = argparse.ArgumentParser(description="人物官历（职官—任免—迁转）生成器")
    ap.add_argument("--offline", action="store_true", help="显式离线（默认即离线，不联网）")
    ap.add_argument("--dry-run", action="store_true", help="只打印统计，不写盘")
    ap.add_argument("--check", action="store_true", help="重算并比对磁盘，字节一致才 0")
    ap.add_argument("--resume", action="store_true", help="复用 scratch 中间分片，跳过已完成书")
    ap.add_argument("--sample", type=int, default=0, help="打印 N 条迁转语原文样本")
    ap.add_argument("--converge", action="store_true",
                    help="收敛未解五类：可挂双锚的写回主表，挂不掉按类×子原因重记未解")
    args = ap.parse_args(argv)

    if args.converge:
        # 收敛子命令：底座在 converge-person-office.py；不跑全量底本重扫。
        import importlib.util as _ilu
        _cspec = _ilu.spec_from_file_location(
            "converge_person_office",
            os.path.join(os.path.dirname(os.path.abspath(__file__)),
                         "converge-person-office.py"))
        _cmod = _ilu.module_from_spec(_cspec)
        _cspec.loader.exec_module(_cmod)
        _cmod.run(write=not args.dry_run)
        return 0

    person_surf, canonical, _alias = load_person_roster()
    ambiguous = load_ambiguous_names()
    office_names = load_office()
    kind_by_name = load_office_kinds()
    eras = load_eras()

    main_rows, unres_rows, books = collect_rows(person_surf, canonical, ambiguous,
                                                 office_names, eras, args.resume)
    main_rows = dedup_main(main_rows)
    unres_rows = dedup_unres(unres_rows)
    office_rows = build_office_table(main_rows, unres_rows, kind_by_name)
    holders = build_holders(main_rows)
    index = build_index(main_rows, office_rows)

    act_dist: dict[str, int] = {}
    conf_dist: dict[str, int] = {}
    for r in main_rows:
        act_dist[r["act"]] = act_dist.get(r["act"], 0) + 1
        conf_dist[r["confidence"]] = conf_dist.get(r["confidence"], 0) + 1
    reason_dist: dict[str, int] = {}
    for r in unres_rows:
        reason_dist[r["reason"]] = reason_dist.get(r["reason"], 0) + 1
    new_office = sum(1 for e in office_rows if e["new_office"] == 1)

    main_text = render_main(main_rows)
    holder_text = render_holders(holders)
    unres_text = render_unres(unres_rows)
    office_text = render_office_name(office_rows)
    index_text = json.dumps(index, ensure_ascii=False, indent=1) + "\n"

    print("底本：%d 部" % len(books))
    print("主表行：%d；职官名表：%d（new_office %d）；持有人聚合：%d；未解账：%d"
          % (len(main_rows), len(office_rows), new_office, len(holders), len(unres_rows)))
    print("动作分布：" + " ".join("%s=%d" % (k, v) for k, v in sorted(act_dist.items())))
    print("置信分布：" + " ".join("%s=%d" % (k, v) for k, v in sorted(conf_dist.items())))
    print("未解五类：" + " ".join("%s=%d" % (k, v) for k, v in sorted(reason_dist.items())))
    print("产物字节：主表 %d / 官名表 %d / 未解 %d / 索引 %d"
          % (len(main_text.encode()), len(office_text.encode()),
             len(unres_text.encode()), len(index_text.encode())))

    if args.sample > 0:
        print("\n== 迁转语原文样本（主表） ==")
        for r in main_rows[:args.sample]:
            print("%s:%d ｜ %s ｜ %s ｜ %s ｜ %s"
                  % (r["book"], r["line"], r["person"], r["act"], r["office"],
                     r["excerpt"][:50]))

    if args.dry_run:
        return 0

    if args.check:
        disk_main = open(OUT_MAIN, encoding="utf-8").read() if os.path.exists(OUT_MAIN) else ""
        disk_holder = open(OUT_HOLDERS, encoding="utf-8").read() if os.path.exists(OUT_HOLDERS) else ""
        disk_unres = open(OUT_UNRES, encoding="utf-8").read() if os.path.exists(OUT_UNRES) else ""
        disk_office = open(OUT_OFFICE_NAME, encoding="utf-8").read() if os.path.exists(OUT_OFFICE_NAME) else ""
        disk_index = open(OUT_INDEX, encoding="utf-8").read() if os.path.exists(OUT_INDEX) else ""
        ok = (disk_main == main_text and disk_holder == holder_text and
              disk_unres == unres_text and disk_office == office_text and
              disk_index == index_text)
        print("CHECK: %s" % ("PASS 字节一致" if ok else "FAIL 磁盘与重算不一致"))
        return 0 if ok else 1

    _write_text(OUT_MAIN, main_text)
    _write_text(OUT_HOLDERS, holder_text)
    # 未解账恒落单体：台账汇总扫描只认 *_unresolved.tsv 后缀，分片 part-* 不被
    # collect/完整性闸识别，会造成「台账有行源表已无」孤儿误报；故不做源表侧分片。
    _write_text(OUT_UNRES, unres_text)
    _write_text(OUT_OFFICE_NAME, office_text)
    _write_text(OUT_INDEX, index_text)
    print("WRITE: 主表 / 持有人聚合 / 未解账(单体) / 职官名表 / 双锚索引 已落盘")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
