#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · 典故源复现体检 + 补源清单派生（只读 ``allusion.txt``，绝不回写源表）。

为什么是这段
  规格 §数据纪律：补源之前禁止自造释义或出处。``allusion.txt`` 是「有销无产」件——
  仓库里没有任何脚本能从仓内基线重建它；本脚本只做三件事：
    1. 只读体检：列数 / 拼音合法性 / 出处空值与待考 / confidence 三档 / 重复与同名异义；
    2. 复现性判定：对照仓内 ``zh_ci.bin`` / ``ci_pinyin.bin`` / ``books/`` 原文 /
       ``AllusionSeed.kt`` 种子，逐字段给出可推导规则与覆盖实数；推不出的明确标「无源」；
    3. 派生补源清单 ``archive/assets-held-20261215/dict/_todo_allusion_source.tsv``：只收出处缺失或释义待考条目。

口径（结论全部由实数计算，不写死、不估）
  - 源表五列：词条 / 拼音 / 释义 / source / confidence（high|medium|low）。
  - 出处缺失 = source 去空白后为空串，或等于 ``待考``；释义待考 = 释义含 ``待考``。
    （``不详``/``阙疑`` 等若是词条本义用字，不算待考标记，不收进清单。）
  - 拼音合法规则：分隔符仅 ASCII 空格；音节字母限 ``a-z ü`` 与带调元音
    ``ā á ǎ à ē é ě è ī í ǐ ì ō ó ǒ ò ū ú ǔ ù ǖ ǘ ǚ ǜ``；
    其余字符（全角空格 U+3000、数字调号、``ɡ`` U+0261、``@``、``?`` 等）判硬非法；
    每个音节须含带调元音，轻声字按 ``NEUTRAL`` 表豁免，表外未标调记入「未标调」桶。
  - 复现性：出处列在仓内无任何承载典籍元数据的基线；``books/`` 原文只能见用例，
    不能反推篇目出处。源表整体判 ``NOT-REPRODUCIBLE``，本脚本永不重建 ``allusion.txt``。
  - 两件派生补源清单已随 SLIMGATE 移出随包目录，落 ``archive/assets-held-20261215/dict/``，
    仅作审计 / 回填参考，不进 APK；默认产出即落 held，重跑不会回写 assets/dict/。
  - 补源建议 ``suggest_source`` 只允许写仓内已有古籍 / 小说的书目名或仓内种子出处，
    不写站外 URL；仓内无文本依据时写固定标记，不凭印象补书名。篇目名不在此轮
    机械抽取（卷首提要 / 目录行与正文行难以区分），留人工回填时核。

用法（仓库根）
  python3 data_scripts/build-allusion.py --check      # 体检 + 两份清单逐字节比对，漂移退出 1
  python3 data_scripts/build-allusion.py --update     # 刷新两份清单 TSV；不写源表
  python3 data_scripts/build-allusion.py              # 同 --update
  python3 data_scripts/build-allusion.py --fix-pinyin          # 拼音硬非法修复 dry-run 预演
  python3 data_scripts/build-allusion.py --fix-pinyin --apply  # 写盘修复；写前打印将改行号

产物
  archive/assets-held-20261215/dict/_todo_allusion_source.tsv
    列：term / pinyin / missing（出处|释义|二者）/ suggest_source / priority（high|medium|low）
  archive/assets-held-20261215/dict/_todo_allusion_tone.tsv
    列：term / pinyin / class（neutral|missing）/ reason / priority（high|medium|low）
