#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""山川地名表抽取器（map/ancient/ 数据底座，2026-12-03）。

产物：
  app/src/main/assets/map/ancient/terrain_places.tsv      主表：山/水/峡/关/津/湖/原/陂 八类山川主体
  app/src/main/assets/map/ancient/terrain_unresolved.tsv 未收录候选 + 细分原因

收录句式（六类定位句，规则见 docs/数据-山川地名表-20261202.md）：
  T1 X山，在（县）X方X里      山/岭/冈/丘 定位句
  T2 X水，出X（山/县/谷）     水/河/江/川 发源句
  T3 X峡（在X）               峡谷条目
  T4 X关，在X                 关隘条目
  T5 X津（渡）                津渡条目
  T6 X湖/陂/泽/原，周X里      湖泽原隰条目

置信度判据：
  high   定位句含方位 + 里程（里），或发源句指明所出山/县；
  medium 定位句有方位无里程，或发源句仅泛指；
  low    仅见名、定位句弱（region 推断不到）。

回源锚：line 为原著物理行号（1 起，含空行）；feature / excerpt 必须是该行
原文逐字子串，回源失败数必须为 0，否则脚本非零退出。

幂等：输入固定时输出排序确定、无时间戳，连跑两次两张表字节不变。
纯标准库；只读原著，只写 map/ancient/ 下两张表；不联网、不编译、不写 manifest。
"""
from __future__ import annotations

import hashlib
import os
import re
import sys
from collections import Counter

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets")
ANCIENT_DIR = os.path.join(ASSETS_DIR, "map", "ancient")
PLACES_TSV = os.path.join(ANCIENT_DIR, "terrain_places.tsv")
UNRESOLVED_TSV = os.path.join(ANCIENT_DIR, "terrain_unresolved.tsv")

# 底本登记：code → (原著文件名, 目录)。
# 前九部为第一棒基线（顺序冻结，既有行定序依赖 book_order）；后两部为本棒追加。
BOOKS = [
    ("fangyu-jiyao", "读史方舆纪要.txt", os.path.join(ASSETS_DIR, "books")),
    ("daqing-yitongzhi", "大清一统志.txt", os.path.join(ASSETS_DIR, "books")),
    ("taiping-huanyuji", "太平寰宇记.txt", os.path.join(ASSETS_DIR, "books")),
    ("yuanhe-junxian-tuzhi", "元和郡县图志.txt", os.path.join(ASSETS_DIR, "books")),
    ("yuanfeng-jiuyuzhi", "元丰九域志.txt", os.path.join(ASSETS_DIR, "books")),
    ("huayang-guozhi", "华阳国志.txt", os.path.join(ASSETS_DIR, "books")),
    ("shuijing", "水经.txt", os.path.join(REPO_ROOT, "data_scripts", "_cache",
                                         "shuijingzhu-20261202")),
    ("shuijingzhu", "水经注.txt", os.path.join(REPO_ROOT, "data_scripts", "_cache",
                                               "shuijingzhu-20261202")),
    ("shuijingzhushu", "水经注疏.txt", os.path.join(REPO_ROOT, "data_scripts", "_cache",
                                                    "shuijingzhu-20261202")),
    ("dayuan-yitongzhi", "大元一统志.txt", os.path.join(ASSETS_DIR, "books")),
    ("ming-yitongzhi", "明一统志.txt", os.path.join(ASSETS_DIR, "books")),
]

# 扩展后缀只对后两部一统志启用；基线九部冻结，避免旧行 kind 重排破坏既有字节。
EXTENDED_BOOKS = {"dayuan-yitongzhi", "ming-yitongzhi"}

# 通名后缀 → kind。长后缀在前，避免「关」抢先吃掉「山」类。
# BASE 为第一棒冻结映射；EXTRA 为本棒补三类（gorge/marsh/plain）新增后缀。
BASE_SUFFIX_KIND: list[tuple[str, str]] = [
    ("峡", "gorge"), ("硖", "gorge"), ("谷", "gorge"), ("峪", "gorge"),
    ("关", "pass"), ("塞", "pass"), ("陉", "pass"),
    ("津", "ford"), ("渡", "ford"),
    ("湖", "lake"), ("泊", "lake"), ("淀", "lake"), ("塘", "lake"),
    ("池", "lake"), ("沼", "lake"),
    ("陂", "marsh"), ("泽", "marsh"), ("薮", "marsh"),
    ("原", "plain"), ("皋", "plain"), ("野", "plain"),
    ("山", "mountain"), ("岭", "mountain"), ("冈", "mountain"),
    ("丘", "mountain"), ("峰", "mountain"), ("崖", "mountain"),
    ("阜", "mountain"),
    ("水", "river"), ("河", "river"), ("江", "river"), ("川", "river"),
    ("溪", "river"), ("涧", "river"), ("泉", "river"), ("潭", "river"),
    ("沟", "river"), ("渠", "river"), ("浦", "river"), ("湾", "river"),
    ("滩", "river"), ("洲", "river"), ("渎", "river"),
]
EXTRA_SUFFIX_KIND: list[tuple[str, str]] = [
    ("渚", "marsh"), ("洼", "marsh"), ("荡", "marsh"),
    ("陆", "plain"), ("衍", "plain"), ("隰", "plain"),
    ("隘", "pass"),
]
SUFFIX_KIND = BASE_SUFFIX_KIND
SUFFIXES = [s for s, _ in BASE_SUFFIX_KIND]
_KIND_BY_SUF = dict(BASE_SUFFIX_KIND)

_TOKEN = r"[\u4e00-\u9fff\ue000-\uf8ff]{2,8}"
_DIR = r"东南|西南|东北|西北|东|西|南|北"
_NUM = r"[〇零一二三四五六七八九十百千两\d]+(?:余|多|半)?"

# 括号条目：NAME【desc】（一统志体例）。
BRACKET_RE = re.compile(
    r"(?P<prefix>%s)(?P<suf>%s)【(?P<desc>[^】]*)】" % (_TOKEN, "|".join(SUFFIXES)))
# 行首条目：NAME，（纪要/元和条目行）。
HEAD_RE = re.compile(
    r"^[　\s]*(?P<prefix>%s)(?P<suf>%s)，" % (_TOKEN, "|".join(SUFFIXES)))
# 行内条目：NAME 后接 在/出/周 定位词（寰宇记/纪要注文体例）。
INLINE_RE = re.compile(
    r"(?P<prefix>%s)(?P<suf>%s)(?P<tail>[^，。；,；）】]{0,18})"
    % (_TOKEN, "|".join(SUFFIXES)))

# 在位句 A：在 + 州县 + 方位 + 里程（里）；B：在 + 州县 + 方位（无里程）。
LOC_ZAI = re.compile(
    r"在(?P<body>[^，。；,；）】]{0,16}?)(?P<dir>%s)?[^，。；,；）】]{0,6}?"
    r"(?P<num>%s)\s*里" % (_DIR, _NUM))
LOC_ZAI_DIR = re.compile(
    r"在(?P<body>[^，。；,；）】]{0,16}?)(?P<dir>%s)[^，。；,；）】]{0,6}"
    % _DIR)
# 发源句：（源）出 + 所出之地。
LOC_CHU = re.compile(r"(?:源)?出(?P<body>[^，。；,；）】]{0,12})")
# 周匝句：周 X 里。
LOC_ZHOU = re.compile(r"周(?P<body>[^，。；,；）】]{0,10}?里)")
# 上级政区 token。
REGION_RE = re.compile(r"[\u4e00-\u9fff\ue000-\uf8ff]{2,5}?(州|县|府|卫|军|监|郡)")

# 名前字不成地名：散文领起字 / 方位虚字 / 史志文体字 / 人工建筑字 / 动宾动词。
_BAD_START = set("之其此彼者也而曰云于以将或又后前今故一")
_BAD_INNER = set(
    "距控接阻枕襟据镇属当临通被出入至于为有在东西南北上下前后内外中"
    "志记注按诗文纪览考辨说论赋铭碑寺观宫殿阁楼台门桥亭庙祠墓冢"
    "城乡里镇城堡寨营卫所垒"
    "绕过进军克抵屯攻趋渡次并开赴走奔守拔围破降平抚戍"
    "克取掠据略袭围战攻名云又因射关隘")
# 不成地名的整词前缀（散文套语）。
_BAD_PREFIX = {"名山", "山水", "山川", "草木", "城池", "关河", "风土", "人物",
               "古迹", "户口", "田赋", "物产", "州郡", "县邑"}

# 标题栈：行首州县名（寰宇记/元和/元丰条目兜底 region）。
HEAD_COUNTY = re.compile(r"^[　\s]*([\u4e00-\u9fff\ue000-\uf8ff]{2,6}?县)")
HEAD_REGION = re.compile(r"^[　\s]*([\u4e00-\u9fff\ue000-\uf8ff]{2,5}?(州|府|郡|军|监))")

PLACEHOLDER = re.compile(r"[\ue000-\uf8ff]")


def valid_name(prefix: str, suf: str) -> bool:
    """地名 token 合法性：长度、首字、内字、整词、叠尾过滤。"""
    name = prefix + suf
    if not name or len(name) < 2 or len(name) > 8:
        return False
    if prefix[0] in _BAD_START:
        return False
    if any(c in _BAD_INNER for c in prefix):
        return False
    if prefix in _BAD_PREFIX or any(prefix.startswith(b) for b in _BAD_PREFIX):
        return False
    if re.search(r"[0-9]", prefix):
        return False
    # 叠尾：武平关关 / 仙人关关 这类后缀重复，判为散文误切。
    if len(prefix) >= 1 and prefix[-1] == suf:
        return False
    return True


def _clean_region(token: str) -> str:
    """剔除夹散文虚字的伪政区 token（如「东陂在县」「永平驿在县」）。"""
    if token and not any(c in token for c in "在之其此彼者也而"):
        return token
    return ""


def locator(desc: str) -> tuple[str, str, bool, bool]:
    """返回 (locator_kind, region, has_dir, has_mile)。

    locator_kind: zai 在位句 / chu 发源句 / zhou 周匝句 / "" 无可读定位。
    """
    z = LOC_ZAI.search(desc)
    if z:
        region = REGION_RE.search(z.group(0).lstrip("在"))
        return "zai", (_clean_region(region.group(0)) if region else ""), \
            bool(z.group("dir")), True
    zd = LOC_ZAI_DIR.search(desc)
    if zd:
        region = REGION_RE.search(zd.group(0).lstrip("在"))
        return "zai", (_clean_region(region.group(0)) if region else ""), \
            True, False
    c = LOC_CHU.search(desc)
    if c:
        region = REGION_RE.search(c.group(0).lstrip("出源"))
        return "chu", (_clean_region(region.group(0)) if region else ""), \
            bool(region), False
    zh = LOC_ZHOU.search(desc)
    if zh:
        return "zhou", "", False, True
    return "", "", False, False


def confidence(loc: str, region: str, has_dir: bool, has_mile: bool) -> str:
    if loc == "zai":
        if has_mile:
            return "high" if (has_dir or region) else "medium"
        return "medium" if has_dir else "low"
    if loc == "chu":
        return "high" if region else "medium"
    if loc == "zhou":
        return "medium"
    return "low"


def excerpt_of(line: str, start: int, name: str) -> str:
    """取命中句（按句读切分）为界定句；超长则以命中处为中心截 ≤60 字。"""
    clauses = re.split(r"(?<=[。；！？])", line)
    for clause in clauses:
        cstart = line.find(clause)
        if clause and cstart <= start < cstart + len(clause):
            text = clause.strip()
            break
    else:
        text = line.strip()
    if len(text) <= 60:
        return text
    left = max(0, start - 24)
    right = min(len(line), start + len(name) + 24)
    return line[left:right].strip()[:60]


def feature_of(desc: str, loc: str) -> str:
    """定位句切片（≤40 字），逐字回源。"""
    if loc == "zai":
        m = LOC_ZAI.search(desc)
        if m:
            return m.group(0)[:40]
    elif loc == "chu":
        m = LOC_CHU.search(desc)
        if m:
            return m.group(0)[:40]
    elif loc == "zhou":
        m = LOC_ZHOU.search(desc)
        if m:
            return m.group(0)[:40]
    return ""


# 大元一统志：名单独行一行、定位句次行另起（「石门山」/「在房陵县……」）。
PENDING_NAME_RE = re.compile(
    r"^[　\s]*(?P<prefix>%s)(?P<suf>%s)[　\s]*$"
    % (_TOKEN, "|".join([s for s, _ in BASE_SUFFIX_KIND])))
# 元丰条目头：「赤，开封。（……」「畿，尉氏。（……」。
YUANFENG_HEAD = re.compile(
    r"^[　\s]*(?:赤|畿|望|紧|上|中|下)，([\u4e00-\u9fff\ue000-\uf8ff]{2,6})。")
# 元丰括注内「有A、B、C。」罗列段。
YUANFENG_LIST = re.compile(r"有([^（）。]*)。")


class BookParser:
    """单行扫描 + 标题栈兜底 region；三层条目抽取。

    基线九部用 BASE 后缀表；后两部一统志叠加 EXTRA 后缀补 gorge/marsh/plain。
    """

    def __init__(self, code: str):
        self.code = code
        self.region = ""
        self.county = ""
        self.pending: tuple[str, str, int, int] | None = None
        sk = (BASE_SUFFIX_KIND + EXTRA_SUFFIX_KIND
              if code in EXTENDED_BOOKS else BASE_SUFFIX_KIND)
        self.suffixes = [s for s, _ in sk]
        self.kind_by = dict(sk)
        if code in EXTENDED_BOOKS:
            # 扩展书按本棒三类口径重归：涧属峡谷、泊/淀属薮泽；基线旧行冻结不动。
            self.kind_by.update({"涧": "gorge", "泊": "marsh", "淀": "marsh"})
        alt = "|".join(self.suffixes)
        self.bracket_re = re.compile(
            r"(?P<prefix>%s)(?P<suf>%s)【(?P<desc>[^】]*)】" % (_TOKEN, alt))
        self.head_re = re.compile(
            r"^[　\s]*(?P<prefix>%s)(?P<suf>%s)，" % (_TOKEN, alt))
        self.inline_re = re.compile(
            r"(?P<prefix>%s)(?P<suf>%s)(?P<tail>[^，。；,；）】]{0,18})"
            % (_TOKEN, alt))

    def detect_headings(self, line: str) -> None:
        m = HEAD_COUNTY.match(line)
        if m:
            self.county = m.group(1)
            return
        m = HEAD_REGION.match(line)
        if m:
            self.region = m.group(1)

    def fallback_region(self) -> str:
        return self.county or self.region

    def parse_line(self, lineno: int, line: str):
        records, unresolved = [], []
        self.detect_headings(line)
        seen: set[tuple[str, str]] = set()

        def emit(prefix: str, suf: str, desc: str, start: int,
                 anchor_line: int | None = None, allow_weak: bool = True):
            # 剥离行内段名标签（山川/古迹/形胜……），避免切进主体名。
            for lab in ("山川", "古迹", "形胜", "土产", "人物", "风俗",
                        "田赋", "户口"):
                if prefix.startswith(lab) and len(prefix) - len(lab) >= 1:
                    prefix = prefix[len(lab):]
                    break
            name = prefix + suf
            if not valid_name(prefix, suf):
                return
            a_line = anchor_line or lineno
            key = (name, a_line)
            if key in seen:
                return
            seen.add(key)
            loc, region, has_dir, has_mile = locator(desc)
            excerpt = excerpt_of(line, start, name)
            if not loc:
                if self.code.startswith("shuijing"):
                    reason = ("体例不同：经文/注疏连续叙述，条目边界与定位句"
                              "不可切分")
                else:
                    reason = "无可读方位：条目名后无在/出/周定位句"
                unresolved.append({
                    "book": self.code, "line": a_line, "name": name,
                    "kind": self.kind_by[suf], "reason": reason,
                    "excerpt": excerpt})
                return
            if not region:
                region = self.fallback_region()
                unresolved.append({
                    "book": self.code, "line": a_line, "name": name,
                    "kind": self.kind_by[suf],
                    "reason": "上级不可考：定位句可辨但州县府卫 token 解析不到",
                    "excerpt": excerpt})
            feat = feature_of(desc, loc)
            conf = confidence(loc, region, has_dir, has_mile)
            # 弱定位（既无方位也无里程、又推不到上级）不入主表，留未解账。
            if conf == "low" and not allow_weak:
                unresolved.append({
                    "book": self.code, "line": a_line, "name": name,
                    "kind": self.kind_by[suf],
                    "reason": "无可读方位：定位句仅见名，方位/里程/上级均不可辨",
                    "excerpt": excerpt})
                return
            records.append({
                "name": name, "kind": self.kind_by[suf], "region": region,
                "feature": feat, "book": self.code, "line": a_line,
                "excerpt": excerpt, "confidence": conf})

        # 层 0（大元独行体例）：上一行名单独成行，本行为在/出/周定位句。
        if self.pending:
            pfx, sfx, p_line, p_start = self.pending
            self.pending = None
            stripped = line.strip()
            if stripped[:1] in ("在", "出", "周"):
                emit(pfx, sfx, stripped, 0, anchor_line=lineno)
            # 非定位句则名单丢弃，不挂入主表。

        # 层 1：括号条目（一统志 NAME【desc】）；基线书 desc 须以定位词起首，
        # 扩展书放宽为句内可读在/出/周定位句（俱在/旧在/俗在 等起首）。
        for m in self.bracket_re.finditer(line):
            desc = m.group("desc")
            head_ok = desc[:1] in ("在", "出", "周", "一", "有", "名")
            if not head_ok:
                if self.code in EXTENDED_BOOKS and locator(desc)[0]:
                    pass
                else:
                    continue
            emit(m.group("prefix"), m.group("suf"), desc, m.start())
        # 层 2：行首条目（纪要/元和 NAME，……）；只取首句定位。
        m = self.head_re.match(line)
        if m:
            first_clause = re.split(r"[。；]", line, 1)[0]
            emit(m.group("prefix"), m.group("suf"), first_clause, m.start())
        # 层 3：行内条目（NAME 在/周……）；出字句只收强定位。
        for im in self.inline_re.finditer(line):
            tail = im.group("tail")
            if tail[:1] not in ("在", "周") and tail[:2] != "源出":
                continue
            emit(im.group("prefix"), im.group("suf"), tail, im.start(),
                 allow_weak=False)

        # 大元独行名单：本行剥净后只剩地名，挂起等次行定位句。
        pm = PENDING_NAME_RE.match(line)
        if pm and self.code == "dayuan-yitongzhi":
            self.pending = (pm.group("prefix"), pm.group("suf"), lineno,
                            pm.start())
        return records, unresolved

    def parse_yuanfeng_bracket(self, lineno: int, text: str, county: str,
                               line_map: list[tuple[int, str]]):
        """元丰括注罗列：「有A、B、C。」逐条拆；父句州县作 region。

        仅对元丰启用；每条 token 在其物理出现行回源，feature 记父句括注。
        """
        records, unresolved = [], []
        lm = YUANFENG_LIST.search(text)
        if not lm:
            return records, unresolved
        enumeration = lm.group(1)
        # 合法字仅 CJK/PUA；缺字 □/┆/代字 一律不收。
        ok_char = re.compile(r"^[\u4e00-\u9fff\ue000-\uf8ff]+$")
        for token in re.split(r"[、，]", enumeration):
            token = token.strip()
            if not token:
                continue
            suf = next((s for s in self.suffixes if token.endswith(s)), "")
            if not suf:
                continue
            prefix = token[:-len(suf)]
            if not valid_name(prefix, suf) or not ok_char.match(token):
                continue
            name = prefix + suf
            # 定位 token 所在物理行；被换行截断、单行拼不出全名的不收。
            hit_line = lineno
            hit_text = ""
            for ln, lt in line_map:
                if name in lt:
                    hit_line, hit_text = ln, lt
                    break
            if not hit_text:
                continue
            excerpt = excerpt_of(hit_text, hit_text.find(name), name)
            # 括注罗列跨两行，feature 不挂跨句切片，避免回源失败。
            feat = ""
            if not county:
                unresolved.append({
                    "book": self.code, "line": hit_line, "name": name,
                    "kind": self.kind_by[suf],
                    "reason": "上级不可考：括注罗列解析不到条目州县",
                    "excerpt": excerpt})
                continue
            records.append({
                "name": name, "kind": self.kind_by[suf], "region": county,
                "feature": feat, "book": self.code, "line": hit_line,
                "excerpt": excerpt, "confidence": "medium"})
        return records, unresolved


def sha256_file(path: str) -> str:
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 16), b""):
            h.update(chunk)
    return h.hexdigest()


def load_source_text() -> dict[str, list[str]]:
    text: dict[str, list[str]] = {}
    for code, fname, directory in BOOKS:
        path = os.path.join(directory, fname)
        if not os.path.exists(path):
            continue
        with open(path, encoding="utf-8") as f:
            text[code] = f.read().splitlines()
    return text


def collect():
    records, unresolved = [], []
    source_text = load_source_text()
    by_book: Counter = Counter()
    for code, _fname, _dir in BOOKS:
        if code not in source_text:
            continue
        parser = BookParser(code)
        lines = source_text[code]
        if code == "yuanfeng-jiuyuzhi":
            # 元丰括注跨两行罗列：先攒齐一对（）再拆条，父句州县作 region。
            buf: list[tuple[int, str]] = []
            depth = 0
            county = ""
            for lineno, line in enumerate(lines, 1):
                hm = YUANFENG_HEAD.match(line)
                if hm:
                    county = hm.group(1)
                if depth == 0:
                    recs, unres = parser.parse_line(lineno, line)
                    records.extend(recs)
                    unresolved.extend(unres)
                    by_book[code] += len(recs)
                depth += line.count("（") - line.count("）")
                if line.count("（"):
                    buf.append((lineno, line))
                elif buf:
                    buf.append((lineno, line))
                if buf and depth <= 0:
                    combined = "".join(t for _, t in buf)
                    recs, unres = parser.parse_yuanfeng_bracket(
                        buf[0][0], combined, county, buf)
                    records.extend(recs)
                    unresolved.extend(unres)
                    by_book[code] += len(recs)
                    buf = []
                    depth = 0
            continue
        for lineno, line in enumerate(lines, 1):
            recs, unres = parser.parse_line(lineno, line)
            records.extend(recs)
            unresolved.extend(unres)
            by_book[code] += len(recs)

    # 同名异地：同一地名在两张以上不同上级政区下出现，留未解账提示消歧。
    region_by_name: dict[str, set[str]] = {}
    first_by_name: dict[str, dict] = {}
    for r in records:
        if r["region"]:
            region_by_name.setdefault(r["name"], set()).add(r["region"])
            first_by_name.setdefault(r["name"], r)
    for name, regions in region_by_name.items():
        if len(regions) > 1:
            r = first_by_name[name]
            unresolved.append({
                "book": r["book"], "line": r["line"], "name": name,
                "kind": r["kind"],
                "reason": "同名异地：同名山川分属不同州/县，需按上下文消歧",
                "excerpt": r["excerpt"]})
    return records, unresolved, source_text, by_book


def check_anchors(records: list[dict], unresolved: list[dict],
                  source_text: dict[str, list[str]]) -> int:
    """回源校验：feature / excerpt 必须逐字出现在锚行；失败数必须 0。"""
    fail = 0
    for r in records:
        line_text = source_text.get(r["book"], [])
        if r["line"] - 1 >= len(line_text):
            fail += 1
            continue
        src = line_text[r["line"] - 1]
        if r["excerpt"] and r["excerpt"] not in src:
            fail += 1
        if r["feature"] and r["feature"] not in src:
            fail += 1
    for u in unresolved:
        line_text = source_text.get(u["book"], [])
        if u["line"] - 1 >= len(line_text):
            fail += 1
            continue
        if u["excerpt"] and u["excerpt"] not in line_text[u["line"] - 1]:
            fail += 1
    return fail


def _read_existing(path: str) -> tuple[str, list[str], set[str]]:
    """读既有表：表头、正文行（逐字节保留）、行指纹集合（追加去重）。"""
    if not os.path.exists(path):
        return "", [], set()
    with open(path, encoding="utf-8") as f:
        raw = f.read().splitlines()
    header = raw[0] if raw else ""
    body = [ln for ln in raw[1:] if ln]
    return header, body, set(body)


def write_outputs(records: list[dict], unresolved: list[dict]) -> None:
    """追加写：既有正文行逐字节不动，仅把本棒新生成且未收录的行排到末尾。"""
    os.makedirs(ANCIENT_DIR, exist_ok=True)
    book_order = {c: i for i, (c, _, _) in enumerate(BOOKS)}
    records.sort(key=lambda r: (book_order[r["book"]], r["line"],
                               r["kind"], r["name"], r["excerpt"]))
    r_cols = ["name", "kind", "region", "feature", "book", "line",
              "excerpt", "confidence"]
    r_header, r_body, r_seen = _read_existing(PLACES_TSV)
    r_new: list[str] = []
    for r in records:
        row = "\t".join(str(r[c]) for c in r_cols)
        if row not in r_seen:
            r_seen.add(row)
            r_new.append(row)
    with open(PLACES_TSV, "w", encoding="utf-8", newline="\n") as f:
        f.write((r_header or "# " + "\t".join(r_cols)) + "\n")
        for line in r_body:
            f.write(line + "\n")
        for row in r_new:
            f.write(row + "\n")

    unresolved.sort(key=lambda u: (book_order[u["book"]], u["line"],
                                   u["name"], u["reason"]))
    u_cols = ["book", "line", "name", "kind", "reason", "excerpt"]
    u_header, u_body, u_seen = _read_existing(UNRESOLVED_TSV)
    u_new: list[str] = []
    for u in unresolved:
        row = "\t".join(str(u.get(c, "")) for c in u_cols)
        if row not in u_seen:
            u_seen.add(row)
            u_new.append(row)
    with open(UNRESOLVED_TSV, "w", encoding="utf-8", newline="\n") as f:
        f.write((u_header or "# " + "\t".join(u_cols)) + "\n")
        for line in u_body:
            f.write(line + "\n")
        for row in u_new:
            f.write(row + "\n")


def cmd_check() -> int:
    """只读校验磁盘两张表：枚举合法 + 回源子串 + 必填列。"""
    source_text = load_source_text()
    problems = 0
    n = 0
    kinds = {"mountain", "river", "gorge", "pass", "ford", "lake",
             "plain", "marsh"}
    confs = {"high", "medium", "low"}
    with open(PLACES_TSV, encoding="utf-8") as f:
        next(f)
        for line in f:
            if not line.strip():
                continue
            cols = line.rstrip("\n").split("\t")
            if len(cols) < 8:
                problems += 1
                continue
            n += 1
            name, kind, region, feature, book, line_no, excerpt, conf = cols[:8]
            if kind not in kinds:
                problems += 1
            if conf not in confs:
                problems += 1
            if not name or not book or not excerpt:
                problems += 1
            src = source_text.get(book, [])
            if line_no.isdigit() and int(line_no) - 1 < len(src):
                if excerpt and excerpt not in src[int(line_no) - 1]:
                    problems += 1
                if feature and feature not in src[int(line_no) - 1]:
                    problems += 1
    u = 0
    with open(UNRESOLVED_TSV, encoding="utf-8") as f:
        next(f)
        for line in f:
            if line.strip():
                u += 1
    print("ANCIENT-TERRAIN: CHECK %s（主表 %d / 未解 %d / 违规 %d）"
          % ("PASS" if problems == 0 else "FAIL", n, u, problems))
    return 0 if problems == 0 else 1


def main(argv: list[str]) -> int:
    if "--check" in argv:
        return cmd_check()

    records, unresolved, source_text, by_book = collect()
    anchor_fail = check_anchors(records, unresolved, source_text)
    if anchor_fail:
        print("ANCIENT-TERRAIN: 回源失败 %d 条，中止" % anchor_fail)
        return 1

    write_outputs(records, unresolved)

    print("ANCIENT-TERRAIN: 主表 %d 条 / 未解 %d 条 / 回源失败 %d"
          % (len(records), len(unresolved), anchor_fail))
    for code, _f, _d in BOOKS:
        if by_book[code]:
            print("  %s: %d" % (code, by_book[code]))
    print("SHA256 terrain_places.tsv: %s" % sha256_file(PLACES_TSV))
    print("SHA256 terrain_unresolved.tsv: %s" % sha256_file(UNRESOLVED_TSV))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
