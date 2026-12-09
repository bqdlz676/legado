#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""诗词「作者缺失」本地名册比对回填（离线、纯标准库 + zhconv）。

口径
----
- 仅处理 ``poetry`` 域主表中 ``author`` 为空、``src=P``（别集/总集正文）的条目；
- 候选作者取自底本目录 ``books/_catalog.tsv`` 的 ``author`` 列（builder 不从目录作者
  回填条目 author，目录作者原只喂 dynasty_guess；本脚本是其离线二次回填）；
- 候选先做官职/地名/辑著后缀清洗，再与名册索引做繁简归一（zhconv → 简体）精确比对：
  名册 ``person.txt`` 本名+别名，二轮并入 ``people/person_alias.tsv`` 的字/号/别称/
  小字/谥（爵称/官称/封号不接入）；一个归一化键映射到多个名册本名判多义跳过；
- 归属闸：``src=P`` 别集正文才继承目录作者；``src=R`` 评点引诗、``src=C`` 类书选集
  不继承（诗话/词话作者是评者，所录诗句另有其主）；总集/选集/诗话/词话/乐府谱论等
  非别集底本亦不继承目录作者（编者/评者 ≠ 诗作者）；
- 三轮回扫无命中的 exhausted 清单内 id 一律不复活；
- 唯一命中才回填名册本名（繁体规范名，对齐主表既有作者用字）；不唯一/未命中/候选不可用
  一律留未解，不硬猜。

落盘面（只写 poetry 域产物，不碰 books/、data_manifest.json、people 主表）
----------------------------------------------------------------------------
- 四体裁主表 ``poetry/{poetry_shi,poetry_ci,poetry_qu,poetry_other}.tsv`` 的 author 列；
- 标题索引 ``poetry/poetry_index.tsv`` 的 author 列；
- 未解源表 ``poetry/_unresolved.tsv`` 中被回填的「作者缺失」锚点行；
- 域台账 ``_unresolved/poetry.tsv`` 中对应 id（与源表一致销账；退役留痕由下轮
  ``collect-unresolved.py --sync-ledger`` 按既有流程补写）；
- 派生元数据 ``poetry/_index.json``（行数/字节/sha256 与 totals 重算对齐）。

用法
----
    python3 data_scripts/backfill-poetry-author-roster.py          # 计算并确定性落盘
    python3 data_scripts/backfill-poetry-author-roster.py --check  # 只比对，RC=0 表示已一致

