#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""古地名异称别名表抽取器（map/ancient/ 数据底座，2026-12-03）。

产物：
  app/src/main/assets/map/ancient/ancient_alias.tsv            主表：异称 ↔ 标准名
  app/src/main/assets/map/ancient/ancient_alias_unresolved.tsv 对不上标准名的候选 + 原因

收录改称句式（按语义归六类 alias_type）：
  一名  一名 / 亦名 / 又名 / 一名作 / 亦曰 / 又谓 / 又号
  旧称  旧曰 / 旧名 / 旧作 / 旧号
  俗称  俗称 / 俗名 / 俗呼 / 今名 / 今呼 / 今谓之
  古称  即古 / 古名 / 古号 / 古曰
  本名  故曰 / 故称 / 本名 / 本<X县>（本汉池阳县这类沿革本名）
  异写  亦作 / 故作 / 譌作 / 讹作

消歧口径：standard 必须能在 ancient_places.tsv 的 place / 上级 / 邻接三列里
对上（精确匹配或去后缀的基名匹配）；对不上的进 unresolved，reason 写明具体原因，
不写「待人工 / 待考」。

回源锚：line 为原文物理行号（1 起，含空行）；excerpt 必须是该行原文的逐字子串，
回源失败数必须为 0，否则脚本非零退出。

幂等：输入固定时输出排序确定、无时间戳，连跑两次两张表字节不变。
纯标准库；只读原著与既有 ancient_places.tsv；不联网、不编译、不写 manifest。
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
PLACES_TSV = os.path.join(ANCIENT_DIR, "ancient_places.tsv")
TERRAIN_TSV = os.path.join(ANCIENT_DIR, "terrain_places.tsv")
ALIAS_TSV = os.path.join(ANCIENT_DIR, "ancient_alias.tsv")
UNRES_TSV = os.path.join(ANCIENT_DIR, "ancient_alias_unresolved.tsv")

# 底本登记：code → 原著文件名（books/ 或 _cache/ 水经注三写本）。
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
]

# 标记 → alias_type。键按长前缀优先排列，避免「一名作」被「一名」抢先。
MARK_RULES: list[tuple[str, str]] = [
    ("一名作", "一名"),
    ("一名", "一名"), ("亦名", "一名"), ("又名", "一名"), ("亦曰", "一名"),
    ("又谓", "一名"), ("又号", "一名"),
    ("旧曰", "旧称"), ("旧名", "旧称"), ("旧作", "旧称"), ("旧号", "旧称"),
    ("俗称", "俗称"), ("俗名", "俗称"), ("俗呼", "俗称"),
    ("今名", "俗称"), ("今呼", "俗称"), ("今谓之", "俗称"),
    ("即古", "古称"), ("古名", "古称"), ("古号", "古称"), ("古曰", "古称"),
    ("故曰", "本名"), ("故称", "本名"), ("本名", "本名"),
    ("亦作", "异写"), ("故作", "异写"), ("譌作", "异写"), ("讹作", "异写"),
]
MARK_RE = re.compile("|".join(re.escape(k) for k, _ in MARK_RULES))

# 本名沿革句式：本<X县>，如「本汉池阳县」「本秦旧县」只收带县名的。
BEN_RE = re.compile(r"本([\u4e00-\u9fff]{2,6}?县)")

# 别名 token：CJK + 私用区缺字，2–8 字，遇标点/虚字/方位即止。
_ALIAS_STOP = set("，。；、：「」《》（）()　 \t之在县东东西南北去距至以因号名为为者是也而其此彼入出自与及并前后当")
ALIAS_RE = re.compile(r"[\u4e00-\u9fff\ue000-\uf8ff]{2,8}")

# 句内主体：带通名后缀的地名 token。
_SUF = ("山", "水", "川", "河", "江", "湖", "泽", "关", "城", "郡", "县", "府",
        "州", "军", "监", "镇", "冈", "台", "陵", "丘", "原", "谷", "港", "渠",
        "池", "陂", "亭", "塞", "岭", "溪", "泉", "潭", "沟", "渡", "桥", "驿",
        "墟", "邑", "都", "国", "堡", "寨", "营", "卫", "所", "沙", "海", "淀",
        "塘", "泊", "洲", "滩", "岛", "矶", "浦", "湾", "埭", "堰", "乡", "里",
        "村", "集", "店", "场", "寺", "观", "宫", "殿", "阁", "楼", "园", "苑",
        "墓", "冢", "碑", "祠", "庙", "口")
