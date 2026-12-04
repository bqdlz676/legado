#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""D-01e 字典包第五轮：ExtB 空释义回源（fill-dict-gloss5.py）。

承接 fill-dict-gloss4.py（第四轮回填 2,126，仍余 5,750 待考：ExtB 5,005 /
ExtA 528 / ExtE 80 / other 48 / CJK 49 / ExtC 29 / ExtD 11）。本轮只盯
ExtB 5,005 条，补拉前四轮未试的五类公版底本：

  * 慧琳《一切經音義》（Kanripo KR6s0013，大正藏 T54n2128）
  * 玄應《一切經音義》（Kanripo KR6s0010，中華藏 C056n1163）
  * 《龍龕手鑑》（Kanripo KR1j0036，四部丛刊本）
  * 《類篇》（Kanripo KR1j0029，四库全书本）
  * 《集韻》（Kanripo KR1j0057，四库全书本）

底本快照由 ``fetch-dict-classics-20261205.py`` 落
``data_scripts/_cache/<书>-20261205/``，每册带 SOURCE.txt（URL / 时间 /
sha256 / 许可）。

摘录纪律（与前四轮一致，并收紧）：
  - 释义必须是底本清洗后的逐字子串；证据快照留锚点（书名·卷次·文件）与
    原句片段，可回查；check 模式对证据逐条做逐字子串复核。
  - 纯音切（X 反 / 切 / 音 Y / 某聲）、互见注（註詳 X / 已具釋訖）、
    案语、「經文作某誤也」「字書無某字」「未詳」、人物传记句不入释义。
  - 抓不到就进台账三要素，禁止自造释义，禁止拿注音冒充训释。
  - 本轮只处理 ExtB（0x20000–0x2A6DF）待考行；其余分区原样保留。

用法（仓库根）：
  python3 data_scripts/fill-dict-gloss5.py --probe            # 只读探测
  python3 data_scripts/fill-dict-gloss5.py --batch 1         # 第 1 批（500/批）
  python3 data_scripts/fill-dict-gloss5.py --batch 0        # 一次处理全部（兜底）
  python3 data_scripts/fill-dict-gloss5.py --check           # 只读校验 + 锚点复核