红线：不联网、不编译；不写 books 正文与 data_manifest.json；不执行 git 操作。
"""

from __future__ import annotations

import argparse
import csv
import hashlib
import json
import os
import re
import sys
from collections import Counter

import zhconv

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets")
BOOKS_DIR = os.path.join(ASSETS_DIR, "books")
POETRY_DIR = os.path.join(ASSETS_DIR, "poetry")
UNRESOLVED_DIR = os.path.join(ASSETS_DIR, "_unresolved")

CATALOG_PATH = os.path.join(BOOKS_DIR, "_catalog.tsv")
PERSON_PATH = os.path.join(ASSETS_DIR, "person.txt")
ALIAS_TABLE_PATH = os.path.join(ASSETS_DIR, "people", "person_alias.tsv")
LEDGER_PATH = os.path.join(UNRESOLVED_DIR, "poetry.tsv")
EXHAUSTED_PATH = os.path.join(UNRESOLVED_DIR, "_poetry_author_exhausted_ids.tsv")
INDEX_JSON_PATH = os.path.join(POETRY_DIR, "_index.json")

MAIN_FILES = ["poetry_shi.tsv", "poetry_ci.tsv", "poetry_qu.tsv", "poetry_other.tsv"]
INDEX_FILE = "poetry_index.tsv"
SOURCE_UNRESOLVED_FILE = "_unresolved.tsv"

MAIN_COLUMNS = ["id", "book", "start_line", "end_line", "char_offset",
                "genre", "title", "author", "tune", "first_line",
                "char_count", "dynasty_guess", "src"]
INDEX_COLUMNS = ["id", "book", "genre", "title", "author", "tune",
                 "first_line", "src"]
UNRESOLVED_COLUMNS = ["book", "start_line", "end_line", "reason",
                      "title_hint", "first_line", "note"]

AUTHOR_COL = MAIN_COLUMNS.index("author")
ANCHOR_COLS = ("book", "start_line", "end_line")
ID_COL = MAIN_COLUMNS.index("id")
SRC_COL = MAIN_COLUMNS.index("src")

# 目录作者字段中视为「不可用候选」的兜底/佚名取值。
SKIP_AUTHORS = {"待核", "佚名", "无名氏", "不着撰人", "不著撰人",
                "现代佚名", "现代佚名辑", "无人", ""}

# 别名表中可归并到真实本名的类型；爵称/官称/封号不是个人名，不参与作者比对。
ALIAS_LINK_TYPES = {"字", "号", "别称", "小字", "谥"}

# 辑/著/编/注等文末后缀。
SUFFIX_RE = re.compile(r"(编次|著|辑|编|注|校)$")
# 官职/头衔前缀（翰林院…、大学士、六部、都察院、知府知县等）。
TITLE_PREFIX_RE = re.compile(
    r"^(赠|原任|前任|翰林院[^\u4e00-\u9fa5]*[检讨侍讲侍读编修学士]?|大学士|"
    r"吏部|户部|礼部|兵部|刑部|工部|都察院[^\u4e00-\u9fa5]*|工部主事|"
    r"吏部郎中|礼部侍郎|兖州府知府|知府|知县|内阁学士|侍讲衔?)")
# 籍贯前缀（X 县/府/郡/邑/州/乡/里）。
PLACE_PREFIX_RE = re.compile(r"^[\u4e00-\u9fa5]{1,3}(县|府|郡|邑|州|乡|里)")
# 自号/僧道/山人/生/氏等非规范人名后缀，判候选不可用。
NICK_SUFFIX_RE = re.compile(r"(主人|道人|老人|畸人|居士|山人|生$|氏$)")

# 总集/选集/评点/谱论/笔记小说等非别集底本：目录作者多为编者/评者，不继承为诗作者。
ANTHOLOGY_RE = re.compile(
    r"选|合集|丛刻|总集|类编|诗话|词话|诗评|词品|诗品|文心雕龙|文评|诗式|诗格|"
    r"乐府|传声|图谱|笔记|随笔|演义|小说")

LEDGER_ID_RE = re.compile(r"^poetry-(?P<book>.+):(?P<start>\d+)-(?P<end>\d+):作者缺失$")


def simp(text: str) -> str:
    """繁简归一到简体，用于名册键比对（名册为繁体，目录作者多为简体）。"""
    return zhconv.convert((text or "").strip(), "zh-cn")


def clean_cell(text: str) -> str:
    return (text or "").replace("\t", " ").replace("\r", " ").replace("\n", " ") \
        .strip().strip("\u3000").strip()


def sha256_file(path: str) -> str:
    h = hashlib.sha256()
    with open(path, "rb") as fh:
        for chunk in iter(lambda: fh.read(1 << 16), b""):
            h.update(chunk)
    return h.hexdigest()


def load_catalog() -> dict[str, dict[str, str]]:
    out: dict[str, dict[str, str]] = {}
    if not os.path.exists(CATALOG_PATH):
        return out
    with open(CATALOG_PATH, encoding="utf-8", errors="ignore") as fh:
        for row in csv.DictReader(fh, delimiter="\t"):
            fname = (row.get("file") or "").strip()
            if fname:
                out[fname] = row
    return out


def load_roster() -> dict[str, set[str]]:
    """归一化名 → 名册本名集合；多义键（>1 本名）由调用方跳过。

    二轮并入 ``people/person_alias.tsv`` 的字/号/别称/小字/谥别名；爵称、官称、
    封号不视为个人名。别名行的归属名须能在名册本名中命中，才接入索引，避免悬空链接。
    """
    index: dict[str, set[str]] = {}
    if os.path.exists(PERSON_PATH):
        with open(PERSON_PATH, encoding="utf-8", errors="ignore") as fh:
            for raw in fh:
                cols = raw.rstrip("\n").split("\t")
                if len(cols) < 2:
                    continue
                canonical = cols[0].strip()
                if not canonical:
                    continue
                index.setdefault(simp(canonical), set()).add(canonical)
                for alias in re.split(r"、", cols[1]):
                    alias = alias.strip()
                    if alias:
                        index.setdefault(simp(alias), set()).add(canonical)

    if os.path.exists(ALIAS_TABLE_PATH):
        with open(ALIAS_TABLE_PATH, encoding="utf-8", errors="ignore") as fh:
            reader = csv.reader(fh, delimiter="\t")
            header = [h.lstrip("# ").strip() for h in next(reader, [])]
            cols_idx = {name: i for i, name in enumerate(header)}
            for cols in reader:
                def _col(key: str) -> str:
                    i = cols_idx.get(key, -1)
                    return cols[i].strip() if 0 <= i < len(cols) else ""
                if _col("alias_type") not in ALIAS_LINK_TYPES:
                    continue
                name_key = simp(_col("name"))
                owners = index.get(name_key)
                if not owners:
                    continue  # 归属名未入名册，悬空链接不接
                canonical = next(iter(owners))
                alias = _col("alias")
                if alias:
                    index.setdefault(simp(alias), set()).add(canonical)
    return index


def load_exhausted_ids() -> set[str]:
    out: set[str] = set()
    if not os.path.exists(EXHAUSTED_PATH):
        return out
    with open(EXHAUSTED_PATH, encoding="utf-8", errors="ignore") as fh:
        for raw in fh:
            line = raw.strip()
            if not line or line.startswith("#"):
                continue
            cols = line.split("\t")
            if cols and cols[0] != "id":
                out.add(cols[0].strip())
    return out


def clean_catalog_author(raw: str) -> str | None:
    """清洗目录作者字段；不可用返回 None。"""
    a = clean_cell(raw)
    if a in SKIP_AUTHORS or re.search(r"[A-Za-z]", a):
        return None
    a = SUFFIX_RE.sub("", a).strip()
    a = TITLE_PREFIX_RE.sub("", a)
    a = PLACE_PREFIX_RE.sub("", a)
    if not a or NICK_SUFFIX_RE.search(a):
        return None
    return a


def read_tsv_lines(path: str) -> tuple[list[str], list[list[str]]]:
    """读 TSV：返回 (保留原样的行列表, 数据行列解析)。首行 ``#`` 注释表头不进数据行。"""
    with open(path, encoding="utf-8", errors="ignore", newline="") as fh:
        lines = fh.read().splitlines()
    data: list[list[str]] = []
    for line in lines:
        if not line.strip() or line.lstrip().startswith("#"):
            continue
        data.append(line.split("\t"))
    return lines, data


