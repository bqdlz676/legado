#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""名琴/名鼎底本条目抽取器（20261204 轮，纯标准库、离线、幂等）。

为什么:
  配合 ``fetch-entity-classics-20261204.py`` 落盘的公版快照，从底本原文抽
  器名入主表：鼎类取考古圖/博古圖/西清古鑒/金石錄/歷代鐘鼎彝器款識法帖
  中的器名条目；琴类取西京雜記中的专名乐器。抽不到的情形分两类如实登记：
    - 源不可达：底本本轮未能合规抓取（见 ``_cache/_unreachable-classics-
      20261204.tsv``）；
    - 已核该书无此条：快照已抓到，但全书未检得该类专名器名。

口径:
  主表十二列：id name alias kind gloss place era book line confidence source verify。
  本轮条目锚点在缓存快照（非 books/ 库），故 book/line 留空；出处写 source
  （书名·卷次），原文片段写 gloss，verify 列回写 ``cache:<快照文件>:<行号>``。
  kind 白名单沿用各 verify 脚本：鼎=礼器；琴=琴。置信档 medium（单底本目录
  著录，未做现代考古报告交叉核对）。

幂等:
  重跑先读现盘主表/未解表，按正名/别名去重；已存在的条目与台账行不重复追加。
  连跑两次三张主表与未解表字节不变。

用法（仓库根）:
  python3 data_scripts/extract-entity-classics-20261204.py