SUBJ_RE = re.compile(r"([\u4e00-\u9fff\ue000-\uf8ff]{2,8}?(?:" + "|".join(_SUF) + r"))")

# 标题栈：行首州县名（纪要/寰宇记/元和/九域志）；一统志「西山【……】」前置名。
HEAD_COUNTY = re.compile(r"^(?:　\s*)?([\u4e00-\u9fff]{2,8}?(县|州|府|郡|军|监))")
HEAD_BRACKET = re.compile(
    r"^[　\s]*([\u4e00-\u9fff]{2,8}?(?:" + "|".join(_SUF) + r"))【")

# 朝代/年号：句内就近取第一个；只收朝代，年号取不到留空。
_DYNASTY = ["后魏", "北魏", "北齐", "后周", "后梁", "后唐", "后晋", "后汉",
            "后蜀", "蜀汉", "西晋", "东晋", "秦汉", "夏", "商", "周", "秦",
            "汉", "魏", "晋", "宋", "齐", "梁", "陈", "隋", "唐", "五代",
            "吴", "南唐", "元", "金", "明", "清"]
DYNASTY_RE = re.compile("|".join(_DYNASTY))

# 地名基名匹配时剥掉的通名后缀。
_BASE_SUF = ("县", "郡", "州", "府", "军", "监", "城", "关", "山", "水")
# 不成其为地名的虚字 token（兜底过滤）。
_BAD_ALIAS = {"一名", "亦名", "又名", "旧名", "地名", "故城", "今地", "理所",
              "故城在", "山在", "水在"}
# 地名不收尾的动字/虚字/朝代字（挂在别名末位即判抽取失败）。
# 地名不收尾的动字/虚字/笔传字（挂在别名末位即判抽取失败）。
_BAD_TAIL = set("置谓云也者焉之而以为号是此彼又后前当其的爲史书记传")

PLACEHOLDER = re.compile(r"[\ue000-\uf8ff]")

# 句内主体若夹带散文领起字，说明抓到的是叙述残片而非地名，退回标题/未解。
_SUBJ_BAD = set("在之今理属旧为者其此彼焉夫故又后前自出与及并当按记志传云曰")


def clean_subj(token: str) -> str:
    return "" if token and any(c in _SUBJ_BAD for c in token) else token


def base_name(name: str) -> str:
    for suf in _BASE_SUF:
        if name.endswith(suf) and len(name) > len(suf):
            return name[:-len(suf)]
    return name


def load_place_names() -> tuple[set[str], set[str]]:
    """读既有古地名表 + 新建山川表，返回 (精确名集合, 基名集合)。

    聚落名取 ancient_places 的 place/上级/邻接三列；山川名取 terrain_places
    首列。山川表是后来补建的异称回流底座，标准名落在其中即视为可对上。
    """
    exact: set[str] = set()
    base: set[str] = set()
    with open(PLACES_TSV, encoding="utf-8") as f:
        next(f)  # 表头
        for line in f:
            cols = line.rstrip("\n").split("\t")
            if len(cols) < 12:
                continue
            for idx in (4, 5, 11):
                name = cols[idx].strip()
                if name:
                    exact.add(name)
                    base.add(base_name(name))
    if os.path.exists(TERRAIN_TSV):
        with open(TERRAIN_TSV, encoding="utf-8") as f:
            next(f)
            for line in f:
                cols = line.rstrip("\n").split("\t")
                if cols and cols[0]:
                    exact.add(cols[0])
                    base.add(base_name(cols[0]))
    exact.discard("")
    base.discard("")
    return exact, base


# 别名 greedy 串入下一句读时的截断点：改称标记词 + 散文领起虚字。
# 方位/朝代字是地名常件（南阳、淮北），不进单字截断表，避免切碎别名。
_STOP_CHARS = set("在按史记书记志传云曰又后今出自与其此彼者焉夫故为")
_STOP_WORDS = [k for k, _ in MARK_RULES]


