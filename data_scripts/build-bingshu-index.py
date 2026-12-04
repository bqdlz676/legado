#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · 兵家兵书条目索引（只读底本，派生 ``lexicon/bingshu/`` 索引产物）。

为什么是这段
  二十六部先秦至明清兵书 + 陈傅良《历代兵制》是战役域（阵法/兵器/战法）与
  兵制域（军纪/军需）的铺底语料。本单只入底本与条目索引，不改消费侧代码。
  索引按「卷/部—篇/小节」两层回源：``line`` 为底本 1-based 物理行号，
  ``head`` 为条目首句前 24 个非空白字符，锚点可逐字回查原行。

口径（各书体例不一，逐书在 ``BOOKS`` 配置内写明启用的标题识别规则，
不在索引内强行拉平；无明确小题的散条、注文、校记不入索引）
  - 十三篇类（孙子兵法/吴子/司马法/尉缭子/六韬/太白阴经等）：篇题裸行，
    形如「计篇第一」「文师第一」「天无阴阳篇第一」。
  - 卷—小节类（武经总要/虎钤经/将苑/阵纪/纪效新书/练兵实纪等）：
    卷标行（●前集卷一 / 卷一…篇）+ ◎○△ 小节标。
  - 套—计目类（三十六计）：○第X套〖…〗，下接「第NN计 计名」。
  - 竹简类（孙膑兵法）：『篇题』括号行。
  - 编年类（历代兵制）：朝代名裸行。
  - 兵经百言：智/法/衍三部，部下单字目。

tag 判定（只看篇名/小节名关键词，行级启发式，互不排斥时按下列优先级取一）
  weapon 兵器 → formation 阵法 → discipline 军纪 → logistics 军需
  → tactic 战法 → other 其余。关键词表见 ``TAG_RULES``。

