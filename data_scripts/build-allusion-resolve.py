#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · 典故未解逐条找源消解生成器（R 轮：出处锚定 / 卷次反查 / 异名闭包 / 多典挂牌）。

为什么是这段
  上一轮 ``build-allusion-lemma.py`` 五路匹配后仍留 9,582 条 ``allusion-lemma-*`` 未解；
  本脚本只做「回仓内原文锚定」，不回写冻结源表，不造出处：
    ① 前缀匹配置信分级（14,348 条既有前缀对）：前 2–6 字窗口 + 虚词切分，
       锚定行 8 字内共现书名 / 人名才记 high；同线共现词条记 medium；仅字面记 low。
    ② 出处缺卷：锚定行号落 ``book_skeleton.tsv`` 区间取卷次；落 ``book_gaps.tsv``
       只标「卷次待考」，不编卷号；骨架未覆盖的书卷次留空。
    ③ 异名无对：既有别称边做传递闭包（A↔B 且 B↔C ⇒ A↔C，链长 ≤2），
       每跳带书证（别名表 book/line/原文子串）；闭包词条必须出现在锚定行内才落 lemma。
    ④ 多典混淆：同词条锚定 ≥2 处不同出处，写多典表交上层裁决，不硬选。

口径（结论全部回原文实数计算；不凭记忆补出处，不把疑似当确定）
  - 只读：``allusion.txt``、两张既有主表、``book_skeleton.tsv``、``book_gaps.tsv``、
    ``books/`` 原文流式逐行（不整书进内存）、人物 / 别称表。
  - 锚定证据 ``evidence`` 必须是锚定行逐字子串；行号 1-based；书名取目录标题。
  - 幂等：落盘按主键排序，行内无随机序；销账时间用固定轮次戳，不写实时钟。
  - 单进程、纯标准库、不联网；不改两张既有主表、其它域、契约与 ``.kt``。

用法（仓库根，串行低优先级）
  nice -n 10 python3 data_scripts/build-allusion-resolve.py            # 生成三表 + 台账销账
  nice -n 10 python3 data_scripts/build-allusion-resolve.py --check     # 重算逐字节比对
  python3 data_scripts/build-allusion-resolve.py --selftest            # 抽样回原文核验

产物（app/src/main/assets/lexicon/allusion/）
  allusion_resolved.tsv      lemma  allusion  book  volume  line  evidence（本轮新消解）
  allusion_polysemy.tsv      lemma  allusion  candidates  note（≥2 出处挂牌）
  allusion_prefix_audit.tsv  allusion_id  allusion  lemma  lemma_id  tier  basis
台账：app/src/main/assets/_unresolved/allusion.tsv（仅回写本脚本段）；
      销账留痕 _retired：扁平台账 _retired.tsv 已废弃，现为分片
      _unresolved/_retired/part-*.tsv，本脚本兼容两种输入。