"""

from __future__ import annotations

import argparse
import re
import struct
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "app" / "src" / "main" / "assets"
# 已移出随包目录的派生 tsv 落位（SLIMGATE 口径）：刷新链重跑也只写 held，不回写 assets。
HELD = ROOT / "archive" / "assets-held-20261215"
SRC_PATH = ASSETS / "allusion.txt"
TODO_TSV = HELD / "dict" / "_todo_allusion_source.tsv"
TODO_TONE_TSV = HELD / "dict" / "_todo_allusion_tone.tsv"
BOOKS_DIR = ASSETS / "books"
LANG_TSV = BOOKS_DIR / "_language.tsv"
CATALOG_TSV = BOOKS_DIR / "_catalog.tsv"
ZH_CI_BIN = ASSETS / "zh_ci.bin"
CI_PINYIN_BIN = ASSETS / "ci_pinyin.bin"
SEED_KT = ROOT / "app" / "src" / "main" / "java" / "io" / "legado" / "app" / "help" / "allusion" / "AllusionSeed.kt"

CONFIDENCE = ("high", "medium", "low")
PENDING = "待考"

# 带调元音与合法拼音字母表（规则见模块 docstring）。
TONE_VOWELS = set("āáǎàēéěèīíǐìōóǒòūúǔùǖǘǚǜ")
PY_ALPHA = set("abcdefghijklmnopqrstuvwxyzü")
PY_LEGAL = PY_ALPHA | TONE_VOWELS
# 常见轻声音节（无调号合法）；表外未标调一律进「未标调」桶，不替源表辩护。
NEUTRAL = {
    "de", "le", "me", "ne", "ba", "ma", "zi", "men", "zhe", "guo",
    "li", "jia", "hu", "lu", "tai", "shang", "xi", "er", "bo",
}
# 词典式轻声额外音节：NEUTRAL 表之外，词末轻读本就不标调的常见音节（张罗/先生/屁股/苍蝇/疙瘩）。
NEUTRAL_EXTRA = {"luo", "sheng", "gu", "ying", "da"}
# 数字调号音节 → 带调元音写法；仅收录已据仓内 ci_pinyin.bin 逐字核定者，未核定不猜。
DIGIT_TONE_MAP = {"diu1": "diū"}
# 显式逐行修法（行号 → (原拼音, 新拼音, 依据说明)）；? 缺损分分隔符缺损 / 韵母缺损两类。
FIX_EXPLICIT = {
    29510: ("zhuā?ěr sāo sāi", "zhuā ěr sāo sāi",
            "? 为缺失的音节分隔符，补半角空格；耳 ěr 据词库「抓耳挠腮」核定"),
    29925: ("zú chǐ ji?èr", "zú chǐ jiā èr",
            "? 为缺损韵母，补 ā 并补分隔空格；加 jiā、二 èr 据词库核定"),
}
# 仓内古典小说（见用例不等于见出处）；其余中文文本按经史注疏类古籍对待。
NOVEL_TITLES = {"西游记", "水浒传", "三国演义", "红楼梦"}
# 出处书名 → books/ 文件标题的保守别名（仅 1:1 明确对应；不确定的不映射）。
BOOK_ALIAS = {
    "庄子": "庄子集释",
    "左传": "春秋左传",
    "春秋左传": "春秋左传",
    "诗": "诗经",
    "论语": "论语集注",
    "老子": "老子道德经王弼注",
    "楚辞": "楚辞补注",
}

# 清单固定表头（与既有派生 TSV 一致，首行 # 起头）。
TODO_HEADER = "# term\tpinyin\tmissing\tsuggest_source\tpriority"
TONE_HEADER = "# term\tpinyin\tclass\treason\tpriority"


# ---------------------------------------------------------------------------
# 源表装载与体检
# ---------------------------------------------------------------------------

def load_records() -> tuple[list[dict], bytes, dict]:
    """逐行只读装载源表；返回条目、原始字节、体检统计与问题清单。"""
    data = SRC_PATH.read_bytes()
    chunks = data.split(b"\n")
    records: list[dict] = []
    stats = {
        "rows": 0,
        "col_bad": [],
        "conf": {c: 0 for c in CONFIDENCE},
        "conf_bad": [],
        "src_empty": 0,
        "src_daikao": 0,
        "def_empty": 0,
        "def_daikao": 0,
        "py_hard_illegal": [],
        "py_untoned": [],
    }
    for i, raw in enumerate(chunks, start=1):
        if i == len(chunks) and raw == b"":  # 末行换行产生的空尾块
            break
        fields = raw.decode("utf-8").split("\t")
        if len(fields) != 5:
            stats["col_bad"].append((i, len(fields)))
            continue
        term, pinyin, defn, source, conf = (f.strip() for f in fields)
        stats["rows"] += 1
        if conf not in CONFIDENCE:
            stats["conf_bad"].append((i, conf))
        else:
            stats["conf"][conf] += 1
        if not source:
            stats["src_empty"] += 1
        elif source == PENDING:
            stats["src_daikao"] += 1
        if not defn:
            stats["def_empty"] += 1
        elif PENDING in defn:
            stats["def_daikao"] += 1
        py_cat, py_detail = audit_pinyin(pinyin)
        if py_cat == "hard":
            stats["py_hard_illegal"].append((i, term, pinyin, py_detail))
        elif py_cat == "untoned":
            stats["py_untoned"].append((i, term, pinyin, py_detail))
        records.append({
            "line": i, "term": term, "pinyin": pinyin,
            "def": defn, "source": source, "confidence": conf,
        })

    # 重复词条 / 同名异义
    by_term: dict[str, list[dict]] = {}
    for rec in records:
        by_term.setdefault(rec["term"], []).append(rec)
    dup = {t: v for t, v in by_term.items() if len(v) > 1}
    stats["dup_term"] = len(dup)
    stats["dup_rows"] = sum(len(v) for v in dup.values())
    stats["homonym"] = sum(1 for v in dup.values()
                           if len({r["def"] for r in v}) > 1)
    return records, data, stats


def audit_pinyin(pinyin: str) -> tuple[str, str]:
    """返回 (类别, 细节)；类别: ``ok`` / ``hard`` / ``untoned``。"""
    py = pinyin.strip()
    if not py:
        return "hard", "拼音为空"
    if "　" in py:
        return "hard", "全角空格分隔"
    for syl in py.split(" "):
        if not syl:
            return "hard", "空音节"
        illegal = set(syl) - PY_LEGAL
        if illegal:
            return "hard", "非法字符 " + "".join(sorted(illegal))
    for syl in py.split(" "):
        if syl and not (set(syl) & TONE_VOWELS) and syl not in NEUTRAL:
            return "untoned", "未标调音节 " + syl
    return "ok", ""


# ---------------------------------------------------------------------------
# 仓内基线装载（只读）
# ---------------------------------------------------------------------------

def decode_ldic(blob: bytes) -> dict[str, str]:
    """解 LDIC 紧凑词库：返回 {key: rest 首字段}。格式与 probe-zh-ci.py 逆向结论一致。"""
    if blob[:4] != b"LDIC":
        raise ValueError("词库魔数不是 LDIC")
    count, idx_off, data_off = struct.unpack(">iii", blob[4:16])
    out: dict[str, str] = {}
    for i in range(count):
        rel = struct.unpack(">i", blob[idx_off + i * 4: idx_off + i * 4 + 4])[0]
        off = data_off + rel
        end = blob.find(b"\n", off)
        raw = blob[off:end].decode("utf-8", "replace")
        key, _, rest = raw.partition("\t")
        out[key] = rest.split("\t")[0] if rest else ""
    return out


def norm_gloss(text: str) -> str:
    """释义归一：去条目序号、空白与常见弯引号 / 括号，供包含比对。"""
    s = re.sub(r"^\s*\d+[.、．]\s*", "", text)
    s = s.replace("﹐", "，").replace("﹔", "；").replace("﹖", "？").replace("﹗", "！")
    return re.sub(r"[“”\"'‘’（）()\s]", "", s)


def load_seeds() -> dict[str, str]:
    """从 ``AllusionSeed.kt`` 抽 {词条: 出处篇目}；种子是仓内手工事实源，可互证。"""
    if not SEED_KT.exists():
        return {}
    kt = SEED_KT.read_text(encoding="utf-8")
    seeds: dict[str, str] = {}
    for block in kt.split("AllusionEntry(")[1:]:
        mw = re.search(r'word\s*=\s*"([^"]+)"', block)
        ms = re.search(r"《([^》]+)》", block)
        if mw:
            seeds[mw.group(1)] = ms.group(1) if ms else ""
    return seeds


def load_books() -> tuple[dict[str, dict], list[dict]]:
    """载入 books/ 文本与分类；返回 {标题: {text, kind}} 与目录清单。

    kind: ``classic`` 经史注疏 / ``novel`` 古典小说 / ``foreign`` 外文译本。
    标题取 ``_catalog.tsv`` 的 title 列；缺目录时退回文件名去扩展名。
    """
    lang: dict[str, str] = {}
    if LANG_TSV.exists():
        for line in LANG_TSV.read_text(encoding="utf-8").splitlines()[1:]:
            cols = line.split("\t")
            if len(cols) >= 2:
                lang[cols[0]] = cols[1]
    title_of: dict[str, str] = {}
    if CATALOG_TSV.exists():
        for line in CATALOG_TSV.read_text(encoding="utf-8").splitlines()[1:]:
            cols = line.split("\t")
            if len(cols) >= 6:
                title_of[cols[0]] = cols[5]

    books: dict[str, dict] = {}
    for fn in sorted(BOOKS_DIR.iterdir()):
        if not fn.name.endswith(".txt"):
            continue
        title = title_of.get(fn.name, fn.name[:-4])
        kind = "foreign" if lang.get(fn.name) == "en" else (
            "novel" if title in NOVEL_TITLES else "classic")
        text = fn.read_text(encoding="utf-8", errors="ignore")
        books[title] = {"text": text, "kind": kind}
    return books, []


# ---------------------------------------------------------------------------
# 复现性判定
# ---------------------------------------------------------------------------

def reproducibility(records: list[dict], zh: dict[str, str],
                    pymap: dict[str, str], books: dict[str, dict],
                    hit_map: dict[str, list[tuple[str, str]]]) -> dict:
    """逐字段对照仓内基线，返回覆盖实数；判定结论不依赖样例估计。"""
    zh_hit = zh_gloss = py_hit = py_same = 0
    sourced_mapped = 0
    book_titles = set(books)
    for rec in records:
        term, defn, py, src = rec["term"], rec["def"], rec["pinyin"], rec["source"]
        if term in zh:
            zh_hit += 1
            a, b = norm_gloss(defn), norm_gloss(zh[term])
            if a and b and (a == b or a in b or b in a):
                zh_gloss += 1
        if term in pymap:
            py_hit += 1
            if pymap[term].strip() == py.strip():
                py_same += 1
        if src and src != PENDING:
            book = src.split("·", 1)[0].strip()
            if book in book_titles or BOOK_ALIAS.get(book) in book_titles:
                sourced_mapped += 1
    daikao_hit = sum(1 for r in records
                     if r["source"] == PENDING and hit_map.get(r["term"]))
    return {
        "zh_total": len(zh),
        "zh_hit": zh_hit,
        "zh_gloss_match": zh_gloss,
        "py_total": len(pymap),
        "py_hit": py_hit,
        "py_identical": py_same,
        "books_total": len(books),
        "daikao_book_hit": daikao_hit,
        "sourced_book_mapped": sourced_mapped,
    }


def build_hit_map(terms: list[str], books: dict[str, dict]) -> dict[str, list[tuple[str, str]]]:
    """待补词条在仓内中文文本的命中书目；先小文本古籍，未命中再扫小说，外文译本跳过。

    返回 {term: [(书名, kind)]}；只记书目不抽篇目——卷首提要 / 目录行与正文行难以
    机械区分，猜错篇目比不写篇目更违背「不造出处」纪律，篇目留人工回填时核。
    """
    pending = set(terms)
    hit: dict[str, list[tuple[str, str]]] = {t: [] for t in terms}

    def scan(book: dict[str, str], title: str, kind: str, pool: set[str]) -> None:
        for term in pool:
            if term in book["text"]:
                hit[term].append((title, kind))

    for title, book in [(t, b) for t, b in books.items() if b["kind"] == "classic"]:
        scan(book, title, "classic", pending)
    rest = {t for t in pending if not hit[t]}
    for title, book in [(t, b) for t, b in books.items() if b["kind"] == "novel"]:
        scan(book, title, "novel", rest)
    return hit


def missing_kind(source: str, defn: str) -> str | None:
    """缺失分类：``出处`` / ``释义`` / ``二者``；不缺返回 None。"""
    src_miss = (not source.strip()) or source.strip() == PENDING
    def_miss = PENDING in defn
    if src_miss and def_miss:
        return "二者"
    if src_miss:
        return "出处"
    if def_miss:
        return "释义"
    return None


def suggest_source(term: str, seeds: dict[str, str],
                   hits: list[tuple[str, str]]) -> tuple[str, str]:
    """返回 (suggest_source, priority)；只写仓内依据，无依据写固定标记。"""
    if term in seeds and seeds[term]:
        return f"种子互证：{seeds[term]}", "high"

    classic = [label for label, kind in hits if kind == "classic"]
    novel = [label for label, kind in hits if kind == "novel"]
    if classic:
        return "；".join(classic[:2]), "high"
    if novel:
        return f"仓内仅见小说用例（{'、'.join(novel[:2])}）；出处典籍未收录", "medium"
    return "仓内无对应典籍", "low"


def build_todo(records: list[dict], seeds: dict[str, str],
               hit_map: dict[str, list[tuple[str, str]]]) -> list[list[str]]:
    rows: list[list[str]] = []
    for rec in records:
        miss = missing_kind(rec["source"], rec["def"])
        if miss is None:
            continue
        suggestion, priority = suggest_source(rec["term"], seeds, hit_map.get(rec["term"], []))
        rows.append([rec["term"], rec["pinyin"], miss, suggestion, priority])
    rows.sort(key=lambda r: ({"high": 0, "medium": 1, "low": 2}[r[4]], r[0]))
    return rows


def render_todo(rows: list[list[str]]) -> str:
    body = [TODO_HEADER] + ["\t".join(r) for r in rows]
    return "\n".join(body) + "\n"


# ---------------------------------------------------------------------------
# 未标调分类（neutral 词典式轻声 / missing 脱调残缺）
# ---------------------------------------------------------------------------

def classify_untoned(pinyin: str) -> tuple[str, str, str]:
    """返回 (class, reason, priority)；class: ``neutral`` | ``missing``。"""
    syllables = [s for s in pinyin.split(" ") if s]
    untoned = [s for s in syllables
               if not (set(s) & TONE_VOWELS) and s not in NEUTRAL]
    if untoned and all(s in NEUTRAL_EXTRA for s in untoned):
        return ("neutral",
                "未标调音节 " + "、".join(untoned) + " 属词典式轻声，词末轻读本就不标调，无需回源补调",
                "low")
    # 残缺片段：音节里没有任何元音字母（j / zh / sh / zhng 等）。
    fragments = [s for s in untoned if not re.search(r"[aeiouü]", s)]
    if fragments:
        return ("missing",
                "音节残缺为辅音片段 " + "、".join(fragments) + "，需回源核字补全并补调",
                "high")
    if len(untoned) >= 3:
        return ("missing", "整行多处音节脱调，需回源逐字补标声调", "medium")
    return ("missing",
            "单音节脱调（" + "、".join(untoned) + "），需回源核定声调后补标", "low")


def build_tone_todo(records: list[dict]) -> list[list[str]]:
    rows: list[list[str]] = []
    for rec in records:
        cat, _ = audit_pinyin(rec["pinyin"])
        if cat != "untoned":
            continue
        cls, reason, priority = classify_untoned(rec["pinyin"])
        rows.append([rec["term"], rec["pinyin"], cls, reason, priority])
    rows.sort(key=lambda r: ({"high": 0, "medium": 1, "low": 2}[r[4]], r[0]))
    return rows


def render_tone_todo(rows: list[list[str]]) -> str:
    body = [TONE_HEADER] + ["\t".join(r) for r in rows]
    return "\n".join(body) + "\n"


# ---------------------------------------------------------------------------
# 写盘 / 校验
# ---------------------------------------------------------------------------

def write_todo(text: str) -> None:
    TODO_TSV.parent.mkdir(parents=True, exist_ok=True)
    TODO_TSV.write_text(text, encoding="utf-8")


# ---------------------------------------------------------------------------
# 拼音硬非法就地修复（--fix-pinyin；默认 dry-run，--apply 才写盘）
# ---------------------------------------------------------------------------

def propose_fix(line_no: int, pinyin: str) -> tuple[str, str] | None:
    """生成单行拼音修法；安全可核定返回 (新拼音, 依据说明)，否则 None（留人工，不猜）。"""
    notes: list[str] = []
    proposal = pinyin
    if "　" in proposal:
        proposal = proposal.replace("　", " ")
        notes.append("全角空格 U+3000 转半角空格")
    if "ɡ" in proposal:
        proposal = proposal.replace("ɡ", "g")
        notes.append("脚本 g U+0261 转标准 g")
    for old, new in DIGIT_TONE_MAP.items():
        if old in proposal:
            proposal = proposal.replace(old, new)
            notes.append("数字调号转带调元音（据仓内词库核定）")
    if "@" in proposal:
        proposal = proposal.replace("@", " ")
        notes.append("@ 为缺失的音节分隔符，补半角空格")
    if line_no in FIX_EXPLICIT:
        old, new, note = FIX_EXPLICIT[line_no]
        if pinyin != old:
            return None
        proposal = new
        notes.append(note)
    if "?" in proposal:  # 未识别的 ? 缺损形态，不猜，留人工核定
        return None
    cat, _ = audit_pinyin(proposal)
    if cat != "ok":
        return None
    return proposal, "；".join(notes)


def fix_pinyin(apply: bool) -> int:
    records, raw, stats = load_records()
    hard = {i: (term, py) for i, term, py, _ in stats["py_hard_illegal"]}
    planned: list[dict] = []
    untouched: list[tuple[int, str, str]] = []
    for line_no, (term, old) in sorted(hard.items()):
        res = propose_fix(line_no, old)
        if res is None:
            untouched.append((line_no, term, old))
            continue
        new, note = res
        planned.append({"line": line_no, "term": term, "old": old,
                         "new": new, "note": note})

    if not apply:
        print(f"FIX-PINYIN(dry-run): 拟改 {len(planned)} 行；未敢改 {len(untouched)} 行")
        for p in planned:
            print(f"  第 {p['line']} 行 {p['term']}: {p['old']} → {p['new']}（{p['note']}）")
        for line_no, term, old in untouched:
            print(f"  未敢改 第 {line_no} 行 {term}: {old}")
        return 0

    if untouched:
        print("FIX-PINYIN-ABORT: 存在未核定行，--apply 不写盘；请先人工核定", file=sys.stderr)
        return 1

    # 写前安全闸：行数与体检一致；逐行只换拼音字段，其余四列逐字节保留。
    lines = raw.split(b"\n")
    if lines and lines[-1] == b"":
        lines = lines[:-1]
    if len(lines) != stats["rows"]:
        print("FIX-PINYIN-ABORT: 行数与体检不符，中止", file=sys.stderr)
        return 1
    fix_by_line = {p["line"]: p["new"] for p in planned}
    out: list[bytes] = []
    for idx, line in enumerate(lines, start=1):
        fields = line.split(b"\t")
        if idx in fix_by_line:
            if len(fields) != 5:
                print(f"FIX-PINYIN-ABORT: 第 {idx} 行列数非 5，中止", file=sys.stderr)
                return 1
            fields[1] = fix_by_line[idx].encode("utf-8")
        out.append(b"\t".join(fields))

    print(f"FIX-PINYIN(apply): 将写 {SRC_PATH.relative_to(ROOT)}，改 {len(planned)} 行："
          + "、".join(str(p["line"]) for p in planned))
    SRC_PATH.write_bytes(b"\n".join(out) + b"\n")
    print(f"FIX-PINYIN(apply): 写盘完成；行数 {len(out)}（源表行序 / 词条 / 出处未动）")
    return 0


def print_audit(stats: dict, repro: dict) -> None:
    print(f"ALLUSION-CHECK: 条目 {stats['rows']}")
    print(f"  列数非 5: {len(stats['col_bad'])} 行")
    print(f"  confidence: high {stats['conf']['high']} / "
          f"medium {stats['conf']['medium']} / low {stats['conf']['low']}"
          f"（非法 {len(stats['conf_bad'])}）")
    print(f"  出处空串 {stats['src_empty']} / 出处待考 {stats['src_daikao']}；"
          f"释义空 {stats['def_empty']} / 释义待考 {stats['def_daikao']}")
    print(f"  重复词条 {stats['dup_term']} 组（{stats['dup_rows']} 行）；"
          f"同名异义 {stats['homonym']} 组")
    print(f"  拼音硬非法 {len(stats['py_hard_illegal'])} 行；"
          f"非轻声未标调 {len(stats['py_untoned'])} 行")
    print("  复现性基线对照：")
    print(f"    zh_ci.bin 条目 {repro['zh_total']}：词条命中 {repro['zh_hit']}，"
          f"释义归一一致/包含 {repro['zh_gloss_match']}")
    print(f"    ci_pinyin.bin 条目 {repro['py_total']}：词条命中 {repro['py_hit']}，"
          f"拼音逐字一致 {repro['py_identical']}")
    print(f"    books/ 文本 {repro['books_total']} 部：待考词条出现于中文原文 "
          f"{repro['daikao_book_hit']}；已署出处书名可映射到仓内文件 "
          f"{repro['sourced_book_mapped']}")
    print("  复现性判定: NOT-REPRODUCIBLE —— 仓内无重建脚本；出处列无仓内元数据基线，"
          "books/ 原文仅见用例；本脚本不重建 allusion.txt")


def check(records: list[dict], stats: dict, repro: dict,
          seeds: dict[str, str],
          hit_map: dict[str, list[tuple[str, str]]]) -> int:
    print_audit(stats, repro)
    rows = build_todo(records, seeds, hit_map)
    text = render_todo(rows)
    errors: list[str] = []
    if not TODO_TSV.exists():
        errors.append(f"缺派生清单: {TODO_TSV.name}（--update 生成）")
    else:
        existing = TODO_TSV.read_text(encoding="utf-8")
        if existing != text:
            errors.append(f"{TODO_TSV.name} 与重算不一致（幂等失败）")
    tone_rows = build_tone_todo(records)
    tone_text = render_tone_todo(tone_rows)
    if not TODO_TONE_TSV.exists():
        errors.append(f"缺派生清单: {TODO_TONE_TSV.name}（--update 生成）")
    elif TODO_TONE_TSV.read_text(encoding="utf-8") != tone_text:
        errors.append(f"{TODO_TONE_TSV.name} 与重算不一致（幂等失败）")
    # 体检硬伤：列数 / 非法 confidence / 重复词条 直接判失败；拼音风格问题只告警。
    if stats["col_bad"]:
        errors.append(f"列数非 5 行: {stats['col_bad'][:5]}")
    if stats["conf_bad"]:
        errors.append(f"非法 confidence: {stats['conf_bad'][:5]}")
    if stats["dup_term"]:
        errors.append(f"重复词条 {stats['dup_term']} 组")
    if errors:
        for e in errors[:20]:
            print("CHECK-FAIL:", e, file=sys.stderr)
        return 1
    print(f"ALLUSION-CHECK: OK（补源清单 {len(rows)} 行；拼音待核清单 {len(tone_rows)} 行，逐字节一致）")
    return 0


def main() -> int:
    parser = argparse.ArgumentParser(description="典故源复现体检 + 补源清单派生")
    parser.add_argument("--update", action="store_true", help="刷新补源清单 TSV（不写 allusion.txt）")
    parser.add_argument("--check", action="store_true", help="体检 + 清单逐字节比对，漂移退出 1")
    parser.add_argument("--fix-pinyin", action="store_true",
                        help="拼音硬非法修复预演；配合 --apply 才写盘")
    parser.add_argument("--apply", action="store_true",
                        help="--fix-pinyin 写盘开关；缺省 dry-run 只打印将改行号")
    args = parser.parse_args()

    if args.fix_pinyin:
        return fix_pinyin(args.apply)

    records, _data, stats = load_records()
    zh = decode_ldic(ZH_CI_BIN.read_bytes()) if ZH_CI_BIN.exists() else {}
    pymap = decode_ldic(CI_PINYIN_BIN.read_bytes()) if CI_PINYIN_BIN.exists() else {}
    seeds = load_seeds()
    books, _ = load_books()
    missing_terms = [r["term"] for r in records if missing_kind(r["source"], r["def"])]
    hit_map = build_hit_map(missing_terms, books)
    repro = reproducibility(records, zh, pymap, books, hit_map)

    if args.check:
        return check(records, stats, repro, seeds, hit_map)

    rows = build_todo(records, seeds, hit_map)
    write_todo(render_todo(rows))
    tone_rows = build_tone_todo(records)
    TODO_TONE_TSV.parent.mkdir(parents=True, exist_ok=True)
    TODO_TONE_TSV.write_text(render_tone_todo(tone_rows), encoding="utf-8")
    print_audit(stats, repro)
    print(f"ALLUSION-UPDATE: 补源清单已写 {TODO_TSV.relative_to(ROOT)}（{len(rows)} 行）；"
          f"拼音待核清单已写 {TODO_TONE_TSV.relative_to(ROOT)}（{len(tone_rows)} 行）；"
          "allusion.txt 未改动（不可复现，禁止回写）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
