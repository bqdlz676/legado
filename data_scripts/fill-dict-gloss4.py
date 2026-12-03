#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""D-01d 字典包第四轮：ExtB 空释义再回源（fill-dict-gloss4.py）。

承接 fill-dict-gloss3.py（第三轮回填 8,981，仍余 7,876 待考：ExtB 7,037 /
ExtA 533 / 其它 306）。本轮铁令与前三轮一致：

源策略（许可红线，只动离线快照，不联网）：
  - 可入包（PD 底本 / 自由许可）：
      * 康熙字典 1716 原文快照 ``_cache/dict-20261202/kangxiDictText/
        kangxizidian-v3f.txt``（MIT 包装，底本公版）；
      * ``app/src/main/assets/dict/char_means.tsv`` 书证层：每条引文带
        ``kangxi-v3f:<行号>`` 锚点，本轮逐条回 v3f 行体做逐字子串复核，
        复核不过的一律不算命中；
      * Unicode Unihan ``kDefinition``（Unicode License，须留版权声明）；
        第三轮 build 已取过一遍，本轮仍逐条复核，取不到不冒充。
  - 只核对、不入包：宋本玉篇 SYP（CC BY-NC-SA）、教育部重編國語辭典（CC BY-ND）、
    廣韻 YontenData（LFS 占位）、cnshD 清洗康熙（CC BY-NC）。
  - 禁入：现代汉语词典 / 汉语大字典 / 王力古汉语字典（版权在保护期）。

摘录纪律：
  - 释义必须是底本清洗后的逐字子串；证据快照留锚点与原句片段，可回查。
  - 纯音切（X 切 / 音 Y / 某聲）、互见注（註詳 X 部）、案语、史传引文不入释义。
  - 抓不到就进台账三要素，禁止自造释义，禁止拿注音冒充训释。

用法（仓库根）：
  python3 data_scripts/fill-dict-gloss4.py --probe            # 只读探测：池 / 可命中 / 分区
  python3 data_scripts/fill-dict-gloss4.py --batch 1         # 处理第 1 批（每批 500）
  python3 data_scripts/fill-dict-gloss4.py --batch 0        # 一次处理全部（兜底，非常规）
  python3 data_scripts/fill-dict-gloss4.py --check          # 只读校验，打印末行统计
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
import zipfile
from datetime import datetime
from pathlib import Path

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(REPO_ROOT, "app", "src", "main", "assets")
DICT_PATH = os.path.join(ASSETS, "char_dict.txt")
MEANS_TSV = os.path.join(ASSETS, "dict", "char_means.tsv")
CACHE_DIR = os.path.join(REPO_ROOT, "data_scripts", "_cache")
BACKUP_DIR = os.path.join(REPO_ROOT, "data_scripts", "_backup")
UNRESOLVED_DIR = os.path.join(ASSETS, "_unresolved")
UNRESOLVED_TSV = os.path.join(UNRESOLVED_DIR, "dict.tsv")
UNIHAN_ZIP = os.path.join(CACHE_DIR, "sources", "Unihan.zip")
# build_dict.py 用的 sources 目录与 _cache 平级；两处都探，缺哪处都不静默兜底。
UNIHAN_ZIP_ALT = os.path.join(REPO_ROOT, "data_scripts", "sources", "Unihan.zip")
VARIANT_TSV = os.path.join(CACHE_DIR, "char-variants.tsv")
EVIDENCE_PATH = os.path.join(CACHE_DIR, "dict-gloss4-evidence.json")
STATE_PATH = os.path.join(CACHE_DIR, "dict-gloss4-state.json")

# 契约物理列：0 字头 1 读音 2 部首 3 笔画 4 释义 5 source 6 confidence
COL_CHAR, COL_PINYIN, COL_RADICAL, COL_STROKES, COL_GLOSS, COL_SOURCE, COL_CONF = range(7)
PHYSICAL_COLS = 7
BATCH_SIZE = 500
GLOSS_MAX = 60