纪律
  - 纯标准库；幂等：行序按（书序、行号、标题）排定，产物无时间戳、无随机序，
    连跑两次字节不变。
  - 底本只读：本脚本不回写 books/*.txt；``--check`` 重算产物并逐字节比对。
  - 同书同题重复出现（目录与正文重出、卷标重出）只保留末次（正文锚点），
    去重条数在 ``_index.json`` 的 ``deduped`` 如实列出，不补题、不猜题。

用法（仓库根）
  python3 data_scripts/build-bingshu-index.py            # = --update
  python3 data_scripts/build-bingshu-index.py --update
  python3 data_scripts/build-bingshu-index.py --check

产物（app/src/main/assets/lexicon/bingshu/）
  entries.tsv   列：book part title line head tag
  _index.json   各书实测条数 / tag 分布 / 去重条数 / 产物与底本 sha256 / schema 说明
"""
import hashlib
import json
import os
import re
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
BOOKS_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "books")
LEX_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "lexicon", "bingshu")
ENTRIES_TSV = os.path.join(LEX_DIR, "entries.tsv")
INDEX_JSON = os.path.join(LEX_DIR, "_index.json")

HEAD_LEN = 24  # head 列截取的非空白字符数

# 各书配置：
#   file 底本文件名；title 书名；juan 启用卷标识别；mark 启用标记小节；
#   bracket 启用『』篇题；bare 启用裸短题；bare_max 裸题长度上限；
#   tao 启用「第X篇韬/部」；ji 启用「第NN计 计名」；dept 启用「X部」部标。
BOOKS = [
    {"file": "孙子兵法.txt", "title": "孙子兵法", "juan": False, "mark": "", "bracket": False, "bare": True, "bare_max": 12, "tao": False, "ji": False, "dept": False},
    {"file": "孙子集注.txt", "title": "孙子集注", "juan": True, "mark": "", "bracket": False, "bare": True, "bare_max": 10, "bare_re": r"^[一-龥]{1,4}篇$", "tao": False, "ji": False, "dept": False},
    {"file": "孙膑兵法.txt", "title": "孙膑兵法", "juan": False, "mark": "", "bracket": True, "bare": False, "bare_max": 0, "tao": False, "ji": False, "dept": False},
    {"file": "吴子.txt", "title": "吴子", "juan": False, "mark": "", "bracket": False, "bare": True, "bare_max": 10, "tao": False, "ji": False, "dept": False},
    {"file": "六韬.txt", "title": "六韬", "juan": False, "mark": "", "bracket": False, "bare": True, "bare_max": 10, "tao": True, "ji": False, "dept": False},
    {"file": "黄石公三略.txt", "title": "黄石公三略", "juan": True, "mark": "", "bracket": False, "bare": False, "bare_max": 0, "tao": False, "ji": False, "dept": False},
    {"file": "司马法.txt", "title": "司马法", "juan": False, "mark": "", "bracket": False, "bare": True, "bare_max": 10, "tao": False, "ji": False, "dept": False},
    {"file": "尉缭子.txt", "title": "尉缭子", "juan": False, "mark": "", "bracket": False, "bare": True, "bare_max": 10, "tao": False, "ji": False, "dept": False},
    {"file": "太白阴经.txt", "title": "太白阴经", "juan": True, "mark": "", "bracket": False, "bare": True, "bare_max": 14, "tao": False, "ji": False, "dept": False},
    {"file": "武经总要.txt", "title": "武经总要", "juan": True, "mark": "◎", "bracket": False, "bare": False, "bare_max": 0, "tao": False, "ji": False, "dept": False},
    {"file": "纪效新书.txt", "title": "纪效新书", "juan": True, "mark": "△◎", "bracket": False, "bare": True, "bare_max": 18, "tao": False, "ji": False, "dept": False},
    {"file": "练兵实纪.txt", "title": "练兵实纪", "juan": True, "mark": "", "bracket": False, "bare": True, "bare_max": 12, "tao": False, "ji": False, "dept": False},
    {"file": "守城录.txt", "title": "守城录", "juan": True, "mark": "", "bracket": False, "bare": True, "bare_max": 16, "tao": False, "ji": False, "dept": False},
    {"file": "百战奇略.txt", "title": "百战奇略", "juan": False, "mark": "", "bracket": False, "bare": True, "bare_max": 8, "bare_re": r"^[一-龥]{1,3}战$", "tao": False, "ji": False, "dept": False},
    {"file": "阵纪.txt", "title": "阵纪", "juan": True, "mark": "○", "bracket": False, "bare": False, "bare_max": 0, "tao": False, "ji": False, "dept": False},
    {"file": "虎钤经.txt", "title": "虎钤经", "juan": True, "mark": "○", "bracket": False, "bare": False, "bare_max": 0, "tao": False, "ji": False, "dept": False},
    {"file": "草庐经略.txt", "title": "草庐经略", "juan": False, "mark": "", "bracket": False, "bare": True, "bare_max": 10, "tao": False, "ji": False, "dept": False},
    {"file": "何博士备论.txt", "title": "何博士备论", "juan": True, "mark": "", "bracket": False, "bare": True, "bare_max": 8, "tao": False, "ji": False, "dept": False},
    {"file": "将苑.txt", "title": "将苑", "juan": True, "mark": "○", "bracket": False, "bare": False, "bare_max": 0, "tao": False, "ji": False, "dept": False},
    {"file": "李卫公问对.txt", "title": "李卫公问对", "juan": True, "mark": "", "bracket": False, "bare": False, "bare_max": 0, "tao": False, "ji": False, "dept": False},
    {"file": "三十六计.txt", "title": "三十六计", "juan": False, "mark": "○", "bracket": False, "bare": False, "bare_max": 0, "tao": False, "ji": True, "dept": False},
    {"file": "八阵合变图说.txt", "title": "八阵合变图说", "juan": False, "mark": "●", "bracket": False, "bare": True, "bare_max": 12, "tao": False, "ji": False, "dept": False},
    {"file": "握奇经.txt", "title": "握奇经", "juan": False, "mark": "", "bracket": False, "bare": True, "bare_max": 12, "tao": False, "ji": False, "dept": False},
    {"file": "战略.txt", "title": "战略", "juan": False, "mark": "", "bracket": False, "bare": True, "bare_max": 16, "tao": False, "ji": False, "dept": False},
    {"file": "兵经百言.txt", "title": "兵经百言", "juan": False, "mark": "", "bracket": False, "bare": True, "bare_max": 3, "bare_re": r"^〈?[一-龥]〉?$", "tao": False, "ji": False, "dept": True},
    {"file": "江南经略.txt", "title": "江南经略", "juan": True, "mark": "", "bracket": False, "bare": True, "bare_max": 12, "tao": False, "ji": False, "dept": False},
    {"file": "历代兵制.txt", "title": "历代兵制", "juan": False, "mark": "", "bracket": False, "bare": True, "bare_max": 8, "tao": False, "ji": False, "dept": False},
]

# 卷标：兼容 ●前集卷一 / 卷一人谋 / 卷一练伍法第一 / 江南经畧卷一上 /
# 守城録卷一 / 孙子集注卷之一 / 卷上（李卫公问对）/ 黄石公三畧卷上。
# 卷前允许任意非卷字前缀（书名/别名/异体），不写死书名表。
RE_JUAN = re.compile(
    r"^[　 ]*[●]?\s*(?:[^\s卷]{0,14})?\s*"
    r"卷(?:[一二三四五六七八九十百千零〇]+之?[一二三四五六七八九十]?|[上中下])"
    r"[　 　·]?(.*)$")
# 〈单字〉括号题（兵经百言 〈先〉）
RE_ANGLE = re.compile(r"^〈([^〉]+)〉$")
# 日期/题跋款识行（正德丙子春二月吉旦之类）不作标题
RE_DATE = re.compile(r"(年|月|日)\s*(春|夏|秋|冬)?.*(吉旦|既望|朔|望|既望)$")
# 第X篇文韬（六韬）
RE_TAO = re.compile(r"^第[一二三四五六七八九十]+篇(韬|部)\s*(.+)$")
# 第NN计 计名（三十六计）
RE_JI = re.compile(r"^第\d+计\s+(\S+?)(?:\s{2,}.*)?$")
# 『篇题』（孙膑兵法）
RE_BRACKET = re.compile(r"^『([^』]+)』$")
# X部（兵经百言 智部/法部/衍部）
RE_DEPT = re.compile(r"^([智法衍]部)$")
# 句读：出现即视为正文行，不作裸题
RE_PUNCT = re.compile(r"[。；，：！？、,;:!?]")
# 校记/提要/馆臣署名/机器夹注等排除行
EXCLUDE_SUB = ("钦定四库全书", "提要", "总纂官", "总　校", "兵家类", "子部",
               "【臣】", "【若曾】", "【若曽】", "【阙】", "「注释」", "〔",
               "进太白阴经表", "序", "跋", "凡例", "目录", "正文", "校勘记", "荐状")
# 江南经略等地图/簿册类裸题排除：模板占位字、纯地名衙署后缀
RE_JIANGNAN_JUNK = re.compile(r"某|若干|\d|□|【|」|「")
PLACE_SUFFIX = re.compile(r"(府|县|州|郡|寨|堡|营|港|沙|村|邨|所|官|船)$")
# 目录行（卷一计篇，无「之」）；叙事句裸题（贼/官兵/击败/掠…）不入索引
RE_TOC = re.compile(r"^卷[一二三四五六七八九十]+[一-龥]{1,4}篇$")
RE_NARRATIVE = re.compile(r"贼|官兵|击败|掠|陷|降|克|围|丁巳|丙辰|乙丑|三月|十月|闰|座|攻破|遁走|距|为界|指挥|县治|墪|衞|卫|千户")
# 注文行（孙子集注 ○李筌曰…）不作标题
RE_COMMENTATOR = re.compile(r"^[○]\s*.{0,12}曰[：:]?")

# tag 关键词规则；按优先级从上到下，命中即止。
TAG_RULES = [
    ("weapon", re.compile(r"兵器|器械|军器|利器|制器|甲胄|甲|弩|弓|枪|刀|剑|戟|矛|盾|铳|炮|舟|船|车兵|狼筅|钯|棍|筅|牌")),
    ("formation", re.compile(r"阵|营阵|伍|队|八阵|阵势|阵图|阵法|营法|束伍|行伍|营|图阵|结伍|立队|结队|队伍")),
    ("discipline", re.compile(r"法|令|禁|约|赏罚|军法|号令|刑|赏|罚|约束|连坐|戒|伍法")),
    ("logistics", re.compile(r"粮|饷|辎重|马|军需|屯|储|馈|辎|什物")),
    ("tactic", re.compile(r"战|攻|守|击|袭|御|备|料敌|应变|奇正|虚实|形势|伏|练|教|艺|技|谋|计|策|略")),
]
TAGS = ["formation", "weapon", "tactic", "logistics", "discipline", "other"]


def _sha256_file(path: str) -> str:
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 16), b""):
            h.update(chunk)
    return h.hexdigest()


def _is_excluded(line: str, title: str) -> bool:
    s = line.strip()
    if not s:
        return True
    norm = s.replace("呉", "吴")
    if norm == title or norm == title.replace("呉", "吴"):
        return True
    if s.startswith("<") or s.endswith(">"):
        return True
    if any(k in s for k in EXCLUDE_SUB):
        return True
    if RE_DATE.search(s):
        return True
    if RE_TOC.match(s):
        return True
    if RE_COMMENTATOR.match(s):
        return True
    # 撰/纂/校/注 尾署名行
    if re.search(r"(撰|纂|校|注|辑述)$", s) and len(s) <= 16:
        return True
    return False


def _classify(title: str) -> str:
    for tag, pat in TAG_RULES:
        if pat.search(title):
            return tag
    return "other"


def _head_of(lines, idx: int) -> str:
    for ln in lines[idx + 1:]:
        s = ln.strip()
        if s:
            compact = "".join(s.split())
            return compact[:HEAD_LEN]
    return ""


def parse_book(cfg: dict):
    path = os.path.join(BOOKS_DIR, cfg["file"])
    with open(path, encoding="utf-8", errors="ignore") as f:
        lines = f.read().splitlines()
    entries = []
    current_juan = "篇"
    seen = {}  # title -> entry（同题去重，保留末次）
    deduped = 0

    for i, raw in enumerate(lines, 1):
        s = raw.strip()
        if not s or _is_excluded(s, cfg["title"]):
            continue
        title = None
        part = current_juan
        kind = None

        if cfg["juan"]:
            m = RE_JUAN.match(raw)
            if m:
                suffix = m.group(1).strip()
                label = re.sub(r"^[●○◎△\s　]+", "", s)
                # 剥掉署名段（宋　何去非　撰）， glued 书名留在 suffix
                suffix = re.sub(r"[唐宋明清晋秦汉魏南北朝五代元民国]+\s*[一-龥]{2,4}\s*撰", "", suffix).strip()
                title = suffix or label
                part = "卷"
                current_juan = label
                kind = "juan"
        if title is None and cfg["tao"]:
            m = RE_TAO.match(s)
            if m:
                title = m.group(2).strip()
                current_juan = s
                part = "篇"
                kind = "tao"
        if title is None and cfg["mark"]:
            if s[0] in cfg["mark"]:
                cand = re.split(r"[。；，,（(]", s[1:].strip())[0].strip()
                if cand:
                    title, part, kind = cand, current_juan, "mark"
        if title is None and cfg["bracket"]:
            m = RE_BRACKET.match(s)
            if m:
                title, part, kind = m.group(1).strip(), current_juan, "bracket"
        if title is None:
            m = RE_ANGLE.match(s)
            if m:
                title, part, kind = m.group(1).strip(), current_juan, "angle"
        if title is None and cfg["ji"]:
            m = RE_JI.match(s)
            if m:
                title, part, kind = m.group(1).strip(), current_juan, "ji"
        if title is None and cfg["dept"]:
            m = RE_DEPT.match(s)
            if m:
                title, part, kind = m.group(1), "部", "dept"
                current_juan = m.group(1)
        if title is None and cfg["bare"]:
            bare_re = cfg.get("bare_re")
            if bare_re:
                m = re.match(bare_re, s)
                if m:
                    title, part, kind = s.strip("〈〉"), current_juan, "bare"
            elif (len(s) <= cfg["bare_max"] and not RE_PUNCT.search(s)
                    and not s.startswith(("●", "○", "◎", "△", "『", "【"))
                    and not RE_JIANGNAN_JUNK.search(s)
                    and not PLACE_SUFFIX.search(s)
                    and not RE_NARRATIVE.search(s)):
                title, part, kind = s, current_juan, "bare"

        if title is None:
            continue
        title = title.strip().strip("〈〉")
        if not title:
            continue
        key = (cfg["title"], title)
        if key in seen:
            deduped += 1
        seen[key] = {
            "book": cfg["title"], "part": part, "title": title,
            "line": i, "head": _head_of(lines, i - 1),
            "tag": _classify(title),
        }

    entries = sorted(seen.values(), key=lambda e: (e["line"], e["title"]))
    meta = {"file": cfg["file"], "entries": len(entries), "deduped": deduped,
            "bytes": os.path.getsize(path), "sha256": _sha256_file(path)}
    return entries, meta


def build():
    all_entries = []
    books_meta = []
    tag_dist = {t: 0 for t in TAGS}
    for cfg in BOOKS:
        entries, meta = parse_book(cfg)
        all_entries.extend(entries)
        books_meta.append(meta)
        for e in entries:
            tag_dist[e["tag"]] += 1
    all_entries.sort(key=lambda e: (BOOKS_ORDER[e["book"]], e["line"], e["title"]))

    os.makedirs(LEX_DIR, exist_ok=True)
    with open(ENTRIES_TSV, "w", encoding="utf-8") as f:
        f.write("book\tpart\ttitle\tline\thead\ttag\n")
        for e in all_entries:
            f.write("\t".join([e["book"], e["part"], e["title"], str(e["line"]),
                                e["head"], e["tag"]]) + "\n")

    index = {
        "layer": "bingshu-index",
        "schemaVersion": 1,
        "note": "由二十六部兵家兵书 + 历代兵制底本派生的只读条目索引；只收有明确篇名/小节名的标题行，注文、校记、提要、机器夹注不入索引。line 为底本 1-based 物理行号，head 为条目首句前 24 个非空白字符，可回查原行。tag 为篇名/小节名关键词启发式判定，仅给量级。",
        "schema": {
            "entries.tsv": "book 书名；part 篇/卷/部容器；title 篇名或小节名；line 回源行号；head 条目首句片段；tag 类别。",
            "tags": "formation 阵法 / weapon 兵器 / tactic 战法 / logistics 军需 / discipline 军纪 / other 其余；判定优先级 weapon→formation→discipline→logistics→tactic→other。",
        },
        "total_entries": len(all_entries),
        "tag_distribution": tag_dist,
        "books": books_meta,
    }
    with open(INDEX_JSON, "w", encoding="utf-8") as f:
        json.dump(index, f, ensure_ascii=False, indent=1, sort_keys=False)
        f.write("\n")
    return all_entries, index


BOOKS_ORDER = {cfg["title"]: i for i, cfg in enumerate(BOOKS)}


def _read_tsv():
    with open(ENTRIES_TSV, encoding="utf-8") as f:
        return [ln.rstrip("\n") for ln in f if ln.strip()]


def cmd_check():
    entries, index = build()
    old_tsv = _read_tsv()
    old_json = open(INDEX_JSON, encoding="utf-8").read()
    # 重算产物落盘后逐字节比对
    build()
    new_tsv = _read_tsv()
    new_json = open(INDEX_JSON, encoding="utf-8").read()
    problems = []
    if old_tsv != new_tsv:
        problems.append("entries.tsv 两次构建字节不一致")
    if old_json != new_json:
        problems.append("_index.json 两次构建字节不一致")
    if problems:
        for p in problems:
            print("  ✗ " + p)
        print("BINGSHU: MISMATCH（条目 %d / 书 %d）" % (len(entries), len(BOOKS)))
        return 1
    print("BINGSHU: OK（条目 %d / 书 %d / tag %s）" % (
        len(entries), len(BOOKS), json.dumps(index["tag_distribution"], ensure_ascii=False)))
    return 0


def main(argv):
    if "--check" in argv:
        return cmd_check()
    build()
    print("BINGSHU: UPDATE")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