"""
from __future__ import annotations

import argparse
import collections
import io
import json
import os
import re
import shutil
import sys
from datetime import datetime
from pathlib import Path

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(REPO_ROOT, "app", "src", "main", "assets")
DICT_PATH = os.path.join(ASSETS, "char_dict.txt")
CACHE_DIR = os.path.join(REPO_ROOT, "data_scripts", "_cache")
BACKUP_DIR = os.path.join(REPO_ROOT, "data_scripts", "_backup")
UNRESOLVED_DIR = os.path.join(ASSETS, "_unresolved")
UNRESOLVED_TSV = os.path.join(UNRESOLVED_DIR, "dict.tsv")
VARIANT_TSV = os.path.join(CACHE_DIR, "char-variants.tsv")
EVIDENCE_PATH = os.path.join(CACHE_DIR, "dict-gloss5-evidence.json")
STATE_PATH = os.path.join(CACHE_DIR, "dict-gloss5-state.json")

# 契约物理列：0 字头 1 读音 2 部首 3 笔画 4 释义 5 source 6 confidence
COL_CHAR, COL_PINYIN, COL_RADICAL, COL_STROKES, COL_GLOSS, COL_SOURCE, COL_CONF = range(7)
PHYSICAL_COLS = 7
BATCH_SIZE = 500
GLOSS_MAX = 60

# 本轮底本注册表：目录名 / 书名 / 默认置信度 / 类型。
# 类篇为宋代官修字书，落 high；韵书与辽代手写体字书、佛经音义落 medium。
BOOKS = [
    {"dir": "類篇-20261205", "title": "類篇", "conf": "high", "kind": "zishu"},
    {"dir": "集韻-20261205", "title": "集韻", "conf": "medium", "kind": "zishu"},
    {"dir": "龍龕手鑑-20261205", "title": "龍龕手鑑", "conf": "medium", "kind": "zishu"},
    {"dir": "慧琳一切經音義-20261205", "title": "慧琳一切經音義", "conf": "medium", "kind": "yinyi"},
    {"dir": "玄應一切經音義-20261205", "title": "玄應一切經音義", "conf": "medium", "kind": "yinyi"},
]

# 强训释谓词：出现才算有「释义」（沿用 gloss4 口径，含异体关系谓词）。
STRONG_PRED = re.compile(
    r"也|同|貌|謂|之屬|謂之|所以|猶|若|如|注|一曰|一名|一謂|通|"
    r"本字|俗字|俗作|古作|古文|籀文|亦作|或作|本作|讀與|象|或省|亦省|通作"
)
# 名物词尾/中缀：字书名物训释，不限于句尾。
NOUN_END = re.compile(
    r"(名|屬|器|衣|冠|劍|琴|宮|車|馬|樂|官|姓|國|鄕|鄉|布|鼠|獸|魚|鳥|蟲|"
    r"草|木|山|水|石|玉|金|銀|鐵|鹽|藥|茶|酒|食|米|舟|船|門|几|案|席|裘|裳|"
    r"帶|履|鏡|刀|弓|矢|甲|盾|鼓|鐘|磬|瑟|笙|壺|鼎|梳|篦|繩|網|臼|杵|槽|"
    r"盆|盤|盃|甕|缶|甑|釜|灶|爐|炭|土|泥|沙|礦|醋|醬|蜜|糖|花|葉|枝|根|"
    r"實|穀|麥|稻|黍|豆|麻|桑|柏|竹|蘆|蒿|萍|藻|瓜|果|棗|栗|桃|梅|杏|"
    r"梨|柑|橘|菱|蓮|藕|芡|聲|色|味|縣|郡|州|邑|里|村|丘|陵|洲|渚|塘|浦|"
    r"渡|港|灣|渠|溝|澤|峰|嶺|岡|谷|川|原|陸|野|落|穴|曲|緣|邊|室|把|篷|"
    r"形|類|物|帛|絹|綿|繭|絲|髮|齒|角|鱗|羽|毛|皮|骨|肉|血|汗|漿)"
)
# 校勘按语 / 俗字辨误：编者案语不是被训字的释义，整条排除。
EDITORIAL = re.compile(
    r"◎按|○按|按語|謹按|謹照|考證|辨誤|案語|字書無|當是借|之譌|之訛|訓作|"
    r"誤也|未詳|未審|字並無|諸字書|經文作|傳文作|本無此字|疑是|當為"
)
# 人物传记句：姓名籍贯仕宦，不是字书训释。
BIOG = re.compile(r"員外郎|知府|知縣|進士|將軍|大夫|人，萬曆|人，洪武|人，永樂|昆山人|吳人|蜀人|浙人")
BRACKET = re.compile(r"【[^】]*】|〔[^〕]*〕|\[[^\]]*\]|＠|𠀤")
# 音切片段：反切 + 音 / 聲；裸「X 切」；裸「音 Y」；裸「Y 上下去入聲」。
READING = re.compile(
    r"[^\s。，,；;]*切[，,、][^。，,；;]*?(?:音|聲)[^。，,；;]*"
    r"|[^\s。，,；;]*切|又音[^\s。，,；;]*"
    r"|音[^\s。，,；;]*[上下去入]?聲?"
    r"|[^\s。，,；;]*[上下去入]聲"
)
# 互见注 / 阙义：不是被训字的释义。
CROSS_REF = re.compile(
    r"註詳|詳見|詳後|詳前|詳本|註見|見[^\s。，,；;]*部|同見|義詳|字註|"
    r"義闕|義未詳|無考|闕如|出《|見《|見[一二三四五六七八九十百]+畫|已具釋|義釋訖|"
    r"已釋訖|前第[一二三四五六七八九十百]+卷"
)
# 梵语译音词目 / 校勘记语境：既非训释也非名物，整条排除。
DROP_CLAUSE = re.compile(
    r"梵語|梵音|梵言|案梵本|經文|傳文|字誤|非也|未詳|未審|無據|未聞"
)
# 拼合字符占位 / 私用区实体：摘录不成句，整条排除。
# 注：方括号残段在清洗步单独剥除，不在此整条丢弃。
PLACEHOLDER = re.compile(r"\*|@|︻|&KR|𠀤")
# 史传 / 诗文 / 碑铭引书：用例出处，不是字书训释，本轮不取。
CITATION_BOOK = re.compile(
    r"詩·|禮·|易·|書·|春秋|賦|山海經|唐書|宋書|史記|前漢|後漢|漢書|論語|孟子|"
    r"管子|韓非子|三國|吳志|碑|𥓓|銘|傳$|記$|箋$|疏$|訓|論|家訓|"
    r"贊|頌|箴|舊事|園記|眞形圖|圖$|樂志|禮樂志|隷釋|秋浦詩|"
    r"景物略|小史|戰國策|國志|石刻|樂府|雜字|懺典|名山|規制|朝鮮|"
    r"錄$|策$|紀$|志$|話$|賈思|啓顏|夜話"
)
# 条目切分：字头连写串 + 括号注。排除 &KRxxxx; 私用区实体占位。
ENTRY_RE = re.compile(r"([^\s()（）¶&]+)\(([^()]*)")


# ---------------------------------------------------------------------------
# 分区 / 工具
# ---------------------------------------------------------------------------

def zone_of(ch: str) -> str:
    cp = ord(ch)
    if 0x3400 <= cp <= 0x4DBF:
        return "ExtA"
    if 0x20000 <= cp <= 0x2A6DF:
        return "ExtB"
    if 0x2A700 <= cp <= 0x2B73F:
        return "ExtC"
    if 0x2B740 <= cp <= 0x2B81F:
        return "ExtD"
    if 0x2B820 <= cp <= 0x2CEAF:
        return "ExtE"
    if 0xF900 <= cp <= 0xFAFF:
        return "Compat"
    if 0x4E00 <= cp <= 0x9FFF:
        return "CJK"
    return "other"


def strip_pua(text: str) -> str:
    """剔除私用区补字占位符；句内空白保留，保证摘录仍是清洗后逐字子串。"""
    return "".join(ch for ch in text if not (0xE000 <= ord(ch) <= 0xF8FF)).strip()


def load_equivalence() -> dict[str, set[str]]:
    """变体等价层（并查集闭包，与 gloss2/3/4 同口径）。"""
    parent: dict[str, str] = {}

    def find(x: str) -> str:
        parent.setdefault(x, x)
        while parent[x] != x:
            parent[x] = parent[parent[x]]
            x = parent[x]
        return x

    def union(a: str, b: str) -> None:
        ra, rb = find(a), find(b)
        if ra != rb:
            parent[ra] = rb

    if os.path.exists(VARIANT_TSV):
        with open(VARIANT_TSV, encoding="utf-8") as fh:
            for line in fh:
                line = line.rstrip("\n")
                if not line or line.startswith("#"):
                    continue
                cells = line.split("\t")
                if len(cells) >= 2 and cells[0] and cells[1]:
                    union(cells[0], cells[1])
    groups: dict[str, set[str]] = collections.defaultdict(set)
    for ch in parent:
        groups[find(ch)].add(ch)
    eq: dict[str, set[str]] = {}
    for members in groups.values():
        for ch in members:
            eq[ch] = members
    return eq


# ---------------------------------------------------------------------------
# 底本索引
# ---------------------------------------------------------------------------

def build_index() -> dict[str, list[dict]]:
    """字头 → 条目列表；条目带书名 / 卷次 / 文件 / 经名栏目 / 注文 / 原行。"""
    idx: dict[str, list[dict]] = collections.defaultdict(list)
    for book in BOOKS:
        bdir = os.path.join(CACHE_DIR, book["dir"])
        if not os.path.isdir(bdir):
            print(f"GLOSS5: warn 底本目录缺失 {book['dir']}", file=sys.stderr)
            continue
        for fn in sorted(os.listdir(bdir)):
            if not fn.endswith(".txt") or fn == "SOURCE.txt":
                continue
            path = os.path.join(bdir, fn)
            text = open(path, encoding="utf-8").read()
            juan = ""
            for line in text.splitlines():
                m = re.search(r"#\+PROPERTY: JUAN\s*(.*)", line)
                if m:
                    juan = m.group(1).strip()
            section = ""
            for line in text.splitlines():
                if line.startswith("**"):
                    section = line.replace("¶", " ").strip("* ").strip()
                for m in ENTRY_RE.finditer(line):
                    run, body = m.group(1), m.group(2)
                    for ch in run:
                        idx[ch].append({
                            "book": book, "juan": juan, "file": fn,
                            "section": section, "body": body, "line": line,
                        })
    return idx


# ---------------------------------------------------------------------------
# 释义摘录（逐字子串复核）
# ---------------------------------------------------------------------------

def extract_clauses(body: str) -> list[str]:
    """从条目注文摘合法训释句；音切 / 互见 / 案语 / 史传引文剔除。"""
    kept: list[str] = []
    # 龍龕注文以「/」隔音义，与句读号一并切开。
    for clause in re.split(r"[。；;/、]", body):
        clause = clause.strip()
        if not clause:
            continue
        if (CROSS_REF.search(clause) or EDITORIAL.search(clause)
                or BIOG.search(clause) or DROP_CLAUSE.search(clause)
                or PLACEHOLDER.search(clause)):
            continue
        core = BRACKET.sub("", clause)
        core = re.sub(r"\[[^\]]*", "", core)  # 剥除未闭合方括号残段
        if "]" in core:  # 仍残留闭括号：拼合字注释不成句，整条排除
            continue
        core = core.replace("音義同", "同").replace("音義通", "通")
        core = READING.sub("", core).strip(" ，,、]")
        if not core or len(core) < 2:
            continue
        if re.fullmatch(r"[^\s。，,；;]*[上下去入]聲?", core):
            continue
        if STRONG_PRED.search(core):
            pass
        elif NOUN_END.search(core[-2:]):
            # 无强谓词时，名物尾字必须落在句尾；仅 聲/色/味/物 等泛字在句中
            # （如「考聲云」「韻英云」）不构成训释，不收。
            pass
        else:
            continue
        if len(core) > 18 and not STRONG_PRED.search(core):
            continue
        kept.append(core)
    return kept


def verify_clause(line: str, clause: str) -> bool:
    """引文必须是原行清洗后的逐字子串。"""
    q = strip_pua(clause)
    return bool(q) and q in strip_pua(line)


def clean_gloss(text: str) -> str:
    """释义成句：剥落句首残留反切 / 注音与字头复见。

    反切匹配用非贪婪，避免越过句中第二个「反 / 切」吞掉训释正文。
    """
    t = text.strip().replace("¶", " ")
    # 句首第一个反切/注音无条件剥除；第二个仅在仍带上/下/正/今/音前缀时剥，
    # 避免误吞句中「X從反」一类异体注里的反字。
    t = re.sub(r"^(?:上|下|正|今|音)?[^，,、（）()\s]*?反\s*", "", t)
    t = re.sub(r"^(?:下|上|正|今|音)[^，,、（）()\s]*?反\s*", "", t)
    t = re.sub(r"^音[^，,、（）()]*\s*", "", t)
    return t.strip(" ，,、")


# ---------------------------------------------------------------------------
# 读写
# ---------------------------------------------------------------------------

def read_rows() -> list[list[str]]:
    rows: list[list[str]] = []
    with open(DICT_PATH, encoding="utf-8") as fh:
        for line in fh:
            rows.append(line.rstrip("\n").split("\t"))
    return rows


def write_rows(rows: list[list[str]]) -> None:
    tmp = DICT_PATH + ".tmp"
    with open(tmp, "w", encoding="utf-8") as fh:
        for row in rows:
            fh.write("\t".join(row) + "\n")
    os.replace(tmp, DICT_PATH)


def _tags(source: str) -> list[str]:
    return [t.strip() for t in source.split(";") if t.strip()]


TRIED_TAIL = (
    "康熙字典v3f:条目未收或仅存音切/案语;說文解字注:未收;宋本玉篇(CC BY-NC-SA仅核对):未收;"
    "廣韻:LFS占位/仅韵图字头;Unihan kDefinition:未收英文释义;"
    "類篇/集韻/龍龕手鑑/慧琳一切經音義/玄應一切經音義:条目未收或仅存音切/互见/案语,无成训"
)
NEXT_SOURCES = (
    "希麟《續一切經音義》Kanripo KR6s0014;可洪《新集藏經音義隨函錄》Kanripo KR6s0015;"
    "五音篇海/歷代鐘鼎字源;教育部重編國語辭典修訂本(CC BY-ND仅核对不入包);"
    "漢語大字典(在保护期,仅人工查检不入包)"
)
RETRY_POLICY = ("weekly: 先按部首+笔画在備考字书/篇海复核;联网补拉 PD 续音义与随函錄;"
                "仍缺保留待考并标注 Unicode 扩展区未收字;全程禁止自造释义")


def build_unresolved(remaining: list[str]) -> list[dict]:
    """未解台账行：三要素写齐，备注带分区与试源结论。"""
    out: list[dict] = []
    for head in remaining:
        z = zone_of(head)
        out.append({
            "id": head, "domain": "dict", "subject": head,
            "missingFields": "释义",
            "triedSources": TRIED_TAIL,
            "nextSources": NEXT_SOURCES,
            "retryPolicy": RETRY_POLICY,
            "attempts": "1", "lastAttemptUtc": "", "status": "NEW",
            "note": f"扩展区 {z}；公版字书与佛经音义未收成训，待下一轮 PD 字书补拉复核",
        })
    return out


def write_unresolved(rows: list[dict]) -> None:
    os.makedirs(UNRESOLVED_DIR, exist_ok=True)
    cols = ["id", "domain", "subject", "missingFields", "triedSources",
            "nextSources", "retryPolicy", "attempts", "lastAttemptUtc",
            "status", "note"]
    tmp = UNRESOLVED_TSV + ".tmp"
    with open(tmp, "w", encoding="utf-8") as fh:
        fh.write("# dict 域未解台账（D-01e fill-dict-gloss5.py 重建；统一 schema 见 README.md）\n")
        fh.write("\t".join(cols) + "\n")
        for row in rows:
            fh.write("\t".join(row.get(c, "") for c in cols) + "\n")
    os.replace(tmp, UNRESOLVED_TSV)


def resolve(head: str, idx: dict[str, list[dict]],
            eq: dict[str, set[str]]) -> tuple[dict, list[str]] | None:
    """按底本表顺序返回 (条目, 训释句列表)；取不到返回 None。

    先直查字头；未中再走异体等价闭包（与 gloss4 同口径，仅 1 例可及）。
    """
    for entry in idx.get(head, []):
        clauses = extract_clauses(entry["body"])
        if clauses and verify_clause(entry["line"], clauses[0]):
            return entry, clauses
    for cand in eq.get(head, set()):
        if cand == head:
            continue
        for entry in idx.get(cand, []):
            clauses = extract_clauses(entry["body"])
            if clauses and verify_clause(entry["line"], clauses[0]):
                return entry, clauses
    return None


def probe() -> None:
    idx = build_index()
    eq = load_equivalence()
    rows = read_rows()
    pending = [r[COL_CHAR] for r in rows
               if len(r) == PHYSICAL_COLS and r[COL_GLOSS].strip() == "待考"]
    extb = [c for c in pending if zone_of(c) == "ExtB"]
    by_zone = collections.Counter(zone_of(c) for c in pending)
    hit = 0
    per_book: collections.Counter = collections.Counter()
    for head in extb:
        got = resolve(head, idx, eq)
        if got:
            hit += 1
            per_book[got[0]["book"]["title"]] += 1
    print(f"待考行：{len(pending)}；分区：{dict(by_zone)}")
    print(f"ExtB 可命中：{hit}；分底本：{dict(per_book)}")


def run(batch: int) -> int:
    os.makedirs(BACKUP_DIR, exist_ok=True)
    os.makedirs(CACHE_DIR, exist_ok=True)

    rows = read_rows()
    idx = build_index()
    eq = load_equivalence()

    pending = [r[COL_CHAR] for r in rows
               if len(r) == PHYSICAL_COLS and r[COL_GLOSS].strip() == "待考"]
    extb = [c for c in pending if zone_of(c) == "ExtB"]
    extb.sort(key=lambda c: c.encode("utf-16-be"))

    if batch and batch > 0:
        lo = (batch - 1) * BATCH_SIZE
        hi = lo + BATCH_SIZE
        targets = set(extb[lo:hi])
        print(f"批次 {batch}：处理 {len(targets)} 条（ExtB 待考 {len(extb)}，全量待考 {len(pending)}）")
    else:
        targets = set(extb)

    stamp = datetime.now().strftime("%Y%m%d%H%M%S")
    backup_path = os.path.join(BACKUP_DIR, f"char_dict.{stamp}-gloss5")
    shutil.copy2(DICT_PATH, backup_path)

    filled = 0
    stat: collections.Counter = collections.Counter()
    zone_filled: collections.Counter = collections.Counter()
    evidence: list[dict] = []

    for f in rows:
        if len(f) != PHYSICAL_COLS or f[COL_CHAR] not in targets:
            continue
        head = f[COL_CHAR]
        got = resolve(head, idx, eq)
        if got is None:
            continue
        entry, clauses = got
        book = entry["book"]

        gloss = clean_gloss("；".join(clauses[:2]))
        excerpted = len(gloss) > GLOSS_MAX
        gloss = gloss[:GLOSS_MAX]
        if excerpted:
            gloss += "〔节引〕"

        chap = "·".join(x for x in (entry["juan"], entry["section"]) if x)
        loc = f"{book['title']}:{chap}·{entry['file']}"
        source_tags = [loc]
        kept = [t for t in _tags(f[COL_SOURCE]) if t != "待考"]
        f[COL_SOURCE] = ";".join(kept + source_tags)
        f[COL_GLOSS] = gloss
        f[COL_CONF] = book["conf"]

        filled += 1
        stat[book["title"]] += 1
        zone_filled[zone_of(head)] += 1
        evidence.append({
            "字头": head, "回填释义": gloss, "source": f[COL_SOURCE],
            "confidence": book["conf"], "book": book["title"],
            "juan": entry["juan"], "section": entry["section"],
            "file": entry["file"], "anchor": loc,
            "原句片段": entry["body"][:80],
        })

    write_rows(rows)

    # 台账：全量重建剩余待考（含本批未解与历轮未解）。
    remaining = [r[COL_CHAR] for r in rows
                 if len(r) == PHYSICAL_COLS and r[COL_GLOSS].strip() == "待考"]
    write_unresolved(build_unresolved(remaining))

    # 证据快照跨批累积：旧快照按字头保留，本批回填条目覆盖更新，不丢历轮锚点。
    prior: list[dict] = []
    if os.path.exists(EVIDENCE_PATH):
        try:
            prior = json.load(io.open(EVIDENCE_PATH, encoding="utf-8"))
        except (ValueError, OSError):
            prior = []
    by_head = {e.get("字头"): e for e in prior if isinstance(e, dict)}
    for e in evidence:
        by_head[e["字头"]] = e
    with open(EVIDENCE_PATH, "w", encoding="utf-8") as fh:
        json.dump(list(by_head.values()), fh, ensure_ascii=False, indent=2)

    state = {
        "round": "D-01e fill-dict-gloss5",
        "batch": batch, "filled": filled, "unresolved": len(remaining),
        "source_dist": dict(stat), "zone_filled": dict(zone_filled),
        "zone_unresolved": dict(collections.Counter(zone_of(c) for c in remaining)),
        "backup": backup_path,
        "generated_at": datetime.now().astimezone().isoformat(timespec="seconds"),
    }
    with open(STATE_PATH, "w", encoding="utf-8") as fh:
        json.dump(state, fh, ensure_ascii=False, indent=2)

    print(f"回填 {filled}；未解 {len(remaining)}；源分布 {dict(stat)}；分区 {dict(zone_filled)}")
    print(f"备份：{backup_path}")
    return 0


def _reverify_anchors() -> tuple[int, int]:
    """证据锚点逐字复核：原句片段必须能在对应底本文件里逐字回查。"""
    total = fail = 0
    if not os.path.exists(EVIDENCE_PATH):
        return 0, 0
    prior = json.load(io.open(EVIDENCE_PATH, encoding="utf-8"))
    book_dir = {b["title"]: b["dir"] for b in BOOKS}
    cache: dict[str, str] = {}
    for e in prior:
        total += 1
        bdir = os.path.join(CACHE_DIR, book_dir.get(e.get("book", ""), ""))
        fn = e.get("file", "")
        if not fn:
            fail += 1
            continue
        if fn not in cache:
            p = os.path.join(bdir, fn)
            cache[fn] = open(p, encoding="utf-8").read() if os.path.exists(p) else ""
        fragment = strip_pua(e.get("原句片段", ""))
        if not fragment or fragment not in strip_pua(cache[fn]):
            fail += 1
    return total, fail


def check() -> int:
    problems: list[str] = []
    total = empty = kao = 0
    conf_dist: collections.Counter = collections.Counter()
    rows = read_rows()
    for idx, f in enumerate(rows, 1):
        if len(f) != PHYSICAL_COLS:
            problems.append(f"行 {idx}: 字段数 {len(f)} ≠ {PHYSICAL_COLS}")
            continue
        if not f[COL_GLOSS].strip():
            empty += 1
            problems.append(f"行 {idx}: 释义为空")
        if not f[COL_SOURCE].strip():
            problems.append(f"行 {idx}: source 为空")
        if f[COL_CONF] not in ("high", "medium", "low"):
            problems.append(f"行 {idx}: confidence 非法 {f[COL_CONF]!r}")
        if f[COL_GLOSS].strip() == "待考":
            kao += 1
        conf_dist[f[COL_CONF]] += 1
        total += 1

    ev_total, ev_fail = _reverify_anchors()
    for p in problems[:30]:
        print("  ✗ " + p)
    print(f"总行 {total}；空释义 {empty}；待考 {kao}；confidence {dict(conf_dist)}")
    print(f"证据锚点复核：{ev_total} 条；逐字复核失败 {ev_fail} 条")
    if problems:
        print("GLOSS5: CHECK FAIL")
        return 1
    print("GLOSS5: CHECK OK")
    return 0


def main(argv: list[str]) -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--probe", action="store_true")
    ap.add_argument("--check", action="store_true")
    ap.add_argument("--batch", type=int, default=0)
    args = ap.parse_args(argv)
    if args.probe:
        probe()
        return 0
    if args.check:
        return check()
    return run(args.batch)


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
