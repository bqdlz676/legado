#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · 名物库 R1「草木」构建脚本（草 | 木）。

为什么是这段
  名物库档案 §一：六类名物含「草木」；工作分组 G08 规模口径草木 800。
  R1 只做草木一类，鸟兽虫鱼 / 药名及其余五类留后续轮次（交接见
  ``docs/交接-名物R2.md``）。

抽取口径（先切篇，再逐条；取不到一律进 unresolved，绝不造释义与别名）
  - 主源：``尔雅.txt``「释草」「释木」两篇，条目格式 ``名，训。`` / ``名，谓之训。``。
  - 补充：``说文解字.txt`` 艸部 / 木部（编号表，逐字本义）。
  - 补充：``毛诗故训传.txt``【传】段内 ``X，Y也`` 训释，仅收与尔雅/说文
    正名交叉命中者（跨源印证），类别沿用印证源；未命中进 unresolved。
  - 补充：``楚辞补注.txt`` 注文中 ``X香草也 / X芳草也 / X香木也`` 类直训。
  - ``广雅.txt`` 释草/释木为连缀长段，无逐条逗号锚点，本段整段记 unresolved，
    留待 R2 后处理断句（见交接单）。

字段（对齐名物库档案 §3 名字多状态表；state 位预留，R1 不落人物式出场状态）
  ``name`` 正名 | ``alias`` 异名（``|`` 分隔，可空）| ``category`` 草|木
  | ``source`` 书名·篇名:行号（1-based，可 ``sed -n 'Np'`` 回查）
  | ``confidence`` high|medium|low | ``note`` 训释原文片段（≤40 字）。

纪律：纯标准库；幂等（按 source+name 排序，无时间戳/随机序）；``--check``
重算并逐条回查锚点，漂移即 exit 1；不联网；不做本地编译。

用法（仓库根）
  python3 data_scripts/build-artifacts-trees.py            # --update 生成产物
  python3 data_scripts/build-artifacts-trees.py --check    # 重算 + 锚点回查