"""

from __future__ import annotations

import argparse
import hashlib
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "app" / "src" / "main" / "assets"
ALLUSION_TXT = ASSETS / "allusion.txt"
LEX_DIR = ASSETS / "lexicon" / "allusion"
FWD_TSV = LEX_DIR / "allusion_lemma.tsv"
REV_TSV = LEX_DIR / "lemma_allusion.tsv"
SKELETON_TSV = ASSETS / "lexicon" / "book_skeleton.tsv"
GAPS_TSV = ASSETS / "lexicon" / "book_gaps.tsv"
BOOKS_DIR = ASSETS / "books"
CATALOG_TSV = BOOKS_DIR / "_catalog.tsv"
LEDGER = ASSETS / "_unresolved" / "allusion.tsv"
RETIRED = ASSETS / "_unresolved" / "_retired.tsv"
RETIRED_DIR = ASSETS / "_unresolved" / "_retired"
PEOPLE_L1 = ASSETS / "people" / "person_l1.txt"
PEOPLE_ALIAS = ASSETS / "people" / "person_alias_src.tsv"
ANCIENT_ALIAS = ASSETS / "map" / "ancient" / "ancient_alias.tsv"
ENTITY_DIR = ASSETS / "entity"

RESOLVED_TSV = LEX_DIR / "allusion_resolved.tsv"
POLYSEMY_TSV = LEX_DIR / "allusion_polysemy.tsv"
AUDIT_TSV = LEX_DIR / "allusion_prefix_audit.tsv"

LEDGER_PREFIX = "allusion-lemma-"
LEGACY_PREFIX = "allusion-legacy-"
FIXED_TS = "2026-12-03T00:00:00Z"  # 幂等固定轮次戳；不写实时钟

# 出处书名 → 仓内目录标题的保守 1:1 别名（沿用 build-allusion.py 核定集 + 本轮机械可定者）。
# 歧义书名（如 韩非子 两个底本）不收进映射，留空交人工。
BOOK_ALIAS = {
    "庄子": "庄子集释",
    "左传": "春秋左传",
    "春秋左传": "春秋左传",
    "诗": "诗经",
    "诗经": "诗经",
    "论语": "论语集注",
    "老子": "老子道德经王弼注",
    "楚辞": "楚辞补注",
    "书": "书经集传",
    "书经": "书经集传",
    "礼": "礼记",
    "礼记": "礼记",
    "春秋": "春秋左传",
    "孟子": "孟子",
    "汉书": "汉书",
    "史记": "史记",
    "后汉书": "后汉书",
}

# 虚词切分表：窗口比对时不作为共现人名 / 书名的切分边界依据，仅记录；
# 典源书名 / 人名共现判定仍以整串子串为准，虚词不参与命中。
STOP_CHARS = set("之乎者也矣焉哉耳尔汝吾余其而以于於则故然乃且若所者")

LEDGER_COLS = ["id", "domain", "subject", "missingFields", "triedSources",
               "nextSources", "retryPolicy", "attempts", "lastAttemptUtc",
               "status", "note"]


# ---------------------------------------------------------------------------
# 基础装载（只读）
# ---------------------------------------------------------------------------

def load_allusions() -> dict[str, dict]:
    """al:##### → 词条 / 拼音 / 释义 / 出处 / 档位 / 源表行号。"""
    recs: dict[str, dict] = {}
    for i, raw in enumerate(ALLUSION_TXT.read_text(encoding="utf-8").splitlines(),
                            start=1):
        if not raw.strip():
            continue
        cols = raw.split("\t")
        if len(cols) != 5:
            raise ValueError(f"allusion.txt:{i} 列数={len(cols)}")
        word, py, defn, src, conf = (c.strip() for c in cols)
        recs[f"al:{i:05d}"] = {"id": f"al:{i:05d}", "line": i, "word": word,
                                "pinyin": py, "defn": defn, "source": src,
                                "conf": conf}
    return recs


def load_pairs() -> tuple[list[dict], dict[str, list[dict]], dict[str, list[dict]]]:
    """既有主表成对行；返回 (forward 行, allusion_id → 行, lemma → 行)。只读不改。"""
    fwd: list[dict] = []
    by_al: dict[str, list[dict]] = {}
    by_lemma: dict[str, list[dict]] = {}
    for raw in FWD_TSV.read_text(encoding="utf-8").splitlines():
        if not raw.strip() or raw.startswith("#"):
            continue
        c = raw.split("\t")
        row = {"allusion_id": c[0], "allusion": c[1], "lemma": c[2],
               "lemma_id": c[3], "type": c[4], "confidence": c[5], "source": c[6]}
        fwd.append(row)
        by_al.setdefault(c[0], []).append(row)
        by_lemma.setdefault(c[2], []).append(row)
    return fwd, by_al, by_lemma


def load_catalog() -> tuple[dict[str, str], dict[str, str]]:
    """文件 → 标题；标题 → 文件（同名标题取字典序首个，确定性）。"""
    file_to_title: dict[str, str] = {}
    title_to_file: dict[str, str] = {}
    for raw in CATALOG_TSV.read_text(encoding="utf-8").splitlines()[1:]:
        c = raw.split("\t")
        if len(c) >= 6 and c[0].endswith(".txt"):
            file_to_title[c[0]] = c[5]
            title_to_file.setdefault(c[5], c[0])
    # 目录缺收时退回文件名去扩展名。
    for fn in sorted(BOOKS_DIR.iterdir()):
        if fn.name.endswith(".txt") and fn.name not in file_to_title:
            file_to_title[fn.name] = fn.name[:-4]
            title_to_file.setdefault(fn.name[:-4], fn.name)
    return file_to_title, title_to_file


def load_skeleton() -> dict[str, list[dict]]:
    """书名 → 区间列表（按 start_line 排序）；区间含 1-based 行号。"""
    sk: dict[str, list[dict]] = {}
    for raw in SKELETON_TSV.read_text(encoding="utf-8").splitlines()[1:]:
        if not raw.strip():
            continue
        c = raw.split("\t")
        if len(c) < 5:
            continue
        book, vol_no, vol_title, start, end = c[0], c[1], c[2], c[3], c[4]
        sk.setdefault(book, []).append(
            {"volume_no": vol_no, "volume_title": vol_title,
             "start": int(start), "end": int(end)})
    for intervals in sk.values():
        intervals.sort(key=lambda r: r["start"])
    return sk


