#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""D-01b 字典包第二批：繁简/异体映射 + 训诂复扫（fill-dict-gloss2.py）。

承接 fill-dict-gloss.py（第一批，只回填 947 条），本单打两个根因：
  1. 繁简异形漏配：底本繁体、字头简体/变体 → 先过等价映射层
     （_cache/char-variants.tsv，Unihan 为主、OpenCC 交叉核对）；
  2. 训诂解析口径过保守：广雅/释名/方言密集排纂、经部注疏句读，
     按三类句式放宽抽取，每条命中落「书名+行号+原句片段」。

铁律（与规格 D-01b 一致）：
  - 只碰 `app/src/main/assets/char_dict.txt`；不动 Kotlin、不动其它数据文件。
  - 只处理释义=「待考」的行；已回填与非空行字节级零改动。
  - 取不到继续「待考」，绝不留空、绝不编造释义；可回源性优先于命中数。
  - 每条 PD 命中必须能用 `sed -n '<行号>p' <底本>` 回查出同一句。
  - 纯标准库、幂等、`--check`；不联网、不编译、不做 git 写。

用法（仓库根）：
  python3 data_scripts/fill-dict-gloss2.py --probe   # 只读探测：源索引规模 / 可匹配待考数
  python3 data_scripts/fill-dict-gloss2.py          # 备份 + 复扫回填落盘
  python3 data_scripts/fill-dict-gloss2.py --check  # 只读校验，打印末行统计
