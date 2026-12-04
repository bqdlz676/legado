#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · 卷/篇级骨架台账生成器（只派生目录级台账，不改 ``books/`` 本体）。

为什么是这段
  规格「卷篇骨架」：把包内前四史、资治通鉴、诸子、类书政书、四大名著等大书
  按原文卷/篇/回切开，抽出可被检索层直接吃的结构（篇名、卷次、起止行号、
  字符数），并点名缺卷缺页。本表只到卷篇骨架，不重复抽条目（条目级已由
  ``lexicon/leishu``、``lexicon/dianzhang`` 承载）。

口径
  - 源书全部逐行只读，流式两遍扫描：第一遍找卷篇标题行，第二遍累计字符数；
    不把整部大书读进内存。纯标准库；不联网；不回写源书。
  - ``volume_no``：原文卷次译阿拉伯数字（卷一→1）；无卷次的按篇/回/章次。
  - ``volume_title``：原文逐字，仅去行首空白与行尾换行；不改写、不合并卷。
  - ``char_count``：区间内去掉全部空白（空格/制表/换行/全角空格）后的字符数。
  - 目录（TOC）剔除：开篇连续成排的标题行（下一行仍是标题）判为目录，不进台账；
    正文标题下一行是散文，予以保留。正文内同题重复行、考证行剔除。
  - 幂等：落盘顺序固定（按源书物理行号），行内无时间戳、无随机序；连跑两次
    两表字节不变。
  - 缺口五类（``book_gaps.tsv`` reason 枚举）：缺卷 / 缺页 / 残文 /
    卷次跳号 / 卷目与正文不符。本脚本机械判得出的是卷次跳号与缺页；
    残文、卷目与正文不符由人工/后续单复核登记。

用法（仓库根，串行低优先级）
  nice -n 10 python3 data_scripts/build-book-skeleton.py            # 生成两表
  nice -n 10 python3 data_scripts/build-book-skeleton.py --check     # 抽样自检
  python3 data_scripts/build-book-skeleton.py --update              # 同上生成