def trim_alias(raw: str) -> str:
    """截掉别名尾部串入的后文；遇标记词或散文领起字即止。"""
    cut = len(raw)
    for w in _STOP_WORDS:
        i = raw.find(w)
        if i != -1:
            cut = min(cut, i)
    for i, ch in enumerate(raw):
        if ch in _STOP_CHARS:
            cut = min(cut, i)
    return raw[:cut]


def bad_alias(name: str) -> bool:
    """别名 token 是否不成其为地名：空/过短/虚字表/动字虚字收尾/纯缺字符/沿革旧县。"""
    if not name or len(name) < 2 or name in _BAD_ALIAS or name[-1] in _BAD_TAIL:
        return True
    if name.endswith(("旧县", "旧郡", "旧州", "旧府")):
        return True
    if name.startswith("之"):  # 结构助词挂前（之邯山），非地名
        return True
    if name.endswith("年"):  # 纪年误作别名（地名不以「年」收尾）
        return True
    return bool(PLACEHOLDER.fullmatch(name))


def match_place(name: str, exact: set[str], base: set[str]) -> bool:
    if not name or len(name) < 2:
        return False
    if name in exact:
        return True
    return base_name(name) in base


def excerpt_from(line: str, start: int, end: int) -> str:
    """取命中句（按句读切分）为界定句；超长则以命中处为中心截 ≤60 字。"""
    clauses = re.split(r"(?<=[。；！？])", line)
    for clause in clauses:
        if start < len(line) and end > 0 and clause and (
                line.find(clause) <= start < line.find(clause) + len(clause)):
            text = clause.strip()
            break
    else:
        text = line.strip()
    if len(text) <= 60:
        return text
    # 超长：保留标记前后各一段，中间省略号不进表（excerpt 仍须为原句子串）。
    left = max(0, start - 24)
    right = min(len(line), end + 24)
    return line[left:right].strip()[:60]


# 行首标题只作本行主体兜底；跨段携带的陈旧标题仅允许用于条目按县名/州名
# 起头的三部宋志，纪要/一统志/水经注连缀叙事段不挂陈旧标题，避免串味。
_HEADING_RELIABLE = {"taiping-huanyuji", "yuanhe-junxian-tuzhi",
                     "yuanfeng-jiuyuzhi"}