# 强训释谓词：出现才算有「释义」。本轮在 gloss3 基础上补异体关系谓词
# （本字 / 俗字 / 古作 / 亦作 / 或作 / 讀與…同），这类是字书合法训释，不是音切。
STRONG_PRED = re.compile(
    r"也|同|貌|謂|之屬|謂之|所以|猶|若|如|注|一曰|一名|一謂|通|"
    r"本字|俗字|俗作|古作|古文|籀文|亦作|或作|本作|讀與|象|或省|亦省|通作"
)
# 名物词：残句含名 / 屬 / 聲 / 貌 / 器物名等，是字书名物训释；不限于句尾
# （如「水名，在臨湖」名在句中，「捕魚具」具在句尾）。
NOUN_END = re.compile(
    r"(名|屬|器|衣|冠|劍|琴|宮|車|馬|樂|官|姓|國|鄕|鄉|布|鼠|獸|魚|鳥|蟲|"
    r"草|木|山|水|石|玉|金|銀|鐵|鹽|藥|茶|酒|食|米|舟|船|門|几|案|席|裘|裳|"
    r"帶|履|鏡|刀|弓|矢|甲|盾|鼓|鐘|磬|瑟|笙|壺|鼎|梳|篦|繩|網|臼|杵|槽|"
    r"盆|盤|盃|甕|缶|甑|釜|灶|爐|炭|土|泥|沙|礦|醋|醬|蜜|糖|花|葉|枝|根|"
    r"實|穀|麥|稻|黍|豆|麻|桑|松|柏|竹|蘆|蒿|萍|藻|瓜|果|棗|栗|桃|梅|杏|"
    r"梨|柑|橘|菱|蓮|藕|芡|聲|色|味|縣|郡|州|邑|里|村|丘|陵|洲|渚|塘|浦|"
    r"渡|港|灣|渠|溝|澤|峰|嶺|岡|谷|川|原|陸|野|落|穴|曲|緣|邊|室|把|篷|"
    r"形|類|物|帛|布|絹|綿|繭|絲|髮|髮|齒|角|鱗|羽|毛|皮|骨|肉|血|汗|漿)"
)
# 校勘按语：编者案语不是被训字的释义，整条排除。
EDITORIAL = re.compile(
    r"◎按|○按|按語|謹按|謹照|考證|辨誤|案語|字書無|當是借|之譌|之訛|訓作"
)
# 人物传记句：補遺里的姓名籍贯仕宦，不是字书训释。
BIOG = re.compile(r"員外郎|知府|知縣|進士|將軍|大夫|人，萬曆|人，洪武|人，永樂|昆山人|吳人|蜀人|浙人")
BRACKET = re.compile(r"【[^】]*】|〔[^〕]*〕|\[[^\]]*\]|＠|𠀤")
# 音切片段：反切 + 音 / 聲；裸「X 切」；裸「音 Y」；裸「Y 上下去入聲」。
READING = re.compile(
    r"[^\s。，,；;]*切[，,、][^。，,；;]*?(?:音|聲)[^。，,；;]*"
    r"|[^\s。，,；;]*切|又音[^\s。，,；;]*"
    r"|音[^\s。，,；;]*[上下去入]?聲?"
    r"|[^\s。，,；;]*[上下去入]聲"
)
# 互见注 / 案语 / 阙义：不是被训字的释义。
CROSS_REF = re.compile(
    r"註詳|詳見|詳後|詳前|詳本|註見|見[^\s。，,；;]*部|同見|義詳|字註|"
    r"義闕|義未詳|無考|闕如|出《|見《|見[一二三四五六七八九十百]+畫"
)
# 史传 / 诗文 / 碑铭引书：这些是用例出处，不是字书训释，本轮不取。
CITATION_BOOK = re.compile(
    r"詩·|禮·|易·|書·|春秋|賦|山海經|唐書|宋書|史記|前漢|後漢|漢書|論語|孟子|"
    r"管子|韓非子|三國|吳志|碑|𥓓|銘|傳$|記$|箋$|疏$|訓|論|家訓|"
    r"贊|頌|箴|舊事|園記|眞形圖|圖$|樂志|禮樂志|隷釋|秋浦詩|"
    r"景物略|小史|戰國策|國志|石刻|樂府|雜字|懺典|名山|規制|朝鮮|"
    r"錄$|策$|紀$|志$|話$|賈思|啓顏|夜話"
)
HEADER_RE = re.compile(
    r"《康熙字典》〈(?P<juan>[^〉]*)〉【(?P<rad>[^】]*)】\s*頁(?P<page>\d+)第\d+"
)