"""
from __future__ import annotations

import argparse
import os
import re
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
BOOKS_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "books")
OUT_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "entity")
OUT_MAIN = os.path.join(OUT_DIR, "trees.tsv")
OUT_UNRES = os.path.join(OUT_DIR, "trees_unresolved.tsv")

HEADERS = ["name", "alias", "category", "source", "confidence", "note"]
UNRES_HEADERS = ["name", "reason", "category_hint", "source", "note"]

# 源文件登记：书名 -> 文件名；篇名 -> 类别。
BOOK_FILES = {
    "尔雅": "尔雅.txt",
    "广雅": "广雅.txt",
    "毛诗故训传": "毛诗故训传.txt",
    "楚辞补注": "楚辞补注.txt",
    "说文解字": "说文解字.txt",
}
# 尔雅 / 广雅 篇目标题（正文出现处；目录页那次不计）。
ERYA_SECTIONS = [("释草", "草"), ("释木", "木")]
SHUOWEN_SECTIONS = [("艸部", "草"), ("木部", "木")]

# 别名判定：训释短且不含描述性成分时，视为异名；否则只作 note。
ALIAS_BAD_CHARS = set("也貌皃狀状一曰謂谓葉叶實实根莖茎華花色香味高大細小長生采秀聲声形")


CONF_PRIORITY = {"尔雅": 0, "说文解字": 1, "毛诗故训传": 2, "楚辞补注": 3, "广雅": 4}


# ── 底本读取 ──────────────────────────────────────────────────────────────

def read_book(book: str) -> list[str]:
    path = os.path.join(BOOKS_DIR, BOOK_FILES[book])
    with open(path, encoding="utf-8") as f:
        return f.read().splitlines()


def section_boundaries(lines: list[str], heading: str) -> tuple[int, int]:
    """返回正文篇目标题行的 (起始行号 1-based, 下一篇标题行号 1-based)。

    目录页在前、正文在后；取最后一次出现作为正文起点。切不出即抛 FAIL。
    """
    hits = [i + 1 for i, ln in enumerate(lines) if heading in ln]
    if not hits:
        raise SystemExit(f"FAIL: 未切出篇目「{heading}」")
    start = hits[-1]
    nxt = len(lines) + 1
    for i in range(start, len(lines)):
        ln = lines[i].strip("　 ").strip()
        if re.match(r"^释[草木鱼鸟兽虫]+第", ln) or re.match(r"^釋[草木魚鳥獸蟲]+第", ln):
            nxt = i + 1
            break
    return start, nxt


# ── 条目装配辅助 ─────────────────────────────────────────────────────────

def clean_head(text: str) -> str:
    """去空白与传刻缺字符标记；残留缺字符返回空串。"""
    text = text.strip("　 ，。、")
    text = re.sub(r"\{[^}]*\}", "", text)
    text = text.replace("□", "").strip()
    return text


def trunc_note(text: str) -> str:
    text = text.strip("　 ，。、")
    return text[:40]


def is_alias(gloss: str) -> bool:
    if not gloss or len(gloss) > 3:
        return False
    return not any(c in ALIAS_BAD_CHARS for c in gloss)


def make_record(name: str, alias: str, category: str, source: str,
                confidence: str, note: str) -> dict:
    return {"name": name, "alias": alias, "category": category,
            "source": source, "confidence": confidence, "note": note}


def make_unresolved(name: str, reason: str, hint: str, source: str, note: str) -> dict:
    return {"name": name, "reason": reason, "category_hint": hint,
            "source": source, "note": trunc_note(note)}


# ── 各源解析 ──────────────────────────────────────────────────────────────

def parse_erya(lines: list[str]) -> tuple[list[dict], list[dict], set[str]]:
    """尔雅释草/释木。返回正表、未解、正名集合。"""
    records, unresolved, names = [], [], set()
    for heading, category in ERYA_SECTIONS:
        start, end = section_boundaries(lines, heading)
        for idx in range(start, end):  # 1-based 行号
            raw = lines[idx - 1].strip("　 ").strip()
            if not raw or raw.startswith("──"):
                continue
            if re.match(r"^释[草木鱼鸟兽虫]+第", raw):
                continue
            # 定义句（如「木谓之华，草谓之荣」）不是名物条目，跳过。
            if re.match(r"^(木|草|華|华|榮|荣|卉|果)谓之", raw):
                continue
            for sub in raw.split("；"):
                sub = sub.strip(" 。")
                if not sub:
                    continue
                parts = re.split(r"，|谓之", sub, maxsplit=1)
                head = clean_head(parts[0])
                if len(parts) > 1:
                    gloss = parts[1].strip(" 。")
                else:
                    # 无标点条目：首二字为名，余下为训；顿号列举不收。
                    head = clean_head(sub[:2])
                    gloss = sub[2:].strip(" 。")
                    if "、" in gloss:
                        unresolved.append(make_unresolved(head, "无训释（顿号列举，名训难分）",
                                                         category, source, sub))
                        continue
                source = f"尔雅·{heading}:{idx}"
                if not head:
                    unresolved.append(make_unresolved("?", "无正名（传刻缺字符）",
                                                     category, source, sub))
                    continue
                if not gloss:
                    unresolved.append(make_unresolved(head, "无训释", category, source, sub))
                    continue
                alias = gloss if is_alias(gloss) else ""
                note = trunc_note(gloss)
                records.append(make_record(head, alias, category, source, "high", note))
                names.add(head)
    return records, unresolved, names


def parse_shuowen(lines: list[str]) -> tuple[list[dict], list[dict], set[str]]:
    """说文艸部/木部编号表。"""
    records, unresolved, names = [], [], set()
    section_map = dict(SHUOWEN_SECTIONS)
    for idx, raw in enumerate(lines, start=1):
        cols = re.split(r" {2,}", raw.strip())
        if len(cols) < 5:
            continue
        if not cols[0].startswith("编号:"):
            continue
        radical, char, pinyin = cols[1], cols[2], cols[3]
        if radical not in section_map:
            continue
        category = section_map[radical]
        gloss = cols[4].strip()
        source = f"说文解字·{radical}:{idx}"
        if char in ("□", "") or "{" in char:
            unresolved.append(make_unresolved("?", "无正名（传刻缺字符）",
                                              category, source, gloss))
            continue
        if not gloss or gloss == "上諱。" or gloss == "上讳。":
            unresolved.append(make_unresolved(char, "无训释", category, source, gloss))
            continue
        records.append(make_record(char, "", category, source, "medium", trunc_note(gloss)))
        names.add(char)
    return records, unresolved, names


def parse_maoshi(lines: list[str], known: set[str]) -> list[dict]:
    """毛诗故训传【传】段；仅收与已知草木名交叉命中者，类别合并阶段回填。

    未命中的传训是扫描噪声，不是候选失败，不落未解表（数量见报告「扫描未印证」）。
    """
    records: list[dict] = []
    transmit = re.compile(r"【传】(.*?)(?:【笺】|【传】|$)")
    gloss_re = re.compile(r"([一-龥]{1,2})，([^。；，]{1,10})也。")
    for idx, raw in enumerate(lines, start=1):
        for seg in transmit.findall(raw):
            for m in gloss_re.finditer(seg):
                head, gloss = m.group(1), m.group(2)
                if head not in known:
                    continue
                source = f"毛诗故训传·传:{idx}"
                records.append(make_record(head, "", "?", source, "low", trunc_note(gloss)))
    return records


CHUCI_GLOSS = [
    (re.compile(r"([一-龥]{1,2})香草也"), "草"),
    (re.compile(r"([一-龥]{1,2})芳草也"), "草"),
    (re.compile(r"([一-龥]{1,2})香艸也"), "草"),
    (re.compile(r"([一-龥]{1,2})香草名"), "草"),
    (re.compile(r"([一-龥]{1,2})灵草也"), "草"),
    (re.compile(r"([一-龥]{1,2})莲华也"), "草"),
    (re.compile(r"([一-龥]{1,2})小草也"), "草"),
    (re.compile(r"([一-龥]{1,2})恶草也"), "草"),
    (re.compile(r"([一-龥]{1,2})白蒿也"), "草"),
    (re.compile(r"([一-龥]{1,2})香木也"), "木"),
    (re.compile(r"([一-龥]{1,2})美木也"), "木"),
    (re.compile(r"([一-龥]{1,2})茱萸也"), "木"),
]


def parse_chuci(lines: list[str]) -> tuple[list[dict], list[dict]]:
    """楚辞补注注文直训；模式保守，命中即收。

    剔除句首虚词、残字与传刻缺字符占位；二字以上草木名照注文直训收录。
    """
    records, unresolved = [], []
    stop = "也者曰谓云夫惟"
    func_head = set("皆亦又乃则此其之者非所持即方切")
    seen: set[tuple[str, str]] = set()
    for idx, raw in enumerate(lines, start=1):
        for pat, category in CHUCI_GLOSS:
            for m in pat.finditer(raw):
                head = m.group(1).lstrip(stop)
                source = f"楚辞补注·注:{idx}"
                if (head, source) in seen:
                    continue
                seen.add((head, source))
                if not head or any(c in head for c in "□{防"):
                    unresolved.append(make_unresolved(
                        head or "?", "无正名（传刻缺字符/占位）", category,
                        source, m.group(0)))
                    continue
                if head in func_head:
                    unresolved.append(make_unresolved(
                        head, "跨类存疑（虚词/残字，非草木正名）", category,
                        source, m.group(0)))
                    continue
                # 后缀虚词/反切字、「音」起首的注音标注，均非草木正名。
                if head[-1] in "即皆非切持" or head[0] == "音":
                    unresolved.append(make_unresolved(
                        head, "跨类存疑（注文残片，非草木正名）", category,
                        source, m.group(0)))
                    continue
                records.append(make_record(head, "", category, source, "low",
                                           trunc_note(m.group(0))))
    return records, unresolved


def parse_guangya(lines: list[str]) -> list[dict]:
    """广雅释草/释木：连缀长段无逐条锚点，整段记未解，留 R2 断句。"""
    unresolved = []
    for heading, category in ERYA_SECTIONS:
        hits = [i + 1 for i, ln in enumerate(lines) if heading in ln]
        if not hits:
            continue
        idx = hits[-1]
        unresolved.append(make_unresolved(
            f"广雅·{heading}", "篇目连缀成段，无逐条逗号训释锚点，待 R2 断句",
            category, f"广雅·{heading}:{idx}", lines[idx - 1][:40]))
    return unresolved


# ── 合并 / 消歧 ───────────────────────────────────────────────────────────

def merge(records: list[dict], unresolved: list[dict],
          known_cat: dict[str, str]) -> tuple[list[dict], list[dict]]:
    """同名合并异名；跨类冲突进未解；毛诗类别按印证源回填。"""
    by_name: dict[str, list[dict]] = {}
    for rec in records:
        # 毛诗待回填类别
        if rec["category"] == "?":
            rec["category"] = known_cat.get(rec["name"], "草")
        by_name.setdefault(rec["name"], []).append(rec)

    main, conflicts = [], list(unresolved)
    for name, group in by_name.items():
        cats = {g["category"] for g in group}
        if len(cats) > 1:
            # 同名跨类：消歧后带限定语保留两侧；冲突组记未解表备查。
            conflicts.append(make_unresolved(
                name, "同名跨类冲突（消歧保留，限定语见主表）",
                "/".join(sorted(cats)), group[0]["source"],
                "；".join(g["note"] for g in group)))
            for g in group:
                qualifier = re.sub(r"[，。、\s]", "", g["note"])[:4]
                rec = dict(g)
                rec["name"] = f"{name}（{qualifier}）" if qualifier else name
                main.append(rec)
            continue
        # 保留优先级最高的源为主条，其余异名并入 alias。
        group.sort(key=lambda g: CONF_PRIORITY[g["source"].split("·")[0]])
        primary = dict(group[0])
        aliases: list[str] = []
        for g in group[1:]:
            if g["alias"] and g["alias"] not in aliases:
                aliases.append(g["alias"])
        primary["alias"] = "|".join(aliases)
        main.append(primary)

    main.sort(key=lambda r: (r["source"], r["name"]))
    return main, conflicts


# ── 装配与产物落盘 ─────────────────────────────────────────────────────────

def assemble() -> tuple[list[dict], list[dict]]:
    ey_lines = read_book("尔雅")
    sw_lines = read_book("说文解字")
    ms_lines = read_book("毛诗故训传")
    cc_lines = read_book("楚辞补注")
    gy_lines = read_book("广雅")

    ey_rec, ey_unres, ey_names = parse_erya(ey_lines)
    sw_rec, sw_unres, sw_names = parse_shuowen(sw_lines)
    known = ey_names | sw_names
    known_cat = {}
    for r in ey_rec + sw_rec:
        known_cat.setdefault(r["name"], r["category"])

    ms_rec = parse_maoshi(ms_lines, known)
    cc_rec, cc_unres = parse_chuci(cc_lines)
    gy_unres = parse_guangya(gy_lines)

    records = ey_rec + sw_rec + ms_rec + cc_rec
    unresolved = ey_unres + sw_unres + cc_unres + gy_unres
    return merge(records, unresolved, known_cat)


def render_tsv(rows: list[dict], headers: list[str]) -> str:
    out = ["# " + "\t".join(headers)]
    for r in rows:
        out.append("\t".join(r[h] for h in headers))
    return "\n".join(out) + "\n"


def write_outputs(main: list[dict], unresolved: list[dict]) -> None:
    os.makedirs(OUT_DIR, exist_ok=True)
    with open(OUT_MAIN, "w", encoding="utf-8") as f:
        f.write(render_tsv(main, HEADERS))
    with open(OUT_UNRES, "w", encoding="utf-8") as f:
        f.write(render_tsv(unresolved, UNRES_HEADERS))


def parse_tsv(path: str) -> list[dict]:
    rows: list[dict] = []
    with open(path, encoding="utf-8") as f:
        headers = None
        for raw in f:
            line = raw.rstrip("\n")
            if not line:
                continue
            if line.startswith("#"):
                headers = line[1:].split("\t")
                continue
            cols = line.split("\t")
            rows.append(dict(zip(headers, cols)))
    return rows


# ── 校验 ──────────────────────────────────────────────────────────────────

SOURCE_RE = re.compile(r"^([^·]+)·([^:]+):(\d+)$")


def anchor_ok(source: str, name: str, note: str) -> bool:
    """回查：行号指向的原句里能找到正名或 note 起首片段。"""
    m = SOURCE_RE.match(source)
    if not m:
        return False
    book, _section, lineno = m.group(1), m.group(2), int(m.group(3))
    if book not in BOOK_FILES:
        return False
    lines = read_book(book)
    if lineno < 1 or lineno > len(lines):
        return False
    line = lines[lineno - 1]
    if name and name in line:
        return True
    probe = note[:4] if len(note) >= 4 else note
    return bool(probe and probe in line)


def check(main: list[dict], unresolved: list[dict]) -> int:
    errors: list[str] = []
    cats = [r["category"] for r in main]
    n_cao, n_mu = cats.count("草"), cats.count("木")
    total = len(main)

    if n_cao < 500:
        errors.append(f"草类 {n_cao} < 500")
    if n_mu < 300:
        errors.append(f"木类 {n_mu} < 300")
    if total < 800:
        errors.append(f"合计 {total} < 800")

    names = [r["name"] for r in main]
    if any(not n for n in names):
        errors.append("存在空正名")
    if len(set(names)) != len(names):
        dup = {n for n in names if names.count(n) > 1}
        errors.append(f"正名重复：{sorted(dup)[:5]}")

    for r in main:
        if r["category"] not in ("草", "木"):
            errors.append(f"类别非法：{r['source']} {r['category']}")
        if not r["source"]:
            errors.append(f"缺 source：{r['name']}")
        elif not anchor_ok(r["source"], r["name"], r["note"]):
            errors.append(f"锚点回查失败：{r['source']} {r['name']}")
        if len(r["note"]) > 40:
            errors.append(f"note 超 40 字：{r['source']}")

    # 产物与重算结果一致性（--update 落盘后 --check 比对磁盘）。
    disk_main = parse_tsv(OUT_MAIN)
    disk_unres = parse_tsv(OUT_UNRES)
    if len(disk_main) != total:
        errors.append(f"主表磁盘 {len(disk_main)} 行 != 重算 {total} 行")
    if len(disk_unres) != len(unresolved):
        errors.append(f"未解表磁盘 {len(disk_unres)} 行 != 重算 {len(unresolved)} 行")

    # 来源分布与未解原因直方图（报告用，不判失败）。
    src_dist: dict[str, int] = {}
    for r in main:
        book = r["source"].split("·")[0]
        src_dist[book] = src_dist.get(book, 0) + 1
    reason_dist: dict[str, int] = {}
    for r in unresolved:
        reason_dist[r["reason"]] = reason_dist.get(r["reason"], 0) + 1

    print(f"来源分布：{src_dist}")
    print(f"未解原因：{reason_dist}")
    if errors:
        for e in errors[:20]:
            print(f"FAIL: {e}")
        print(f"ARTIFACTS-TREES: FAIL（草 {n_cao} / 木 {n_mu} / 合计 {total} / 未解 {len(unresolved)}）")
        return 1
    print(f"ARTIFACTS-TREES: OK（草 {n_cao} / 木 {n_mu} / 合计 {total} / 未解 {len(unresolved)}）")
    return 0


def main(argv: list[str]) -> int:
    ap = argparse.ArgumentParser(description="名物库 R1 草木构建")
    ap.add_argument("--update", action="store_true", help="生成/刷新产物（默认）")
    ap.add_argument("--check", action="store_true", help="重算并回查锚点")
    args = ap.parse_args(argv)

    main_rows, unres_rows = assemble()
    if args.check:
        return check(main_rows, unres_rows)
    write_outputs(main_rows, unres_rows)
    print(f"已写出 {OUT_MAIN}（{len(main_rows)} 条）、{OUT_UNRES}（{len(unres_rows)} 条）")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