def plan_matches(catalog: dict[str, dict[str, str]],
                 roster: dict[str, set[str]],
                 exhausted: set[str]) -> dict:
    """计算回填计划。

    返回:
      matches: {(book,start,end): {"id":..., "canonical":..., "file":...}}
      main_rows: {file: [cols,...]}
      index_rows: [cols,...]
      source_rows: [cols,...]
      ledger_rows: [cols,...]
      stats: 分类计数（留未解原因桶）
    """
    main_rows: dict[str, list[list[str]]] = {}
    by_anchor: dict[tuple[str, str, str], dict] = {}
    for fname in MAIN_FILES:
        path = os.path.join(POETRY_DIR, fname)
        _, rows = read_tsv_lines(path)
        main_rows[fname] = rows
        for cols in rows:
            if len(cols) <= AUTHOR_COL:
                continue
            anchor = (cols[MAIN_COLUMNS.index("book")],
                      cols[MAIN_COLUMNS.index("start_line")],
                      cols[MAIN_COLUMNS.index("end_line")])
            by_anchor[anchor] = {"file": fname, "cols": cols}

    _, index_rows = read_tsv_lines(os.path.join(POETRY_DIR, INDEX_FILE))
    _, source_rows = read_tsv_lines(os.path.join(POETRY_DIR, SOURCE_UNRESOLVED_FILE))
    _, ledger_rows = read_tsv_lines(LEDGER_PATH)

    matches: dict[tuple[str, str, str], dict] = {}
    stats = Counter({"filled": 0, "non_p_route": 0, "already_author": 0,
                     "anthology_book": 0, "candidate_unusable": 0,
                     "roster_miss": 0, "roster_ambiguous": 0,
                     "exhausted": 0, "not_in_main": 0})

    # 以台账「作者缺失」行为准对齐主表（与 collector 源表口径一致）。
    for lcols in ledger_rows:
        if len(lcols) < 4 or lcols[3] != "作者缺失":
            continue
        m = LEDGER_ID_RE.match(lcols[0] or "")
        if not m:
            continue
        anchor = (m.group("book"), m.group("start"), m.group("end"))
        ledger_id = lcols[0]
        if ledger_id in exhausted:
            stats["exhausted"] += 1
            continue
        rec = by_anchor.get(anchor)
        if rec is None:
            stats["not_in_main"] += 1
            continue
        mcols = rec["cols"]
        if len(mcols) <= AUTHOR_COL:
            stats["not_in_main"] += 1
            continue
        if clean_cell(mcols[AUTHOR_COL]):
            stats["already_author"] += 1
            continue
        src = clean_cell(mcols[SRC_COL])
        if src != "P":
            stats["non_p_route"] += 1
            continue
        cat = catalog.get(anchor[0], {})
        title = clean_cell(cat.get("title", ""))
        if ANTHOLOGY_RE.search(title):
            stats["anthology_book"] += 1
            continue
        candidate = clean_catalog_author(cat.get("author", ""))
        if candidate is None:
            stats["candidate_unusable"] += 1
            continue
        hits = roster.get(simp(candidate))
        if not hits:
            stats["roster_miss"] += 1
            continue
        if len(hits) > 1:
            stats["roster_ambiguous"] += 1
            continue
        canonical = next(iter(hits))
        matches[anchor] = {"id": mcols[ID_COL], "canonical": canonical,
                           "file": rec["file"], "ledgerId": ledger_id}
        stats["filled"] += 1

    return {"matches": matches, "main_rows": main_rows, "index_rows": index_rows,
            "source_rows": source_rows, "ledger_rows": ledger_rows, "stats": stats}