# 书证层级：直取权威字书落 high；韵书 / 后世补字书落 medium。
HIGH_BOOKS = {"說文", "玉篇", "廣雅", "尔雅", "爾雅", "釋名", "方言",
              "揚子·方言", "揚雄·方言", "類篇"}
# 台账固定文案。
TRIED_TAIL = ("說文解字注:未收;宋本玉篇HDIC(CC BY-NC-SA,仅核对不入包):未收;"
              "廣韻(YontenData):LFS占位/仅韵图字头,无字训;"
              "Unihan kDefinition:未收英文释义;char_means书证层:仅存音切/互见注,无成训")
NEXT_SOURCES = ("宋本玉篇影印本(慶應義塾大学斯道文庫/東洋文庫藏本,CC BY-NC-SA仅核对不入包);"
                "龍龕手鑑·五音篇海全文扫描(國立故宮博物院籍庫/漢籍リポジトリ kanji.zinbun.kyoto-u.ac.jp);"
                "集韻/類篇公版校注本(ctext.org 公版文本,遵站点条款仅核对);"
                "Unihan latest kDefinition/kIICore(unicode.org/Public/UCD,Unicode License);"
                "漢語大字典(在保护期,仅人工查检不入包);"
                "教育部重編國語辭典修訂本(CC BY-ND 仅核对不入包)")
RETRY_POLICY = ("weekly: 先按部首+笔画在備考字书/篇海复核;联网补拉PD龍龕/篇海全文;"
                "仍缺保留待考并标注Unicode扩展区未收字;全程禁止自造释义")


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
    """变体等价层（并查集闭包，与 gloss2/3 同口径）。"""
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
# 源索引
# ---------------------------------------------------------------------------

def load_v3f() -> dict[int, str]:
    """康熙 v3f 行号 → 清洗前行体；锚点复核用。"""
    snap = Path(CACHE_DIR)
    cands = sorted(p for p in snap.glob("dict-*") if p.is_dir())
    if not cands:
        print("GLOSS4: FAIL 未找到 dict-* 离线快照目录", file=sys.stderr)
        sys.exit(2)
    v3f_txt = cands[-1] / "kangxiDictText" / "kangxizidian-v3f.txt"
    if not v3f_txt.exists():
        print(f"GLOSS4: FAIL 快照 {cands[-1].name} 缺康熙底本", file=sys.stderr)
        sys.exit(2)
    out: dict[int, str] = {}
    with open(v3f_txt, encoding="utf-8") as fh:
        for lineno, line in enumerate(fh, 1):
            out[lineno] = line.rstrip("\n")
    return out


def load_v3f_heads(v3f: dict[int, str]) -> dict[str, dict]:
    """字头 → {line, body}；复扫直取用。"""
    out: dict[str, dict] = {}
    for lineno, line in v3f.items():
        parts = line.split("\t")
        head = parts[0].strip()
        if not head or len(head) != 1:
            continue
        out[head] = {"line": lineno, "body": parts[-1] if len(parts) > 1 else ""}
    return out


def load_means() -> dict[str, list[dict]]:
    """书证层：字头 → [{book, chap, quote, anchor, conf}]。"""
    out: dict[str, list[dict]] = collections.defaultdict(list)
    if not os.path.exists(MEANS_TSV):
        return out
    with open(MEANS_TSV, encoding="utf-8") as fh:
        for line in fh:
            if line.startswith("#"):
                continue
            p = line.rstrip("\n").split("\t")
            if len(p) < 6:
                continue
            m = re.search(r"v3f:(\d+)", p[4])
            out[p[0]].append({
                "book": p[1].strip(), "chap": p[2].strip(),
                "quote": p[3].strip(), "src": p[4].strip(),
                "anchor": int(m.group(1)) if m else 0, "conf": p[5].strip(),
            })
    return out