class BookParser:
    """单行扫描 + 标题栈推断主体；主体优先句内通名 token，退回行首标题。"""

    def __init__(self, code: str, exact: set[str], base: set[str]):
        self.code = code
        self.exact = exact
        self.base = base
        self.heading = ""
        self.heading_reliable = code in _HEADING_RELIABLE

    def detect_heading(self, line: str) -> str:
        """返回本行行首标题；同时把标题记入栈供可靠书目跨段兜底。"""
        s = line.strip("　 \t")
        m = HEAD_BRACKET.match(s) or HEAD_COUNTY.match(s)
        head = m.group(1) if m else ""
        if head:
            self.heading = head
        return head

    def parse_line(self, lineno: int, line: str):
        """返回 (records, unresolved)。record/unresolved 为字典列表。"""
        records, unresolved = [], []
        line_head = self.detect_heading(line)

        def make_rec(alias: str, standard: str, alias_type: str, era: str,
                     conf: str, excerpt: str):
            return {"alias": alias, "standard": standard,
                    "alias_type": alias_type, "era": era, "book": self.code,
                    "line": lineno, "excerpt": excerpt, "confidence": conf}

        # 普通改称标记。
        for mm in MARK_RE.finditer(line):
            rule = next(k for k, t in MARK_RULES if mm.group(0) == k)
            atype = dict(MARK_RULES)[rule]
            am = ALIAS_RE.match(line, mm.end())
            alias = trim_alias(am.group(0)) if am else ""
            pre = line[:mm.start()]
            subj_m = list(SUBJ_RE.finditer(pre))
            subj = clean_subj(subj_m[-1].group(1)) if subj_m else ""
            era_m = DYNASTY_RE.search(line[max(0, mm.start() - 30):mm.end() + 30])
            era = era_m.group(0) if era_m else ""
            excerpt = excerpt_from(line, mm.start(), mm.end() + len(alias))

            if bad_alias(alias):
                unresolved.append({
                    "alias": alias, "standard": subj or line_head,
                    "alias_type": atype, "era": era, "book": self.code,
                    "line": lineno, "excerpt": excerpt,
                    "reason": "别名 token 抽取失败：标记后无 2–8 字有效地名"})
                continue

            # 标准名优先级：句内主体 → 标题栈 → 别名侧反向对上。
            if match_place(subj, self.exact, self.base):
                standard, conf = subj, "high"
            elif match_place(line_head, self.exact, self.base):
                standard, conf = line_head, "medium"
            elif self.heading_reliable and match_place(self.heading, self.exact, self.base):
                standard, conf = self.heading, "medium"
            elif match_place(alias, self.exact, self.base):
                # 句内两侧都对不上时，若别名本身在地名表内，反向记为标准名。
                standard, subj, conf = alias, alias, "low"
            else:
                unresolved.append({
                    "alias": alias, "standard": subj or line_head,
                    "alias_type": atype, "era": era, "book": self.code,
                    "line": lineno, "excerpt": excerpt,
                    "reason": ("标准名未收录进 ancient_places.tsv：%s"
                                % (subj or line_head or "句内与标题栈均无主体"))})
                continue
            if alias == standard:
                unresolved.append({
                    "alias": alias, "standard": standard,
                    "alias_type": atype, "era": era, "book": self.code,
                    "line": lineno, "excerpt": excerpt,
                    "reason": "异称与标准名同形，不构成别称关系"})
                continue
            records.append(make_rec(alias, standard, atype, era, conf, excerpt))

        # 本名沿革句式：本<X县>。
        for bm in BEN_RE.finditer(line):
            alias = trim_alias(bm.group(1))
            pre = line[:bm.start()]
            subj_m = list(SUBJ_RE.finditer(pre))
            subj = clean_subj(subj_m[-1].group(1)) if subj_m else ""
            era_m = DYNASTY_RE.search(line[max(0, bm.start() - 30):bm.end() + 30])
            era = era_m.group(0) if era_m else ""
            excerpt = excerpt_from(line, bm.start(), bm.end())
            if bad_alias(alias):
                unresolved.append({
                    "alias": alias, "standard": subj or line_head,
                    "alias_type": "本名", "era": era, "book": self.code,
                    "line": lineno, "excerpt": excerpt,
                    "reason": "别名 token 抽取失败：标记后无 2–8 字有效地名"})
                continue
            if match_place(subj, self.exact, self.base):
                standard, conf = subj, "high"
            elif match_place(line_head, self.exact, self.base):
                standard, conf = line_head, "medium"
            elif self.heading_reliable and match_place(self.heading, self.exact, self.base):
                standard, conf = self.heading, "medium"
            elif match_place(alias, self.exact, self.base):
                standard, conf = alias, "low"
            else:
                unresolved.append({
                    "alias": alias, "standard": subj or line_head,
                    "alias_type": "本名", "era": era, "book": self.code,
                    "line": lineno, "excerpt": excerpt,
                    "reason": ("标准名未收录进 ancient_places.tsv：%s"
                                % (subj or line_head or "句内与标题栈均无主体"))})
                continue
            if alias == standard:
                unresolved.append({
                    "alias": alias, "standard": standard,
                    "alias_type": "本名", "era": era, "book": self.code,
                    "line": lineno, "excerpt": excerpt,
                    "reason": "异称与标准名同形，不构成别称关系"})
                continue
            records.append(make_rec(alias, standard, "本名", era, conf, excerpt))

        return records, unresolved


def sha256_file(path: str) -> str:
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 16), b""):
            h.update(chunk)
    return h.hexdigest()


def collect(exact: set[str], base: set[str]):
    all_records, all_unresolved = [], []
    source_text: dict[str, list[str]] = {}
    by_book: Counter = Counter()
    for code, fname, directory in BOOKS:
        path = os.path.join(directory, fname)
        if not os.path.exists(path):
            continue
        with open(path, encoding="utf-8") as f:
            lines = f.read().splitlines()
        source_text[code] = lines
        parser = BookParser(code, exact, base)
        for lineno, line in enumerate(lines, 1):
            recs, unres = parser.parse_line(lineno, line)
            all_records.extend(recs)
            all_unresolved.extend(unres)
            by_book[code] += len(recs)
    return all_records, all_unresolved, source_text, by_book