def load_gaps() -> dict[str, set[str]]:
    """书名 → 缺口卷次集合；落缺口只许标「卷次待考」。"""
    gaps: dict[str, set[str]] = {}
    for raw in GAPS_TSV.read_text(encoding="utf-8").splitlines()[1:]:
        if not raw.strip():
            continue
        c = raw.split("\t")
        if len(c) >= 2:
            gaps.setdefault(c[0], set()).add(c[1])
    return gaps


def load_aliases() -> tuple[dict[str, list[dict]], dict[str, list[dict]]]:
    """别称边：alias → [{canonical, book, line, evidence, src}]，反向同形另存。

    每跳书证来自别称表自身的 book/line/原文子串列；entity 表取 name/alias/book/line。
    """
    edges: dict[str, list[dict]] = {}

    def add(alias: str, canon: str, book: str, line: str, evidence: str,
            src: str) -> None:
        alias, canon = alias.strip(), canon.strip()
        if not alias or not canon or alias == canon:
            return
        edges.setdefault(alias, []).append(
            {"canonical": canon, "book": book, "line": line,
             "evidence": evidence, "src": src})

    for raw in PEOPLE_ALIAS.read_text(encoding="utf-8").splitlines()[1:]:
        if not raw.strip():
            continue
        c = raw.split("\t")
        if len(c) >= 5:
            add(c[0], c[1], c[2], c[3], c[4], PEOPLE_ALIAS.name)
    for raw in ANCIENT_ALIAS.read_text(encoding="utf-8").splitlines()[1:]:
        if not raw.strip() or raw.startswith("#"):
            continue
        c = raw.split("\t")
        if len(c) >= 6:
            add(c[0], c[1], c[4], c[5], c[6], ANCIENT_ALIAS.name)
    for ent in sorted(ENTITY_DIR.glob("*.tsv")):
        if "unresolved" in ent.name:
            continue
        lines = ent.read_text(encoding="utf-8").splitlines()
        if not lines or not lines[0].startswith("#"):
            continue
        header = lines[0].lstrip("#").strip().split("\t")
        if "alias" not in header or "name" not in header:
            continue
        ai, ni = header.index("alias"), header.index("name")
        bi = header.index("book") if "book" in header else -1
        li = header.index("line") if "line" in header else -1
        for raw in lines[1:]:
            if not raw.strip():
                continue
            c = raw.split("\t")
            if len(c) > max(ai, ni):
                book = c[bi] if bi >= 0 and len(c) > bi else ""
                line = c[li] if li >= 0 and len(c) > li else ""
                add(c[ai], c[ni], book, line, "", ent.name)
    reverse: dict[str, list[dict]] = {}
    for alias, outs in edges.items():
        for e in outs:
            reverse.setdefault(e["canonical"], []).append(
                {"canonical": alias, "book": e["book"], "line": e["line"],
                 "evidence": e["evidence"], "src": e["src"]})
    return edges, reverse


def load_person_names() -> set[str]:
    """共现人名集合：person_l1 本名 + 别称表别名 / 归属；单字不入集防误命中。"""
    names: set[str] = set()
    for raw in PEOPLE_L1.read_text(encoding="utf-8").splitlines()[1:]:
        c = raw.split("\t")
        if len(c) >= 2 and len(c[1].strip()) >= 2:
            names.add(c[1].strip())
    for raw in PEOPLE_ALIAS.read_text(encoding="utf-8").splitlines()[1:]:
        c = raw.split("\t")
        for col in (0, 1):
            if len(c) > col and len(c[col].strip()) >= 2:
                names.add(c[col].strip())
    return names


# ---------------------------------------------------------------------------
# 书名解析 + 骨架卷次反查
# ---------------------------------------------------------------------------