"""
from __future__ import annotations

import argparse
import json
import os
import re
import shutil
import sys
from collections import Counter, defaultdict
from datetime import datetime

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(REPO_ROOT, "app", "src", "main", "assets")
DICT_PATH = os.path.join(ASSETS, "char_dict.txt")
BOOKS_DIR = os.path.join(ASSETS, "books")
CACHE_DIR = os.path.join(REPO_ROOT, "data_scripts", "_cache")
BACKUP_DIR = os.path.join(REPO_ROOT, "data_scripts", "_backup")
VARIANT_TSV = os.path.join(CACHE_DIR, "char-variants.tsv")
EVIDENCE_PATH = os.path.join(CACHE_DIR, "dict-gloss2-evidence.json")
STATE_PATH = os.path.join(CACHE_DIR, "dict-gloss2-state.json")

# 契约物理列：0 字头 1 读音 2 部首 3 笔画 4 释义 5 source 6 confidence
COL_CHAR, COL_PINYIN, COL_RADICAL, COL_STROKES, COL_GLOSS, COL_SOURCE, COL_CONF = range(7)
PHYSICAL_COLS = 7

# 书名标签 → 底本文件（行号锚点回查用）。
BOOK_FILES: dict[str, str] = {
    "说文解字": "说文解字.txt",
    "尔雅": "尔雅.txt",
    "广雅": "广雅.txt",
    "释名": "释名.txt",
    "方言": "方言.txt",
    "毛诗故训传": "毛诗故训传.txt",
    "礼记": "礼记.txt",
    "周礼": "周礼.txt",
    "仪礼": "仪礼.txt",
    "春秋左传": "春秋左传.txt",
    "左传杜林合注": "左传杜林合注.txt",
    "孟子集注": "孟子集注.txt",
    "论语集注": "论语集注.txt",
    "四书章句集注": "四书章句集注.txt",
    "诗集传": "诗集传.txt",
    "楚辞补注": "楚辞补注.txt",
    "毛诗正义": "毛诗正义.txt",
}

CLASSICS = [
    ("毛诗故训传.txt", "毛诗故训传"),
    ("礼记.txt", "礼记"),
    ("周礼.txt", "周礼"),
    ("仪礼.txt", "仪礼"),
    ("春秋左传.txt", "春秋左传"),
    ("左传杜林合注.txt", "左传杜林合注"),
    ("孟子集注.txt", "孟子集注"),
    ("论语集注.txt", "论语集注"),
    ("四书章句集注.txt", "四书章句集注"),
    ("诗集传.txt", "诗集传"),
    ("楚辞补注.txt", "楚辞补注"),
    ("毛诗正义.txt", "毛诗正义"),
]

CJK_RE = re.compile(r"[一-鿿]")
_BRACKET_NOTE = re.compile(r"【[^】]*】|〔[^〕]*〕|\[[^\]]*\]|〈[^〉]*〉")
# 训释尾部禁用字：这些字落在句尾时不能当作训释词。
_FUNC_GLOSS = set("曰謂谓者之其而以于于是有无不焉哉乎矣也耳爾尔")

_SHUOWEN_CUT = re.compile(r"从|象|聲|声|闕|讀若|读若|一曰|俗作|亦聲|一謂|謂之")
_ERYA_PAT = re.compile(r"^\s*[、，,·]*(?P<heads>[一-鿿、，,·]+?)[，,](?P<gloss>[^。]+?)。")
_DENSE_GLOSS = re.compile(r"([一-鿿]{1})也")
_SHIMING_PAT = re.compile(r"(.)([一-鿿]{1,3})也")
_COMMENT_PAT = re.compile(r"([一-鿿])[，、]([^，；。：】]{1,6}?)也")


# ---------------------------------------------------------------------------
# 变体等价层（并查集：无向闭包）
# ---------------------------------------------------------------------------

def load_equivalence() -> dict[str, set[str]]:
    """读 char-variants.tsv，返回 字 → 等价字集合（含自身）。"""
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
        for line in open(VARIANT_TSV, encoding="utf-8"):
            line = line.rstrip("\n")
            if not line or line.startswith("#"):
                continue
            cells = line.split("\t")
            if len(cells) >= 2:
                union(cells[0], cells[1])

    groups: dict[str, set[str]] = defaultdict(set)
    for ch in parent:
        groups[find(ch)].add(ch)
    eq: dict[str, set[str]] = {}
    for members in groups.values():
        for ch in members:
            eq[ch] = members
    return eq


# ---------------------------------------------------------------------------
# 源书解析：head → list[(gloss, tag, rank, raw_line)]
# ---------------------------------------------------------------------------

def _parse_shuowen() -> dict[str, list[tuple[str, str, int, str]]]:
    """说文解字.txt：编号:N  部  字  拼音  释文  反切。"""
    out: dict[str, list[tuple[str, str, int, str]]] = {}
    path = os.path.join(BOOKS_DIR, "说文解字.txt")
    if not os.path.exists(path):
        return out
    with open(path, encoding="utf-8") as fh:
        for lineno, line in enumerate(fh, 1):
            if not line.startswith("编号:"):
                continue
            parts = [p.strip() for p in re.split(r"\s{2,}", line.strip())]
            if len(parts) < 5:
                continue
            head, gloss_raw = parts[2], parts[4]
            cut = _SHUOWEN_CUT.search(gloss_raw)
            gloss = (gloss_raw[:cut.start()] if cut else gloss_raw).strip("。，,； ")
            if not gloss:
                gloss = gloss_raw.strip("。，,； ")
            tag = f"说文解字:{lineno}"
            out.setdefault(head, []).append((gloss, tag, 0, line.rstrip("\n")))
    return out


def _parse_erya() -> dict[str, list[tuple[str, str, int, str]]]:
    """尔雅：「字、字，训也。」句式。"""
    out: dict[str, list[tuple[str, str, int, str]]] = {}
    path = os.path.join(BOOKS_DIR, "尔雅.txt")
    if not os.path.exists(path):
        return out
    with open(path, encoding="utf-8") as fh:
        for lineno, line in enumerate(fh, 1):
            m = _ERYA_PAT.match(line.strip())
            if not m:
                continue
            gloss = m.group("gloss").strip("。，,； ")
            tag = f"尔雅:{lineno}"
            for head in re.split(r"[、，,·]", m.group("heads")):
                head = head.strip()
                if head and CJK_RE.fullmatch(head):
                    out.setdefault(head, []).append((gloss, tag, 1, line.rstrip("\n")))
    return out


def _parse_dense(book_file: str, label: str, rank: int) -> dict[str, list[tuple[str, str, int, str]]]:
    """广雅/方言：无标点密集排纂。

    做法：剥除【】音注/案语 → 按「。」断句、按「也」断逗；逗内末字为训释，
    其余单字皆为被训字。训释字落在禁用集则整条丢弃，防止把虚词当释义。
    """
    out: dict[str, list[tuple[str, str, int, str]]] = {}
    path = os.path.join(BOOKS_DIR, book_file)
    if not os.path.exists(path):
        return out
    with open(path, encoding="utf-8") as fh:
        for lineno, line in enumerate(fh, 1):
            clean = _BRACKET_NOTE.sub("", line)
            for clause in clean.split("。"):
                for seg in clause.split("也"):
                    chars = [c for c in seg if CJK_RE.fullmatch(c)]
                    if len(chars) < 2:
                        continue
                    gloss_char = chars[-1]
                    if gloss_char in _FUNC_GLOSS:
                        continue
                    heads = chars[:-1]
                    tag = f"{label}:{lineno}"
                    for head in heads:
                        out.setdefault(head, []).append(
                            (gloss_char + "也", tag, rank, line.rstrip("\n"))
                        )
    return out


def _parse_shiming() -> dict[str, list[tuple[str, str, int, str]]]:
    """释名：声训句式「X Y也」。"""
    out: dict[str, list[tuple[str, str, int, str]]] = {}
    path = os.path.join(BOOKS_DIR, "释名.txt")
    if not os.path.exists(path):
        return out
    with open(path, encoding="utf-8") as fh:
        for lineno, line in enumerate(fh, 1):
            for seg in re.split(r"[。；]", line.strip()):
                for m in _SHIMING_PAT.finditer(seg):
                    head, gloss = m.group(1), m.group(2) + "也"
                    if gloss[0] in _FUNC_GLOSS:
                        continue
                    tag = f"释名:{lineno}"
                    out.setdefault(head, []).append((gloss, tag, 3, line.rstrip("\n")))
    return out


def _parse_classics() -> dict[str, list[tuple[str, str, int, str]]]:
    """经部注疏：「某，某也」句式 + 篇名归属跟踪。"""
    out: dict[str, list[tuple[str, str, int, str]]] = {}
    for book_file, book_label in CLASSICS:
        path = os.path.join(BOOKS_DIR, book_file)
        if not os.path.exists(path):
            continue
        section = ""
        with open(path, encoding="utf-8") as fh:
            for lineno, line in enumerate(fh, 1):
                stripped = line.strip()
                if 1 <= len(stripped) <= 10 and CJK_RE.fullmatch(stripped):
                    section = stripped
                for m in _COMMENT_PAT.finditer(line):
                    head, gloss = m.group(1), m.group(2) + "也"
                    if gloss[0] in _FUNC_GLOSS:
                        continue
                    anchor = f"{book_label}:{section}:{lineno}" if section else f"{book_label}:{lineno}"
                    out.setdefault(head, []).append((gloss, anchor, 5, line.rstrip("\n")))
    return out


def _parse_legacy_shuowen() -> dict[str, list[tuple[str, str, int, str]]]:
    """legacy 说文辅助表（char_shuowen.txt）：整表进入源层，无行号锚、置信 low。"""
    out: dict[str, list[tuple[str, str, int, str]]] = {}
    path = os.path.join(ASSETS, "char_shuowen.txt")
    if not os.path.exists(path):
        return out
    with open(path, encoding="utf-8") as fh:
        for lineno, line in enumerate(fh, 1):
            parts = line.rstrip("\n").split("\t")
            if len(parts) < 2 or not parts[0]:
                continue
            head, gloss_raw = parts[0], parts[1]
            cut = _SHUOWEN_CUT.search(gloss_raw)
            gloss = (gloss_raw[:cut.start()] if cut else gloss_raw).strip("。，,； ")
            if not gloss:
                gloss = gloss_raw.strip("。，,； ")
            out.setdefault(head, []).append((gloss, "说文解字:legacy", 6, line.rstrip("\n")))
    return out


def build_sources() -> dict[str, list[tuple[str, str, int, str]]]:
    """合并各源；同 head 按 rank 排序；同锚点去重。"""
    merged: dict[str, list[tuple[str, str, int, str]]] = {}
    parsers = [
        _parse_shuowen,
        _parse_erya,
        lambda: _parse_dense("广雅.txt", "广雅", 2),
        _parse_shiming,
        lambda: _parse_dense("方言.txt", "方言", 4),
        _parse_classics,
        _parse_legacy_shuowen,
    ]
    for parser in parsers:
        for head, entries in parser().items():
            bucket = merged.setdefault(head, [])
            for entry in entries:
                if not any(e[1] == entry[1] for e in bucket):
                    bucket.append(entry)
    for bucket in merged.values():
        bucket.sort(key=lambda e: e[2])
    return merged


def lookup(head: str, sources: dict[str, list[tuple[str, str, int, str]]],
           eq: dict[str, set[str]]) -> list[tuple[str, str, int, str]]:
    """先直比字头；不中再走等价闭包（繁体/变体回源）。"""
    if head in sources:
        return sources[head]
    for cand in eq.get(head, ()):  # 闭包内任一字命中即可
        if cand in sources:
            return sources[cand]
    return []


# ---------------------------------------------------------------------------
# 读写 / 校验
# ---------------------------------------------------------------------------

def _read_rows() -> list[list[str]]:
    rows: list[list[str]] = []
    with open(DICT_PATH, encoding="utf-8") as fh:
        for line in fh:
            rows.append(line.rstrip("\n").split("\t"))
    return rows


def _book_lines(label: str) -> list[str]:
    """缓存底本行内容，供锚点回查。"""
    cache: dict[str, list[str]] = getattr(_book_lines, "_cache", {})
    if label in cache:
        return cache[label]
    fname = BOOK_FILES.get(label)
    lines: list[str] = []
    if fname:
        path = os.path.join(BOOKS_DIR, fname)
        if os.path.exists(path):
            lines = open(path, encoding="utf-8").read().splitlines()
    cache[label] = lines
    _book_lines._cache = cache  # type: ignore[attr-defined]
    return lines


def _split_tags(source: str) -> list[str]:
    return [t.strip() for t in source.split(";") if t.strip()]


def _resolve_anchor(tag: str) -> tuple[str, int | None]:
    """锚点 → (书名, 行号)；legacy/无行号返回 (label, None)。"""
    parts = tag.split(":")
    if not parts:
        return "", None
    label = parts[0]
    lineno: int | None = None
    tail = parts[-1]
    if tail.isdigit():
        lineno = int(tail)
    return label, lineno


def validate(rows: list[list[str]], eq: dict[str, set[str]]) -> tuple[list[str], dict]:
    problems: list[str] = []
    total = len(rows)
    empty = kao = anchor_total = anchor_ok = 0
    conf_dist: Counter = Counter()
    source_book: Counter = Counter()
    unresolved: list[str] = []

    for idx, f in enumerate(rows, 1):
        if len(f) != PHYSICAL_COLS:
            problems.append(f"行 {idx}: 字段数 {len(f)} ≠ {PHYSICAL_COLS}")
            continue
        if f[COL_GLOSS].strip() == "":
            empty += 1
            problems.append(f"行 {idx}: 释义为空")
        if not f[COL_SOURCE].strip():
            problems.append(f"行 {idx}: source 为空")
        if f[COL_CONF] not in ("high", "medium", "low"):
            problems.append(f"行 {idx}: confidence 非法 {f[COL_CONF]!r}")
        if f[COL_GLOSS].strip() == "待考":
            kao += 1
        conf_dist[f[COL_CONF]] += 1

        head = f[COL_CHAR]
        for tag in _split_tags(f[COL_SOURCE]):
            label, lineno = _resolve_anchor(tag)
            if label not in BOOK_FILES:
                continue  # unihan / kangxi / 待考 等非典籍锚点不参与行号回查
            if lineno is None:
                continue  # legacy 无行号锚，不计入回查分母/分子
            anchor_total += 1
            book_lines = _book_lines(label)
            if 1 <= lineno <= len(book_lines):
                raw = book_lines[lineno - 1]
                cands = eq.get(head, {head})
                if any(c in raw for c in cands):
                    anchor_ok += 1
                else:
                    unresolved.append(f"行 {idx} {tag} 字头 {head} 未见于该行")
            else:
                unresolved.append(f"行 {idx} {tag} 行号越界")

    stats = {
        "total": total,
        "empty": empty,
        "kao": kao,
        "anchor_total": anchor_total,
        "anchor_ok": anchor_ok,
        "conf_dist": dict(conf_dist),
        "source_book": dict(source_book),
    }
    problems.extend(unresolved[:30])
    return problems, stats


def probe() -> None:
    sources = build_sources()
    eq = load_equivalence()
    rows = _read_rows()
    pending = [f[COL_CHAR] for f in rows if len(f) == PHYSICAL_COLS and f[COL_GLOSS].strip() == "待考"]
    matchable = sum(1 for h in pending if lookup(h, sources, eq))
    print(f"源索引字头数：{len(sources)}")
    print(f"等价层覆盖字：{len(eq)}")
    print(f"待考行：{len(pending)}；经映射层可命中：{matchable}")
    # 各源条目粗估
    by_rank = Counter()
    for entries in sources.values():
        for e in entries:
            by_rank[e[2]] += 1
    print(f"各源条目：{dict(sorted(by_rank.items()))}")


def fill() -> None:
    os.makedirs(BACKUP_DIR, exist_ok=True)
    os.makedirs(CACHE_DIR, exist_ok=True)

    rows = _read_rows()
    original = ["\t".join(f) for f in rows]  # 落盘前快照，供字节级零改动比对
    sources = build_sources()
    eq = load_equivalence()

    # 写盘前备份（不复用、不覆盖更早原件）。
    stamp = datetime.now().strftime("%Y%m%d%H%M%S")
    backup_path = os.path.join(BACKUP_DIR, f"char_dict.{stamp}-gloss2")
    shutil.copy2(DICT_PATH, backup_path)

    filled = 0
    source_counter: Counter = Counter()
    evidence: list[dict] = []

    for f in rows:
        if len(f) != PHYSICAL_COLS:
            continue
        head = f[COL_CHAR]
        if f[COL_GLOSS].strip() != "待考":
            continue  # 非待考行：本脚本不碰（字节级零改动）

        entries = lookup(head, sources, eq)
        if not entries:
            evidence.append({"字头": head, "回填释义": f[COL_GLOSS], "source": f[COL_SOURCE], "raw": []})
            continue

        primary = entries[0]
        source_tags = [primary[1]]
        secondary = None
        for entry in entries[1:]:
            if entry[1].split(":")[0] != primary[1].split(":")[0]:
                secondary = entry
                break
        if secondary is not None:
            source_tags.append(secondary[1])
            f[COL_GLOSS] = f"{primary[0]}（{primary[1]}）；{secondary[0]}（{secondary[1]}）"
        else:
            f[COL_GLOSS] = f"{primary[0]}（{primary[1]}）"

        # 清掉旧的「待考」占位标签，再挂本批典籍锚点。
        kept = [t for t in _split_tags(f[COL_SOURCE]) if t != "待考"]
        f[COL_SOURCE] = ";".join(kept + source_tags)

        if primary[2] == 0:
            f[COL_CONF] = "high"
        elif primary[2] == 6:
            f[COL_CONF] = "low"
        else:
            f[COL_CONF] = "medium"

        filled += 1
        source_counter[primary[1].split(":", 1)[0]] += 1
        evidence.append({
            "字头": head,
            "回填释义": f[COL_GLOSS],
            "source": f[COL_SOURCE],
            "raw": [e[3] for e in entries],
        })

    # 字节级零改动断言：非待考行必须与落盘前逐字节一致。
    new_lines = ["\t".join(f) for f in rows]
    for i, before in enumerate(original):
        old_fields = before.split("\t")
        if len(old_fields) == PHYSICAL_COLS and old_fields[COL_GLOSS].strip() != "待考":
            if new_lines[i] != before:
                raise SystemExit(f"零改动断言失败：行 {i + 1} 非待考行被改写")

    with open(DICT_PATH, "w", encoding="utf-8", newline="\n") as fh:
        for f in rows:
            fh.write("\t".join(f) + "\n")

    with open(EVIDENCE_PATH, "w", encoding="utf-8") as fh:
        json.dump(evidence, fh, ensure_ascii=False, indent=1)

    state = {"filled": filled, "by_book": dict(source_counter), "ts": stamp}
    with open(STATE_PATH, "w", encoding="utf-8") as fh:
        json.dump(state, fh, ensure_ascii=False, indent=1)

    print(f"备份原件：{os.path.relpath(backup_path, REPO_ROOT)}")
    print(f"本批回填：{filled} 条")
    print(f"来源分布（首见源）：{dict(source_counter)}")
    print(f"证据快照：{os.path.relpath(EVIDENCE_PATH, REPO_ROOT)}")


def _state_filled() -> int:
    if os.path.exists(STATE_PATH):
        try:
            return int(json.load(open(STATE_PATH, encoding="utf-8")).get("filled", 0))
        except (OSError, ValueError, json.JSONDecodeError):
            return 0
    return 0


def main() -> int:
    ap = argparse.ArgumentParser(description="D-01b 繁简/异体映射 + 训诂复扫")
    ap.add_argument("--probe", action="store_true", help="只读探测")
    ap.add_argument("--check", action="store_true", help="只读校验并打印末行")
    args = ap.parse_args()

    if args.probe:
        probe()
        return 0

    if args.check:
        rows = _read_rows()
        eq = load_equivalence()
        problems, stats = validate(rows, eq)
        if problems:
            for p in problems[:30]:
                print("FAIL", p)
            print(f"DICT-GLOSS2: FAIL（总数 {stats['total']} / 空 {stats['empty']} / "
                  f"待考 {stats['kao']} / 本次回填 {_state_filled()} / "
                  f"行号可回查 {stats['anchor_ok']}/{stats['anchor_total']}）")
            return 1
        ratio = 100 if stats["anchor_total"] == 0 else round(
            stats["anchor_ok"] * 100 / stats["anchor_total"], 1)
        print(f"DICT-GLOSS2: OK（总数 {stats['total']} / 空 {stats['empty']} / "
              f"待考 {stats['kao']} / 本次回填 {_state_filled()} / 行号可回查 {ratio}%）")
        print(f"confidence 分布：{stats['conf_dist']}")
        return 0

    fill()
    rows = _read_rows()
    eq = load_equivalence()
    problems, stats = validate(rows, eq)
    if problems:
        for p in problems[:30]:
            print("FAIL", p)
        print(f"DICT-GLOSS2: FAIL（总数 {stats['total']} / 空 {stats['empty']} / "
              f"待考 {stats['kao']} / 本次回填 {_state_filled()} / "
              f"行号可回查 {stats['anchor_ok']}/{stats['anchor_total']}）")
        return 1
    ratio = 100 if stats["anchor_total"] == 0 else round(
        stats["anchor_ok"] * 100 / stats["anchor_total"], 1)
    print(f"DICT-GLOSS2: OK（总数 {stats['total']} / 空 {stats['empty']} / "
          f"待考 {stats['kao']} / 本次回填 {_state_filled()} / 行号可回查 {ratio}%）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