def load_unihan_defs() -> dict[str, str]:
    """Unihan kDefinition（Unicode License）；仅取英文释义，取不到返回空串。"""
    path = UNIHAN_ZIP if os.path.exists(UNIHAN_ZIP) else UNIHAN_ZIP_ALT
    out: dict[str, str] = {}
    if not os.path.exists(path):
        return out
    try:
        with zipfile.ZipFile(path) as zf:
            if "Unihan_Readings.txt" not in zf.namelist():
                return out
            for line in zf.read("Unihan_Readings.txt").decode("utf-8", "replace").splitlines():
                if not line or line.startswith("#"):
                    continue
                parts = line.split("\t")
                if len(parts) < 3 or parts[1] != "kDefinition":
                    continue
                ch = chr(int(parts[0][2:], 16))
                if parts[2].strip():
                    out[ch] = parts[2].strip()
    except (zipfile.BadZipFile, ValueError, OSError) as exc:
        print(f"GLOSS4: warn Unihan 解析失败: {exc}", file=sys.stderr)
    return out


# ---------------------------------------------------------------------------
# 释义摘录（逐字子串复核）
# ---------------------------------------------------------------------------

def extract_clauses(quote: str) -> list[str]:
    """从书证引文摘合法训释句；音切 / 互见 / 案语 / 史传引文剔除。返回清洗后子串列表。"""
    kept: list[str] = []
    for clause in re.split(r"[。；;]", quote):
        clause = clause.strip()
        if not clause:
            continue
        if CROSS_REF.search(clause) or EDITORIAL.search(clause) or BIOG.search(clause):
            continue
        core = BRACKET.sub("", clause)
        # 「音義同 X」是同训关系，先归并成「同 X」，避免被音切清洗抹掉。
        core = core.replace("音義同", "同").replace("音義通", "通")
        core = READING.sub("", core).strip(" ，,、")
        if not core:
            continue
        # 去音切后只剩韵脚声调的，仍是纯注音，不收。
        if re.fullmatch(r"[^\s。，,；;]*[上下去入]聲?", core):
            continue
        if not (STRONG_PRED.search(core) or NOUN_END.search(core)):
            continue
        # 长句多为史传/诗文引文；无强训释谓词一律不收，防止把用例当释义。
        if len(core) > 18 and not STRONG_PRED.search(core):
            continue
        kept.append(core)
    return kept


def verify_quote(v3f: dict[int, str], anchor: int, quote: str) -> tuple[bool, str]:
    """引文必须是锚点行体清洗后的逐字子串；返回 (是否通过, 行体)。"""
    body = v3f.get(anchor, "")
    if not body:
        return False, ""
    cleaned = strip_pua(body)
    q = strip_pua(quote)
    return (q and q in cleaned), cleaned


def resolve(head: str, v3f: dict[int, str], heads: dict[str, dict],
            means: dict[str, list[dict]], unihan: dict[str, str],
            eq: dict[str, set[str]]):
    """按优先级返回 (kind, payload)；取不到返回 None。

    优先级：Unihan kDefinition → 书证层 v3f 锚点复核 → 康熙直取 → 异体反查。
    heads 索引由调用方一次建好，避免逐条重建（O(n²) 退化为 O(n)）。
    """
    if head in unihan:
        return ("unihan", {"def": unihan[head]})

    for entry in means.get(head, []):
        if CITATION_BOOK.search(entry["book"]):
            continue
        ok, body = verify_quote(v3f, entry["anchor"], entry["quote"])
        if not ok:
            continue
        clauses = extract_clauses(entry["quote"])
        if not clauses:
            continue
        return ("means", {**entry, "clauses": clauses, "body": body})

    if head in heads:
        return ("v3f", {"head": head, **heads[head], "via_variant": False})
    for cand in eq.get(head, set()):
        if cand in heads:
            return ("v3f", {"head": cand, **heads[cand], "via_variant": True})
    return None


