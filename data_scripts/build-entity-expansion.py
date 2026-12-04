#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · D-08 名物扩类构建器（器用 / 建筑 / 天文 / 饮食 / 药名）。

口径（与 R1 草木、R2 鸟兽一致）：
  - 主源全部在 app/src/main/assets/books 公版古籍内，每条带 book + line（1-based 物理行号）；
  - gloss 必须是锚点行原文子串；抽不出训释 / 归属存疑 / 缺字符占位的进 *_unresolved.tsv；
  - 不联网、不跑编译、不改既有 entity 表；纯标准库，可复跑。

产物列序沿用 animal.tsv：name  alias  kind  gloss  book  line  confidence。
未解表列序沿用 animal_unresolved.tsv：name  kind  reason  books_seen。
"""
from __future__ import annotations

import os
import re
import sys
from collections import Counter

REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
BOOKS = os.path.join(REPO, "app", "src", "main", "assets", "books")
ENTITY = os.path.join(REPO, "app", "src", "main", "assets", "entity")

CJK = r"一-鿿"
PLACEHOLDER = {"□", "{", "}", "", "防", ""}  # 传刻缺字符占位（R2 坑位 4）

# ---------------------------------------------------------------------------
# 既有表 / 天文六表名集合：跨类去重、天文对账
# ---------------------------------------------------------------------------

def _existing_names() -> set[str]:
    names: set[str] = set()
    for fname in ("animal.tsv", "trees.tsv", "landscape.tsv"):
        path = os.path.join(ENTITY, fname)
        if not os.path.isfile(path):
            continue
        with open(path, encoding="utf-8") as f:
            f.readline()
            for raw in f:
                parts = raw.rstrip("\n").split("\t")
                if parts and parts[0].strip():
                    names.add(parts[0].strip())
    return names


def _astro_names() -> set[str]:
    """astro/ 六表既有星官 / 星名，astro_object 表不重复落。"""
    astro_dir = os.path.join(REPO, "app", "src", "main", "assets", "astro")
    names: set[str] = set()
    files = {
        "asterisms.csv": (1,),          # code,name,parentGroup,source
        "star_names.csv": (1,),          # starId,name,lang,source,isPrimary
        "asterism_members.csv": (0,),    # asterismId,memberIndex,starId,...
    }
    for fname, cols in files.items():
        path = os.path.join(astro_dir, fname)
        if not os.path.isfile(path):
            continue
        with open(path, encoding="utf-8") as f:
            f.readline()
            for raw in f:
                parts = raw.rstrip("\n").split(",")
                for c in cols:
                    if len(parts) > c and parts[c].strip():
                        names.add(parts[c].strip())
    # 成员表里的中文名随 starId 落在 star_names.csv，此处以名字列为准
    return names


EXISTING = _existing_names()
ASTRO_EXISTING = _astro_names()


# ---------------------------------------------------------------------------
# 底本装载与篇切分
# ---------------------------------------------------------------------------

def load_lines(book: str) -> list[str] | None:
    path = os.path.join(BOOKS, book)
    if not os.path.isfile(path):
        return None
    with open(path, encoding="utf-8") as f:
        return f.read().splitlines()


def section_boundaries(lines: list[str], heading: str) -> tuple[int, int]:
    """篇切分：取标题最后一次出现（目录页那次跳过，R2 坑位 1）。"""
    hits = [i for i, ln in enumerate(lines) if heading in ln]
    if not hits:
        return (-1, -1)
    start = hits[-1]
    nxt = [h for h in hits[1:]] if len(hits) > 1 else []
    end = len(lines)
    # 找下一篇标题（按书名号内“释X”或卷标）——由调用方传入后续标题
    return start, end


def slice_section(lines: list[str], start: int, next_heading: str | None) -> list[tuple[int, str]]:
    out: list[tuple[int, str]] = []
    end = len(lines)
    if next_heading:
        for i in range(start + 1, len(lines)):
            if next_heading in lines[i]:
                end = i
                break
    for i in range(start + 1, end):
        ln = lines[i].strip("　 ")
        if ln:
            out.append((i + 1, ln))  # 1-based 物理行号
    return out


def valid_name(name: str) -> bool:
    name = name.strip()
    if not name or len(name) > 6:
        return False
    if any(p in name for p in PLACEHOLDER):
        return False
    if not re.fullmatch(f"[{CJK}·]+", name):
        return False
    return True


# ---------------------------------------------------------------------------
# 类别判定关键词（白名单子类）
# ---------------------------------------------------------------------------

IMPLEMENT_RULES = [
    # (kind, 关键词集合) 顺序命中
    ("instrument", {"钟", "鼓", "瑟", "琴", "笙", "箫", "磬", "埙", "篪", "竽",
                    "柷", "敔", "搏拊", "鼗", "铙", "筑", "筝", "箜篌", "琵琶", "籁",
                    "籥", "管", "簧", "籥", "乐", "笛", "篴", "柷", "圉"}),
    ("weapon", {"弓", "矢", "箭", "刀", "剑", "戟", "戈", "矛", "矟", "铍", "胄",
                "甲", "殳", "钺", "戚", "斧", "戉", "鏦", "鋋", "镞", "鞬", "弣",
                "弭", "弦", "箙", "韣", "韬", "干", "盾", "铠", "櫜", "韛", "矰",
                "砮", "镝", "劒", "剑", "削", "拍髀", "矛"}),
    ("chariot", {"车", "舆", "轮", "辕", "衡", "轼", "较", "輗", "軏", "辀", "軨",
                 "箱", "轓", "靷", "轭", "绥", "鞌", "勒", "羁", "鞘", "绊", "桊",
                 "箳篂", "軬", "篷", "辂", "辇", "轺", "辎", "軿", "輀", "轒", "辌",
                 "轩", "轱", "辘", "毂", "轴", "釭", "辖", "链", "軚", "辁", "轨",
                 "舟", "船", "檝", "楫", "樯", "帆", "舵"}),
    ("stationery", {"笔", "书", "简", "札", "册", "削", "牍", "椠", "觚", "毕",
                    "笏", "印", "玺", "镜", "梳", "栉", "笄", "簪"}),
]
IMPLEMENT_DEFAULT = "ritual-vessel"

ARCHITECTURE_RULES = [
    ("gate-tower", {"阙", "观", "闺", "闱", "门", "阁", "扉", "闳", "閍", "塾",
                    "閤", "闾", "閈", "阎", "衖", "闼", "扉", "枢", "椳", "阈", "楔",
                    "枨", "闑", "楎", "臬", "杙", "楎"}),
    ("pavilion", {"亭", "台", "榭", "楼", "轩", "阁", "观", "榭", "陻", "堞"}),
    ("district", {"坊", "市", "里", "巷", "街", "术", "衢", "康", "庄", "逵",
                  "旅", "途", "道", "鄽", "阛", "阓", "羡", "队", "陌", "徧"}),
    ("bridge", {"桥", "梁", "杠", "徛", "彴", "石杠", "隄"}),
    ("fortification", {"城", "郭", "墉", "墙", "垣", "堞", "陴", "睥睨", "女墙",
                       "堡", "栅", "藩", "篱", "埤", "堄", "椤", "栫", "柤", "隁",
                       "隄", "塘", "埒", "塍"}),
]
ARCHITECTURE_DEFAULT = "palace"

ASTRO_RULES = [
    ("calendar", {"岁", "祀", "年", "载", "月", "阳", "阏逢", "旃蒙", "柔兆", "强圉",
                  "著雍", "屠维", "上章", "重光", "玄黓", "昭阳", "摄提格", "单阏",
                  "执徐", "大荒落", "敦牂", "协洽", "涒滩", "作噩", "阉茂", "大渊献",
                  "困敦", "赤奋若", "陬", "如", "皋", "且", "相", "壮", "玄", "辜",
                  "涂", "毕", "橘", "修", "圉", "厉", "则", "窒", "塞", "终", "极",
                  "景风", "玉烛", "醴泉"}),
    ("weather", {"风", "雨", "霾", "曀", "雾", "虹", "蜺", "霓", "雷", "霆", "雪",
                 "霖", "霁", "暴", "飘", "飙", "猋", "穨", "庉", "露", "云", "曀",
                 "霡霂", "淫", "涷", "霄", "霄雪", "蔽云", "蟷蝀", "雩"}),
    ("asterism", {"宿", "星官", "大辰", "汉津", "析木", "星纪", "玄枵", "颛顼之虚",
                  "北陆", "营室", "娵觜", "降娄", "大梁", "西陆", "鹑火", "辰",
                  "天根", "天驷", "大火", "箕", "斗", "牵牛", "启明", "北辰",
                  "欃枪", "彴约", "寿星", "角", "亢", "氐", "房", "心", "尾", "毕",
                  "咮", "柳", "何鼓"}),
]
ASTRO_DEFAULT = "star"

FOOD_RULES = [
    ("grain", {"稻", "黍", "稷", "粱", "麦", "粟", "米", "禾", "穄", "糜", "粥",
               "飧", "饙", "糁", "粢", "穱", "黄粱", "糒", "糗", "麪", "糜", "餭",
               "饴", "饧", "粿", "糏", "馓", "粰", "精米"}),
    ("vegetable", {"葱", "薤", "韭", "藿", "芥", "葵", "葑", "芹", "笋", "蘑",
                   "木耳", "黄精", "蓼", "荠", "荼", "荠", "葅", "菹", "齑", "薜荔",
                   "蓏"}),
    ("fruit", {"枣", "梅", "李", "桃", "栗", "梨", "葡萄", "荔", "柿", "莲", "芡",
               "菱", "芰", "橘", "柚", "瓜", "瓠", "榛", "柿", "茧栗", "藕"}),
    ("wine", {"酒", "醴", "醪", "酎", "醅", "酴", "醝", "酾", "清酌", "宜成醪",
              "苍梧清"}),
    ("drink", {"浆", "汤", "酪", "茶", "乳", "湩", "醇", "饮", "湩"}),
    ("condiment", {"酱", "盐", "醢", "豉", "醋", "梅", "蜜", "饴", "饧", "醯",
                   "醝", "苦", "咸", "酸", "辛", "甘", "斎", "盐梅"}),
]
FOOD_DEFAULT = "dish"

MEDICINE_KINDS = {"herb", "wood", "animal", "mineral", "other"}

# 进食动作动词，非食物名物（释饮食开篇即此类），分流到未解表
FOOD_VERBS = {"饮", "食", "啜", "吮", "嗽", "含", "咀", "嚼", "啄", "啮", "嘬",
              "嚵", "啗", "噉", "尝", "餐", "啖", "吞", "咂", "呐", "唊", "喋",
              "啜", "唼", "齧", "龁", "啅"}

# 释天中的猎名 / 步趋界说，非天文名物
ASTRO_SKIP = {"猎", "狩", "蒐", "苗", "狝", "步", "趋", "走", "奔"}

# 说文部首归部 ≠ 类别（R2 坑位 7）：下列名物标记命中才落主表，
# 未命中的动词 / 形容词 / 身体词 / 抽象词一律进未解表待甄别。
NOUN_MARKERS = {
    "implement": ["器", "皿", "壶", "碗", "杯", "爵", "斝", "觯", "觚", "卮", "鼎",
                  "鬲", "甗", "甑", "簋", "簠", "笾", "豆", "俎", "匜", "盘", "盂",
                  "盏", "勺", "匕", "箸", "筐", "筥", "箪", "笥", "匮", "椟", "镜",
                  "梳", "栉", "笄", "簪", "印", "玺", "弓", "矢", "箭", "刀", "剑",
                  "戟", "戈", "矛", "甲", "胄", "盾", "铠", "钺", "戚", "斧", "殳",
                  "镞", "鞬", "韬", "干", "车", "舆", "轮", "辕", "衡", "轼", "辀",
                  "辂", "辇", "毂", "轴", "轭", "勒", "羁", "舟", "船", "楫", "帆",
                  "舵", "钟", "鼓", "瑟", "琴", "笙", "箫", "磬", "埙", "篪", "竽",
                  "柷", "敔", "鼗", "铙", "筑", "筝", "笛", "籥", "管", "簧", "籁",
                  "珠", "玉", "璧", "璋", "圭", "琮", "琥", "璜", "环", "玦", "瑗",
                  "琳", "镠", "银", "锡", "铜", "铁", "铅", "矿", "钩", "锥", "锯",
                  "凿", "斤", "杵", "臼", "耒", "耨", "篝", "篮", "笼", "席", "簟",
                  "帘", "帷", "幔", "帐", "旌", "旗", "旐", "旆", "旂", "旟", "旃",
                  "盖", "笔", "简", "牍", "册", "笏", "绶", "杖", "策", "耒", "鎌"],
    "architecture": ["宫", "殿", "庙", "寝", "堂", "室", "房", "庭", "序", "奥",
                     "屋", "栋", "楣", "梁", "楹", "桷", "榱", "椽", "柱", "础",
                     "甍", "壁", "牖", "户", "窗", "门", "阙", "观", "闺", "闱",
                     "阁", "扉", "塾", "闾", "亭", "台", "榭", "楼", "轩", "城",
                     "郭", "墉", "墙", "垣", "堞", "陴", "堡", "栅", "藩", "篱",
                     "桥", "坊", "市", "里", "巷", "街", "衢", "康", "庄", "庑",
                     "廊", "馆", "庐", "厩", "仓", "廪", "囷", "窖", "灶", "窑",
                     "屏", "阈", "椳", "楔", "枨", "闑", "臬", "杙", "厕", "圂",
                     "居", "舍", "宇", "檐", "墀", "阶", "砌", "牢", "圜土",
                     "囹圄", "閈", "阎", "闼", "庑", "廡", "窔", "宧", "霤"],
    "astro_object": ["日", "月", "星", "辰", "宿", "斗", "箕", "角", "亢", "氐",
                      "房", "心", "尾", "毕", "柳", "昴", "虚", "危", "参", "弧",
                      "汉", "云", "雨", "风", "雷", "霆", "雪", "霜", "露", "雹",
                      "虹", "霓", "蜺", "霾", "曀", "雾", "霖", "霁", "飙", "飘",
                      "猋", "天", "岁", "祀", "年", "载", "月", "摄提", "阏逢",
                      "旃蒙", "曆", "历", "旦", "昃", "晞", "曜", "晷", "暈", "旬",
                      "暘", "昕", "昏", "朝", "暮", "晓", "晨", "夕", "夜", "宿",
                      "昃", "晢"],
    "food": ["稻", "黍", "稷", "粱", "麦", "粟", "米", "禾", "糜", "粥", "飧",
             "粢", "糗", "糒", "餭", "饧", "粿", "饼", "饵", "糍", "糁", "馂",
             "羹", "脯", "腊", "脍", "炙", "肴", "膳", "脩", "臡", "胾", "脔",
             "馔", "酒", "醴", "醪", "酎", "醅", "酴", "浆", "汤", "酪", "茶",
             "乳", "酱", "盐", "醢", "豉", "醋", "蜜", "饴", "醯", "葱", "薤",
             "韭", "藿", "芥", "葵", "芹", "笋", "枣", "梅", "李", "桃", "栗",
             "梨", "葡萄", "柿", "莲", "芡", "菱", "芰", "橘", "柚", "瓜", "榛",
             "藕", "菹", "齑", "荠", "蓼", "菜", "穄", "麪", "脂", "膏", "饭",
             "餐", "食", "糇", "粻", "粮", "糠", "粝", "精", "糯", "粳", "粲",
             "粹", "糈", "饙", "餬", "糜", "馐", "羞", "臐", "臊", "膉", "肥",
             "醝", "酾", "醇", "酿", "麴", "蘖", "菽", "麻", "蔬", "菇", "木耳",
             "黄精", "蕨", "薇", "苹", "蘩", "荼", "笋", "芋", "薯", "韭", "薤"],
}


def classify(rule_list, default, text: str) -> str:
    for kind, words in rule_list:
        for w in words:
            if w in text:
                return kind
    return default


# ---------------------------------------------------------------------------
# 条目装配
# ---------------------------------------------------------------------------

class Row:
    def __init__(self, name: str, alias: str, kind: str, gloss: str,
                 book: str, line: int, confidence: str):
        self.name, self.alias, self.kind = name, alias, kind
        self.gloss, self.book, self.line, self.conf = gloss, book, line, confidence

    def as_tsv(self) -> str:
        return "\t".join([self.name, self.alias, self.kind, self.gloss,
                          self.book, str(self.line), self.conf])


class Unresolved:
    def __init__(self, name: str, kind: str, reason: str, book: str, line: int):
        self.name, self.kind, self.reason, self.book, self.line = name, kind, reason, book, line

    def as_tsv(self) -> str:
        return "\t".join([self.name, self.kind, self.reason,
                          f"{self.book}:{self.line}"])


# 释宫中表行走步趋的界说句，非建筑名物，跳过（R2 坑位 6：界说句不收主语）
ERYA_SKIP = {"行", "步", "趋", "走", "奔", "时", "旅", "场", "猷", "行"}


def erya_entries(book: str, heading: str, next_heading: str, kind_rules,
                 default_kind, target_filter=None):
    lines = load_lines(book)
    rows: list[Row] = []
    unres: list[Unresolved] = []
    if lines is None:
        return rows, unres
    start, _ = section_boundaries(lines, heading)
    if start < 0:
        return rows, unres
    for line_no, text in slice_section(lines, start, next_heading):
        for clause in re.split(r"[。；，]", text):
            clause = clause.strip("　 ")
            if not clause:
                continue
            head, gloss = clause, clause
            alias = ""
            # “X 谓之 Y”：X 为正名，Y 为异名
            if "谓之" in head:
                head, alias = head.split("谓之", 1)
            heads = [h.strip() for h in head.split("、") if h.strip()]
            for h in heads:
                h = re.sub(r"(也|皃|貌)$", "", h)
                if any(g in h for g in ERYA_SKIP) and default_kind == "palace":
                    continue
                if any(s in h for s in ASTRO_SKIP) and default_kind != "palace" \
                        and default_kind != IMPLEMENT_DEFAULT:
                    continue
                if not valid_name(h):
                    if h:
                        unres.append(Unresolved(h, default_kind, "名目含缺字符或字数越界", book, line_no))
                    continue
                if h in EXISTING:
                    continue
                if target_filter and not target_filter(h, gloss):
                    continue
                kind = classify(kind_rules, default_kind, h + gloss)
                rows.append(Row(h, alias, kind, gloss, book, line_no, "high"))
    return rows, unres


def shiming_entries(book: str, start_heading: str, next_heading: str,
                    kind_rules, default_kind, skip: set[str] | None = None):
    lines = load_lines(book)
    rows: list[Row] = []
    unres: list[Unresolved] = []
    if lines is None:
        return rows, unres
    start, _ = section_boundaries(lines, start_heading)
    if start < 0:
        return rows, unres
    for line_no, text in slice_section(lines, start, next_heading):
        # “X 曰 Y”句：Y 为被训释名物，取曰后首字；否则头词取首字，余字皆训释
        m = re.search(rf"曰([{CJK}])", text)
        if m:
            head = m.group(1)
            gloss = text
        else:
            head = text[:1]
            gloss = text[1:]
            # 首字兜底：头词须在训释中复现（声训回环），否则判为句首误切，分流
            if head not in gloss:
                unres.append(Unresolved(head, default_kind, "句首字非训释回环，切分存疑",
                                        book, line_no))
                continue
        if skip and head in skip:
            unres.append(Unresolved(head, default_kind, "进食动作动词，非食物名物", book, line_no))
            continue
        if not valid_name(head) or not gloss.strip():
            unres.append(Unresolved(head, default_kind, "名目含缺字符或训释为空", book, line_no))
            continue
        if head in EXISTING:
            continue
        kind = classify(kind_rules, default_kind, head + gloss)
        rows.append(Row(head, "", kind, gloss, book, line_no, "medium"))
    return rows, unres


SHUOWEN_RADICAL = {
    # implement: 部首 -> 默认子类
    "金部": ("implement", "ritual-vessel"),
    "玉部": ("implement", "ritual-vessel"),
    "弓部": ("implement", "weapon"),
    "竹部": ("implement", "stationery"),
    "皿部": ("implement", "ritual-vessel"),
    "缶部": ("implement", "ritual-vessel"),
    "瓦部": ("implement", "ritual-vessel"),
    "车部": ("implement", "chariot"),
    "戈部": ("implement", "weapon"),
    "刀部": ("implement", "weapon"),
    "宀部": ("architecture", "palace"),
    "門部": ("architecture", "gate-tower"),
    "广部": ("architecture", "palace"),
    "厂部": ("architecture", "palace"),
    "穴部": ("architecture", "palace"),
    "尸部": ("architecture", "palace"),
    "日部": ("astro_object", "star"),
    "雨部": ("astro_object", "weather"),
    "食部": ("food", "dish"),
    "米部": ("food", "grain"),
    "酉部": ("food", "wine"),
    "禾部": ("food", "grain"),
    "肉部": ("food", "dish"),
}


def shuowen_entries():
    lines = load_lines("说文解字.txt")
    rows_by_class: dict[str, list[Row]] = {k: [] for k in
        ("implement", "architecture", "astro_object", "food")}
    unres_by_class: dict[str, list[Unresolved]] = {k: [] for k in rows_by_class}
    if lines is None:
        return rows_by_class, unres_by_class
    for idx, raw in enumerate(lines, start=1):
        parts = re.split(r"\s{2,}", raw.strip())
        if len(parts) < 5:
            continue
        # 编号:N   部首   name   pinyin   gloss   qie
        _, radical, name, _py, gloss = parts[0], parts[1], parts[2], parts[3], parts[4]
        if radical not in SHUOWEN_RADICAL:
            continue
        if not valid_name(name):
            unres_by_class[SHUOWEN_RADICAL[radical][0]].append(
                Unresolved(name, SHUOWEN_RADICAL[radical][1], "说文字头缺字符/非正名",
                           "说文解字.txt", idx))
            continue
        if name in EXISTING:
            continue
        cls, default = SHUOWEN_RADICAL[radical]
        # 日部只收天象/历法正名，明/光/皃/乾/溫一类状态形容词分流；
        # 尸部（人体）、肉部（身体词）、刀部（动词）、雨部（杂字）严格按标记甄别。
        day_keep = {"日", "昃", "晷", "曜", "暈", "旬", "曆", "暦", "暘", "昏",
                    "晦", "朝", "暮", "旦", "昕", "晨", "夕", "夜", "昴", "星",
                    "月", "宿", "辰", "昩", "晢"}
        if radical == "日部" and name not in day_keep:
            unres_by_class[cls].append(
                Unresolved(name, default, "日部状态形容词/时间词，非天象正名",
                           "说文解字.txt", idx))
            continue
        strict = radical in {"尸部", "肉部", "刀部", "雨部"}
        core = re.sub(r"从.*$", "", gloss)
        if strict and not any(m in name + core for m in NOUN_MARKERS[cls]):
            unres_by_class[cls].append(
                Unresolved(name, default, "说文义非该类名物（动/形/身体词），待甄别",
                           "说文解字.txt", idx))
            continue
        rules = {"implement": IMPLEMENT_RULES, "architecture": ARCHITECTURE_RULES,
                 "astro_object": ASTRO_RULES, "food": FOOD_RULES}[cls]
        kind = classify(rules, default, name + gloss)
        rows_by_class[cls].append(Row(name, "", kind, gloss, "说文解字.txt", idx, "medium"))
    return rows_by_class, unres_by_class


# ---------------------------------------------------------------------------
# 散文底本关键词回填（礼书 / 诗经 / 史传 / 小说）
# ---------------------------------------------------------------------------

PROSE_BOOKS = [
    "周礼.txt", "仪礼.txt", "礼记.txt", "诗经.txt", "诗集传.txt",
    "毛诗故训传.txt", "春秋左传.txt", "左传杜林合注.txt", "楚辞补注.txt",
    "庄子集释.txt", "尚书.txt", "春秋繁露.txt",
    "罗贯中·三国演义.txt", "施耐庵·水浒传.txt", "曹雪芹·红楼梦.txt",
    "吴承恩·西游记.txt",
]

PROSE_LEXICON = {
    "implement": {
        "ritual-vessel": ["鼎", "簋", "簠", "笾", "豆", "登", "盎", "缶", "瓯", "瓿",
                          "爵", "斝", "觯", "觚", "卮", "彝", "卣", "罍", "壶", "盘",
                          "盂", "盏", "杯", "勺", "匕", "箸", "俎", "匜", "鉴", "镬",
                          "鬲", "甗", "甑", "篚", "筐", "筥", "箪", "椟", "匮"],
        "weapon": ["弓", "矢", "箭", "刀", "剑", "戟", "戈", "矛", "甲", "胄", "盾",
                   "殳", "钺", "戚", "斧", "矟", "铍", "镞", "鞬", "韬", "干", "铠"],
        "chariot": ["车", "舆", "轮", "辕", "衡", "轼", "辀", "辂", "辇", "轺", "辎",
                    "轩", "毂", "轴", "轭", "绥", "勒", "羁", "鞘", "帆", "舟", "船"],
        "instrument": ["钟", "鼓", "瑟", "琴", "笙", "箫", "磬", "埙", "篪", "竽",
                       "柷", "敔", "鼗", "铙", "筑", "筝", "笛", "籥", "管", "簧"],
        "stationery": ["笔", "简", "册", "牍", "笏", "印", "镜", "梳", "栉", "笄", "簪"],
    },
    "architecture": {
        "palace": ["宫", "殿", "庙", "寝", "堂", "室", "房", "庭", "序", "奥", "屋",
                   "栋", "楣", "梁", "楹", "桷", "榱", "椽", "柱", "础", "甍", "壁",
                   "牖", "户", "斋", "轩"],
        "gate-tower": ["阙", "观", "门", "闺", "闱", "阁", "扉", "塾", "閤", "闾"],
        "pavilion": ["亭", "台", "榭", "楼", "阁"],
        "district": ["坊", "市", "里", "巷", "街", "衢", "康", "庄", "逵"],
        "bridge": ["桥", "梁", "杠", "徛"],
        "fortification": ["城", "郭", "墉", "墙", "垣", "堞", "陴", "堡", "栅", "藩", "篱"],
    },
    "astro_object": {
        "asterism": ["宿", "辰", "大辰", "汉津", "星纪", "玄枵", "营室", "降娄",
                     "大梁", "鹑火", "寿星", "天根", "天驷", "牵牛", "启明", "北辰",
                     "欃枪"],
        "star": ["星", "斗", "箕", "角", "亢", "氐", "房", "心", "尾", "毕", "柳",
                 "昴", "虚", "危", "昴", "参", "弧", "建星", "婺女"],
        "calendar": ["岁", "祀", "年", "载", "月", "摄提格", "月阳"],
        "weather": ["风", "雨", "霾", "雾", "虹", "霓", "蜺", "雷", "霆", "雪", "霖",
                    "霁", "飘", "飙", "云", "露", "雹", "霜", "霞"],
    },
    "food": {
        "grain": ["稻", "黍", "稷", "粱", "麦", "粟", "米", "禾", "糜", "粥", "飧",
                  "粢", "糗", "糒", "餭", "饧", "粿"],
        "vegetable": ["葱", "薤", "韭", "藿", "芥", "葵", "芹", "笋", "蘑", "木耳",
                      "齑", "菹", "荠", "蓼"],
        "fruit": ["枣", "梅", "李", "桃", "栗", "梨", "葡萄", "荔", "柿", "莲", "芡",
                  "菱", "芰", "橘", "柚", "瓜", "榛", "藕"],
        "wine": ["酒", "醴", "醪", "酎", "醅", "酴"],
        "drink": ["浆", "汤", "酪", "茶", "乳", "湩", "饮"],
        "condiment": ["酱", "盐", "醢", "豉", "醋", "蜜", "饴", "醯"],
        "dish": ["羹", "脯", "腊", "脍", "炙", "肴", "膳", "脩", "臡", "胾", "脔",
                 "餤", "馔", "饵", "糍", "饼", "糁", "馂", "脟", "膴", "胖"],
    },
}


def prose_entries(cls: str, candidates: set[str]):
    """散文回填：只收已在尔雅/释名/说文候选名表中交叉印证过的条目，
    正名长度 ≥2，避免单字常用字在散文里误命中（R2 口径：未命中名表不落主表）。"""
    rows: list[Row] = []
    seen: set[tuple[str, str, int]] = set()
    lex = PROSE_LEXICON[cls]
    for book in PROSE_BOOKS:
        lines = load_lines(book)
        if lines is None:
            continue
        for line_no, text in enumerate(lines, start=1):
            for kind, words in lex.items():
                for w in words:
                    if len(w) < 2 or w not in candidates:
                        continue
                    if w in EXISTING:
                        continue
                    if cls == "astro_object" and w in ASTRO_EXISTING:
                        continue
                    pos = text.find(w)
                    if pos < 0:
                        continue
                    key = (w, book, line_no)
                    if key in seen:
                        continue
                    seen.add(key)
                    lo, hi = max(0, pos - 6), min(len(text), pos + len(w) + 6)
                    gloss = text[lo:hi]
                    rows.append(Row(w, "", kind, gloss, book, line_no, "low"))
    return rows, []


# ---------------------------------------------------------------------------
# 药名：仅收本地底本同行明载性味者；其余进未解表
# ---------------------------------------------------------------------------

FLAVOR_RE = re.compile(r"味(甘|苦|辛|咸|酸|平|寒|温|凉|热|淡|涩)")

# 本地底本中可回源的药名（人工核对行内确有药名 + 性味/主治片段）
MEDICINE_ANCHORS = [
    # (name, alias, kind, book, line, flavor+indication 片段)
    ("大黄", "", "herb", "吴承恩·西游记.txt", 5068, "大黄味苦，性寒无毒，其性沉而不浮"),
    ("巴豆", "", "herb", "吴承恩·西游记.txt", 5068, "巴豆味辛，性热有毒，削坚积"),
    ("马兜铃", "兜铃", "herb", "吴承恩·西游记.txt", 5088, "兜铃味苦寒无毒，定喘消痰大有功"),
]


def medicine_entries():
    rows: list[Row] = []
    unres: list[Unresolved] = []
    used: set[tuple[str, str, int]] = set()
    seen_unres: set[tuple[str, str]] = set()
    for name, alias, kind, book, line, snippet in MEDICINE_ANCHORS:
        lines = load_lines(book)
        if lines is None or line < 1 or line > len(lines):
            unres.append(Unresolved(name, kind, "锚点行不存在", book, line))
            continue
        original = lines[line - 1]
        if snippet not in original:
            unres.append(Unresolved(name, kind, "性味/主治片段非该行子串", book, line))
            continue
        rows.append(Row(name, alias, kind, snippet, book, line, "medium"))
        used.add((name, book, line))

    # 候选分流：本地典籍提及、但同行无性味 / 主治可回源者，进未解表，不编性味。
    # 公版本草底本（证类本草 / 本草纲目）在本环境不可达，候选待联网后回源补性味主治。
    cand_books = ["楚辞补注.txt", "诗经.txt", "礼记.txt", "周礼.txt",
                  "春秋左传.txt", "尔雅.txt", "广雅.txt", "释名.txt"]
    cand_words = ["兰", "芷", "蕙", "椒", "桂", "菊", "艾", "蘼芜", "杜若", "杜衡",
                  "木兰", "薜荔", "蘩", "苹", "葑", "荼", "荠", "蓼", "藿", "葵",
                  "枣", "梅", "榛", "栗", "葛", "藒车", "荩草", "枲耳", "菱", "荷",
                  "蘋", "芷", "茝", "荃", "荪", "蘅", "蓍", "艾", "栌", "栀子",
                  "枸杞", "茱萸", "梓", "漆", "桑", "柘", "枫", "蕺", "荸荠",
                  "百草霜", "姜", "桂", "薑", "葱", "韭", "蒜", "芥", "蜜", "饴"]
    for book in cand_books:
        lines = load_lines(book)
        if lines is None:
            continue
        for line_no, text in enumerate(lines, start=1):
            for w in cand_words:
                if w in text and (w, book, line_no) not in used and w not in EXISTING:
                    if FLAVOR_RE.search(text):
                        continue  # 同行有味属标记，但缺主治，仍待本草底本核
                    key = (w, book)
                    if key in seen_unres:
                        continue
                    seen_unres.add(key)
                    unres.append(Unresolved(w, "herb", "同行无性味/主治明载，待公版本草底本回源",
                                            book, line_no))
                    used.add((w, book, line_no))
    return rows, unres


# ---------------------------------------------------------------------------
# 落盘
# ---------------------------------------------------------------------------

HEADERS = {
    "implement": "# name\talias\tkind\tgloss\tbook\tline\tconfidence",
    "architecture": "# name\talias\tkind\tgloss\tbook\tline\tconfidence",
    "astro_object": "# name\talias\tkind\tgloss\tbook\tline\tconfidence",
    "food": "# name\talias\tkind\tgloss\tbook\tline\tconfidence",
    "medicine": "# name\talias\tkind\tgloss\tbook\tline\tconfidence",
}
UNRES_HEADER = "# name\tkind\treason\tbooks_seen"

TARGETS = {"implement": 200, "architecture": 200, "astro_object": 150,
           "food": 200, "medicine": 1800}


def dedup(rows: list[Row]) -> list[Row]:
    seen: set[tuple[str, str, str, int]] = set()
    out: list[Row] = []
    for r in rows:
        key = (r.name, r.kind, r.book, r.line)
        if key in seen:
            continue
        seen.add(key)
        out.append(r)
    return out


def write_table(cls: str, rows: list[Row], unres: list[Unresolved]) -> dict:
    rows = dedup(rows)
    main_path = os.path.join(ENTITY, f"{cls}.tsv")
    unres_path = os.path.join(ENTITY, f"{cls}_unresolved.tsv")
    with open(main_path, "w", encoding="utf-8") as f:
        f.write(HEADERS[cls] + "\n")
        for r in rows:
            f.write(r.as_tsv() + "\n")
    with open(unres_path, "w", encoding="utf-8") as f:
        f.write(UNRES_HEADER + "\n")
        for u in unres:
            f.write(u.as_tsv() + "\n")
    kind_dist = Counter(r.kind for r in rows)
    return {"main": len(rows), "unresolved": len(unres),
            "kind": dict(kind_dist), "target": TARGETS[cls]}


def main() -> int:
    report: dict[str, dict] = {}

    # 1. 尔雅：释器/释乐→implement，释宫→architecture，释天→astro_object
    impl, impl_u = erya_entries("尔雅.txt", "释器第六", "释乐第七",
                                IMPLEMENT_RULES, IMPLEMENT_DEFAULT)
    impl2, impl2_u = erya_entries("尔雅.txt", "释乐第七", "释天第八",
                                   IMPLEMENT_RULES, "instrument")
    arch, arch_u = erya_entries("尔雅.txt", "释宫第五", "释器第六",
                                ARCHITECTURE_RULES, ARCHITECTURE_DEFAULT)
    astro, astro_u = erya_entries("尔雅.txt", "释天第八", "释地第九",
                                  ASTRO_RULES, ASTRO_DEFAULT)

    # 2. 释名：按正文篇题切分（首饰/衣服/典艺三节不收，避免服饰、典籍混入）
    food, food_u = shiming_entries("释名.txt", "释饮食第十三", "释首饰第十五",
                                   FOOD_RULES, FOOD_DEFAULT, skip=FOOD_VERBS)
    arch2, arch2_u = shiming_entries("释名.txt", "释宫室第十七", "释床帐第十八",
                                     ARCHITECTURE_RULES, ARCHITECTURE_DEFAULT)
    impl3, impl3_u = shiming_entries("释名.txt", "释床帐第十八", "释书契第十九",
                                     IMPLEMENT_RULES, IMPLEMENT_DEFAULT)
    impl4, impl4_u = shiming_entries("释名.txt", "释书契第十九", "释典艺第二十",
                                     IMPLEMENT_RULES, "stationery")
    impl5, impl5_u = shiming_entries("释名.txt", "释用器第二十一", "释乐器第二十二",
                                     IMPLEMENT_RULES, IMPLEMENT_DEFAULT)
    impl6, impl6_u = shiming_entries("释名.txt", "释乐器第二十二", "释兵第二十三",
                                     IMPLEMENT_RULES, "instrument")
    impl7, impl7_u = shiming_entries("释名.txt", "释兵第二十三", "释车第二十四",
                                     IMPLEMENT_RULES, "weapon")
    impl8, impl8_u = shiming_entries("释名.txt", "释车第二十四", "释船第二十五",
                                     IMPLEMENT_RULES, "chariot")
    impl9, impl9_u = shiming_entries("释名.txt", "释船第二十五", None,
                                     IMPLEMENT_RULES, "chariot")

    # 3. 说文部首
    sw_rows, sw_unres = shuowen_entries()

    # 4. 散文回填：先汇总候选名表，只收交叉印证命中者
    base_rows = {
        "implement": impl + impl2 + impl3 + impl4 + impl5 + impl6 + impl7 + impl8
                     + impl9 + sw_rows["implement"],
        "architecture": arch + arch2 + sw_rows["architecture"],
        "astro_object": astro + sw_rows["astro_object"],
        "food": food + sw_rows["food"],
    }
    candidates = {cls: {r.name for r in rows} for cls, rows in base_rows.items()}
    prose_impl, _ = prose_entries("implement", candidates["implement"])
    prose_arch, _ = prose_entries("architecture", candidates["architecture"])
    prose_astro, _ = prose_entries("astro_object", candidates["astro_object"])
    prose_food, _ = prose_entries("food", candidates["food"])

    all_rows = {
        "implement": base_rows["implement"] + prose_impl,
        "architecture": base_rows["architecture"] + prose_arch,
        "astro_object": base_rows["astro_object"] + prose_astro,
        "food": base_rows["food"] + prose_food,
    }
    all_unres = {
        "implement": impl_u + impl2_u + impl3_u + impl4_u + impl5_u + impl6_u
                     + impl7_u + impl8_u + impl9_u + sw_unres["implement"],
        "architecture": arch_u + arch2_u + sw_unres["architecture"],
        "astro_object": astro_u + sw_unres["astro_object"],
        "food": food_u + sw_unres["food"],
    }

    # 天文与既有六表对账去重
    kept_astro: list[Row] = []
    dropped_astro = 0
    for r in all_rows["astro_object"]:
        if r.name in ASTRO_EXISTING:
            dropped_astro += 1
            continue
        kept_astro.append(r)
    all_rows["astro_object"] = kept_astro
    report["astro_dedup_existing"] = dropped_astro

    med_rows, med_unres = medicine_entries()
    all_rows["medicine"] = med_rows
    all_unres["medicine"] = med_unres

    for cls in ("implement", "architecture", "astro_object", "food", "medicine"):
        report[cls] = write_table(cls, all_rows[cls], all_unres[cls])

    print("== 名物扩类构建结果 ==")
    for cls in ("implement", "architecture", "astro_object", "food", "medicine"):
        r = report[cls]
        print(f"{cls}: main={r['main']} target={r['target']} unresolved={r['unresolved']} "
              f"kind={r['kind']}")
    print(f"astro 与六表重合去重: {report['astro_dedup_existing']} 条")
    return 0


if __name__ == "__main__":
    sys.exit(main())