"""
from __future__ import annotations

import os
import re
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ENTITY_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "entity")
UNRES_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "_unresolved")
CACHE_DIR = os.path.join(REPO_ROOT, "data_scripts", "_cache")

MAIN_HEADER = ["id", "name", "alias", "kind", "gloss", "place", "era", "book",
               "line", "confidence", "source", "verify"]
UNRES_HEADER = ["name", "alias", "kind", "missingFields", "triedSources",
                "nextSources", "reason"]

CJK = r"一-龥㐀-䶿"
# 散文/按语起手字：不是器名标题，避免把「按鼎銘…」「右方鼎銘…」抽成条目。
BAD_START = ("右", "按", "古", "此", "其", "爾", "若", "又", "字", "以", "王",
             "蓋", "隔", "一", "二", "三", "四", "五", "六", "七", "八", "九",
             "十", "稱", "是", "則", "與", "於", "云", "乃", "蓋", "史")

# 类目标题（如款識卷首「商鼎」是商器鼎类总目，不是一件器），不抽为主表条目。
GROUP_LABELS = {"商鼎"}

# 鼎类底本扫描规则：缓存目录 / 书名 / 模式（toc|jinshi|kuanshi）。
DING_BOOKS = [
    ("重修宣和博古圖-20261204", "重修宣和博古圖", "toc"),
    ("西清古鑒-20261204", "西清古鑒", "toc"),
    ("歷代鐘鼎彝器款識法帖-20261204", "歷代鐘鼎彝器款識法帖", "kuanshi"),
    ("金石錄-20261204", "金石錄", "jinshi"),
    # 考古圖 OCR 叙事条目多与上述三书重出，标题行噪声大，本轮不据其抽器名，
    # 仅作已核底本留档（见报告「已核无新增」说明）。
]

# 琴类：西京雜記卷五「趙后有寳琴曰鳯凰」。人工复核快照原文后登记。
QIN_CURATED = [{
    "name": "鳳凰琴",
    "alias": "鳳凰",
    "kind": "琴",
    "cache_dir": "西京雜記-20261204",
    "file": "KR3l0001_005.txt",
    "line": 17,
    "source": "西京雜記·卷五",
}]

# 未解台账登记项：subject / 归域 / 类别 / 缺失情形 / 已试 / 下次条件 / 说明。
UNRESOLVED_ITEMS = [
    {
        "subject": "琴操", "category": "琴", "kind": "琴",
        "missing": "源不可达：本轮未取得合规可抓取的公版全文快照",
        "tried": "probe-kanripo-catalog|https://github.com/kanripo/KR-Catalog|no-entry;"
                 "probe-ctext|https://ctext.org/|blocked-by-cloudflare-tos;"
                 "probe-zh-wikisource|https://zh.wikisource.org/|unreachable-000",
        "next": "ctext-institutional-api|https://ctext.org/tools/subscribe|pending;"
                "kanripo-future-repo|-|pending;"
                "local-sikuquanshan-edition|-|pending",
        "reason": "琴类底本《琴操》（题汉蔡邕撰）：Kanripo 目录无著录；ctext 站点条款"
                  "禁止抓取且有 Cloudflare 验证，本轮未绕过；中文维基文库连接不可达。"
                  "下次条件：机构订阅 ctext JSON API 后取录，或入库本地四库/汉魏丛书"
                  "电子版，或 Kanripo 转录发布后按 fetch 脚本同口径拉取。",
    },
    {
        "subject": "樂府雜錄", "category": "琴", "kind": "琴",
        "missing": "源不可达：本轮未取得合规可抓取的公版全文快照",
        "tried": "probe-kanripo-KR3h0080|https://github.com/kanripo/KR3h0080|repo-not-found;"
                 "probe-ctext|https://ctext.org/|blocked-by-cloudflare-tos;"
                 "probe-zh-wikisource|https://zh.wikisource.org/|unreachable-000",
        "next": "kanripo-KR3h0080-future|-|pending;"
                "ctext-institutional-api|https://ctext.org/tools/subscribe|pending;"
                "local-sibu-congkan-edition|-|pending",
        "reason": "琴类底本《樂府雜錄》（唐段安節撰）：Kanripo 目录著录 KR3h0080，"
                  "对应 GitHub 仓库尚未发布（ls-remote 返回 Repository not found）；"
                  "ctext 受站点条款与验证页限制未抓取；中文维基文库不可达。下次条件："
                  "KR3h0080 仓库发布后拉取，或机构订阅 ctext API，或入本地四部丛刊辑本。",
    },
    {
        "subject": "世說新語", "category": "琴", "kind": "琴",
        "missing": "已核该书无此条：快照五卷全文未检得名琴/瑟/琵琶/箜篌/筝/阮/笳专名",
        "tried": "cache-shishuoxinyu|data_scripts/_cache/世說新語-20261204/|scanned-no-vessel-name",
        "next": "recheck-with-qincao-yuefu|-|pending",
        "reason": "已抓《世說新語》（劉宋劉義慶）快照五卷，逐卷检得「人琴俱亡」一类"
                  "奏琴记事与「阮籍/阮咸」姓氏，未检得作为专名的琴/瑟/琵琶/箜篌/筝/"
                  "阮（乐器）/笳器名条目。本轮不据记事反推器名。",
    },
]


def read_lines(path: str) -> list[str]:
    with open(path, encoding="utf-8") as f:
        return f.read().splitlines()


def clean_line(raw: str) -> str:
    s = raw.strip().rstrip("¶").strip()
    return re.sub(r"[\s　]+", " ", s)


def juan_of(path: str) -> str:
    """从卷首 `#+PROPERTY: JUAN/ FILE` 取卷次标签。"""
    juan = ""
    for line in read_lines(path)[:12]:
        m = re.match(r"#\+PROPERTY:\s*JUAN\s+(\S.*)", line)
        if m:
            juan = m.group(1).strip()
    return juan


def scan_ding_book(cache_dir: str, title: str, mode: str) -> dict[str, dict]:
    """扫一册鼎类底本，返回 {器名: 候选条目}。"""
    out: dict[str, dict] = {}
    base = os.path.join(CACHE_DIR, cache_dir)
    if not os.path.isdir(base):
        return out
    for name in sorted(os.listdir(base)):
        if not name.endswith(".txt"):
            continue
        path = os.path.join(base, name)
        juan = juan_of(path)
        source = f"{title}·{juan}" if juan else title
        for lineno, raw in enumerate(read_lines(path), start=1):
            s = clean_line(raw)
            if not s:
                continue
            if mode == "toc":
                m = re.match(rf"^([{CJK}]{{1,10}}鼎)\s*[（(]", s)
            elif mode == "jinshi":
                m = re.match(rf"^([{CJK}]{{1,10}}鼎)銘$", s)
            else:  # kuanshi：标题行 或 标题+短释文 token
                m = re.match(rf"^([{CJK}]{{1,10}}鼎)([\s　][^\s　]{{0,4}})?$", s)
            if not m:
                continue
            vessel = m.group(1)
            if vessel.startswith(BAD_START) or vessel in GROUP_LABELS:
                continue
            if vessel not in out:
                out[vessel] = {
                    "name": vessel, "alias": "", "kind": "礼器",
                    "source": source, "excerpt": s,
                    "file": name, "line": lineno,
                }
    return out


def load_main(tsv: str) -> tuple[list[str], dict[str, set[str]], int]:
    """读主表：返回 (全部行, {names, aliases}, 最大序号)。"""
    rows = read_lines(tsv) if os.path.isfile(tsv) else [
        "\t".join(MAIN_HEADER)]
    names: set[str] = set()
    aliases: set[str] = set()
    max_no = 0
    for raw in rows[1:]:
        if not raw.strip():
            continue
        cols = raw.split("\t")
        if len(cols) < 2:
            continue
        names.add(cols[1].strip())
        if len(cols) > 2 and cols[2].strip():
            for a in cols[2].replace("、", "|").split("|"):
                aliases.add(a.strip())
        m = re.search(r"-(\d+)$", cols[0])
        if m:
            max_no = max(max_no, int(m.group(1)))
    return rows, {"names": names, "aliases": aliases}, max_no


def append_main(tsv: str, prefix: str, candidates: list[dict]) -> int:
    rows, existing, max_no = load_main(tsv)
    added = 0
    for cand in candidates:
        if cand["name"] in existing["names"] or cand["name"] in existing["aliases"]:
            continue
        if cand["alias"] and cand["alias"] in existing["aliases"]:
            continue
        max_no += 1
        new_id = f"{prefix}-{max_no:03d}"
        row = [
            new_id, cand["name"], cand["alias"], cand["kind"],
            cand["excerpt"], "", "", "", "", "medium",
            cand["source"], f"cache:{cand['file']}:{cand['line']}",
        ]
        rows.append("\t".join(row))
        existing["names"].add(cand["name"])
        added += 1
    if added:
        with open(tsv, "w", encoding="utf-8") as f:
            f.write("\n".join(rows) + "\n")
    return added


def load_unresolved_source(tsv: str) -> tuple[list[str], set[str]]:
    rows = read_lines(tsv) if os.path.isfile(tsv) else [
        "\t".join(UNRES_HEADER)]
    subjects = {r.split("\t", 1)[0].strip() for r in rows[1:] if r.strip()}
    return rows, subjects


def append_unresolved_source(tsv: str, item: dict) -> bool:
    rows, subjects = load_unresolved_source(tsv)
    if item["subject"] in subjects:
        return False
    rows.append("\t".join([
        item["subject"], "", item["kind"], item["missing"],
        item["tried"], item["next"], item["reason"],
    ]))
    with open(tsv, "w", encoding="utf-8") as f:
        f.write("\n".join(rows) + "\n")
    return True


def load_ledger() -> tuple[list[str], set[str]]:
    path = os.path.join(UNRES_DIR, "entity.tsv")
    rows = read_lines(path) if os.path.isfile(path) else []
    ids = {r.split("\t", 1)[0].strip() for r in rows[2:] if r.strip()}
    return rows, ids


def append_ledger(item: dict) -> bool:
    path = os.path.join(UNRES_DIR, "entity.tsv")
    rows, ids = load_ledger()
    ledger_id = f"entity-{item['subject']}"
    if ledger_id in ids:
        return False
    rows.append("\t".join([
        ledger_id, "entity", item["subject"], item["missing"],
        item["tried"], item["next"],
        "weekly: 周更 CI 重试；底本可达后逐字核对回填",
        "0", "", "NEW", item["reason"],
    ]))
    with open(path, "w", encoding="utf-8") as f:
        f.write("\n".join(rows) + "\n")
    return True


def main() -> int:
    # ── 鼎类抽取 ──────────────────────────────────────────────
    ding: dict[str, dict] = {}
    for cache_dir, title, mode in DING_BOOKS:
        for vessel, cand in scan_ding_book(cache_dir, title, mode).items():
            ding.setdefault(vessel, cand)
    ding_rows = list(ding.values())
    ding_tsv = os.path.join(ENTITY_DIR, "cauldron.tsv")
    ding_added = append_main(ding_tsv, "cauldron", ding_rows)

    # ── 琴类抽取（人工复核快照的专名条目）──────────────────────
    qin_rows: list[dict] = []
    for cur in QIN_CURATED:
        qin_rows.append({
            "name": cur["name"], "alias": cur["alias"], "kind": cur["kind"],
            "source": cur["source"], "excerpt": None,
            "file": cur["file"], "line": cur["line"],
        })
        # 回填逐字原文片段，确保 excerpt 确实出自快照行。
        snap = os.path.join(CACHE_DIR, cur["cache_dir"], cur["file"])
        lines = read_lines(snap)
        if 1 <= cur["line"] <= len(lines):
            qin_rows[-1]["excerpt"] = clean_line(lines[cur["line"] - 1])
    qin_tsv = os.path.join(ENTITY_DIR, "zither.tsv")
    qin_added = append_main(qin_tsv, "zither", qin_rows)

    # ── 未解台账双写：源表 + 域台账 ────────────────────────────
    src_by_cat = {"琴": os.path.join(ENTITY_DIR, "zither_unresolved.tsv"),
                  "鼎": os.path.join(ENTITY_DIR, "cauldron_unresolved.tsv")}
    ledger_added = 0
    for item in UNRESOLVED_ITEMS:
        src_tsv = src_by_cat[item["category"]]
        append_unresolved_source(src_tsv, item)
        if append_ledger(item):
            ledger_added += 1

    print(f"鼎类新增主表条目：{ding_added}（去重后候选 {len(ding_rows)}）")
    print(f"琴类新增主表条目：{qin_added}（候选 {len(qin_rows)}）")
    print(f"未解台账新增登记：{ledger_added}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