class Corpus:
    """装载层合集；扫描阶段流式填充锚定命中。"""

    def __init__(self) -> None:
        self.allusions = load_allusions()
        self.word_to_id = {r["word"]: aid for aid, r in self.allusions.items()}
        self.fwd, self.by_al, self.by_lemma = load_pairs()
        self.file_to_title, self.title_to_file = load_catalog()
        self.skeleton = load_skeleton()
        self.gaps = load_gaps()
        self.alias_fwd, self.alias_rev = load_aliases()
        self.names = load_person_names()
        self.hits: dict[str, list[dict]] = {}

    # -- 书名 → 文件 -------------------------------------------------------

    def resolve_book(self, src_name: str) -> str | None:
        """出处书名 → 仓内文件名；对不上返 None（不猜、不编）。"""
        name = src_name.strip()
        if not name or name == "待考":
            return None
        if name in self.title_to_file:
            return self.title_to_file[name]
        if name in BOOK_ALIAS and BOOK_ALIAS[name] in self.title_to_file:
            return self.title_to_file[BOOK_ALIAS[name]]
        # 唯一包含关系：书名是标题子串，或标题是书名子串；多候选判歧义不取。
        by_in: list[str] = []
        for title, fn in self.title_to_file.items():
            if len(name) >= 2 and (name in title or title in name):
                by_in.append(fn)
        if len(by_in) == 1:
            return by_in[0]
        return None

    def skeleton_for(self, file_name: str, title: str) -> list[dict]:
        title_hit = self.skeleton.get(title, [])
        if title_hit:
            return title_hit
        # 骨架书名与目录标题异名：按同一解析器对齐。
        for book, intervals in self.skeleton.items():
            if self.resolve_book(book) == file_name:
                return intervals
        return []

    def volume_of(self, file_name: str, title: str, line_no: int) -> str:
        """行号落骨架区间取卷次；缺口书标「卷次待考」；无骨架留空。"""
        intervals = self.skeleton_for(file_name, title)
        for iv in intervals:
            if iv["start"] <= line_no <= iv["end"]:
                return f'{iv["volume_no"]} {iv["volume_title"]}'.strip()
        if title in self.gaps or any(self.resolve_book(b) == file_name
                                     for b in self.gaps):
            return "卷次待考"
        return ""

    # -- 流式扫描 ----------------------------------------------------------

    def target_words(self) -> set[str]:
        """扫描目标词：未解典故词 + 既有前缀对典故词（其余类型不回源审计）。"""
        words: set[str] = set()
        for al_id in load_ledger_unresolved(self):
            words.add(self.allusions[al_id]["word"])
        for row in self.fwd:
            if row["type"] == "前缀":
                words.add(row["allusion"])
        return words

    def scan(self) -> None:
        """单遍流式扫 books/：桶索引命中；每词至多留 9 条最早锚定行（跨书上限，控内存）。"""
        targets: dict[str, list[str]] = {}
        for word in self.target_words():
            targets.setdefault(_head(word), []).append(word)
        for head in targets:
            targets[head] = sorted(set(targets[head]))

        for fn in sorted(BOOKS_DIR.iterdir()):
            if not fn.name.endswith(".txt"):
                continue
            title = self.file_to_title.get(fn.name, fn.name[:-4])
            with fn.open(encoding="utf-8", errors="ignore") as fh:
                for line_no, raw in enumerate(fh, start=1):
                    line = raw.rstrip("\n").rstrip("\r")
                    if not line.strip():
                        continue
                    words: list[str] = []
                    for i in range(len(line) - 1):
                        bucket = targets.get(line[i:i + 2])
                        if bucket:
                            words.extend(bucket)
                    if line[:1] in targets:
                        words.extend(targets[line[:1]])
                    for word in sorted(set(words)):
                        if word not in line:
                            continue
                        bucket = self.hits.setdefault(word, [])
                        if len(bucket) >= 9:
                            continue
                        bucket.append({"file": fn.name, "title": title,
                                       "line": line_no,
                                       "snippet": line.strip()[:120]})

    # -- 共现判定 ----------------------------------------------------------

    def cooccurs(self, hit: dict, word: str) -> tuple[str, str | None]:
        """锚定行 8 字窗口内共现书名 / 人名；返 (档位依据, 命中名称)。无共现返 ("", None)。"""
        pos = hit["snippet"].find(word)
        if pos < 0:
            return "", None
        lo = max(0, pos - 8)
        hi = min(len(hit["snippet"]), pos + len(word) + 8)
        window = hit["snippet"][lo:hi]
        for title in sorted(self.title_to_file):
            if len(title) >= 2 and title in window:
                return f"窗口8字内共现书名《{title}》", title
        for name in sorted(self.names):
            if name in window:
                return f"窗口8字内共现人名「{name}」", name
        return "", None


def _head(word: str) -> str:
    return word[:2] if len(word) >= 2 else word[:1]


# ---------------------------------------------------------------------------
# 异名传递闭包（链长 ≤2，每跳带书证）
# ---------------------------------------------------------------------------

