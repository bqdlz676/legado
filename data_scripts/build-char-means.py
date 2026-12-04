#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""字→书证层构建器（build-char-means.py）。

口径对齐旧项目 `char_mean(ch, book, chap, keep, src)`（见 Luowen Db.java:30）：
为 ``char_dict.txt`` 收录的字头，逐条挂「哪本书 / 第几卷页 / 书证原文 / 来源锚点」。

产出 `app/src/main/assets/dict/char_means.tsv`，列：
    ch  book  chap  quote  src  confidence
  - book：括注里的书名原样保留（集韻/說文/正字通/風俗通/詩/書/左傳…），不清洗。
  - chap：康熙拆「集次 / 頁 / 序」；说文取卷次；取不到留空并在 confidence 降档。
  - quote：书名后逐字截取的原文片段（≤120 字），禁改写；必须是回源行的连续子串。
  - src：``kangxi-v3f:<行号>`` 或 ``shuowen-duanzhu:<文件>:<行号>``，必须能回源。

数据源（纯离线，只读 `data_scripts/_cache/dict-20261202/`，不联网、不读 assets 之外路径）：
  - ``kangxiDictText/kangxizidian-v3f.txt``：康熙字典全文 46814 行。
  - ``shuowen-duanzhu/Codes/data/*.json``：说文段注 9833 条（取許慎說文原文句，段注案语不入）。

规则：
  - 先按 `char_dict.txt` 字头命中；命中才出条目。
  - 单字书证按书名去重后取前 8 条。
  - 纯标准库、确定性、幂等；不编译、不做 git 写。

用法（仓库根）：
  python3 data_scripts/build-char-means.py            # 生成产物并登记 manifest
  python3 data_scripts/build-char-means.py --check  # 四项自检，不通过 exit 1
"""
from __future__ import annotations

import hashlib
import json
import os
import re
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CACHE_DIR = os.path.join(REPO_ROOT, "data_scripts", "_cache", "dict-20261202")
KANGXI_FILE = os.path.join(CACHE_DIR, "kangxiDictText", "kangxizidian-v3f.txt")
SHUOWEN_DIR = os.path.join(CACHE_DIR, "shuowen-duanzhu", "Codes", "data")
CHAR_DICT = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "char_dict.txt")
OUT_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "dict")
OUT_TSV = os.path.join(OUT_DIR, "char_means.tsv")
MANIFEST = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "data_manifest.json")

QUOTE_MAX = 120          # 单条文证截字上限（任务口径 ≤120 字）
MAX_PER_CHAR = 8         # 单字书证上限（按书名去重后取前 8）
SOURCE_SNAPSHOT = "kangxi-v3f / shuowen-duanzhu 快照（data_scripts/_cache/dict-20261202/，见 SOURCES.md）"

# 括注里的非书名标记：传注/音义/按语连接词，不是引证典籍，单列剔除。
# 为什么写死：表格式是契约的一部分；让脚本按词典猜书名会把「註」「疏」误挂成书。
STOP_BOOKS = {
    "註", "疏", "傳", "箋", "釋文", "徐曰", "徐鉉曰", "徐鍇曰", "又",
    "郭註", "師古註", "鄭註", "朱註", "毛傳", "朱傳", "音義", "直音",
    "正義", "案", "按", "急就篇註", "郭璞註",
}

HEADER = "# ch\tbook\tchap\tquote\tsrc\tconfidence\n"
HEADER_NOTE = "# 字→书证层：book 书名原样；chap 卷/页/序；quote 为回源行逐字子串；src 锚点可回源\n"

_BRACKET_RE = re.compile(r"【([^】]+)】")
_JIJI_RE = re.compile(r"〈([^〉]+)〉")
_PAGE_RE = re.compile(r"頁(\d+)第(\d+)")


def _sha256_file(path: str) -> str:
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 16), b""):
            h.update(chunk)
    return h.hexdigest()


def _strip_ends(s: str) -> str:
    """去两端空白与私用区分隔符；内部字符一字不动（保住回源子串锚点）。"""
    while s:
        ch = s[0]
        if ch.isspace() or 0xE000 <= ord(ch) <= 0xF8FF:
            s = s[1:]
        else:
            break
    while s:
        ch = s[-1]
        if ch.isspace() or 0xE000 <= ord(ch) <= 0xF8FF:
            s = s[:-1]
        else:
            break
    return s


def _clean_quote(slice_text: str) -> str:
    """截出书證片段：只去两端空白/私用区分隔符/尾缀连接词，内部一字不改。

    为什么不剥内部字符：--check 要求 quote 是回源行的连续子串，剥内部字符会断锚点。
    """
    s = _strip_ends(slice_text)
    # 尾部残留的连接词/圈号再收一次。
    s = s.rstrip("又〇 \u3000")
    s = _strip_ends(s)
    if len(s) > QUOTE_MAX:
        s = s[:QUOTE_MAX]
    return s


def _chap_confidence(chap: str, quote: str) -> str:
    """三档置信：有卷页且书证成句=high；缺卷页或书证过短=medium；两头都缺=low。"""
    if chap and len(quote) >= 4:
        return "high"
    if chap or len(quote) >= 4:
        return "medium"
    return "low"


def load_dict_heads() -> list[str]:
    """读 char_dict.txt 字头，保持文件顺序；去重但保留首次出现次序。"""
    heads: list[str] = []
    seen: set[str] = set()
    with open(CHAR_DICT, encoding="utf-8") as f:
        for line in f:
            parts = line.rstrip("\n").split("\t")
            if not parts:
                continue
            ch = parts[0].strip()
            if ch and ch not in seen:
                seen.add(ch)
                heads.append(ch)
    return heads


def parse_kangxi(heads: set[str]):
    """解析康熙全文，产出 {(ch): [ {book, chap, quote, src, confidence}, ... ]}。"""
    out: dict[str, list[dict]] = {}
    with open(KANGXI_FILE, encoding="utf-8") as f:
        for lineno, raw in enumerate(f, 1):
            line = raw.rstrip("\n")
            cols = line.split("\t")
            head = cols[0].strip() if cols else ""
            if head not in heads:
                continue
            body = cols[2] if len(cols) > 2 else (cols[-1] if cols else "")

            jiji_m = _JIJI_RE.search(body)
            page_m = _PAGE_RE.search(body)
            chap_parts = []
            if jiji_m:
                chap_parts.append(jiji_m.group(1))
            if page_m:
                chap_parts.append("頁" + page_m.group(1))
                chap_parts.append("第" + page_m.group(2))
            chap = "/".join(chap_parts)

            marks = list(_BRACKET_RE.finditer(body))
            seen_books: set[str] = set()
            entries = out.setdefault(head, [])
            for idx, m in enumerate(marks):
                book = m.group(1).strip()
                if book.endswith("字部") or book in STOP_BOOKS:
                    continue  # 部首括注 / 传注标记，不是引证书名
                end = marks[idx + 1].start() if idx + 1 < len(marks) else len(body)
                quote = _clean_quote(body[m.end():end])
                if not quote or book in seen_books:
                    continue
                seen_books.add(book)
                entries.append({
                    "book": book,
                    "chap": chap,
                    "quote": quote,
                    "src": "kangxi-v3f:%d" % lineno,
                    "confidence": _chap_confidence(chap, quote),
                })
    return out


def _explanation_line(raw_lines: list[str], explanation: str) -> int:
    """定位 explanation 字段所在行号（1-based）；找不到回落 1。"""
    for i, ln in enumerate(raw_lines, 1):
        if '"explanation"' in ln:
            return i
    return 1


def parse_shuowen(heads: set[str]):
    """解析说文段注 JSON：书证取 explanation（許慎原文句），段注案语不采。"""
    out: dict[str, list[dict]] = {}
    names = sorted(n for n in os.listdir(SHUOWEN_DIR) if n.endswith(".json"))
    for fname in names:
        fpath = os.path.join(SHUOWEN_DIR, fname)
        try:
            with open(fpath, encoding="utf-8") as f:
                raw_lines = f.read().splitlines()
            data = json.loads("\n".join(raw_lines))
        except (OSError, ValueError):
            continue
        head = (data.get("wordhead") or "").strip()
        explanation = (data.get("explanation") or "").strip()
        if not head or head not in heads or not explanation:
            continue
        volume = (data.get("volume") or "").strip()
        chap = volume if volume else ""
        quote = _clean_quote(explanation)
        if not quote:
            continue
        lineno = _explanation_line(raw_lines, explanation)
        entries = out.setdefault(head, [])
        entries.append({
            "book": "說文",
            "chap": chap,
            "quote": quote,
            "src": "shuowen-duanzhu:%s:%d" % (fname, lineno),
            "confidence": _chap_confidence(chap, quote),
        })
    return out


def build_rows():
    """生成 TSV 行（不含表头），按 char_dict 顺序；返回 (rows, stats)。"""
    heads = load_dict_heads()
    head_set = set(heads)
    kangxi = parse_kangxi(head_set)
    shuowen = parse_shuowen(head_set)

    rows: list[list[str]] = []
    covered: set[str] = set()
    book_count: dict[str, int] = {}
    for ch in heads:
        entries: list[dict] = []
        # 康熙在前、说文兜底；同书名去重保留先见。
        for e in kangxi.get(ch, []) + shuowen.get(ch, []):
            if any(x["book"] == e["book"] for x in entries):
                continue
            entries.append(e)
        entries = entries[:MAX_PER_CHAR]
        if not entries:
            continue
        covered.add(ch)
        for e in entries:
            rows.append([ch, e["book"], e["chap"], e["quote"], e["src"], e["confidence"]])
            book_count[e["book"]] = book_count.get(e["book"], 0) + 1

    stats = {
        "dict_heads": len(heads),
        "covered": len(covered),
        "uncovered": len(head_set - covered),
        "entries": len(rows),
        "book_count": book_count,
    }
    return rows, stats


def render_tsv(rows: list[list[str]]) -> str:
    out = HEADER_NOTE + HEADER
    for r in rows:
        # body 列来自源文本切列，本不含制表/换行；兜底替换保 TSV 结构不坏。
        cells = [c.replace("\t", " ").replace("\r", " ").replace("\n", " ") for c in r]
        out += "\t".join(cells) + "\n"
    return out


def update_manifest(rows: list[list[str]], text: str) -> None:
    """把本产物登记进 data_manifest.json；只补本条目，其余条目原样保留。"""
    os.makedirs(OUT_DIR, exist_ok=True)
    rel = "dict/char_means.tsv"
    conf_dist: dict[str, int] = {}
    for r in rows:
        conf_dist[r[5]] = conf_dist.get(r[5], 0) + 1
    # 行数口径与 data-manifest.py measure() 对齐：非空行即计，含 # 表头注释行。
    nonempty = sum(1 for ln in text.splitlines() if ln.strip())
    entry = {
        "path": rel,
        "domain": "DICT",
        "rows": nonempty,
        "bytes": len(text.encode("utf-8")),
        "sha256": hashlib.sha256(text.encode("utf-8")).hexdigest(),
        "generator": "build-char-means.py",
        "legacy_flat": False,
        "has_source": True,
        "confidence": conf_dist,
        "source_snapshot": SOURCE_SNAPSHOT,
    }
    manifest = {"schemaVersion": 1, "entries": []}
    if os.path.exists(MANIFEST):
        try:
            with open(MANIFEST, encoding="utf-8") as f:
                manifest = json.load(f)
        except (OSError, ValueError):
            manifest = {"schemaVersion": 1, "entries": []}
    entries = [e for e in manifest.get("entries", []) if e.get("path") != rel]
    entries.append(entry)
    entries.sort(key=lambda e: e["path"])
    manifest["entries"] = entries
    with open(MANIFEST, "w", encoding="utf-8") as f:
        json.dump(manifest, f, ensure_ascii=False, indent=2)
        f.write("\n")


def cmd_build() -> int:
    rows, stats = build_rows()
    text = render_tsv(rows)
    os.makedirs(OUT_DIR, exist_ok=True)
    with open(OUT_TSV, "w", encoding="utf-8") as f:
        f.write(text)
    update_manifest(rows, text)
    avg = stats["entries"] / stats["covered"] if stats["covered"] else 0.0
    print("BUILD char_means: 条目 %d / 覆盖字 %d / 无书证字 %d / 平均 %.2f 条每字"
          % (stats["entries"], stats["covered"], stats["uncovered"], avg))
    return 0


# ---- --check 自检 -----------------------------------------------------------

def _read_tsv() -> list[list[str]]:
    rows: list[list[str]] = []
    with open(OUT_TSV, encoding="utf-8") as f:
        for line in f:
            if not line.strip() or line.startswith("#"):
                continue
            rows.append(line.rstrip("\n").split("\t"))
    return rows


def _load_sources():
    """预载快照：康熙全文行表 + 说文 JSON 缓存，避免逐条开文件拖慢 --check。"""
    kangxi_lines: list[str] = []
    with open(KANGXI_FILE, encoding="utf-8") as f:
        kangxi_lines = [raw.rstrip("\n") for raw in f]
    shuowen: dict[str, dict] = {}
    for fname in os.listdir(SHUOWEN_DIR):
        if not fname.endswith(".json"):
            continue
        try:
            with open(os.path.join(SHUOWEN_DIR, fname), encoding="utf-8") as f:
                raw = f.read()
            shuowen[fname] = {"data": json.loads(raw), "lines": raw.splitlines()}
        except (OSError, ValueError):
            continue
    return kangxi_lines, shuowen


def _resolve_source(src: str, quote: str, kangxi_lines: list[str],
                   shuowen: dict[str, dict]) -> tuple[bool, str]:
    """回源校验：src 锚点能定位到快照行，且 quote 是该行（或说文 explanation）子串。"""
    if src.startswith("kangxi-v3f:"):
        lineno = int(src.split(":", 1)[1])
        if not (1 <= lineno <= len(kangxi_lines)):
            return False, "kangxi 行号越界 %d" % lineno
        return (quote in kangxi_lines[lineno - 1]), "kangxi 行 %d" % lineno
    if src.startswith("shuowen-duanzhu:"):
        _, fname, lineno_s = src.split(":", 2)
        lineno = int(lineno_s)
        entry = shuowen.get(fname)
        if entry is None:
            return False, "说文文件缺失 %s" % fname
        explanation = entry["data"].get("explanation", "")
        if not (1 <= lineno <= len(entry["lines"])):
            return False, "说文行号越界 %s:%d" % (fname, lineno)
        return (quote in explanation), "说文 %s:%d" % (fname, lineno)
    return False, "src 前缀未知：" + src


def cmd_check() -> int:
    problems: list[str] = []
    heads = set(load_dict_heads())
    rows = _read_tsv()

    # ① src 回源 + quote 子串；② ch 在 char_dict.txt 存在。
    kangxi_lines, shuowen = _load_sources()
    for i, r in enumerate(rows, 1):
        if len(r) != 6:
            problems.append("第 %d 行列数 %d（应为 6）" % (i, len(r)))
            continue
        ch, book, chap, quote, src, conf = r
        if ch not in heads:
            problems.append("第 %d 行字头 %s 不在 char_dict.txt" % (i, ch))
        if not book or not quote:
            problems.append("第 %d 行 book/quote 为空" % i)
        if conf not in ("high", "medium", "low"):
            problems.append("第 %d 行 confidence 非法：%s" % (i, conf))
        ok, where = _resolve_source(src, quote, kangxi_lines, shuowen)
        if not ok:
            problems.append("第 %d 行回源失败（%s，quote=%s）" % (i, where, quote[:20]))

    with open(OUT_TSV, encoding="utf-8") as f:
        on_disk = f.read()
    nonempty = sum(1 for ln in on_disk.splitlines() if ln.strip())

    # ③ 条数与 sha256 与 manifest 一致。
    if os.path.exists(MANIFEST):
        with open(MANIFEST, encoding="utf-8") as f:
            manifest = json.load(f)
        entry = next((e for e in manifest.get("entries", [])
                      if e.get("path") == "dict/char_means.tsv"), None)
        if entry is None:
            problems.append("manifest 未登记 dict/char_means.tsv")
        else:
            if entry.get("rows") != nonempty:
                problems.append("manifest 条数 %s / 磁盘 %d" % (entry.get("rows"), nonempty))
            if entry.get("sha256") != _sha256_file(OUT_TSV):
                problems.append("manifest sha256 与磁盘不一致")

    # ④ 幂等：重跑流水线序列化结果与磁盘逐字节一致。
    rebuilt_rows, _ = build_rows()
    rebuilt_text = render_tsv(rebuilt_rows)
    if rebuilt_text != on_disk:
        problems.append("重跑产物与磁盘不一致（幂等失败）")

    if problems:
        for p in problems[:30]:
            print("  ✗ " + p)
        print("CHAR-MEANS-CHECK: FAIL（条目 %d / 问题 %d）" % (len(rows), len(problems)))
        return 1
    print("CHAR-MEANS-CHECK: OK（条目 %d / 回源全通过 / 幂等一致）" % len(rows))
    return 0


def main(argv: list[str]) -> int:
    if "--check" in argv:
        return cmd_check()
    return cmd_build()


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
