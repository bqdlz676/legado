#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""D-01 第一段：字典字头扩容生成器（char_dict_cn.tsv 追加档）。

口径（任务书 D-01 第一段，2026-12-02）：
  - 既有 ``dict/char_dict_cn.tsv`` 逐字节不动，只在末尾追加新字头，不重排。
  - 释义只取本地公版缓存逐字子串：康熙字典 v3f 原文 / 說文解字注許慎原文句；
    不自撰释义、不机翻填充、不碰 CC-CEDICT 等 SA/NC 源正文。
  - 每个新增字头带：释义摘录、``book``+``line`` 锚点（写在 mean 列尾缀，
    现表三列结构 ``ch / py / mean`` 一字不改）、拼音（补不到留空并降 confidence）。
  - 取不到释义的字头追加进 ``dict/char_dict_gap.tsv``，reason 具体到桶。

离线约束：只读 ``data_scripts/_cache/dict-20261202/`` 与 assets 既有表；不联网、
不编译、不做 git 写；纯标准库；单进程、确定性、幂等（二跑追加为空，字节不变）。

用法（仓库根）：
  python3 data_scripts/build-char-cn-expand-20261202.py            # 建索引 + 追加写盘
  python3 data_scripts/build-char-cn-expand-20261202.py --check    # 只跑抽样自检，不写盘