def closure_lemma(corpus: Corpus, word: str) -> tuple[str | None, list[str]]:
    """A → B（别称边）→ C（既有主表 lemma）；返 (lemma, 书证链)。

    链长 ≤2：第一跳别称（带 book/line/子串），第二跳落到既有成对 lemma。
    闭包结果必须由调用方在锚定行内复核；不在行内不落 lemma。
    """
    evidence: list[str] = []
    # 第一跳：word 是异称 → 正名 B。
    first = corpus.alias_fwd.get(word, [])
    # 反向：word 是正名 → 异称 B（异称再对 lemma 的情形）。
    first += corpus.alias_rev.get(word, [])
    seen: set[str] = set()
    for hop1 in first:
        b = hop1["canonical"]
        if b in seen:
            continue
        seen.add(b)
        ev1 = f"别称边 {word}→{b}（{hop1['src']}"
        if hop1["book"]:
            ev1 += f" {hop1['book']}:{hop1['line']}"
        if hop1["evidence"]:
            ev1 += f" 子串「{hop1['evidence'][:20]}」"
        ev1 += ")"
        # 第二跳：B 本身是既有主表 lemma 键。
        hit_rows = corpus.by_lemma.get(b, [])
        if hit_rows:
            row = hit_rows[0]
            return row["lemma"], [ev1, f"既有成对 {b}↔{row['allusion']}（{row['source']}）"]
        # 第二跳：B 的别称 C 落到主表 lemma。
        for hop2 in corpus.alias_fwd.get(b, []):
            c = hop2["canonical"]
            hit_rows = corpus.by_lemma.get(c, [])
            if hit_rows:
                row = hit_rows[0]
                ev2 = f"别称边 {b}→{c}（{hop2['src']}"
                if hop2["book"]:
                    ev2 += f" {hop2['book']}:{hop2['line']}"
                ev2 += ")"
                return row["lemma"], [ev1, ev2]
    return None, evidence


# ---------------------------------------------------------------------------
# 消解主流程
# ---------------------------------------------------------------------------

def load_resolved_baseline() -> list[dict]:
    """既有 resolved 表回读为基线（幂等：销账后二轮重算不丢已消解条目）。"""
    if not RESOLVED_TSV.exists():
        return []
    out: list[dict] = []
    for raw in RESOLVED_TSV.read_text(encoding="utf-8").splitlines():
        if not raw.strip() or raw.startswith("#"):
            continue
        c = raw.split("\t")
        if len(c) != 6:
            continue
        out.append({"lemma": c[0], "allusion": c[1], "book": c[2],
                    "volume": c[3], "line": int(c[4]), "evidence": c[5],
                    "al_id": "", "closure_ev": [], "src_book": ""})
    return out


def resolve(corpus: Corpus) -> dict:
    unresolved = load_ledger_unresolved(corpus)
    resolved: list[dict] = []
    remaining: dict[str, dict] = {}
    break_stats = {"出处待考": 0, "书名对不上": 0, "原句未命中": 0,
                  "闭包落lemma": 0, "自锚定": 0}

    for al_id, row in unresolved.items():
        rec = corpus.allusions[al_id]
        word = rec["word"]
        src_book = rec["source"].split("·", 1)[0].strip()

        if not src_book or src_book == "待考":
            break_stats["出处待考"] += 1
            remaining[al_id] = reason_row(row, "出处待考",
                "源表未署书名（待考），仓内无源可锚；待外部典故语料回填出处")
            continue

        fn = corpus.resolve_book(src_book)
        if fn is None:
            break_stats["书名对不上"] += 1
            remaining[al_id] = reason_row(row, "书名对不上",
                f"出处书名「{src_book}」对不上仓内书目（异名 / 未收典籍），未猜映射")
            continue

        title = corpus.file_to_title[fn]
        hits = [h for h in corpus.hits.get(word, []) if h["file"] == fn]
        if not hits:
            break_stats["原句未命中"] += 1
            remaining[al_id] = reason_row(row, "原句未命中",
                f"书名「{title}」可对，但原句未在底本命中（异文或未收段落）")
            continue

        anchor = pick_anchor(corpus, hits, word)
        closure, closure_ev = closure_lemma(corpus, word)
        lemma = closure if closure and closure in anchor["snippet"] else word
        if closure:
            break_stats["闭包落lemma"] += 1
        else:
            break_stats["自锚定"] += 1

        volume = corpus.volume_of(fn, title, anchor["line"])
        evidence = lemma if lemma in anchor["snippet"] else word
        resolved.append({"lemma": lemma, "allusion": word, "book": title,
                         "volume": volume, "line": anchor["line"],
                         "evidence": evidence, "al_id": al_id,
                         "closure_ev": closure_ev, "src_book": src_book})

    # 合并既有基线：幂等二轮不丢已消解条目；新条目按 (书,行,词) 去重。
    baseline = load_resolved_baseline()
    base_keys = {(b["book"], b["line"], b["allusion"]) for b in baseline}
    fresh = [e for e in resolved
             if (e["book"], e["line"], e["allusion"]) not in base_keys]
    merged = baseline + fresh
    merged.sort(key=lambda e: (e["book"], e["line"], e["allusion"]))
    return {"resolved": merged, "fresh": fresh, "remaining": remaining,
            "stats": break_stats, "unresolved": unresolved}


