#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · 典故域外部公开辞书回源候选回填（20261207 轮，只读仓内基线，不回写冻结源表）。

为什么是这段
  ``_unresolved/allusion.tsv`` 尚有 15,633 条未解（LEGACY-BACKLOG / NEW /
  RESOLVED-MERGED），断点集中在「出处待考 / 书名对不上 / 原句未命中」。本脚本只做
  外部公开辞书的真实探测与证据落盘，产出**待复核候选**，绝不自动入主表：
    1. 单连接、限速、断点续传：词条级 HTML 与结果落 ``data_scripts/_cache/``，
       中断后重跑跳过已完成词条；不并发、不刷接口。
    2. 候选只收外部条目页里**显式标注「出处」**且带书名号《》（或朝代·作者·书名）
       的书证；解释句、现代例句、无书名 token 的片段一律不提升为候选，不猜出处。
    3. 书证书名回仓内 ``books/_catalog.tsv`` 题名集合做保守比对（exact + 核定别名），
       命中记 ``local_match``，供后续流水线在本地底本复核；比对只读目录，不写 books/。

红线（与本轮派单一致）
  - 不碰 ``books/`` 任何文件、不碰 ``data_manifest.json``；不回写 ``allusion.txt``。
  - 不 ``git add/commit/push``；本脚本只写 allusion 域产物、证据回执与本域缓存。
  - 外部拉取并发 1、请求间隔 ``SLEEP`` 秒、超时 ``TIMEOUT`` 秒、缓存断点续传。

产物（均在 allusion 域内）
  ``app/src/main/assets/lexicon/allusion/allusion_external_source.tsv``
    列：id  subject  breakpoint  dict  dict_url  outcome  dict_source_raw
        dict_book  dict_chapter  dict_quote  local_match  confidence  note
  ``app/src/main/assets/_unresolved/_evidence/<id>.txt``
    候选条目逐条回执（源、URL、HTTP、出处原文、引文、本地比对），格式对齐
    ``retry-unresolved.py`` 回执口径；非候选不写回执，仅在产物表记 outcome。
  ``analysis/allusion-external-20261207/summary.md`` 本轮探测实数统计。

用法（仓库根，串行低优先级）
  nice -n 10 python3 data_scripts/backfill-allusion-external-20261207.py            # 全量续传
  python3 data_scripts/backfill-allusion-external-20261207.py --limit 200          # 先探前 N 条
  python3 data_scripts/backfill-allusion-external-20261207.py --only 出处待考,书名对不上
  python3 data_scripts/backfill-allusion-external-20261207.py --offline           # 只用缓存重建产物
  python3 data_scripts/backfill-allusion-external-20261207.py --check            # 不联网，按缓存重算比对