def render_main_rows(rows: list[list[str]], matches: dict[tuple, dict],
                     anchor_to_match: dict[tuple, dict]) -> list[list[str]]:
    out: list[list[str]] = []
    for cols in rows:
        cols = list(cols)
        anchor = (cols[MAIN_COLUMNS.index("book")],
                  cols[MAIN_COLUMNS.index("start_line")],
                  cols[MAIN_COLUMNS.index("end_line")])
        hit = anchor_to_match.get(anchor)
        if hit and len(cols) > AUTHOR_COL and not clean_cell(cols[AUTHOR_COL]):
            cols[AUTHOR_COL] = hit["canonical"]
        out.append(cols)
    return out


def write_tsv(path: str, rows: list[list[str]], header_prefix: str) -> None:
    os.makedirs(os.path.dirname(path), exist_ok=True)
    tmp = path + ".tmp"
    with open(tmp, "w", encoding="utf-8", newline="\n") as fh:
        fh.write(header_prefix + "\n")
        for cols in rows:
            fh.write("\t".join(clean_cell(c) for c in cols) + "\n")
    os.replace(tmp, path)


def _file_meta(path: str) -> dict:
    _, rows = read_tsv_lines(path)
    return {"bytes": os.path.getsize(path), "rows": len(rows),
            "sha256": sha256_file(path)}


def _merge_counter(prev: dict[str, int], counts: Counter) -> dict[str, int]:
    """按既有键序回填计数；新增键追加在末尾，不重排既有键。"""
    out: dict[str, int] = {k: counts.get(k, 0) for k in prev}
    for k, v in counts.items():
        if k not in out:
            out[k] = v
    return out


def refresh_index_json(plan: dict) -> dict:
    """按落盘后的实盘文件重算 _index.json 元数据；保留既有声明字段与键序。"""
    with open(INDEX_JSON_PATH, encoding="utf-8") as fh:
        doc = json.load(fh)

    main_records = 0
    by_genre: Counter = Counter()
    by_src: Counter = Counter()
    for fname in MAIN_FILES:
        path = os.path.join(POETRY_DIR, fname)
        _, rows = read_tsv_lines(path)
        main_records += len(rows)
        g_idx = MAIN_COLUMNS.index("genre")
        for cols in rows:
            if len(cols) > g_idx:
                by_genre[clean_cell(cols[g_idx]) or "不明"] += 1
            if len(cols) > SRC_COL:
                for s in clean_cell(cols[SRC_COL]).split(";"):
                    if s:
                        by_src[s] += 1

    source_path = os.path.join(POETRY_DIR, SOURCE_UNRESOLVED_FILE)
    source_rows = read_tsv_lines(source_path)[1]
    reason_idx = UNRESOLVED_COLUMNS.index("reason")
    by_reason: Counter = Counter(clean_cell(c[reason_idx]) for c in source_rows
                                  if len(c) > reason_idx)

    # files：沿用既有文件键序，仅刷新 rows/bytes/sha256。
    prev_files = doc.get("files", {})
    files_meta: dict[str, dict] = {}
    for fname in list(prev_files) + MAIN_FILES + [INDEX_FILE, SOURCE_UNRESOLVED_FILE]:
        if fname in files_meta:
            continue
        if fname in MAIN_FILES:
            files_meta[fname] = _file_meta(os.path.join(POETRY_DIR, fname))
        elif fname == INDEX_FILE:
            files_meta[fname] = _file_meta(os.path.join(POETRY_DIR, INDEX_FILE))
        elif fname == SOURCE_UNRESOLVED_FILE:
            files_meta[fname] = _file_meta(source_path)
    doc["files"] = files_meta

    totals = doc.setdefault("totals", {})
    totals["entries"] = main_records
    totals["byGenre"] = _merge_counter(totals.get("byGenre", {}), by_genre)
    totals["bySrc"] = _merge_counter(totals.get("bySrc", {}), by_src)
    totals["unresolved"] = len(source_rows)
    totals["unresolvedByReason"] = _merge_counter(
        totals.get("unresolvedByReason", {}), by_reason)
    return doc