def build_polysemy(corpus: Corpus) -> list[dict]:
    """④ 多典混淆：同一 lemma 在既有主表挂到 ≥2 个不同出处书名的典故上。

    只挂牌不硬选：候选逐字取主表 declared source + 典故词，交上层按上下文裁决。
    """
    rows: list[dict] = []
    for lemma, pair_rows in sorted(corpus.by_lemma.items()):
        src_of: dict[str, list[dict]] = {}
        for r in pair_rows:
            src = corpus.allusions.get(r["allusion_id"], {}).get("source", "")
            book = src.split("·", 1)[0].strip() or "待考"
            src_of.setdefault(book, []).append(r)
        if len(src_of) < 2:
            continue
        candidates = []
        for book in sorted(src_of):
            for r in sorted(src_of[book], key=lambda x: x["allusion_id"]):
                candidates.append(f"{book}·{r['allusion']}（{r['allusion_id']}）")
        rows.append({
            "lemma": lemma,
            "allusion": "；".join(sorted({r["allusion"] for r in pair_rows})),
            "candidates": ";".join(candidates),
            "note": f"同词条挂 {len(src_of)} 处出处：{('、'.join(sorted(src_of)))}；未硬选，交上下文裁决"})
    return rows


def pick_anchor(corpus: Corpus, hits: list[dict], word: str) -> dict:
    """优先 8 字窗口共现书名 / 人名的行；否则取最早一行。"""
    for h in hits:
        basis, _ = corpus.cooccurs(h, word)
        if basis:
            return h
    return hits[0]


def reason_row(row: dict, stage: str, reason: str) -> dict:
    """未消解行：missingFields / note 改写为「断在哪一步」，其余要素原样保留。"""
    out = dict(row)
    out["missingFields"] = f"回源锚定未解：断在{stage}；{reason}"
    out["note"] = f"{row['note'].split('；', 1)[0]}；断在哪一步：{stage}｜{reason}"
    out["status"] = "NEW"
    return out


# ---------------------------------------------------------------------------
# 前缀审计（路径①）
# ---------------------------------------------------------------------------

def audit_prefix(corpus: Corpus) -> list[dict]:
    rows: list[dict] = []
    for row in corpus.fwd:
        if row["type"] != "前缀":
            continue
        word = row["allusion"]
        hits = corpus.hits.get(word, [])
        tier = "low"
        basis = "仅字面前缀，仓内原文无共现佐证"
        if hits:
            high_hit = next((h for h in hits if corpus.cooccurs(h, word)[0]), None)
            if high_hit:
                tier = "high"
                basis = corpus.cooccurs(high_hit, word)[0]
            elif any(row["lemma"] in h["snippet"] for h in hits):
                tier = "medium"
                basis = f"同线共现词条「{row['lemma']}」，窗口内无书名 / 人名"
            else:
                basis = "仓内原文命中典故词，但同线无词条、窗口无书名 / 人名"
        else:
            basis = "仓内原文未命中该典故词，前缀对降级"
        rows.append({"allusion_id": row["allusion_id"], "allusion": word,
                     "lemma": row["lemma"], "lemma_id": row["lemma_id"],
                     "tier": tier, "basis": basis})
    rows.sort(key=lambda r: (r["allusion_id"], r["lemma_id"]))
    return rows


# ---------------------------------------------------------------------------
# 台账读取 / 销账回写
# ---------------------------------------------------------------------------

def load_ledger_unresolved(corpus: Corpus) -> dict[str, dict]:
    out: dict[str, dict] = {}
    for raw in LEDGER.read_text(encoding="utf-8").splitlines():
        if not raw.strip() or raw.startswith("#") or raw.startswith("id\t"):
            continue
        c = raw.split("\t")
        if not c[0].startswith(LEDGER_PREFIX):
            continue
        al_id = c[0][len(LEDGER_PREFIX):]
        out[al_id] = {col: (c[i] if i < len(c) else "")
                      for i, col in enumerate(LEDGER_COLS)}
    return out


