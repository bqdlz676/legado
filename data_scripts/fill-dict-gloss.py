#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""D-01 字典包第一批：char_dict 空释义回填（fill-dict-gloss.py）。

口径铁律（对应规格 D-01）：
  - 只碰 `app/src/main/assets/char_dict.txt`；不动 allusion.txt / en_dict / person*，
    不动任何 Kotlin 代码。
  - 释义为空的字头，按优先序取公版原文直证：
      1) 《说文解字》（PD 底本 books/说文解字.txt，标 说文解字:<行号>）
      2) 《尔雅》《广雅》《释名》《方言》（标 书名:<行号>）
      3) 经部注疏（毛诗故训传 / 礼记 / 周礼 / 仪礼 / 春秋左传 / 左传杜林合注 /
         孟子集注 / 论语集注 / 四书章句集注 / 诗集传 / 楚辞补注 / 毛诗正义，
         标 书名:篇名:<行号>）
      4) 仓库内 legacy 说文辅助表 char_shuowen.txt（异体重见，标 说文解字:legacy，
         无行号可锚，置信度 low）——仅作说文层兜底，不算 PD 行号直证。
  - 取不到：释义=待考、confidence=low；绝不留空、绝不编造释义。
  - 多义字最多拼两条不同源训释，用「；」分隔，各自带 source。
  - 幂等：已回填行（source 已带本批标签）不再改写；重复执行结果收敛。
  - 纯标准库、不联网；不跑 gradle/gradle/javac/kotlinc；不做 git 写操作。

用法（仓库根）：
  python3 data_scripts/fill-dict-gloss.py --probe     # 只读格式探测，不写盘
  python3 data_scripts/fill-dict-gloss.py            # 备份 + 回填落盘
  python3 data_scripts/fill-dict-gloss.py --check    # 只读校验，打印末行统计