def write_outputs(plan: dict) -> None:
    matches = plan["matches"]
    anchor_to_match = matches

    # 1) 四体裁主表回填 author。
    for fname, rows in plan["main_rows"].items():
        new_rows = render_main_rows(rows, matches, anchor_to_match)
        header = "# " + "\t".join(MAIN_COLUMNS)
        write_tsv(os.path.join(POETRY_DIR, fname), new_rows, header)

    # 2) 标题索引按主表 id 回填 author。
    match_by_id = {v["id"]: v["canonical"] for v in matches.values()}
    index_out: list[list[str]] = []
    id_idx = INDEX_COLUMNS.index("id")
    iauthor = INDEX_COLUMNS.index("author")
    for cols in plan["index_rows"]:
        cols = list(cols)
        if len(cols) > iauthor and cols[id_idx] in match_by_id \
                and not clean_cell(cols[iauthor]):
            cols[iauthor] = match_by_id[cols[id_idx]]
        index_out.append(cols)
    write_tsv(os.path.join(POETRY_DIR, INDEX_FILE), index_out,
              "# " + "\t".join(INDEX_COLUMNS))

    # 3) 未解源表：剔除被回填的「作者缺失」锚点。
    source_out: list[list[str]] = []
    sbook = UNRESOLVED_COLUMNS.index("book")
    sstart = UNRESOLVED_COLUMNS.index("start_line")
    send = UNRESOLVED_COLUMNS.index("end_line")
    sreason = UNRESOLVED_COLUMNS.index("reason")
    for cols in plan["source_rows"]:
        anchor = (clean_cell(cols[sbook]), clean_cell(cols[sstart]),
                  clean_cell(cols[send]))
        if clean_cell(cols[sreason]) == "作者缺失" and anchor in matches:
            continue
        source_out.append(cols)
    write_tsv(os.path.join(POETRY_DIR, SOURCE_UNRESOLVED_FILE), source_out,
              "# " + "\t".join(UNRESOLVED_COLUMNS))

    # 4) 域台账：剔除对应 id（与源表一致销账；退役留痕交下轮 sync-ledger）。
    match_ids = {v["ledgerId"] for v in matches.values()}
    ledger_out = [list(c) for c in plan["ledger_rows"] if c[0] not in match_ids]
    ledger_header = "# poetry 域未解台账（collect-unresolved.py --sync-ledger 对账生成；统一 schema 见 README.md）"
    write_tsv(LEDGER_PATH, ledger_out, ledger_header)

    # 5) 派生元数据重算对齐。
    doc = refresh_index_json(plan)
    with open(INDEX_JSON_PATH, "w", encoding="utf-8", newline="\n") as fh:
        json.dump(doc, fh, ensure_ascii=False, indent=2)
        fh.write("\n")