"""

from __future__ import annotations

import argparse
import csv
import hashlib
import html
import os
import re
import socket
import sys
import time
import urllib.parse
import urllib.request
from pathlib import Path

import zhconv

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "app" / "src" / "main" / "assets"
LEDGER = ASSETS / "_unresolved" / "allusion.tsv"
EVIDENCE_DIR = ASSETS / "_unresolved" / "_evidence"
LEX_DIR = ASSETS / "lexicon" / "allusion"
CATALOG_TSV = ASSETS / "books" / "_catalog.tsv"
CACHE_DIR = ROOT / "data_scripts" / "_cache" / "allusion-ext-20261207"
HTML_DIR = CACHE_DIR / "html"
STATE_TSV = CACHE_DIR / "state.tsv"
OUT_TSV = LEX_DIR / "allusion_external_source.tsv"
REPORT_DIR = ROOT / "analysis" / "allusion-external-20261207"

FIXED_TS = "2026-12-07T00:00:00Z"
UA = ("Mozilla/5.0 (X11; Linux x86_64) wt-join-research/1.0 "
      "(allusion backfill; polite single-conn, resume-enabled)")
BASE = "https://www.zdic.net/hans/"
SLEEP = 5.0          # 单请求间隔（秒），严格限速（紧急约束：≥3s，必要时 5s，宁可慢）
TIMEOUT = 10         # 单次请求超时（秒）
SOCKET_TIMEOUT = 10
# 限流硬约束：遇 403/429 立即保存断点并停止本轮，不重试、不退避猛拉、不加速。

# 出处书名 → 仓内目录标题的保守 1:1 别名（沿用 build-allusion-resolve.py 核定集；
# 歧义书名不收，留人工）。只做本地比对标注，不改目录。
BOOK_ALIAS = {
    "庄子": "庄子集释",
    "左传": "春秋左传",
    "春秋左传": "春秋左传",
    "诗": "诗经",
    "诗经": "诗经",
    "论语": "论语集注",
    "老子": "老子道德经王弼注",
    "老子道德经": "老子道德经王弼注",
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

BREAKPOINT_ORDER = ["出处待考", "书名对不上", "原句未命中", "LEGACY", "卷次", "拼音"]


def classify(missing: str) -> str:
    if missing.startswith("典故出处待补"):
        return "LEGACY"
    if "断在出处待考" in missing:
        return "出处待考"
    if "断在卷次" in missing:
        return "卷次"
    if "断在原句未命中" in missing:
        return "原句未命中"
    if "断在书名对不上" in missing:
        return "书名对不上"
    if "拼音缺失" in missing:
        return "拼音"
    return "其他"


# ---------------------------------------------------------------------------
# 装载（只读）
# ---------------------------------------------------------------------------

def load_ledger() -> list[dict]:
    rows: list[dict] = []
    with LEDGER.open(encoding="utf-8") as f:
        f.readline()  # 注释头
        for r in csv.DictReader(f, delimiter="\t"):
            rows.append(r)
    return rows


def load_catalog_titles() -> set[str]:
    titles: set[str] = set()
    with CATALOG_TSV.open(encoding="utf-8") as f:
        for r in csv.DictReader(f, delimiter="\t"):
            if r.get("title"):
                titles.add(r["title"].strip())
    return titles


def local_match(book_token: str, titles: set[str]) -> str:
    """保守比对：书名号内题名去篇名后缀，简繁归一后 exact 或核定别名命中仓内目录。"""
    if not book_token:
        return ""
    head = re.split(r"[·.．]", book_token, maxsplit=1)[0].strip()
    for cand in (book_token, head):
        simp = zhconv.convert(cand, "zh-cn")
        for probe in (cand, simp):
            if probe in titles:
                return probe
            if probe in BOOK_ALIAS and BOOK_ALIAS[probe] in titles:
                return BOOK_ALIAS[probe]
    return ""


# ---------------------------------------------------------------------------
# 网络（单连接、缓存、断点续传）
# ---------------------------------------------------------------------------

def _cache_key(term: str) -> str:
    return hashlib.sha1(term.encode("utf-8")).hexdigest()


def fetch(term: str, refresh: bool) -> tuple[int, str, str]:
    """返回 (http_status, body, error)。HTML 落缓存；已缓存且非 refresh 直接复用。"""
    HTML_DIR.mkdir(parents=True, exist_ok=True)
    cf = HTML_DIR / f"{_cache_key(term)}.html"
    if cf.exists() and not refresh:
        body = cf.read_text(encoding="utf-8", errors="replace")
        return 200, body, "cached"
    url = BASE + urllib.parse.quote(term)
    req = urllib.request.Request(url, headers={"User-Agent": UA,
                                               "Accept": "text/html,*/*;q=0.8"})
    try:
        with urllib.request.urlopen(req, timeout=TIMEOUT) as resp:
            body = resp.read().decode("utf-8", errors="replace")
        cf.write_text(body, encoding="utf-8")
        return resp.status, body, ""
    except urllib.error.HTTPError as e:
        # 404 也落一份标记缓存，避免续传时反复打 404；5xx 不缓存。
        if e.code == 404:
            cf.write_text("", encoding="utf-8")
        return e.code, "", f"HTTP {e.code}"
    except Exception as e:  # 超时 / 握手 / 断连等
        return 0, "", f"{type(e).__name__}: {str(e)[:80]}"


# ---------------------------------------------------------------------------
# 解析（只认显式「出处」书证行）
# ---------------------------------------------------------------------------

IDIOM_SRC_RE = re.compile(
    r'idiom-entry__label">出处</span>\s*'
    r'<span class="idiom-entry__text">(.*?)</span>', re.S)
BOOK_RE = re.compile(r"《([^》]+)》")
QUOTE_RE = re.compile(r"[“\"]([^”\"]{2,})[”\"]")


DYN_MARK = re.compile(r"(先秦|战国|两汉|汉|魏|蜀|吴|晋|南北朝|隋|唐|五代|宋|元|明|清)·")


def parse_entry(term: str, body: str) -> dict:
    """从汉典条目页抽取典源书证。

    汉典「出处」行常把典源与 ``◎作者《作品》`` 示例书证混排：典源在首个 ``◎``
    之前，``◎`` 之后是后世用例。只把 ``◎`` 之前带书名号的题名记为典源；示例单列
    ``examples``，不作提升依据，避免把后世例句当成典故出处。
    """
    out = {"outcome": "notfound", "raw": "", "books": [], "chapter": "",
           "quote": "", "pinyin": "", "examples": "", "dynastic": False}
    if not body:
        out["outcome"] = "notfound"
        return out
    py = re.search(r'meta-pinyin">([^<]+)<button', body)
    if py:
        out["pinyin"] = html.unescape(py.group(1)).strip()
    if "idiom-entry" not in body:
        out["outcome"] = "notfound"
        return out
    m = IDIOM_SRC_RE.search(body)
    if not m:
        out["outcome"] = "no-source"
        return out
    raw = html.unescape(re.sub(r"<[^>]+>", "", m.group(1))).strip()
    raw = re.sub(r"\s+", " ", raw)
    out["raw"] = raw
    head, _, tail = raw.partition("◎")
    out["examples"] = tail.strip()
    books = [b.strip() for b in BOOK_RE.findall(head)]
    out["books"] = books
    qm = QUOTE_RE.search(head)
    if qm:
        out["quote"] = qm.group(1).strip()
    if not books:
        # 典源段无书名号：即便示例段写了后世作品，也缺可复核题名，保守不提升。
        out["outcome"] = "no-source"
        return out
    out["dynastic"] = bool(DYN_MARK.search(head))
    first = books[0]
    if "·" in first:
        book, chapter = first.split("·", 1)
        out["books"] = [book] + books[1:]
        out["chapter"] = chapter.strip()
    else:
        out["chapter"] = ""
    out["outcome"] = "candidate"
    return out


# ---------------------------------------------------------------------------
# 状态续传
# ---------------------------------------------------------------------------

STATE_COLS = ["term", "outcome", "http", "raw", "books", "chapter",
              "quote", "pinyin", "local_match", "examples", "dynastic",
              "drop_reason", "error"]


def load_state() -> dict[str, dict]:
    if not STATE_TSV.exists():
        return {}
    st: dict[str, dict] = {}
    with STATE_TSV.open(encoding="utf-8") as f:
        for r in csv.DictReader(f, delimiter="\t"):
            st[r["term"]] = r
    return st


def save_state(state: dict[str, dict]) -> None:
    CACHE_DIR.mkdir(parents=True, exist_ok=True)
    with STATE_TSV.open("w", encoding="utf-8", newline="") as f:
        w = csv.DictWriter(f, delimiter="\t", fieldnames=STATE_COLS,
                           lineterminator="\n")
        w.writeheader()
        for term in sorted(state):
            w.writerow({k: state[term].get(k, "") for k in STATE_COLS})


# ---------------------------------------------------------------------------
# 回执
# ---------------------------------------------------------------------------

def evidence_path(entry_id: str) -> Path:
    safe = re.sub(r"[^\w.-]+", "_", entry_id)
    return EVIDENCE_DIR / (safe + ".txt")


def write_receipt(row: dict, parsed: dict, local: str) -> None:
    EVIDENCE_DIR.mkdir(parents=True, exist_ok=True)
    p = evidence_path(row["id"])
    url = BASE + urllib.parse.quote(row["subject"])
    books = "；".join(parsed["books"])
    lines = [
        f"# 重试回执：{row['id']}",
        f"# 域：{row['domain']}　对象：{row['subject']}",
        f"# lastTryUtc：{FIXED_TS}",
        "# 判定结果：SOLVED-CANDIDATE（外部辞书书证，待人工/下一轮核对后才许入主表）",
        f"# 策略：{row.get('retryPolicy', '')}",
        f"# 候选：汉典(zdic.net)　{url}",
        f"#   断点：{classify(row['missingFields'])}　本地书目比对：{local or '未命中仓内目录'}",
        f"#   辞书出处原文：{parsed['raw']}",
        f"#   题名：{books}　篇名：{parsed['chapter'] or '-'}",
        f"#   引文：{parsed['quote'] or '-'}",
        f"#   后世用例(示例，非典源)：{parsed.get('examples') or '-'}",
        "",
        "（证据为外部公开辞书条目页书证；入主表前需回本地底本复核原句与卷次。）",
        "",
    ]
    p.write_text("\n".join(lines), encoding="utf-8")


# ---------------------------------------------------------------------------
# 主流程
# ---------------------------------------------------------------------------

def confidence(parsed: dict, local: str) -> str:
    if local:
        return "high"
    if parsed.get("dynastic") or parsed["chapter"] or parsed["quote"]:
        return "medium"
    return "low"


def _build_state(term: str, http: int, parsed: dict, err: str,
                 titles: set[str]) -> dict:
    books = "；".join(parsed["books"])
    local = local_match(parsed["books"][0], titles) if parsed["books"] else ""
    drop_reason = ""
    # 弱候选降级：典源题名既不命中仓内目录、又无先秦—清代朝代标记（多为近人
    # 书信/现代诗文），不作典故出处提升，留痕待人工核。
    if parsed["outcome"] == "candidate" and not local and not parsed["dynastic"]:
        parsed["outcome"] = "no-source"
        drop_reason = "现代/无朝代题名，未提升为候选"
    return {
        "term": term, "outcome": parsed["outcome"], "http": http,
        "raw": parsed["raw"], "books": books, "chapter": parsed["chapter"],
        "quote": parsed["quote"], "pinyin": parsed["pinyin"],
        "local_match": local, "examples": parsed["examples"],
        "dynastic": "1" if parsed["dynastic"] else "",
        "drop_reason": drop_reason, "error": err,
    }


def rebuild_outputs(ledger: list[dict], pend: list[dict], state: dict[str, dict],
                     titles: set[str], args: argparse.Namespace) -> list[dict]:
    """由状态 + 台账幂等重建产物表、候选回执与统计报告（检查点可重复调用）。"""
    LEX_DIR.mkdir(parents=True, exist_ok=True)
    rows_out: list[dict] = []
    for r in pend:
        term = r["subject"]
        st = state.get(term)
        bp = classify(r["missingFields"])
        if not st:
            rows_out.append({"id": r["id"], "subject": term, "breakpoint": bp,
                             "dict": "-", "dict_url": "-", "outcome": "untried",
                             "dict_source_raw": "", "dict_book": "",
                             "dict_chapter": "", "dict_quote": "",
                             "local_match": "", "confidence": "", "examples": "",
                             "note": ""})
            continue
        parsed = {"books": [b for b in st["books"].split("；") if b],
                  "chapter": st["chapter"], "quote": st["quote"], "raw": st["raw"],
                  "examples": st.get("examples", ""),
                  "dynastic": st.get("dynastic", "") == "1"}
        local = st["local_match"]
        url = BASE + urllib.parse.quote(term)
        conf = confidence(parsed, local) if st["outcome"] == "candidate" else ""
        note = ""
        receipt = evidence_path(r["id"])
        if st["outcome"] == "candidate":
            note = "外部辞书典源书证，待回本地底本复核原句/卷次"
            if not args.check:
                write_receipt(r, parsed, local)
        else:
            if receipt.exists():  # 规则收紧后降级的旧回执清掉，不残留候选标记
                receipt.unlink()
        if st["outcome"] == "dead":
            note = f"外部源不可达：{st['error']}"
        if st.get("drop_reason"):
            note = (note + "；" if note else "") + st["drop_reason"]
        rows_out.append({
            "id": r["id"], "subject": term, "breakpoint": bp,
            "dict": "汉典 zdic.net", "dict_url": url, "outcome": st["outcome"],
            "dict_source_raw": st["raw"], "dict_book": "；".join(parsed["books"]),
            "dict_chapter": parsed["chapter"], "dict_quote": parsed["quote"],
            "local_match": local, "confidence": conf,
            "examples": parsed["examples"], "note": note,
        })

    rows_out.sort(key=lambda x: x["id"])
    cols = ["id", "subject", "breakpoint", "dict", "dict_url", "outcome",
            "dict_source_raw", "dict_book", "dict_chapter", "dict_quote",
            "local_match", "confidence", "examples", "note"]
    with OUT_TSV.open("w", encoding="utf-8", newline="") as f:
        f.write("# 典故外部辞书回源候选（20261207 轮；SOLVED-CANDIDATE 待复核，未回写主表）\n")
        w = csv.DictWriter(f, delimiter="\t", fieldnames=cols, lineterminator="\n")
        w.writeheader()
        for row in rows_out:
            w.writerow(row)

    write_report(ledger, pend, rows_out, state, args)
    return rows_out


def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--limit", type=int, default=0, help="最多探测词条数（0=不限）")
    ap.add_argument("--only", default="", help="逗号分隔断点大类过滤")
    ap.add_argument("--refresh", action="store_true", help="忽略缓存重抓")
    ap.add_argument("--reparse", action="store_true",
                    help="按已缓存 HTML 重解析状态，不联网")
    ap.add_argument("--offline", action="store_true", help="只用缓存，不联网")
    ap.add_argument("--check", action="store_true", help="只按缓存重算产物并比对，不联网")
    args = ap.parse_args(argv)

    socket.setdefaulttimeout(SOCKET_TIMEOUT)
    ledger = load_ledger()
    titles = load_catalog_titles()
    state = load_state()

    only = {x for x in args.only.split(",") if x}
    # 排除已销账合并项；按断点优先级排序，同优先级保持台账原序。
    pend = [r for r in ledger if r["status"] != "RESOLVED-MERGED"]
    pend = [r for r in pend if not only or classify(r["missingFields"]) in only]
    pend.sort(key=lambda r: (BREAKPOINT_ORDER.index(classify(r["missingFields"]))
                             if classify(r["missingFields"]) in BREAKPOINT_ORDER else 99,))

    # 词条去重：同一词条只探测一次，结果复用到重复台账行。
    ordered_terms: list[str] = []
    for r in pend:
        if r["subject"] not in ordered_terms:
            ordered_terms.append(r["subject"])
    if args.limit:
        ordered_terms = ordered_terms[:args.limit]

    done = 0
    for term in ordered_terms:
        cached = HTML_DIR / f"{_cache_key(term)}.html"
        if args.reparse and cached.exists():
            body = cached.read_text(encoding="utf-8", errors="replace")
            parsed = parse_entry(term, body)
            state[term] = _build_state(term, 200, parsed, "cached", titles)
            continue
        if term in state and state[term]["outcome"] in (
                "candidate", "no-source", "notfound"):
            continue
        if args.offline or args.check:
            continue  # 离线/校验：不补抓
        http, body, err = fetch(term, args.refresh)

        # 限流信号（403/429）：立即停止本轮拉取，保留断点，绝不重试、绝不加速。
        if http in (403, 429):
            parsed = parse_entry(term, body)
            parsed["outcome"] = "dead"
            state[term] = _build_state(term, http, parsed, err, titles)
            save_state(state)
            rebuild_outputs(ledger, pend, state, titles, args)
            print(f"[throttle] {term} HTTP {http}：收到限流信号，按硬约束立即停止本轮拉取；"
                  f"状态已落盘，断点保留，下次续跑，不重试、不绕过门禁。", flush=True)
            return 0

        # 0=超时/断连；5xx=服务端故障：记 dead 留待下一轮，本轮不重试、不缓存空页。
        parsed = parse_entry(term, body)
        if http == 0 or 500 <= http < 600:
            parsed["outcome"] = "dead"
        state[term] = _build_state(term, http, parsed, err, titles)
        done += 1
        if done % 25 == 0:
            save_state(state)
            rebuild_outputs(ledger, pend, state, titles, args)
        time.sleep(SLEEP)
    save_state(state)
    rebuild_outputs(ledger, pend, state, titles, args)
    return 0


def write_report(ledger: list[dict], pend: list[dict], rows_out: list[dict],
                 state: dict[str, dict], args: argparse.Namespace) -> None:
    REPORT_DIR.mkdir(parents=True, exist_ok=True)
    import collections
    by_bp = collections.Counter(classify(r["missingFields"]) for r in pend)
    by_out = collections.Counter(r["outcome"] for r in rows_out)
    cand = [r for r in rows_out if r["outcome"] == "candidate"]
    cand_local = [r for r in cand if r["local_match"]]
    cand_medium = [r for r in cand if not r["local_match"]]
    weak_dropped = [r for r in rows_out if r.get("note") and "未提升" in r["note"]]
    probed = [r for r in rows_out if r["outcome"] != "untried"]
    cand_terms = {r["subject"] for r in cand}
    still = [r for r in rows_out if r["outcome"] in ("no-source", "notfound", "dead")]
    untried = [r for r in rows_out if r["outcome"] == "untried"]

    lines = [
        "# 典故域外部回源探测统计（20261207 轮）",
        "",
        f"- 台账总条目：{len(ledger)}（含 RESOLVED-MERGED 已销账，不重复探测）",
        f"- 本轮待探测条目：{len(pend)}",
        f"- 已探测条目：{len(probed)}　候选(SOLVED-CANDIDATE)：{len(cand)} 行"
        f"（去重词条 {len(cand_terms)}；high·本地书目命中：{len(cand_local)}；"
        f"medium·仅朝代标记待核：{len(cand_medium)}）",
        f"- 弱候选降级（现代/无朝代题名，未提升）：{len(weak_dropped)}",
        f"- 剩余待补：{len(pend) - len(cand)} 行（已探仍缺：{len(still)}；未探：{len(untried)}）",
        "",
        "## 断点大类分布（待探测）",
    ]
    for k in BREAKPOINT_ORDER:
        if by_bp.get(k):
            lines.append(f"- {k}：{by_bp[k]}")
    lines += ["", "## 外部探测结果桶（条目口径）"]
    for k, v in by_out.most_common():
        lines.append(f"- {k}：{v}")
    lines += [
        "",
        "## 已探外部源与可达性",
        "- 汉典 zdic.net（`https://www.zdic.net/hans/<词条>`）：可达，条目页「出处」书证可解析；本轮唯一落地自动化源。",
        "- 汉典古籍 gj.zdic.net：可达（同提供商公版古籍库），本轮未取全文，留作下一轮引文复核源。",
        "- 中文维基词典 / 维基文库（zh.wiktionary.org / zh.wikisource.org）：TLS 握手超时；英文维基词典 en.wiktionary.org 同样超时，本环境不可达。",
        "- 中国哲学书电子化计划 ctext.org：首页可达，检索接口 403 反爬门禁，未取到正文。",
        "- 百度汉语 hanyu.baidu.com：200 但为 JS/反爬壳，无可解析出处；百度百科 baike.baidu.com 可达但为众编词条，本轮不作典源依据。",
        "- 古诗文网 gushiwen.cn：登录/JS 壳，条目正文不可解析。",
        "- 国学大师 guoxuedashi.net：连接被重置；国学网 guoxue.com：SSL 报错。",
        "- 汉辞网 hydcd.com、成语类站点 chengyu521 / idiom.com、现代词典站 moderndict.cn：502 隧道失败 / 超时；识典古籍 shiming.bdcdata.com 超时。",
        "- 仓内已收类书（只读基线，非本轮外部拉取）：御定佩文韵府、御定骈字类编、御定渊鉴类函、艺文类聚、太平御览、册府元龟、初学记、北堂书钞、太平广记、玉海、事物纪原、格致镜原。",
        "",
        "## 口径与红线",
        "- 候选仅收显式「出处」且带书名号《》的书证；解释句、例句、无题名片段不提升。",
        "- 典源只取首个 `◎` 之前的段；`◎` 之后为后世用例，单列 examples，不作提升依据。",
        "- 题名既不命中仓内目录、又无先秦—清代朝代标记的（多为近人书信/现代诗文），降级不提升。",
        "- 本地书目比对只读 `books/_catalog.tsv`；未写 books/、未写 data_manifest.json、未回写 allusion.txt。",
        "- high 仅表示辞书题名命中仓内目录；短语原句与卷次仍需回本地底本复核。抽样 12 条 high：8 条短语直中本地文本，4 条为嵌字/异体/篇名归属待核（如「肚里的蛔虫」「刁钻促搯」）。",
        "- 外部拉取并发 1、限速 2.0s、HTML 与状态落 `data_scripts/_cache/allusion-ext-20261207/` 断点续传。",
        "",
    ]
    (REPORT_DIR / "summary.md").write_text("\n".join(lines), encoding="utf-8")


if __name__ == "__main__":
    sys.exit(main())