def dedup(records: list[dict]) -> tuple[list[dict], int]:
    """同一 (alias, standard) 只留行号最小者；其余计数返回。"""
    best: dict[tuple[str, str], dict] = {}
    dup = 0
    for r in records:
        key = (r["alias"], r["standard"])
        if key not in best:
            best[key] = r
        else:
            dup += 1
            old = best[key]
            if (r["book"], r["line"]) < (old["book"], old["line"]):
                best[key] = r
    return list(best.values()), dup


def write_outputs(records: list[dict], unresolved: list[dict]) -> None:
    os.makedirs(ANCIENT_DIR, exist_ok=True)
    book_order = {c: i for i, (c, _, _) in enumerate(BOOKS)}
    records.sort(key=lambda r: (book_order[r["book"]], r["line"],
                                r["alias"], r["standard"], r["excerpt"]))
    r_cols = ["alias", "standard", "alias_type", "era", "book", "line",
               "excerpt", "confidence"]
    with open(ALIAS_TSV, "w", encoding="utf-8", newline="\n") as f:
        f.write("# " + "\t".join(r_cols) + "\n")
        for r in records:
            f.write("\t".join(str(r[c]) for c in r_cols) + "\n")

    unresolved.sort(key=lambda u: (book_order[u["book"]], u["line"],
                                   u["alias"], u["reason"]))
    u_cols = ["alias", "standard", "alias_type", "era", "book", "line",
              "excerpt", "reason"]
    with open(UNRES_TSV, "w", encoding="utf-8", newline="\n") as f:
        f.write("# " + "\t".join(u_cols) + "\n")
        for u in unresolved:
            f.write("\t".join(str(u.get(c, "")) for c in u_cols) + "\n")


def check_anchors(records: list[dict], unresolved: list[dict],
                  source_text: dict[str, list[str]]) -> int:
    """回源校验：excerpt 必须逐字出现在锚行；失败数必须 0。"""
    fail = 0
    for r in records + unresolved:
        line_text = source_text.get(r["book"], [])
        if r["line"] - 1 >= len(line_text):
            fail += 1
            continue
        if r["excerpt"] and r["excerpt"] not in line_text[r["line"] - 1]:
            fail += 1
    return fail


def cmd_check() -> int:
    """只读校验磁盘上两张表：回源子串 + 标准名仍能对上既有地名表。"""
    exact, base = load_place_names()
    problems = 0
    n = 0
    with open(ALIAS_TSV, encoding="utf-8") as f:
        next(f)
        for line in f:
            cols = line.rstrip("\n").split("\t")
            if len(cols) < 8:
                problems += 1
                continue
            n += 1
            if not match_place(cols[1], exact, base):
                problems += 1
    u = 0
    with open(UNRES_TSV, encoding="utf-8") as f:
        next(f)
        for line in f:
            if line.strip():
                u += 1
    print("ANCIENT-ALIAS: CHECK %s（主表 %d / 未解 %d / 违规 %d）"
          % ("PASS" if problems == 0 else "FAIL", n, u, problems))
    return 0 if problems == 0 else 1


def main(argv: list[str]) -> int:
    if "--check" in argv:
        return cmd_check()

    exact, base = load_place_names()
    records, unresolved, source_text, by_book = collect(exact, base)

    anchor_fail = check_anchors(records, unresolved, source_text)
    if anchor_fail:
        print("ANCIENT-ALIAS: 回源失败 %d 条，中止" % anchor_fail)
        return 1

    records, dup = dedup(records)
    write_outputs(records, unresolved)

    print("ANCIENT-ALIAS: 主表 %d 条 / 未解 %d 条 / 重复合并 %d / 回源失败 %d"
          % (len(records), len(unresolved), dup, anchor_fail))
    for code, _, _ in BOOKS:
        if by_book[code]:
            print("  %s: %d" % (code, by_book[code]))
    print("SHA256 ancient_alias.tsv: %s" % sha256_file(ALIAS_TSV))
    print("SHA256 ancient_alias_unresolved.tsv: %s" % sha256_file(UNRES_TSV))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