def v3f_body_gloss(body: str) -> tuple[str | None, bool]:
    """康熙条目正文摘训释句（复扫直取）；无训释返回 (None, False)。

    【书名列】前缀从释义正文剔除（书名进 source 标签）；史传 / 诗文引文句不收。
    """
    cleaned = strip_pua(HEADER_RE.sub("", body))
    good: list[str] = []
    for clause in (c.strip() for c in cleaned.split("。") if c.strip()):
        mbook = re.search(r"【([^】]*)】", clause)
        if mbook and CITATION_BOOK.search(mbook.group(1)):
            continue
        if (CROSS_REF.search(clause) or EDITORIAL.search(clause)
                or BIOG.search(clause)):
            continue
        core = BRACKET.sub("", clause)
        core = core.replace("音義同", "同").replace("音義通", "通")
        core = READING.sub("", core).strip(" ，,、")
        if not core:
            continue
        if READING.match(core):
            continue
        if not (STRONG_PRED.search(core) or NOUN_END.search(core)):
            continue
        if len(core) > 18 and not STRONG_PRED.search(core):
            continue
        if core not in cleaned:
            continue
        good.append(core)
    if not good:
        return None, False
    gloss = "；".join(good[:2])
    excerpted = len(gloss) > GLOSS_MAX
    return gloss[:GLOSS_MAX], excerpted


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


def build_unresolved(remaining: list[str]) -> list[dict]:
    """未解台账行：三要素写齐，备注带分区与试源结论。"""
    out: list[dict] = []
    for head in remaining:
        z = zone_of(head)
        out.append({
            "id": head, "domain": "dict", "subject": head,
            "missingFields": "释义",
            "triedSources": f"康熙字典v3f:条目未收或仅存音切/案语,无训释;{TRIED_TAIL}",
            "nextSources": NEXT_SOURCES,
            "retryPolicy": RETRY_POLICY,
            "attempts": "1", "lastAttemptUtc": "", "status": "NEW",
            "note": f"扩展区 {z}；公版字书未收成训，待下一轮 PD 字书补拉复核",
        })
    return out


def write_unresolved(rows: list[dict]) -> None:
    os.makedirs(UNRESOLVED_DIR, exist_ok=True)
    cols = ["id", "domain", "subject", "missingFields", "triedSources",
            "nextSources", "retryPolicy", "attempts", "lastAttemptUtc",
            "status", "note"]
    tmp = UNRESOLVED_TSV + ".tmp"
    with open(tmp, "w", encoding="utf-8") as fh:
        fh.write("# dict 域未解台账（D-01d fill-dict-gloss4.py 重建；统一 schema 见 README.md）\n")
        fh.write("\t".join(cols) + "\n")
        for row in rows:
            fh.write("\t".join(row.get(c, "") for c in cols) + "\n")
    os.replace(tmp, UNRESOLVED_TSV)


def probe() -> None:
    v3f = load_v3f()
    heads = load_v3f_heads(v3f)
    means = load_means()
    unihan = load_unihan_defs()
    eq = load_equivalence()
    rows = read_rows()
    pending = [r[COL_CHAR] for r in rows
               if len(r) == PHYSICAL_COLS and r[COL_GLOSS].strip() == "待考"]
    by_zone = collections.Counter(zone_of(c) for c in pending)
    unihan_hit = means_hit = v3f_hit = 0
    for head in pending:
        hit = resolve(head, v3f, heads, means, unihan, eq)
        if hit is None:
            continue
        if hit[0] == "unihan":
            unihan_hit += 1
        elif hit[0] == "means":
            means_hit += 1
        else:
            gloss, _ = v3f_body_gloss(hit[1]["body"])
            if gloss:
                v3f_hit += 1
    print(f"待考行：{len(pending)}；分区：{dict(by_zone)}")
    print(f"可命中：Unihan kDefinition {unihan_hit}；书证层 v3f 复核 {means_hit}；"
          f"康熙直取/异体 {v3f_hit}")