def render_ledger(corpus: Corpus, result: dict) -> tuple[str, list[dict]]:
    """保留遗留段原样；本脚本段：已消解销账移出，未消解改写断点。"""
    kept: list[str] = []
    for raw in LEDGER.read_text(encoding="utf-8").splitlines():
        if raw.startswith("#") or raw.startswith("id\t"):
            kept.append(raw)
            continue
        c = raw.split("\t")
        if c and c[0].startswith(LEDGER_PREFIX):
            continue
        kept.append(raw)

    retired: list[dict] = []
    remaining_lines: list[str] = []

    for al_id, row in sorted(result["remaining"].items()):
        remaining_lines.append("\t".join(row[c] for c in LEDGER_COLS))
    for e in result["fresh"]:
        al_id = e["al_id"]
        rec = corpus.allusions[al_id]
        retired.append({
            "id": f"{LEDGER_PREFIX}{al_id}", "domain": "allusion",
            "subject": e["allusion"], "retiredFromSource": f"allusion.txt:{rec['line']}",
            "retiredAtUtc": FIXED_TS,
            "note": f"锚定 {e['book']}:{e['line']}；卷次 {e['volume'] or '无骨架'}；"
                    f"证据「{e['evidence']}」"})

    body = kept + remaining_lines
    return "\n".join(body) + "\n", retired


def _retired_shard_files() -> list[Path]:
    """列既有 _retired/part-*.tsv；按文件名排序保证重写顺序可复现。"""
    if not RETIRED_DIR.is_dir():
        return []
    return sorted(p for p in RETIRED_DIR.iterdir()
                  if p.name.startswith("part-") and p.suffix == ".tsv")


def _read_retired_existing() -> list[str]:
    """读既有销账留痕数据行：优先扁平台账；扁平已废弃时读分片全量。

    跳过各文件的注释行与表头行；返回原始数据行（逐字保留，不重排）。
    """
    if RETIRED.exists():
        rows: list[str] = []
        for raw in RETIRED.read_text(encoding="utf-8").splitlines():
            if raw.startswith("#") or raw.startswith("id\t"):
                continue
            rows.append(raw)
        return rows
    rows = []
    for shard in _retired_shard_files():
        for raw in shard.read_text(encoding="utf-8").splitlines():
            if raw.startswith("#") or raw.startswith("id\t"):
                continue
            rows.append(raw)
    return rows


def render_retired(new_retired: list[dict]) -> str:
    existing = _read_retired_existing()
    existing_ids = {r.split("\t")[0] for r in existing}
    cols = ["id", "domain", "subject", "retiredFromSource", "retiredAtUtc", "note"]
    additions = [r for r in new_retired if r["id"] not in existing_ids]
    additions.sort(key=lambda r: r["id"])
    out = ["# _retired.tsv — --sync-ledger 销账留痕；源表已无的 id 从域台账移出，不在此删除。",
           "\t".join(cols)]
    out.extend(existing)
    out.extend("\t".join(r[c] for c in cols) for r in additions)
    return "\n".join(out) + "\n"


# ---------------------------------------------------------------------------
# 渲染 / 写盘
# ---------------------------------------------------------------------------

def render_resolved(rows: list[dict]) -> str:
    body = ["# lemma\tallusion\tbook\tvolume\tline\tevidence"]
    for r in rows:
        body.append("\t".join([r["lemma"], r["allusion"], r["book"],
                               r["volume"], str(r["line"]), r["evidence"]]))
    return "\n".join(body) + "\n"


def render_polysemy(rows: list[dict]) -> str:
    body = ["# lemma\tallusion\tcandidates\tnote"]
    for r in rows:
        body.append("\t".join([r["lemma"], r["allusion"], r["candidates"], r["note"]]))
    return "\n".join(body) + "\n"


def render_audit(rows: list[dict]) -> str:
    body = ["# allusion_id\tallusion\tlemma\tlemma_id\ttier\tbasis"]
    for r in rows:
        body.append("\t".join([r["allusion_id"], r["allusion"], r["lemma"],
                               r["lemma_id"], r["tier"], r["basis"]]))
    return "\n".join(body) + "\n"


def write_outputs(resolved: list[dict], polysemy: list[dict],
                  audit: list[dict], ledger_text: str, retired_text: str) -> None:
    LEX_DIR.mkdir(parents=True, exist_ok=True)
    RESOLVED_TSV.write_text(render_resolved(resolved), encoding="utf-8")
    POLYSEMY_TSV.write_text(render_polysemy(polysemy), encoding="utf-8")
    AUDIT_TSV.write_text(render_audit(audit), encoding="utf-8")
    LEDGER.write_text(ledger_text, encoding="utf-8")
    # 分片化后扁平 _retired.tsv 已废弃：不回写重建，新增留痕由 collect-unresolved 分片流程落盘。
    if not _retired_shard_files():
        RETIRED.write_text(retired_text, encoding="utf-8")


# ---------------------------------------------------------------------------
# 自检：抽样回原文逐字核验
# ---------------------------------------------------------------------------