"""
from __future__ import annotations

import argparse
import json
import os
import re
import shutil
import sys
from collections import Counter
from datetime import datetime

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(REPO_ROOT, "app", "src", "main", "assets")
DICT_REL = "char_dict.txt"
DICT_PATH = os.path.join(ASSETS, DICT_REL)
BOOKS_DIR = os.path.join(ASSETS, "books")
BACKUP_DIR = os.path.join(REPO_ROOT, "data_scripts", "_backup")
CACHE_DIR = os.path.join(REPO_ROOT, "data_scripts", "_cache")
EVIDENCE_PATH = os.path.join(CACHE_DIR, "dict-gloss-evidence.json")

# 契约物理列（check-data-contract.py dict_char 映射）：
# 0 字头 1 读音 2 部首 3 笔画 4 释义 5 source 6 confidence
COL_CHAR, COL_PINYIN, COL_RADICAL, COL_STROKES, COL_GLOSS, COL_SOURCE, COL_CONF = range(7)
PHYSICAL_COLS = 7

# 经部注疏：文件名 → 著录书名。篇名按正文内短标题行跟踪。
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

# 说文释文里截断本义、转入字形/读音说明的结构标记。
_SHUOWEN_CUT = re.compile(r"从|象|聲|声|闕|讀若|读若|一曰|俗作|亦聲|一謂|謂之")
# 注疏「某，某也」句式：单字字头 + 1~6 字训释。
_COMMENT_PAT = re.compile(r"([一-鿿])[，、]([^，；。：】]{1,6}?)也")
# 尔雅「字、字，训也。」句式。
_ERYA_PAT = re.compile(r"^[\s　]*([一-鿿、，,·]+)[，,]([^。]+?)。")
# 释名「X也」声训句式（无逗号）。
_SHIMING_PAT = re.compile(r"(.)([一-鿿]{1,4})也")
# 广雅/方言密集排纂：句尾 1~2 字训释 + 也。
_DENSE_GLOSS = re.compile(r"([一-鿿]{1,2})也$")
_BRACKET_NOTE = re.compile(r"【[^】]*】|〔[^〕]*〕|\[[^\]]*\]")

CJK_RE = re.compile(r"[一-鿿]")


# ---------------------------------------------------------------------------
# 源书解析：head → list[(gloss, source_tag, rank, raw_line)]
# rank 越小越优先；同一 head 保留各源首见。
# ---------------------------------------------------------------------------

def _parse_shuowen() -> dict[str, list[tuple[str, str, int, str]]]:
    """说文解字.txt：编号:N   部   字   拼音   释文   反切。"""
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
            # 本义取结构标记之前的首句；截不到再回退整条释文，不删字。
            cut = _SHUOWEN_CUT.search(gloss_raw)
            gloss = gloss_raw[:cut.start()] if cut else gloss_raw
            gloss = gloss.strip("。，,； ")
            if not gloss:
                gloss = gloss_raw.strip("。，,； ")
            tag = f"说文解字:{lineno}"
            out.setdefault(head, []).append((gloss, tag, 0, line.rstrip("\n")))
    return out


def _parse_erya() -> dict[str, list[tuple[str, str, int, str]]]:
    out: dict[str, list[tuple[str, str, int, str]]] = {}
    path = os.path.join(BOOKS_DIR, "尔雅.txt")
    if not os.path.exists(path):
        return out
    with open(path, encoding="utf-8") as fh:
        for lineno, line in enumerate(fh, 1):
            m = _ERYA_PAT.match(line.strip())
            if not m:
                continue
            gloss = m.group(2).strip()
            tag = f"尔雅:{lineno}"
            for head in re.split(r"[、，,·]", m.group(1)):
                head = head.strip()
                if head and CJK_RE.fullmatch(head):
                    out.setdefault(head, []).append((gloss, tag, 1, line.rstrip("\n")))
    return out


def _parse_dense(book_file: str, book_label: str, rank: int) -> dict[str, list[tuple[str, str, int, str]]]:
    """广雅/方言：无标点密集排纂，按「也」切句，句尾 1~2 字为训释，余字为被训字。"""
    out: dict[str, list[tuple[str, str, int, str]]] = {}
    path = os.path.join(BOOKS_DIR, book_file)
    if not os.path.exists(path):
        return out
    with open(path, encoding="utf-8") as fh:
        for lineno, line in enumerate(fh, 1):
            for clause in re.split(r"。", line):
                m = _DENSE_GLOSS.search(clause)
                if not m:
                    continue
                gloss = m.group(1) + "也"
                heads_raw = _BRACKET_NOTE.sub("", clause[:m.start()])
                heads = [c for c in heads_raw if CJK_RE.fullmatch(c)]
                if not heads:
                    continue
                tag = f"{book_label}:{lineno}"
                for head in heads:
                    out.setdefault(head, []).append((gloss, tag, rank, line.rstrip("\n")))
    return out


def _parse_shiming() -> dict[str, list[tuple[str, str, int, str]]]:
    out: dict[str, list[tuple[str, str, int, str]]] = {}
    path = os.path.join(BOOKS_DIR, "释名.txt")
    if not os.path.exists(path):
        return out
    with open(path, encoding="utf-8") as fh:
        for lineno, line in enumerate(fh, 1):
            for seg in re.split(r"[。；]", line.strip()):
                m = _SHIMING_PAT.match(seg)
                if not m:
                    continue
                head, gloss = m.group(1), m.group(2) + "也"
                tag = f"释名:{lineno}"
                out.setdefault(head, []).append((gloss, tag, 3, line.rstrip("\n")))
    return out


def _parse_classics() -> dict[str, list[tuple[str, str, int, str]]]:
    out: dict[str, list[tuple[str, str, int, str]]] = {}
    for book_file, book_label in CLASSICS:
        path = os.path.join(BOOKS_DIR, book_file)
        if not os.path.exists(path):
            continue
        section = ""
        with open(path, encoding="utf-8") as fh:
            for lineno, line in enumerate(fh, 1):
                stripped = line.strip()
                # 短而纯汉字的行视为篇名标题（如「曲礼」「关雎」）。
                if 1 <= len(stripped) <= 10 and CJK_RE.fullmatch(stripped):
                    section = stripped
                for m in _COMMENT_PAT.finditer(line):
                    head, gloss = m.group(1), m.group(2) + "也"
                    anchor = f"{book_label}:{section}:{lineno}" if section else f"{book_label}:{lineno}"
                    out.setdefault(head, []).append((gloss, anchor, 5, line.rstrip("\n")))
    return out


def _parse_legacy_shuowen() -> dict[str, list[tuple[str, str, int, str]]]:
    """legacy 说文辅助表：字 / 说文释文 / 反切 / source / confidence。"""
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
            gloss = gloss_raw[:cut.start()] if cut else gloss_raw
            gloss = gloss.strip("。，,； ") or gloss_raw.strip("。，,； ")
            out.setdefault(head, []).append((gloss, "说文解字:legacy", 6, line.rstrip("\n")))
    return out


def build_sources() -> dict[str, list[tuple[str, str, int, str]]]:
    """合并各源，按 rank 排序；同 head 去重（同 source_tag 只留首见）。"""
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


# ---------------------------------------------------------------------------
# 探测 / 校验 / 回填
# ---------------------------------------------------------------------------

def probe() -> dict:
    """只读探测 char_dict 真实字节与列结构；结论同时打印、返回字典。"""
    info: dict = {"path": os.path.relpath(DICT_PATH, REPO_ROOT)}
    raw = open(DICT_PATH, "rb").read()
    info["bytes"] = len(raw)
    info["nul_count"] = raw.count(b"\x00")
    info["tab_count"] = raw.count(b"\t")
    info["crlf"] = raw.count(b"\r\n")
    info["lf"] = raw.count(b"\n")
    try:
        text = raw.decode("utf-8")
        info["utf8_decode"] = "ok"
    except UnicodeDecodeError as exc:
        info["utf8_decode"] = f"fail: {exc}"
        return info
    lines = text.splitlines()
    info["lines"] = len(lines)
    field_counts = Counter(len(l.split("\t")) for l in lines if l)
    info["field_count_dist"] = dict(field_counts)
    empty = 0
    sources, confs = Counter(), Counter()
    for l in lines:
        f = l.split("\t")
        if len(f) >= PHYSICAL_COLS:
            if f[COL_GLOSS].strip() == "":
                empty += 1
            sources[f[COL_SOURCE]] += 1
            confs[f[COL_CONF]] += 1
    info["empty_gloss"] = empty
    info["source_dist"] = sources.most_common()
    info["confidence_dist"] = confs.most_common()

    # 二进制紧凑层盘点：char_dict 自身文本之外，assets 内 bin 层各自归属。
    info["binary_layers"] = {}
    for bin_name in ("zh_ci.bin", "ci_pinyin.bin", "en_dict.bin"):
        bp = os.path.join(ASSETS, bin_name)
        info["binary_layers"][bin_name] = {
            "present": os.path.exists(bp),
            "bytes": os.path.getsize(bp) if os.path.exists(bp) else 0,
        }
    info["conclusion"] = (
        "char_dict 为 UTF-8 纯文本 TSV（TAB 分隔、LF 换行、无 NUL），物理 7 列；"
        "二进制紧凑层 zh_ci.bin / ci_pinyin.bin / en_dict.bin 独立于本表，"
        "char_dict 自身不含二进制段。"
    )
    return info


def _read_rows() -> list[list[str]]:
    rows: list[list[str]] = []
    with open(DICT_PATH, encoding="utf-8") as fh:
        for line in fh:
            rows.append(line.rstrip("\n").split("\t"))
    return rows


# 本批回源的典籍锚点前缀（与 build_sources 各源 tag 前缀一致）。
_BOOK_TAG_PREFIXES = (
    "说文解字", "尔雅", "广雅", "释名", "方言", "毛诗故训传", "礼记", "周礼",
    "仪礼", "春秋左传", "左传杜林合注", "孟子集注", "论语集注", "四书章句集注",
    "诗集传", "楚辞补注", "毛诗正义",
)


def _book_tags(source: str) -> list[str]:
    """从 source 列拆出本批典籍锚点标签（不含 unihan/kangxi/待考 等旧标签）。"""
    return [t.strip() for t in source.split(";")
            if t.strip().startswith(_BOOK_TAG_PREFIXES)]


def _validate(rows: list[list[str]]) -> tuple[list[str], dict]:
    """校验：列数一致、释义非空、source 非空、confidence 合法。返回违规清单与统计。"""
    problems: list[str] = []
    total = len(rows)
    empty = kan = multi = 0
    source_book = Counter()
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
            kan += 1
        # 多源：同一字头挂了 ≥2 个不同典籍锚点（释义内部引文自带的「；」不算）。
        if len(_book_tags(f[COL_SOURCE])) >= 2:
            multi += 1
        # 来源分桶：按本批标签前缀归类
        for tag in f[COL_SOURCE].split(";"):
            tag = tag.strip()
            if ":" in tag:
                source_book[tag.split(":", 1)[0]] += 1
            elif tag:
                source_book[tag] += 1
    stats = {
        "total": total,
        "empty": empty,
        "kao": kan,
        "multi": multi,
        "source_book": dict(source_book),
    }
    return problems, stats


def fill() -> None:
    os.makedirs(BACKUP_DIR, exist_ok=True)
    os.makedirs(CACHE_DIR, exist_ok=True)

    rows = _read_rows()
    sources = build_sources()

    # 改动前备份：保留最早原件，不覆盖。
    stamp = datetime.now().strftime("%Y%m%d%H%M%S")
    backup_path = os.path.join(BACKUP_DIR, f"char_dict.{stamp}")
    if not any(name.startswith("char_dict.") for name in os.listdir(BACKUP_DIR)):
        shutil.copy2(DICT_PATH, backup_path)
    else:
        # 已有更早备份时，复用最早一份，不重复堆原件。
        earliest = sorted(n for n in os.listdir(BACKUP_DIR) if n.startswith("char_dict."))[0]
        backup_path = os.path.join(BACKUP_DIR, earliest)

    filled = 0
    source_counter: Counter = Counter()

    # 批次字头以备份原件为准（幂等重跑时当前文件已无空释义，不能再扫当前空列）。
    batch_heads: list[str] = []
    with open(backup_path, encoding="utf-8") as fh:
        for line in fh:
            bf = line.rstrip("\n").split("\t")
            if len(bf) >= PHYSICAL_COLS and bf[COL_GLOSS].strip() == "":
                batch_heads.append(bf[COL_CHAR])

    for f in rows:
        if len(f) != PHYSICAL_COLS:
            continue
        head = f[COL_CHAR]
        if f[COL_GLOSS].strip() != "":
            continue  # 已有释义，不动（幂等）
        entries = sources.get(head, [])
        batch_heads.append(head)
        if not entries:
            f[COL_GLOSS] = "待考"
            existing = f[COL_SOURCE].strip()
            f[COL_SOURCE] = f"{existing};待考" if existing else "待考"
            f[COL_CONF] = "low"
            continue

        primary = entries[0]
        source_tags = [primary[1]]
        # 第二条不同源训释（至多一条）。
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

        existing = f[COL_SOURCE].strip()
        f[COL_SOURCE] = ";".join([existing] + source_tags) if existing else ";".join(source_tags)

        # 置信度：说文 PD 直证 high；其余 PD 训释 medium；legacy 兜底 low；待考 low。
        if primary[2] == 0:
            f[COL_CONF] = "high"
        elif primary[2] == 6:
            f[COL_CONF] = "low"
        else:
            f[COL_CONF] = "medium"

        filled += 1
        source_counter[primary[1].split(":", 1)[0]] += 1

    # 落盘：同分隔符、同列序、不新增列。
    with open(DICT_PATH, "w", encoding="utf-8", newline="\n") as fh:
        for f in rows:
            fh.write("\t".join(f) + "\n")

    # 证据快照：从落盘结果 + 源书索引确定性重建（幂等，重跑不丢证据）。
    final = {f[COL_CHAR]: f for f in rows if len(f) == PHYSICAL_COLS}
    evidence: list[dict] = []
    for head in batch_heads:
        row = final[head]
        raw_lines = [e[3] for e in sources.get(head, [])]
        evidence.append({
            "字头": head,
            "原空": "",
            "回填释义": row[COL_GLOSS],
            "source": row[COL_SOURCE],
            "raw": raw_lines,
        })
    with open(EVIDENCE_PATH, "w", encoding="utf-8") as fh:
        json.dump(evidence, fh, ensure_ascii=False, indent=1)

    print(f"备份原件：{os.path.relpath(backup_path, REPO_ROOT)}")
    print(f"本批回填：{filled} 条")
    print(f"来源分布（首见源）：{dict(source_counter)}")
    print(f"证据快照：{os.path.relpath(EVIDENCE_PATH, REPO_ROOT)}")


def main() -> int:
    ap = argparse.ArgumentParser(description="D-01 char_dict 空释义回填")
    ap.add_argument("--probe", action="store_true", help="只读格式探测")
    ap.add_argument("--check", action="store_true", help="只读校验并打印统计末行")
    args = ap.parse_args()

    if args.probe:
        info = probe()
        for key, val in info.items():
            print(f"{key}: {val}")
        return 0

    if args.check:
        rows = _read_rows()
        problems, stats = _validate(rows)
        if problems:
            for p in problems[:30]:
                print("FAIL", p)
            print(f"DICT-GLOSS: FAIL（总数 {stats['total']} / 空 {stats['empty']} / "
                  f"待考 {stats['kao']} / 多源 {stats['multi']}）")
            return 1
        print(f"DICT-GLOSS: OK（总数 {stats['total']} / 空 {stats['empty']} / "
              f"待考 {stats['kao']} / 多源 {stats['multi']}）")
        return 0

    fill()
    # 回填后自检一遍，再打印末行。
    rows = _read_rows()
    problems, stats = _validate(rows)
    if problems:
        for p in problems[:30]:
            print("FAIL", p)
        print(f"DICT-GLOSS: FAIL（总数 {stats['total']} / 空 {stats['empty']} / "
              f"待考 {stats['kao']} / 多源 {stats['multi']}）")
        return 1
    print(f"DICT-GLOSS: OK（总数 {stats['total']} / 空 {stats['empty']} / "
          f"待考 {stats['kao']} / 多源 {stats['multi']}）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