def check_consistency(plan: dict) -> list[str]:
    """比对实盘是否与计划一致；返回不一致描述列表（空 = RC 0）。"""
    problems: list[str] = []
    matches = plan["matches"]

    # 主表：计划命中行 author 应为名册本名。
    for fname, rows in plan["main_rows"].items():
        path = os.path.join(POETRY_DIR, fname)
        _, disk_rows = read_tsv_lines(path)
        if len(disk_rows) != len(rows):
            problems.append(f"{fname} 行数 {len(disk_rows)} ≠ 计划 {len(rows)}")
            continue
        for old, new in zip(rows, disk_rows):
            anchor = (old[MAIN_COLUMNS.index("book")],
                      old[MAIN_COLUMNS.index("start_line")],
                      old[MAIN_COLUMNS.index("end_line")])
            hit = matches.get(anchor)
            if hit is None:
                if old != new:
                    problems.append(f"{fname} 非计划行被改动：{old[ID_COL]}")
            else:
                if len(new) <= AUTHOR_COL or clean_cell(new[AUTHOR_COL]) != hit["canonical"]:
                    problems.append(f"{fname} {hit['id']} author 未回填为 {hit['canonical']}")

    # 索引：按 id 核对。
    match_by_id = {v["id"]: v["canonical"] for v in matches.values()}
    _, disk_index = read_tsv_lines(os.path.join(POETRY_DIR, INDEX_FILE))
    for cols in disk_index:
        if len(cols) > INDEX_COLUMNS.index("author") and \
                cols[INDEX_COLUMNS.index("id")] in match_by_id:
            want = match_by_id[cols[INDEX_COLUMNS.index("id")]]
            if clean_cell(cols[INDEX_COLUMNS.index("author")]) != want:
                problems.append(f"索引 {cols[0]} author ≠ {want}")

    # 源未解 / 台账：计划锚点与 id 不得残留。
    _, disk_source = read_tsv_lines(os.path.join(POETRY_DIR, SOURCE_UNRESOLVED_FILE))
    for cols in disk_source:
        anchor = (clean_cell(cols[UNRESOLVED_COLUMNS.index("book")]),
                  clean_cell(cols[UNRESOLVED_COLUMNS.index("start_line")]),
                  clean_cell(cols[UNRESOLVED_COLUMNS.index("end_line")]))
        if anchor in matches:
            problems.append(f"源未解残留命中锚点 {anchor}")
    _, disk_ledger = read_tsv_lines(LEDGER_PATH)
    for cols in disk_ledger:
        if cols[0] in {v["ledgerId"] for v in matches.values()}:
            problems.append(f"台账残留命中 id {cols[0]}")

    # _index.json 实盘统计核对。
    doc = json.load(open(INDEX_JSON_PATH, encoding="utf-8"))
    for fname in MAIN_FILES + [INDEX_FILE, SOURCE_UNRESOLVED_FILE]:
        path = os.path.join(POETRY_DIR, fname)
        meta = doc["files"].get(fname, {})
        if meta.get("rows") != len(read_tsv_lines(path)[1]):
            problems.append(f"_index.json {fname} rows 不符")
        if meta.get("bytes") != os.path.getsize(path):
            problems.append(f"_index.json {fname} bytes 不符")
        if meta.get("sha256") != sha256_file(path):
            problems.append(f"_index.json {fname} sha256 不符")
    _, source_rows = read_tsv_lines(os.path.join(POETRY_DIR, SOURCE_UNRESOLVED_FILE))
    if doc["totals"]["unresolved"] != len(source_rows):
        problems.append("_index.json totals.unresolved 不符")

    return problems


def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser(description="诗词作者缺失本地名册比对回填")
    ap.add_argument("--check", action="store_true",
                    help="只比对不写盘；RC=0 表示实盘与回填计划一致")
    args = ap.parse_args(argv)

    catalog = load_catalog()
    roster = load_roster()
    exhausted = load_exhausted_ids()
    plan = plan_matches(catalog, roster, exhausted)
    stats = plan["stats"]

    if args.check:
        problems = check_consistency(plan)
        if problems:
            print("BACKFILL-POETRY-AUTHOR --check 不一致：")
            for p in problems[:50]:
                print("  - " + p)
            return 1
        print(f"BACKFILL-POETRY-AUTHOR --check OK：计划回填 {stats['filled']} 条，"
              f"实盘一致 RC=0")
        return 0

    write_outputs(plan)
    print("BACKFILL-POETRY-AUTHOR 落盘完成：")
    print(f"  回填唯一命中：{stats['filled']} 条")
    print(f"  留未解：非P路别 {stats['non_p_route']} / 选集谱论底本 {stats['anthology_book']} / "
          f"候选不可用 {stats['candidate_unusable']} / 名册未命中 {stats['roster_miss']} / "
          f"名册多义 {stats['roster_ambiguous']} / exhausted 不复活 {stats['exhausted']} / "
          f"主表未对齐 {stats['not_in_main']} / 已有作者 {stats['already_author']}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