def selftest(corpus: Corpus, result: dict) -> int:
    import math
    rows = result["resolved"]
    if not rows:
        print("SELFTEST: 本轮无新消解条目，跳过抽样")
        return 0
    k = max(50, math.ceil(len(rows) * 0.003))
    stride = max(1, len(rows) // k)
    sample = rows[::stride][:k]
    errors: list[str] = []
    by_file: dict[str, list[dict]] = {}
    for r in sample:
        by_file.setdefault(r["book"], []).append(r)

    for title, entries in by_file.items():
        fn = corpus.title_to_file.get(title)
        if fn is None:
            errors.append(f"书名「{title}」在目录无文件")
            continue
        path = BOOKS_DIR / fn
        wanted = {e["line"]: e for e in entries}
        seen_lines: set[int] = set()
        with path.open(encoding="utf-8", errors="ignore") as fh:
            for line_no, raw in enumerate(fh, start=1):
                if line_no not in wanted:
                    continue
                seen_lines.add(line_no)
                e = wanted[line_no]
                line = raw.rstrip("\n").rstrip("\r")
                if e["evidence"] not in line:
                    errors.append(f"{title}:{line_no} 证据「{e['evidence']}」非行内子串")
                if e["lemma"] not in line:
                    errors.append(f"{title}:{line_no} lemma「{e['lemma']}」不在行内")
                intervals = corpus.skeleton_for(fn, title)
                if intervals and e["volume"] != "卷次待考":
                    ok = any(iv["start"] <= line_no <= iv["end"]
                             for iv in intervals)
                    if not ok:
                        errors.append(f"{title}:{line_no} 行号不落骨架区间")
        for line_no in wanted:
            if line_no not in seen_lines:
                errors.append(f"{title}:{line_no} 行号在底本不存在")

    if errors:
        for e in errors[:20]:
            print("SELFTEST-FAIL:", e, file=sys.stderr)
        return 1
    print(f"SELFTEST: OK（抽样 {len(sample)} / 新消解 {len(rows)}；证据逐字子串、lemma 行内、卷次落区间）")
    return 0


def sha256_text(text: str) -> str:
    return hashlib.sha256(text.encode("utf-8")).hexdigest()


def main() -> int:
    ap = argparse.ArgumentParser(description="典故未解回源消解生成 / 校验")
    ap.add_argument("--update", action="store_true", help="生成并刷新产物与台账段")
    ap.add_argument("--check", action="store_true", help="重算逐字节比对，漂移退出 1")
    ap.add_argument("--selftest", action="store_true", help="抽样回原文核验")
    args = ap.parse_args()

    corpus = Corpus()
    corpus.scan()
    result = resolve(corpus)
    polysemy = build_polysemy(corpus)
    audit = audit_prefix(corpus)
    ledger_text, retired_new = render_ledger(corpus, result)
    retired_text = render_retired(retired_new)

    resolved_text = render_resolved(result["resolved"])
    polysemy_text = render_polysemy(polysemy)
    audit_text = render_audit(audit)

    if args.selftest:
        return selftest(corpus, result)

    if args.check:
        errors: list[str] = []
        for path, text in ((RESOLVED_TSV, resolved_text), (POLYSEMY_TSV, polysemy_text),
                           (AUDIT_TSV, audit_text), (LEDGER, ledger_text)):
            if not path.exists():
                errors.append(f"缺产物: {path.name}")
                continue
            if path.read_text(encoding="utf-8") != text:
                errors.append(f"{path.name} 与重算不一致（幂等失败）")
        # retired 销账留痕：扁平在则逐字节比对；已分片则核对记录不缺、不重。
        if RETIRED.exists():
            if RETIRED.read_text(encoding="utf-8") != retired_text:
                errors.append("_retired.tsv 与重算不一致（幂等失败）")
        else:
            existing_ids = {r.split("\t")[0] for r in _read_retired_existing()}
            missing = [r["id"] for r in retired_new if r["id"] not in existing_ids]
            if missing:
                errors.append(f"_retired 分片缺销账记录 {len(missing)} 条")
        if errors:
            for e in errors[:20]:
                print("CHECK-FAIL:", e, file=sys.stderr)
            return 1
        print("ALLUSION-RESOLVE: OK（幂等逐字节一致）")
        return 0

    write_outputs(result["resolved"], polysemy, audit,
                  ledger_text, retired_text)
    st = result["stats"]
    print(f"ALLUSION-RESOLVE: OK（新消解 {len(result['resolved'])} / "
          f"多典挂牌 {len(polysemy)} / 前缀审计 {len(audit)}；"
          f"断点 待考 {st['出处待考']} 书名不符 {st['书名对不上']} "
          f"原句未命中 {st['原句未命中']} 闭包 {st['闭包落lemma']}）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