退出码：0=通过 | 1=自检失败 | 2=参数/环境错
"""
from __future__ import annotations

import argparse
import os
import random
import re
import sys

# ---------------------------------------------------------------------------
# 路径常量：脚本位于 ``data_scripts/``，仓库根为其上一级。
# 为什么写死相对仓库根：台账落位契约要求 ``assets/lexicon/``，随仓库移动不漂移。
REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
BOOKS_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "books")
LEX_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "lexicon")
SKELETON_TSV = os.path.join(LEX_DIR, "book_skeleton.tsv")
GAPS_TSV = os.path.join(LEX_DIR, "book_gaps.tsv")

SKELETON_HEADER = ["book", "volume_no", "volume_title", "start_line",
                    "end_line", "char_count", "note"]
GAPS_HEADER = ["book", "expect_volume", "reason", "evidence_line"]

VALID_REASONS = {"缺卷", "缺页", "残文", "卷次跳号", "卷目与正文不符"}

# 中文数字解析：支持到千位（卷一千）。
_CN_DIGIT = {"〇": 0, "零": 0, "一": 1, "二": 2, "两": 2, "三": 3, "四": 4,
             "五": 5, "六": 6, "七": 7, "八": 8, "九": 9}


def cn_to_int(text: str) -> int | None:
    """把中文卷次号译成整数；无法解析返回 None。

    支持：十 / 百 / 千 组合，如 一百三十、二百九十四、一千。
    """
    text = text.strip()
    if not text:
        return None
    if text.isdigit():  # 阿拉伯数字直通（如初学记目录 卷01）。
        return int(text)
    total, section, digit = 0, 0, None
    for ch in text:
        if ch in _CN_DIGIT:
            digit = _CN_DIGIT[ch]
        elif ch == "十":
            section += (digit or 1) * 10
            digit = None
        elif ch == "百":
            section += (digit or 1) * 100
            digit = None
        elif ch == "千":
            section += (digit or 1) * 1000
            digit = None
        else:
            return None
    if digit is not None:
        section += digit
    return total + section


# ---------------------------------------------------------------------------
# 底本配置。
# kind 说明：
#   juan  卷次标题，正则组 1 为中文卷次；组 2 为上下分卷后缀；组 3 为题名残段。
#   pian  篇次标题（诸子），组 1 篇名，组 2 中文篇次。
#   hui   回目标题（小说），组 1 中文回次，组 2 回目题名。
#   zhang 章次标题（老子），组 1 中文章次。
# pattern 全部锚定行首；标题行首空白在比对前剥离。
BOOKS: list[dict] = [
    dict(book="史记", file="史记.txt", kind="juan", has_toc=True,
         pattern=r"^\s*[●○]?卷(?:第)?([〇零一二三四五六七八九十百千]+)([上下]?)\s*(.*)$"),
    dict(book="汉书", file="汉书.txt", kind="juan", has_toc=True,
         pattern=r"^\s*前汉书卷([一二三四五六七八九十百]+)([上下]?)\s*(.*)$"),
    dict(book="后汉书", file="后汉书.txt", kind="juan", has_toc=True,
         pattern=r"^\s*(?:后汉书)?[●○]?卷(?:第)?([〇零一二三四五六七八九十百千]+)([上下]?)\s*(.*)$"),
    dict(book="三国志", file="三国志.txt", kind="juan",
         pattern=r"^\s*(魏|蜀|吴)志卷([一二三四五六七八九十百]+)\s*$"),
    dict(book="资治通鉴", file="资治通鉴.txt", kind="juan",
         pattern=r"^\s*●卷第([一二三四五六七八九十百千]+)\s*$"),
    dict(book="荀子", file="荀子.txt", kind="pian", has_toc=True,
         pattern=r"^\s*([一-龥]{2,10})篇第([一二三四五六七八九十百]+)\s*$"),
    dict(book="韩非子", file="韩非子（诸子）.txt", kind="pian",
         pattern=r"^\s*([一-龥]{2,10})第([一二三四五六七八九十百]+)\s*$"),
    dict(book="墨子", file="墨子.txt", kind="juan",
         pattern=r"^\s*卷([一二三四五六七八九十]+)\s*$"),
    dict(book="庄子", file="庄子集释.txt", kind="juan", has_toc=True,
         pattern=r"^\s*卷([一二三四五六七八九十]+[上下]?)\s*(.*)$"),
    dict(book="老子", file="老子道德经王弼注.txt", kind="zhang",
         pattern=r"^\s*([一二三四五六七八九十]+)章.*$"),
    dict(book="艺文类聚", file="艺文类聚.txt", kind="juan",
         pattern=r"^\s*●卷([一二三四五六七八九十百]+)\s*(.*)$"),
    dict(book="太平御览", file="太平御览.txt", kind="juan", has_toc=True,
         pattern=r"^\s*卷([一二三四五六七八九十百千]+)\s*(.*)$"),
    dict(book="初学记", file="初学记.txt", kind="juan", has_toc=True,
         pattern=r"^\s*卷([0-9一二三四五六七八九十]+)\s*(.*)$"),
    dict(book="通典", file="通典.txt", kind="juan",
         pattern=r"^\s*通典卷第?([一二三四五六七八九十百]+)\s*(.*)$"),
    dict(book="文献通考", file="文献通考.txt", kind="juan", has_toc=True,
         pattern=r"^\s*●(?:卷([一二三四五六七八九十百]+)|自序)\s*(.*)$"),
    dict(book="唐会要", file="唐会要.txt", kind="juan",
         pattern=r"^\s*唐会要卷([一二三四五六七八九十百]+)[^\s]*\s*(.*)$"),
    dict(book="三国演义", file="罗贯中·三国演义.txt", kind="hui",
         pattern=r"^\s*第([一二三四五六七八九十百零]+)回[\s　]+(.*)$"),
    dict(book="水浒传", file="施耐庵·水浒传.txt", kind="hui",
         pattern=r"^\s*第([一二三四五六七八九十百零]+)回[\s　]+(.*)$"),
    dict(book="西游记", file="吴承恩·西游记.txt", kind="hui",
         pattern=r"^\s*第([一二三四五六七八九十百零]+)回[\s　]+(.*)$"),
    dict(book="红楼梦", file="曹雪芹·红楼梦.txt", kind="hui",
         pattern=r"^\s*第([一二三四五六七八九十百零]+)回[\s　]+(.*)$"),
]

# 包内未收单行本的底本：进缺口表点名，不拿残本充全本。
MISSING_BASES = [
    dict(book="水经注", expect_volume="卷一", reason="缺卷", evidence_line=0),
]

# 相邻两卷之间允许的空白行数；超过即记缺页。
MAX_BLANK_GAP = 3


def _strip(line: str) -> str:
    return line.strip()


def _norm(title: str) -> str:
    """标题归一化：去掉全部空白（含全角空格），用于目录/重复行比对。"""
    return "".join(ch for ch in title if not ch.isspace())


def _non_ws_count(text: str) -> int:
    """去掉全部空白字符后的字符数（含全角空格 \\u3000）。"""
    return sum(1 for ch in text if not ch.isspace())


def parse_headings(cfg: dict) -> list[dict]:
    """第一遍流式扫描：返回正文标题行列表（已剔目录/重复/考证）。

    每条：``line``(1-based)、``title``(逐字去首尾空白)、``num``(int|None)、
    ``note``。
    """
    path = os.path.join(BOOKS_DIR, cfg["file"])
    if not os.path.exists(path):
        return []
    pattern = re.compile(cfg["pattern"])
    kind = cfg["kind"]

    raw: list[dict] = []
    with open(path, encoding="utf-8") as fh:
        for idx, line in enumerate(fh, start=1):
            stripped = _strip(line)
            m = pattern.match(stripped)
            if not m:
                continue
            groups = m.groups()
            num: int | None = None
            suffix = ""
            note = ""
            if kind == "juan":
                if cfg["book"] == "三国志":
                    num = cn_to_int(groups[1])
                elif cfg["book"] == "文献通考" and groups[0] is None:
                    num = 0  # 自序，无卷次
                elif cfg["book"] == "庄子":
                    head = groups[0]
                    # 庄子卷题带上下分卷后缀（卷一上），译号时剥掉后缀。
                    suffix = "".join(ch for ch in head if ch in "上下")
                    head = head.rstrip("上下")
                    num = cn_to_int(head)
                else:
                    head = groups[0]
                    g1 = groups[1] if len(groups) > 1 else ""
                    suffix = g1 if g1 in ("上", "下") else ""
                    num = cn_to_int(head)
            elif kind == "pian":
                num = cn_to_int(groups[1])
            elif kind == "hui":
                num = cn_to_int(groups[0])
            elif kind == "zhang":
                num = cn_to_int(groups[0])
            arabic = bool(kind == "juan" and groups[0] and groups[0].isdigit())
            raw.append(dict(line=idx, title=stripped, num=num,
                            suffix=suffix, note=note, arabic=arabic))

    if not raw:
        return []

    # 目录剔除：有目录的底本，首卷第二次出现处即正文起点；
    # 目录段内同题行全部不进台账。按卷次号比对，兼容目录用阿拉伯数字、
    # 正文用中文数字的异体（如初学记 卷01 / 卷一）。
    if cfg.get("has_toc") and len(raw) >= 2:
        first = (raw[0]["num"], raw[0]["suffix"])
        body_start = next((x["line"] for x in raw[1:]
                           if (x["num"], x["suffix"]) == first), raw[0]["line"])
        raw = [x for x in raw if x["line"] >= body_start]

    # 中段目录残片：相邻 2 行内又是标题行，判为成排目录条目（如初学记
    # 卷十七~三十在正文前另有一段阿拉伯数字目录），不进骨架。
    match_lines = sorted(x["line"] for x in raw)
    line_set = set(match_lines)

    def _is_toc_run(item: dict) -> bool:
        nxt = item["line"] + 1
        limit = item["line"] + 2
        while nxt <= limit:
            if nxt in line_set:
                return True
            nxt += 1
        return False

    cn_keys = {(x["num"], x["suffix"]) for x in raw if not x.get("arabic")}
    kept: list[dict] = []
    seen_titles: set[str] = set()
    for item in raw:
        if "考证" in item["title"]:
            continue  # 考证重复行不进骨架
        if item.get("arabic") and (item["num"], item["suffix"]) in cn_keys:
            continue  # 阿拉伯数字目录条目，正文已有同号中文标题
        if _is_toc_run(item):
            continue
        # 同题重复行（正文内重复标卷名）只留首条。
        key = _norm(item["title"])
        if key in seen_titles:
            continue
        seen_titles.add(key)
        if len(re.findall(r"第[一二三四五六七八九十百]+", item["title"])) >= 2:
            item["note"] = "双篇合行"
        elif "原阙" in item["title"]:
            item["note"] = "原阙今据四库本增补"
        kept.append(item)
    return kept


def accumulate_chars(cfg: dict, headings: list[dict]) -> None:
    """第二遍流式扫描：按区间累计非空白字符数，回填 ``char_count``。"""
    if not headings:
        return
    path = os.path.join(BOOKS_DIR, cfg["file"])
    bounds = [(h["line"], i) for i, h in enumerate(headings)]
    cur = -1
    counts = [0] * len(headings)
    with open(path, encoding="utf-8") as fh:
        for idx, line in enumerate(fh, start=1):
            while cur + 1 < len(bounds) and idx >= bounds[cur + 1][0]:
                cur += 1
            if cur >= 0:
                counts[cur] += _non_ws_count(line)
    for h, c in zip(headings, counts):
        h["char_count"] = c


def build_gaps(cfg: dict, headings: list[dict], total_lines: int) -> list[dict]:
    """机械判缺口：卷次跳号、相邻卷空白行超阈（缺页）。"""
    gaps: list[dict] = []
    book = cfg["book"]

    # 卷次跳号：观测到的最小号到最大号之间缺号。
    # 三国志魏/蜀/吴三志各自编卷，号段重叠，须分志判缺。
    def _key(h: dict) -> str:
        if book == "三国志":
            return h["title"][:1]
        return ""

    grouped: dict[str, list[dict]] = {}
    for h in headings:
        grouped.setdefault(_key(h), []).append(h)
    for gname, hs in grouped.items():
        nums = [h["num"] for h in hs if h["num"] is not None and h["num"] > 0]
        if not nums:
            continue
        lo, hi = min(nums), max(nums)
        present = set(nums)
        prefix = f"{gname}志" if gname else "卷"
        for missing in range(lo, hi + 1):
            if missing not in present:
                gaps.append(dict(book=book, expect_volume=f"{prefix}卷{missing}",
                                 reason="卷次跳号", evidence_line=hs[0]["line"]))

    # 相邻卷空白行超阈：本卷 end+1 到下一卷 start 之间空行 > 3。
    for prev, nxt in zip(headings, headings[1:]):
        prev_end = prev.get("end", prev["line"])
        blank = nxt["line"] - prev_end - 1
        if blank > MAX_BLANK_GAP:
            gaps.append(dict(book=book, expect_volume=prev["title"],
                             reason="缺页", evidence_line=nxt["line"]))

    # 末卷到书尾之间大段空白（兜底残文判据之一）。
    if headings:
        tail_blank = total_lines - headings[-1]["line"]
        if tail_blank > MAX_BLANK_GAP and headings[-1]["char_count"] == 0:
            gaps.append(dict(book=book, expect_volume=headings[-1]["title"],
                             reason="残文", evidence_line=headings[-1]["line"]))
    return gaps


def total_line_count(path: str) -> int:
    n = 0
    with open(path, encoding="utf-8") as fh:
        for n, _ in enumerate(fh, start=1):
            pass
    return n


def generate() -> tuple[list[list[str]], list[list[str]], dict]:
    """解析全部底本，返回骨架行、缺口行与统计信息。"""
    skeleton_rows: list[list[str]] = []
    gap_rows: list[list[str]] = []
    stats = dict(books=0, volumes=0, gaps=0, per_book={})

    for cfg in BOOKS:
        path = os.path.join(BOOKS_DIR, cfg["file"])
        if not os.path.exists(path):
            gap_rows.append([cfg["book"], "卷一", "缺卷", "0"])
            stats["gaps"] += 1
            continue
        headings = parse_headings(cfg)
        accumulate_chars(cfg, headings)
        total = total_line_count(path)
        # 回填 end_line：下一卷 start-1；末卷到全书末行。
        for i, h in enumerate(headings):
            h["end"] = (headings[i + 1]["line"] - 1
                        if i + 1 < len(headings) else total)
        gaps = build_gaps(cfg, headings, total)

        stats["books"] += 1
        stats["per_book"][cfg["book"]] = dict(
            file=cfg["file"], lines=total, volumes=len(headings),
            gaps=len(gaps))
        for h in headings:
            skeleton_rows.append([
                cfg["book"], str(h["num"] if h["num"] is not None else 0),
                h["title"], str(h["line"]), str(h["end"]),
                str(h["char_count"]), h["note"],
            ])
        for g in gaps:
            gap_rows.append([g["book"], g["expect_volume"], g["reason"],
                             str(g["evidence_line"])])
        stats["volumes"] += len(headings)
        stats["gaps"] += len(gaps)

    for m in MISSING_BASES:
        gap_rows.append([m["book"], m["expect_volume"], m["reason"],
                         str(m["evidence_line"])])
        stats["gaps"] += 1

    skeleton_rows.sort(key=lambda r: (r[0], int(r[3])))
    gap_rows.sort(key=lambda r: (r[0], r[3], r[1]))
    return skeleton_rows, gap_rows, stats


def _write_tsv(path: str, header: list[str], rows: list[list[str]]) -> None:
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="\n") as fh:
        fh.write("\t".join(header) + "\n")
        for row in rows:
            fh.write("\t".join(row) + "\n")


def _read_tsv(path: str) -> tuple[list[str], list[list[str]]]:
    with open(path, encoding="utf-8") as fh:
        lines = fh.read().splitlines()
    header = lines[0].split("\t")
    rows = [ln.split("\t") for ln in lines[1:] if ln.strip()]
    return header, rows


def self_check(seed: int = 20261203, sample: int = 3) -> tuple[bool, list[str]]:
    """抽样自检：每部随机抽 3 卷，核首行标题、字符数、相邻卷衔接。

    判败项（任一即失败）：
      1. start_line 行剥离首尾空白后不等于台账 volume_title；
      2. 区间重算非空白字符数不等于台账 char_count；
      3. 下一卷 start 与本卷 end 之间空行 > 3，且缺口表未登记。
    """
    _, skel = _read_tsv(SKELETON_TSV)
    _, gaps = _read_tsv(GAPS_TSV)
    rng = random.Random(seed)
    failures: list[str] = []
    checked = 0

    by_book: dict[str, list[list[str]]] = {}
    for row in skel:
        by_book.setdefault(row[0], []).append(row)

    gap_keys = {(g[0], g[3]) for g in gaps}

    for book, rows in by_book.items():
        picks = rng.sample(rows, min(sample, len(rows)))
        for row in picks:
            checked += 1
            _, vol_no, title, start_s, end_s, char_s, _ = row
            start, end, char_count = int(start_s), int(end_s), int(char_s)
            path = os.path.join(BOOKS_DIR, next(
                c["file"] for c in BOOKS if c["book"] == book))
            if not os.path.exists(path):
                failures.append(f"{book} 底本缺失：{title}")
                continue
            # 流式重读区间首行与区间字符数。
            first_line: str | None = None
            recomputed = 0
            with open(path, encoding="utf-8") as fh:
                for idx, line in enumerate(fh, start=1):
                    if idx < start:
                        continue
                    if idx > end:
                        break
                    if idx == start:
                        first_line = line.strip()
                    recomputed += _non_ws_count(line)
            if first_line != title:
                failures.append(f"{book} 行{start} 标题不符：台账「{title}」≠ 原文「{first_line}」")
            if recomputed != char_count:
                failures.append(f"{book} 行{start}-{end} 字符数不符：台账 {char_count} ≠ 重算 {recomputed}")

        # 相邻卷衔接检查（整书遍历，不占抽样额度）。
        rows_sorted = sorted(rows, key=lambda r: int(r[3]))
        for prev, nxt in zip(rows_sorted, rows_sorted[1:]):
            blank = int(nxt[3]) - int(prev[4]) - 1
            if blank > MAX_BLANK_GAP and (book, nxt[3]) not in gap_keys:
                failures.append(f"{book} 相邻卷空行 {blank} 未登记缺口：{prev[2]} → {nxt[2]}")

    return (not failures), failures


def main(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(description="卷/篇级骨架台账生成器")
    parser.add_argument("--update", action="store_true", help="生成两张台账（默认）")
    parser.add_argument("--check", action="store_true", help="抽样自检，不改产物")
    args = parser.parse_args(argv)

    if not args.check:
        skeleton, gaps, stats = generate()
        _write_tsv(SKELETON_TSV, SKELETON_HEADER, skeleton)
        _write_tsv(GAPS_TSV, GAPS_HEADER, gaps)
        print(f"[骨架] 书目 {stats['books']} 部，卷/篇 {stats['volumes']} 条，"
              f"缺口 {stats['gaps']} 条")
        for book, info in stats["per_book"].items():
            print(f"  {book}: {info['volumes']} 卷 / {info['lines']} 行 / 缺口 {info['gaps']}")

    ok, failures = self_check()
    if failures:
        print("[自检] 失败：")
        for f in failures:
            print("  - " + f)
        return 1
    print("[自检] 通过：抽样首行标题、字符数、相邻卷衔接全部一致")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