"""
from __future__ import annotations

import argparse
import hashlib
import json
import math
import os
import re
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(REPO_ROOT, "app", "src", "main", "assets")
CN_TSV = os.path.join(ASSETS, "dict", "char_dict_cn.tsv")
GAP_TSV = os.path.join(ASSETS, "dict", "char_dict_gap.tsv")
MEANS_TSV = os.path.join(ASSETS, "dict", "char_means.tsv")  # 既有书证层（只读兜底底稿）
SWT_TXT = os.path.join(ASSETS, "char_shuowen.txt")        # 旧藏说文辅助表（只读；说文原文句）
USAGE_TXT = os.path.join(ASSETS, "char_usage.txt")        # 旧藏用例层（只读字头清单，不作释义源）
PIN_TXT = os.path.join(ASSETS, "char_pinyin.txt")          # 既有拼音层（unihan/kangxi 回填）
LEGACY_TXT = os.path.join(ASSETS, "char_dict.txt")         # 旧库兜底拼音（只读读音列；释义英文层禁取）
CACHE_DIR = os.path.join(REPO_ROOT, "data_scripts", "_cache", "dict-20261202")
KANGXI_FILE = os.path.join(CACHE_DIR, "kangxiDictText", "kangxizidian-v3f.txt")
SHUOWEN_DIR = os.path.join(CACHE_DIR, "shuowen-duanzhu", "Codes", "data")
SYP_TSV = os.path.join(CACHE_DIR, "pr-hdic", "SYP.tsv")    # NC-SA：只取字头清单核对，不搬注文
EVIDENCE = os.path.join(REPO_ROOT, "data_scripts", "_cache",
                        "dict-cn-expand-20261202-evidence.json")

GLOSS_MAX = 60          # 单条释义摘录截字上限；节引仍是底本前缀子串
TARGET_TOTAL = 47000    # 规格下限：字头一万五千七百九十三补到四万七千（下限，不是终点）
SAMPLE_RATE = 0.003     # 自检抽样：新增总数千分之三，错 1 条即失败
SAMPLE_MIN = 20         # 抽样下限：池子过小时也至少回查 20 条

# 强训释谓词 / 训释名词：出现才算「有释义」；只剩反切/音切的条目进 gap，不拿注音冒充释义。
STRONG_PRED = re.compile(
    r"也|同|貌|謂|之屬|謂之|所以|猶|若|如|注|一曰|一名|一謂|通|"
    r"名|本字|俗字|不安|器|姓|狀|聲|色|味|種|國|山|水|草|木|獸|鳥|蟲|魚|樂|宮|車|馬|衣|冠|劍|琴|書|數|職|官|號")
BRACKET_RE = re.compile(r"【([^】]*)】|〔[^〕]*〕|\[[^\]]*\]")
BRACKET_BOOK = re.compile(r"【([^】]*)】")
# 纯音切句：去括注后只剩「X 切，音 Y / 聲」一类。
PHONETIC_ONLY = re.compile(r"^[，、\s]*[A-Za-z0-9.]*切?[，,、\s]*(音|聲).*$")
# 反切注音片：「X 切，音 Y / 聲 Y」；剔掉后残余才允许判作训释。
FANQIE = re.compile(r"[^\s。，,；;]*切[，,、][^。，,；;]*?(?:音|聲)[^。，,；;]*")


def _residual_after_fanqie(clause: str) -> str:
    """剔掉反切注音片后的残余训释文本；残余过短即纯音切，不拿注音冒充释义。

    反切首段「X 切」或「X 切，音 Y / 聲 Y」整段剔除；逗号之后才允许是训释。
    """
    parts = re.split(r"[，,、]", clause)
    if parts and "切" in parts[0]:
        rest = "，".join(parts[1:])
    else:
        rest = FANQIE.sub("", clause)
    return rest.strip(" 　，,、。；;")
# 编者校勘按语：不是被训字释义，整条排除。
EDITORIAL_RE = re.compile(r"考證|謹按|按語|謹照|案語|辨誤")
HEADER_RE = re.compile(
    r"《康熙字典》〈(?P<juan>[^〉]*)〉【(?P<rad>[^】]*)】\s*頁(?P<page>\d+)第\d+")
# 說文句式切分：释义之后接「从…聲/象形/讀若」等构形说明，截在该处。
SHUOWEN_CUT = re.compile(r"从|象|聲|声|闕|讀若|读若|一曰|俗作|亦聲|一謂|謂之")

CN_HEADER = "# ch\tpy\tmean"


# ---------------------------------------------------------------------------
# 基础工具
# ---------------------------------------------------------------------------

def _is_head(ch: str) -> bool:
    """单字表头过滤：只收单一 CJK 表意文字；复字母头（〈忄柬〉一类）不进索引。"""
    if len(ch) != 1:
        return False
    o = ord(ch)
    return (0x4E00 <= o <= 0x9FFF or 0x3400 <= o <= 0x4DBF or
            0x20000 <= o <= 0x2A6DF or 0x2A700 <= o <= 0x2B73F or
            0x2B740 <= o <= 0x2B81F or 0x2B820 <= o <= 0x2CEAF or
            0x2CEB0 <= o <= 0x2EBEF or 0xF900 <= o <= 0xFAFF)


def _cjk_count(s: str) -> int:
    return sum(
        1 for ch in s
        if (0x4E00 <= ord(ch) <= 0x9FFF or 0x3400 <= ord(ch) <= 0x4DBF or
            0x20000 <= ord(ch) <= 0x2A6DF or 0xF900 <= ord(ch) <= 0xFAFF))


def _strip_pua(text: str) -> str:
    """剔私用区排版残片；句内空白原样保留，只去首尾空白，保住回源子串锚点。"""
    return "".join(
        ch for ch in text if not (0xE000 <= ord(ch) <= 0xF8FF)).strip()


def _clean_cell(text: str) -> str:
    """TSV 兜底：释义/锚点里不允许出现制表与换行，避免破列。"""
    return text.replace("\t", " ").replace("\r", " ").replace("\n", " ").strip()


def _sha256_bytes(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


# ---------------------------------------------------------------------------
# 既有表 / 拼音层加载（各只读一遍）
# ---------------------------------------------------------------------------

def load_existing_cn() -> tuple[bytes, list[str], set[str]]:
    """读既有主表：返回原始字节、数据行 list、字头集合（既有行逐字节保留）。"""
    with open(CN_TSV, "rb") as f:
        raw = f.read()
    heads: list[str] = []
    seen: set[str] = set()
    for line in raw.decode("utf-8").splitlines():
        if not line or line.startswith("#"):
            continue
        parts = line.split("\t")
        ch = parts[0].strip() if parts else ""
        if ch and ch not in seen:
            seen.add(ch)
            heads.append(ch)
    return raw, heads, seen


def load_gap_heads() -> set[str]:
    heads: set[str] = set()
    if not os.path.exists(GAP_TSV):
        return heads
    with open(GAP_TSV, encoding="utf-8") as f:
        for line in f:
            if not line.strip() or line.startswith("#"):
                continue
            parts = line.rstrip("\n").split("\t")
            if parts and parts[0].strip():
                heads.add(parts[0].strip())
    return heads


def load_pinyin_map(path: str, py_col: int) -> dict[str, str]:
    """既有拼音层：字头 → 读音；空读音不收。冲突不覆盖，先见为准。"""
    out: dict[str, str] = {}
    if not os.path.exists(path):
        return out
    with open(path, encoding="utf-8") as f:
        for line in f:
            parts = line.rstrip("\n").split("\t")
            if len(parts) <= py_col:
                continue
            ch, py = parts[0].strip(), parts[py_col].strip()
            if ch and py and ch not in out:
                out[ch] = py
    return out


# ---------------------------------------------------------------------------
# 公版源索引（单遍扫描，内存建「字 → 条目」）
# ---------------------------------------------------------------------------

def load_kangxi() -> dict[str, dict]:
    """康熙 v3f：字头 → {line, body}。一字一条；复字母头跳过。"""
    out: dict[str, dict] = {}
    with open(KANGXI_FILE, encoding="utf-8") as f:
        for lineno, raw in enumerate(f, 1):
            line = raw.rstrip("\n")
            if not line:
                continue
            cols = line.split("\t")
            head = cols[0].strip()
            if not _is_head(head):
                continue
            body = cols[-1] if len(cols) > 1 else ""
            out.setdefault(head, {"line": lineno, "body": body})
    return out


def load_shuowen() -> dict[str, dict]:
    """說文段注 JSON：字头 → {file, line, explanation, volume, pinyin_full}。"""
    out: dict[str, dict] = {}
    names = sorted(n for n in os.listdir(SHUOWEN_DIR) if n.endswith(".json"))
    for fname in names:
        fpath = os.path.join(SHUOWEN_DIR, fname)
        try:
            raw_lines = open(fpath, encoding="utf-8").read().splitlines()
            data = json.loads("\n".join(raw_lines))
        except (OSError, ValueError):
            continue
        head = (data.get("wordhead") or "").strip()
        if not _is_head(head):
            continue
        explanation = str(data.get("explanation") or "").strip()
        lineno = next((i for i, ln in enumerate(raw_lines, 1)
                        if '"explanation"' in ln), 1)
        out.setdefault(head, {
            "file": fname, "line": lineno,
            "explanation": explanation,
            "volume": str(data.get("volume") or "").strip(),
            "pinyin_full": str(data.get("pinyin_full") or "").strip(),
        })
    return out


def load_means() -> dict[str, list[dict]]:
    """既有书证层 char_means.tsv：字头 → 多条 {book, chap, quote, src, confidence}。

    该层摘录前轮已逐条回源；本单只作第三顺位兜底底稿，quote 仍须通过同一道
    强训释谓词 / 非纯音切过滤，锚点沿用其 src（kangxi-v3f / shuowen-duanzhu）。
    """
    out: dict[str, list[dict]] = {}
    if not os.path.exists(MEANS_TSV):
        return out
    with open(MEANS_TSV, encoding="utf-8") as f:
        for line in f:
            if not line.strip() or line.startswith("#"):
                continue
            c = line.rstrip("\n").split("\t")
            if len(c) < 5:
                continue
            ch = c[0].strip()
            if not _is_head(ch):
                continue
            out.setdefault(ch, []).append({
                "book": c[1].strip(), "chap": c[2].strip(),
                "quote": c[3].strip(), "src": c[4].strip(),
                "confidence": c[5].strip() if len(c) > 5 else "",
            })
    return out


def load_syp_heads() -> set[str]:
    """pr-hdic 宋本玉篇字头清单（CC BY-NC-SA，仅作核对 inventory，不取 SY_def 注文）。"""
    heads: set[str] = set()
    if not os.path.exists(SYP_TSV):
        return heads
    with open(SYP_TSV, encoding="utf-8") as f:
        for line in f:
            if line.startswith("#") or not line.strip():
                continue
            c = line.rstrip("\n").split("\t")
            if len(c) > 3 and _is_head(c[3].strip()):
                heads.add(c[3].strip())
    return heads


def load_swt() -> dict[str, dict]:
    """旧藏说文辅助表：字头 → {line, gloss, source}。

    释义列是許慎說文原文句（公版底本）；缺字形以 □ 占位的条目不收（残壳）。
    锚点用本表行号 ``shuowen-legacy:<line>``，可回源到本地旧藏行。
    """
    out: dict[str, dict] = {}
    if not os.path.exists(SWT_TXT):
        return out
    with open(SWT_TXT, encoding="utf-8") as f:
        for lineno, raw in enumerate(f, 1):
            c = raw.rstrip("\n").split("\t")
            if len(c) < 2:
                continue
            head = c[0].strip()
            if not _is_head(head):
                continue
            gloss = c[1].strip()
            if "□" in gloss or _cjk_count(gloss) < 2:
                continue
            out.setdefault(head, {"line": lineno, "gloss": gloss,
                                   "source": c[4].strip() if len(c) > 4 else ""})
    return out


def load_headset(path: str) -> set[str]:
    """只读字头清单（用例层 / 旧库字头）；不取其释义正文。"""
    heads: set[str] = set()
    if not os.path.exists(path):
        return heads
    with open(path, encoding="utf-8") as f:
        for line in f:
            if line.startswith("#") or not line.strip():
                continue
            c = line.rstrip("\n").split("\t")
            if c and _is_head(c[0].strip()):
                heads.add(c[0].strip())
    return heads


# ---------------------------------------------------------------------------
# 释义摘录（必须是回源行的连续子串；不自造、不拼接多句）
# ---------------------------------------------------------------------------

def _kangxi_candidates(cleaned: str) -> list[tuple[str, str]]:
    """把清洗后正文切成「书名 / 片段」候选段；自由文本段书名记康熙字典。"""
    marks = list(BRACKET_BOOK.finditer(cleaned))
    segs: list[tuple[str, str]] = []
    prev = 0
    for m in marks:
        if m.start() > prev:
            segs.append(("康熙字典", cleaned[prev:m.start()]))
        end = marks[marks.index(m) + 1].start() if marks.index(m) + 1 < len(marks) else len(cleaned)
        book = m.group(1).strip()
        if book.endswith("字部"):
            book = "康熙字典"
        segs.append((book, cleaned[m.end():end]))
        prev = end
    if prev < len(cleaned):
        segs.append(("康熙字典", cleaned[prev:]))
    return segs


def _kx_clause_ok(clause: str, cleaned: str, strong_only: bool) -> tuple[bool, str]:
    """单条训释句过滤；返回 (是否可取, 去括注核心)。音切片先剔再判残余。"""
    core = BRACKET_RE.sub("", clause).strip()
    residual = _residual_after_fanqie(core)
    if PHONETIC_ONLY.match(core) or _cjk_count(residual) < 2:
        return False, core
    if EDITORIAL_RE.search(clause):
        return False, core
    if clause.startswith("〔古文〕") or clause.startswith("古文"):
        return False, core
    if strong_only and not STRONG_PRED.search(residual):
        return False, core
    if clause not in cleaned:
        return False, core
    return True, residual


def extract_kangxi(body: str) -> dict | None:
    """从康熙条目摘首条训释句。返回 {gloss, book, src}；无训释返回 None。

    两遍：先取带强训释谓词/名词的句子；都不中再退到非音切的普通训释句，
    保证摘录仍是回源行连续子串，不自造。
    """
    cleaned = _strip_pua(HEADER_RE.sub("", body))
    clauses: list[tuple[str, str]] = []
    for book, seg in _kangxi_candidates(cleaned):
        for clause in (c.strip() for c in seg.split("。") if c.strip()):
            clauses.append((book, clause))
    for strong_only in (True, False):
        for book, clause in clauses:
            ok, _core = _kx_clause_ok(clause, cleaned, strong_only)
            if ok:
                return {"gloss": clause[:GLOSS_MAX], "book": book,
                        "src": "kangxi-v3f:%d" % _kangxi_line, "cleaned": cleaned}
    return None


def extract_shuowen(entry: dict) -> dict | None:
    """說文原文：截在构形说明处，保留释义原句；段注案语不采。"""
    text = (entry["explanation"] or "").strip("。，,； ")
    if not text:
        return None
    cut = SHUOWEN_CUT.search(text)
    gloss = (text[:cut.start()] if cut else text).strip("。，,； ")
    if not gloss or _cjk_count(gloss) < 2:
        return None
    return {"gloss": gloss[:GLOSS_MAX], "book": "說文",
            "src": "shuowen-duanzhu:%s:%d" % (entry["file"], entry["line"]),
            "cleaned": entry["explanation"]}


def extract_means(rows: list[dict]) -> dict | None:
    """书证层兜底：挑首条过强训释过滤的 quote；沿用其 book/src/confidence。"""
    order = {"high": 0, "medium": 1, "low": 2}
    cand = sorted(
        (r for r in rows if _means_ok(r["quote"])),
        key=lambda r: order.get(r["confidence"], 3))
    if not cand:
        return None
    r = cand[0]
    return {"gloss": r["quote"][:GLOSS_MAX], "book": r["book"] or "康熙字典",
            "src": r["src"], "cleaned": "", "means_conf": r["confidence"]}


def _means_ok(quote: str) -> bool:
    """书证层兜底过滤：剔纯音切 / 编者按语 / 古文标目；其余训释短语皆收。

    不强加强谓词：书证层前轮已人工/流水线筛过一道，此处只挡注音冒充释义。
    """
    core = BRACKET_RE.sub("", quote).strip()
    residual = _residual_after_fanqie(core)
    if not quote or PHONETIC_ONLY.match(core) or _cjk_count(residual) < 2:
        return False
    if EDITORIAL_RE.search(quote):
        return False
    if quote.startswith("〔古文〕") or quote.startswith("古文"):
        return False
    return True


def extract_swt(entry: dict) -> dict | None:
    """旧藏说文表兜底：取說文原文句前缀；锚点回本地旧藏行号。"""
    text = (entry["gloss"] or "").strip("。，,； ")
    if not text or "□" in text:
        return None
    cut = SHUOWEN_CUT.search(text)
    gloss = (text[:cut.start()] if cut else text).strip("。，,； ")
    if not gloss or _cjk_count(gloss) < 2:
        return None
    return {"gloss": gloss[:GLOSS_MAX], "book": "說文",
            "src": "shuowen-legacy:%d" % entry["line"],
            "cleaned": entry["gloss"], "means_conf": "low"}


# 运行期回填当前行号（extract_kangxi 闭包取行号用）。
_kangxi_line = 0


def classify_gap_reason(kx_body: str | None, sw_entry: dict | None, ch: str,
                        swt_present: bool = False) -> str:
    """取不到释义时落具体原因桶。"""
    if kx_body is None and sw_entry is not None:
        return "说文条残"
    if kx_body is None and not swt_present:
        # 公版字书未收，仅见于旧藏清单 / 玉篇字头，归生僻异体桶。
        return "生僻异体"
    cleaned = _strip_pua(HEADER_RE.sub("", kx_body or ""))
    if _cjk_count(cleaned) < 2:
        # 扩展区罕用字形、条目近乎空壳，归生僻异体桶。
        o = ord(ch)
        if o >= 0x3400:
            return "生僻异体"
        return "康熙条残"
    return "仅音无义"


# ---------------------------------------------------------------------------
# 主流程
# ---------------------------------------------------------------------------

def build() -> dict:
    global _kangxi_line

    _raw, _old_order, old_heads = load_existing_cn()
    gap_heads = load_gap_heads()
    pin_table = load_pinyin_map(PIN_TXT, 1)
    legacy_pin = load_pinyin_map(LEGACY_TXT, 1)

    kangxi = load_kangxi()
    shuowen = load_shuowen()
    means = load_means()
    swt = load_swt()
    usage = load_headset(USAGE_TXT)
    syp = load_syp_heads()
    legacy_heads = set(legacy_pin)

    new_rows: list[list[str]] = []
    gap_rows: list[list[str]] = []
    stats = {
        "before": len(old_heads),
        "def_kangxi": 0, "def_shuowen": 0, "def_means": 0, "def_swt": 0,
        "py_table": 0, "py_legacy": 0, "py_shuowen": 0, "py_missing": 0,
        "gap": {}, "pr_hdic_head": 0,
        # 库存清单命中（无公版训释，仅登记核对，不取其正文）。
        "inv_usage": 0, "inv_legacy": 0, "inv_swt": 0, "inv_syp": 0,
        # 源耗尽判据：各源逐行/逐文件过完后的去重前条数。
        "src_kangxi": len(kangxi), "src_shuowen": len(shuowen),
        "src_means": len(means), "src_swt": len(swt),
        "src_usage": len(usage), "src_legacy": len(legacy_heads),
        "src_syp": len(syp),
    }

    # 候选次序（确定性、幂等）：康熙底本行序 → 说文 JSON 文件名序 → 书证层 →
    # 旧藏说文表 → 其余库存清单（用例层 / 旧库 / 玉篇字头），清单头只进 gap。
    ordered: list[str] = []
    seen: set[str] = set()

    def _add(ch: str) -> None:
        if ch not in old_heads and ch not in seen:
            ordered.append(ch)
            seen.add(ch)

    for ch in kangxi:
        _add(ch)
    for ch in sorted(shuowen):
        _add(ch)
    for ch in sorted(means):
        _add(ch)
    for ch in sorted(swt):
        _add(ch)
    for ch in sorted(usage | legacy_heads | syp):
        _add(ch)

    for ch in ordered:
        kx = kangxi.get(ch)
        sw = shuowen.get(ch)

        pick: dict | None = None
        def_source = ""
        if kx is not None:
            _kangxi_line = kx["line"]
            pick = extract_kangxi(kx["body"])
            if pick:
                def_source = "kangxi"
        if pick is None and sw is not None:
            pick = extract_shuowen(sw)
            if pick:
                def_source = "shuowen"
        if pick is None and ch in means:
            pick = extract_means(means[ch])
            if pick:
                def_source = "means"
        if pick is None and ch in swt:
            pick = extract_swt(swt[ch])
            if pick:
                def_source = "swt"

        if pick is None:
            if ch in gap_heads:
                continue  # 既有台账已登记，不重复追加
            reason = classify_gap_reason(kx["body"] if kx else None, sw, ch,
                                          ch in swt)
            in_old = "1" if ch in legacy_pin else "0"
            gap_rows.append([ch, in_old, "0", "", reason])
            stats["gap"][reason] = stats["gap"].get(reason, 0) + 1
            if ch in syp:
                stats["pr_hdic_head"] += 1
                stats["inv_syp"] += 1
            if ch in usage:
                stats["inv_usage"] += 1
            if ch in legacy_heads:
                stats["inv_legacy"] += 1
            if ch in swt:
                stats["inv_swt"] += 1
            continue
        if ch in syp:
            stats["pr_hdic_head"] += 1

        # 拼音优先级：既有拼音表 → 旧库读音列 → 说文 pinyin_full；都缺留空并降档。
        py = ""
        py_src = ""
        if ch in pin_table:
            py, py_src = pin_table[ch], "pinyin-table"
        elif ch in legacy_pin:
            py, py_src = legacy_pin[ch], "legacy-dict"
        elif sw and sw["pinyin_full"]:
            py, py_src = sw["pinyin_full"], "shuowen"
        else:
            py_src = "missing"

        if py_src == "pinyin-table":
            stats["py_table"] += 1
        elif py_src == "legacy-dict":
            stats["py_legacy"] += 1
        elif py_src == "shuowen":
            stats["py_shuowen"] += 1
        else:
            stats["py_missing"] += 1

        # 置信度：书证层 / 旧藏兜底沿用其既有档位；直取条目按「成句 + 有音」落 high，
        # 缺音或释义过短降 medium，双缺降 low（补不到拼音不在此列伪造读音）。
        if def_source in ("means", "swt") and pick.get("means_conf") in ("high", "medium", "low"):
            conf = pick["means_conf"]
        elif len(pick["gloss"]) >= 4 and py:
            conf = "high"
        elif len(pick["gloss"]) >= 4 or py:
            conf = "medium"
        else:
            conf = "low"

        mean = "%s 〔%s｜%s｜%s〕" % (
            _clean_cell(pick["gloss"]), _clean_cell(pick["book"]),
            pick["src"], conf)
        new_rows.append([ch, _clean_cell(py), mean])
        stats["def_" + def_source] += 1

    stats["after"] = stats["before"] + len(new_rows)
    stats["new"] = len(new_rows)
    stats["gap_new"] = len(gap_rows)
    stats["src_pool"] = len(ordered)
    return {"new_rows": new_rows, "gap_rows": gap_rows, "stats": stats,
            "old_raw": _raw}


def write_outputs(new_rows: list[list[str]], gap_rows: list[list[str]]) -> None:
    """追加写盘：既有字节原样保留，新行补到文件末尾；gap 同样只追加。"""
    if new_rows:
        with open(CN_TSV, "rb") as f:
            raw = f.read()
        if not raw.endswith(b"\n"):
            raw += b"\n"
        body = "".join("\t".join(r) + "\n" for r in new_rows)
        with open(CN_TSV, "wb") as f:
            f.write(raw + body.encode("utf-8"))

    if gap_rows:
        # 追加模式：先保证既有文件末尾换行，再补新行；既有行一字不动。
        if os.path.exists(GAP_TSV):
            with open(GAP_TSV, "rb") as f:
                tail = f.read()
            if tail and not tail.endswith(b"\n"):
                with open(GAP_TSV, "ab") as f:
                    f.write(b"\n")
        body = "".join("\t".join(r) + "\n" for r in gap_rows)
        with open(GAP_TSV, "a", encoding="utf-8") as f:
            f.write(body)


# ---------------------------------------------------------------------------
# 抽样自检：释义为回源行子串 + 锚点行号指对字头
# ---------------------------------------------------------------------------

def _resolve_anchor(src: str) -> tuple[str, str]:
    """锚点 → (源类型, 定位串)。"""
    if src.startswith("kangxi-v3f:"):
        return "kangxi", src.split(":", 1)[1]
    if src.startswith("shuowen-duanzhu:"):
        return "shuowen", src.split(":", 1)[1]
    if src.startswith("shuowen-legacy:"):
        return "swt", src.split(":", 1)[1]
    return "unknown", src


def load_anchored_rows() -> list[list[str]]:
    """读回已落盘的本批字头（mean 带本生成器锚点后缀）；幂等二跑时用于复验。"""
    rows: list[list[str]] = []
    if not os.path.exists(CN_TSV):
        return rows
    with open(CN_TSV, encoding="utf-8") as f:
        for line in f:
            if line.startswith("#") or not line.strip():
                continue
            c = line.rstrip("\n").split("\t")
            if len(c) != 3 or " 〔" not in c[2]:
                continue
            tag = c[2].rsplit(" 〔", 1)[1].rstrip("〕")
            src = tag.split("｜")[1] if "｜" in tag else ""
            if src.startswith(("kangxi-v3f:", "shuowen-duanzhu:", "shuowen-legacy:")):
                rows.append(c)
    return rows


def _load_swt_lines() -> dict[int, list[str]]:
    """旧藏说文表行号 → 列；自检回源用，只读一遍。"""
    out: dict[int, list[str]] = {}
    if not os.path.exists(SWT_TXT):
        return out
    with open(SWT_TXT, encoding="utf-8") as f:
        for lineno, raw in enumerate(f, 1):
            out[lineno] = raw.rstrip("\n").split("\t")
    return out


def self_check(new_rows: list[list[str]]) -> list[dict]:
    """按新增总数千分之三分层抽样逐条回源；任一条子串不成立或行号错即 fail。"""
    def block(ch: str) -> int:
        o = ord(ch)
        if 0x4E00 <= o <= 0x9FFF:
            return 0
        if 0x3400 <= o <= 0x4DBF:
            return 1
        return 2

    buckets: list[list[list[str]]] = [[], [], []]
    for r in new_rows:
        buckets[block(r[0])].append(r)

    total = len(new_rows)
    want = max(SAMPLE_MIN, math.ceil(total * SAMPLE_RATE))  # 千分之三，向上取整
    picks: list[list[str]] = []
    for bucket in buckets:
        if not bucket:
            continue
        k = max(0, round(want * len(bucket) / total))
        if k == 0:
            continue
        step = max(1, len(bucket) // k)
        picks.extend(bucket[i] for i in range(0, len(bucket), step)[:k])
    picks = picks[:want]

    swt_lines = _load_swt_lines()
    results: list[dict] = []
    for ch, py, mean in picks:
        suffix = mean.rsplit(" 〔", 1)
        gloss, tag = suffix[0], suffix[1].rstrip("〕") if len(suffix) > 1 else ""
        parts = tag.split("｜")
        src = parts[1] if len(parts) > 1 else ""
        kind, loc = _resolve_anchor(src)
        ok, detail = False, ""
        if kind == "kangxi":
            lineno = int(loc)
            with open(KANGXI_FILE, encoding="utf-8") as f:
                for i, raw in enumerate(f, 1):
                    if i == lineno:
                        cols = raw.rstrip("\n").split("\t")
                        body = _strip_pua(HEADER_RE.sub("", cols[-1]))
                        ok = cols[0].strip() == ch and gloss in body
                        detail = "行%d 字头=%s" % (lineno, cols[0].strip())
                        break
        elif kind == "shuowen":
            fname, _line = loc.rsplit(":", 1)
            data = json.load(open(os.path.join(SHUOWEN_DIR, fname), encoding="utf-8"))
            exp = str(data.get("explanation") or "")
            ok = (data.get("wordhead") or "").strip() == ch and gloss in exp
            detail = "%s 字头=%s" % (fname, (data.get("wordhead") or "").strip())
        elif kind == "swt":
            lineno = int(loc)
            cols = swt_lines.get(lineno, [])
            legacy = cols[1] if len(cols) > 1 else ""
            ok = bool(cols) and cols[0].strip() == ch and gloss in legacy
            detail = "旧藏行%d 字头=%s" % (lineno, cols[0].strip() if cols else "?")
        results.append({"ch": ch, "py": py, "gloss": gloss, "src": src,
                        "book": parts[0] if parts else "", "ok": ok, "detail": detail})
    return results


def main(argv: list[str]) -> int:
    ap = argparse.ArgumentParser(description="D-01 第一段 字头扩容生成器")
    ap.add_argument("--check", action="store_true", help="只跑抽样自检，不写盘")
    args = ap.parse_args(argv)

    built = build()
    new_rows, gap_rows, stats = built["new_rows"], built["gap_rows"], built["stats"]

    # 幂等二跑追加为 0 时，复验对象取回落盘的本批锚点行，保证自检始终有样本。
    check_rows = new_rows or load_anchored_rows()
    stats["anchored_cohort"] = len(check_rows)
    checks = self_check(check_rows)
    fail = [r for r in checks if not r["ok"]]

    os.makedirs(os.path.dirname(EVIDENCE), exist_ok=True)
    with open(EVIDENCE, "w", encoding="utf-8") as f:
        json.dump({"stats": stats, "checks": checks}, f, ensure_ascii=False, indent=2)

    print("DICT-CN-EXPAND: 既有 %d → 追加 %d → 合计 %d；gap 新增 %d"
          % (stats["before"], stats["new"], stats["after"], stats["gap_new"]))
    print("  释义源：康熙 %d / 说文 %d" % (stats["def_kangxi"], stats["def_shuowen"]))
    print("  拼音：拼音表 %d / 旧库 %d / 说文 %d / 缺音 %d"
          % (stats["py_table"], stats["py_legacy"], stats["py_shuowen"], stats["py_missing"]))
    print("  gap 桶：%s" % json.dumps(stats["gap"], ensure_ascii=False))
    print("  自检：%d 条抽样，失败 %d" % (len(checks), len(fail)))
    for r in checks:
        print("    %s %s｜%s｜%s" % ("OK " if r["ok"] else "FAIL",
                                    r["ch"], r["src"], r["detail"]))

    if args.check:
        return 1 if fail else 0

    write_outputs(new_rows, gap_rows)
    print("  已追加写盘（既有前缀字节未改）。")
    return 1 if fail else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