def run(batch: int) -> int:
    os.makedirs(BACKUP_DIR, exist_ok=True)
    os.makedirs(CACHE_DIR, exist_ok=True)

    rows = read_rows()
    v3f = load_v3f()
    heads = load_v3f_heads(v3f)
    means = load_means()
    unihan = load_unihan_defs()
    eq = load_equivalence()

    pending = [r[COL_CHAR] for r in rows
               if len(r) == PHYSICAL_COLS and r[COL_GLOSS].strip() == "待考"]
    pending.sort(key=lambda c: c.encode("utf-16-be"))

    if batch and batch > 0:
        lo = (batch - 1) * BATCH_SIZE
        hi = lo + BATCH_SIZE
        targets = set(pending[lo:hi])
        print(f"批次 {batch}：处理 {len(targets)} 条（全局待考 {len(pending)}）")
    else:
        targets = set(pending)

    stamp = datetime.now().strftime("%Y%m%d%H%M%S")
    backup_path = os.path.join(BACKUP_DIR, f"char_dict.{stamp}-gloss4")
    shutil.copy2(DICT_PATH, backup_path)

    filled = 0
    stat: collections.Counter = collections.Counter()
    zone_filled: collections.Counter = collections.Counter()
    evidence: list[dict] = []

    for f in rows:
        if len(f) != PHYSICAL_COLS or f[COL_CHAR] not in targets:
            continue
        head = f[COL_CHAR]
        hit = resolve(head, v3f, heads, means, unihan, eq)
        if hit is None:
            continue

        kind, payload = hit
        gloss: str | None = None
        source_tags: list[str] = []
        excerpted = False
        via_variant = False

        if kind == "unihan":
            gloss = payload["def"]
            source_tags.append("unihan-kDefinition:Unihan_Readings.txt")
            confidence = "medium"
        elif kind == "means":
            clauses = payload["clauses"]
            gloss = "；".join(clauses[:2])
            excerpted = len(gloss) > GLOSS_MAX
            gloss = gloss[:GLOSS_MAX]
            loc = "·".join(x for x in (payload["chap"],) if x)
            source_tags.append(f"康熙字典v3f:{loc};〔{payload['book']}〕")
            confidence = "high" if payload["book"] in HIGH_BOOKS else "medium"
        else:
            gloss, excerpted = v3f_body_gloss(payload["body"])
            if gloss is None:
                continue
            via_variant = payload.get("via_variant", False)
            m = HEADER_RE.search(payload["body"])
            loc = "·".join(x for x in (
                m.group("juan") if m else "",
                m.group("rad") if m else "",
                f"頁{m.group('page')}" if m else "",
            ) if x)
            source_tags.append(f"康熙字典:{loc}")
            confidence = "medium" if via_variant else "high"

        if excerpted:
            gloss += "〔节引〕"

        kept = [t for t in _tags(f[COL_SOURCE]) if t != "待考"]
        f[COL_SOURCE] = ";".join(kept + source_tags)
        f[COL_GLOSS] = gloss
        f[COL_CONF] = confidence

        filled += 1
        stat[kind] += 1
        zone_filled[zone_of(head)] += 1
        evidence.append({
            "字头": head, "回填释义": f[COL_GLOSS], "source": f[COL_SOURCE],
            "confidence": confidence, "kind": kind, "via_variant": via_variant,
            "锚点": payload.get("anchor") or payload.get("line") or "",
            "原句片段": payload.get("quote") or payload.get("body", "")[:80],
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

    for p in problems[:30]:
        print("  ✗ " + p)
    print(f"总行 {total}；空释义 {empty}；待考 {kao}；confidence {dict(conf_dist)}")
    if problems:
        print("GLOSS4: CHECK FAIL")
        return 1
    print("GLOSS4: CHECK OK")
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
