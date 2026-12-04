#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · 类书条目索引（只读底本，派生 ``lexicon/leishu/`` 索引产物）。

为什么是这段
  四大类书（太平御览 / 艺文类聚 / 北堂书钞 / 初学记）是典故、名物、制度、地名
  的最大引文库；本单只入底本与条目索引，不改消费侧代码。索引按「部—类—条」
  三层回源：``line`` 为底本 1-based 物理行号，``head`` 为条目首句前 24 个非
  空白字符，锚点可逐字回查原行。

口径（四书体例不一，分级口径在下方逐书写明，不在索引内强行拉平）
  - 太平御览：「部—类—引文」编排。条目引文以 ``《某书》曰：`` / ``又曰：``
    起头，自身无小题；索引只收类级条目，title 为类名（如 元气、谏诤三），
    section 为部名（如 天部一、人事部九十四）。
  - 艺文类聚：``●卷X 部名`` 卷首 + ``◇类名`` 类头。索引收类级条目，
    title 为 ◇ 类名，section 为部名；``【诗】【赋】`` 等体裁标签不入小题。
  - 北堂书钞：``○类名`` 类头，类下「标目 【引文】」inline 连排。索引收
    条目级条目，title 为标目短句，section 为类名。
  - 初学记：``○类名`` 类头，类下 ``【小题】正文`` 起行。索引收条目级条目，
    title 为【】内小题，section 为类名；叙事 / 事对 / 赋 / 诗 等体例标
    签是结构层标记，不作小题收录。

纪律
  - 纯标准库；幂等：行序按（书序、行号、标题）排定，产物无时间戳、无随机序，
    连跑两次字节不变。
  - 底本只读：本脚本不回写 books/*.txt；``--check`` 重算产物并逐字节比对。
  - 无明确小题或部类的散条（纯引文行、续行、校勘夹注行）不入索引，其行数
    在 ``_index.json`` 的 ``untitled_lines`` 与报告中如实列出，不补题、不猜题。

用法（仓库根）
  python3 data_scripts/build-leishu-index.py            # = --update
  python3 data_scripts/build-leishu-index.py --update
  python3 data_scripts/build-leishu-index.py --check

产物（app/src/main/assets/lexicon/leishu/）
  entries.tsv   列：book volume section title line head
  _index.json   四书实测条数 / 散条行数 / 域抽样数 / 产物与底本 sha256 / schema 说明
"""
import hashlib
import json
import os
import re
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
BOOKS_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "books")
LEX_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "lexicon", "leishu")
ENTRIES_TSV = os.path.join(LEX_DIR, "entries.tsv")
INDEX_JSON = os.path.join(LEX_DIR, "_index.json")

HEAD_LEN = 24  # head 列截取的非空白字符数

# 四书配置：file 底本文件名；title 书名；kind 解析体例
BOOKS = [
    {"file": "太平御览.txt", "title": "太平御览", "kind": "yulan"},
    {"file": "艺文类聚.txt", "title": "艺文类聚", "kind": "leiju"},
    {"file": "北堂书钞.txt", "title": "北堂书钞", "kind": "shuchao"},
    {"file": "初学记.txt", "title": "初学记", "kind": "chuxue"},
]

# 体例标签（初学记结构层标记，不作小题收录）
CHUXUE_LABELS = {"叙事", "事对", "赋", "诗", "铭", "赞", "颂", "箴"}

# 域抽样启发式（行级命中，互不排斥；仅给量级，不作实体抽取结论）
DOMAIN_PATTERNS = {
    "gudian": re.compile(r"《[^》]{1,12}》(?:曰|云|传|书|记|志|论|赋|诗|铭|颂|疏|奏|议|诏|令|箴|诔|檄|序|赞)"),
    "zhidu": re.compile(r"[官爵禄品级阶礼制律令科秩朝仪封]"),
    "mingwu": re.compile(r"[草木花果鸟兽虫鱼玉金帛丝器谷粮茶饮衣冠舟车羽毛鳞介]"),
    "diming": re.compile(r"[州郡县府京都关山江海乡里城邑阙塞]"),
}

VOL_YULAN = re.compile(r"^卷([一二三四五六七八九十百千零〇]+)[　\s]+(.+)$")
VOL_LEIJU = re.compile(r"^●卷([0-9一二三四五六七八九十]+)\s+(.+?)[［\[].*?$")
VOL_SHUCHAO = re.compile(r"^●?北堂书钞卷第([一二三四五六七八九十百零〇]+)\s*(.*)$")
VOL_CHUXUE = re.compile(r"^卷([0-9一二三四五六七八九十]+)\s+(.+?)(?:\u3000○.*)?$")
CLASS_CHUXUE = re.compile(r"^○\s*(.+)$")
BRACKET = re.compile(r"【([^】]*)】")

CITATION_MARK = re.compile(r"(《[^》]{1,12}》|又曰|又云|曰：|云：)")
PUNCT = re.compile(r"[，。、：；！？「」『』（）《》【】…—·]")


def _sha256_bytes(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def _sha256_file(path: str) -> str:
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 16), b""):
            h.update(chunk)
    return h.hexdigest()


def _snippet(text: str) -> str:
    """取首句前 HEAD_LEN 个非空白字符；TSV 安全转义。"""
    compact = "".join(text.split())
    return compact[:HEAD_LEN].replace("\t", " ").replace("\n", " ")


def _esc(value: str) -> str:
    return str(value).replace("\t", " ").replace("\n", " ").strip()


def _body_start_second_header(lines, header_re):
    """目录区在正文前重复一遍卷首；正文起点 = 第一个卷首行的第二次出现位置。"""
    first_idx = next((i for i, ln in enumerate(lines) if header_re.match(ln.strip())), None)
    if first_idx is None:
        return 0
    first = lines[first_idx].strip()
    for i in range(first_idx + 1, len(lines)):
        if lines[i].strip() == first:
            return i
    return first_idx


def parse_yulan(lines, book_title):
    """太平御览：类级条目。返回 (rows, untitled_lines)。"""
    rows = []
    body_start = _body_start_second_header(lines, VOL_YULAN)
    volume, section = "", ""
    untitled = 0
    for i in range(body_start, len(lines)):
        raw = lines[i]
        s = raw.strip()
        if not s:
            continue
        m = VOL_YULAN.match(s)
        if m:
            volume, section = "卷" + m.group(1), m.group(2).strip()
            continue
        if CITATION_MARK.search(s):
            untitled += 1
            continue
        # 类名：短行、无引文标点、非部名重复行、非占位符
        if len(s) <= 12 and not PUNCT.search(s) and "部" not in s:
            if s.strip("□") and not re.fullmatch(r"[-□]+", s):
                head = ""
                for j in range(i + 1, len(lines)):
                    if lines[j].strip():
                        head = _snippet(lines[j])
                        break
                rows.append({"book": book_title, "volume": volume, "section": section,
                             "title": s, "line": i + 1, "head": head})
                continue
        untitled += 1
    return rows, untitled


def _clean_leiju_title(t: str) -> str:
    """◇ 类头与首条引文同行连排时，截到引文标记前；去尾部校勘夹注。"""
    t = re.split(r"《|曰|云|［|\[", t, maxsplit=1)[0].strip()
    t = re.sub(r"［.*?］|\[.*?\]$", "", t).strip()
    return t


def parse_leiju(lines, book_title):
    """艺文类聚：类级条目（◇ 类头）。"""
    rows = []
    volume, section = "", ""
    untitled = 0
    in_body = False
    for i, raw in enumerate(lines):
        s = raw.strip()
        if not s:
            continue
        m = VOL_LEIJU.match(s)
        if m:
            in_body = True
            volume, section = "卷" + m.group(1), m.group(2).strip()
            continue
        if not in_body:
            continue
        if s.startswith("◇"):
            title = _clean_leiju_title(s[1:])
            if not title:
                untitled += 1
                continue
            head = ""
            for j in range(i + 1, len(lines)):
                if lines[j].strip():
                    head = _snippet(lines[j])
                    break
            rows.append({"book": book_title, "volume": volume, "section": section,
                         "title": title, "line": i + 1, "head": head})
            continue
        untitled += 1
    return rows, untitled


def parse_shuchao(lines, book_title):
    """北堂书钞：条目级（标目 【引文】 inline 连排）。"""
    rows = []
    volume, section, current_class = "", "", ""
    body_start = next((i for i, ln in enumerate(lines)
                       if VOL_SHUCHAO.match(ln.strip())), 0)
    in_body = False
    for i in range(body_start, len(lines)):
        raw = lines[i]
        s = raw.strip()
        if not s:
            continue
        m = VOL_SHUCHAO.match(s)
        if m:
            in_body = True
            volume, section = "卷" + m.group(1), m.group(2).strip()
            continue
        if not in_body:
            continue
        cm = CLASS_CHUXUE.match(s)
        if cm:
            current_class = cm.group(1).strip()
            continue
        # 一行内多个「标目 【引文】」逐对切分；标目须为短名，夹注/引文漂移段拒收
        pairs = list(BRACKET.finditer(s))
        prev_end = 0
        for pm in pairs:
            label = s[prev_end:pm.start()].strip()
            quote = pm.group(1).strip()
            prev_end = pm.end()
            if not label or len(label) > 12:
                continue  # 无标目或标目过长（括号错位漂移），纯引文，散条
            if re.search(r"[【】［］○]", label) or "云" in label or "曰" in label:
                continue  # 标目混入引文/校勘夹注，拒收防漂移
            rows.append({"book": book_title, "volume": volume,
                         "section": current_class, "title": label,
                         "line": i + 1, "head": _snippet(quote)})
    # 散条 = 正文非空行 − 出现在索引里的行（书钞一行可含多条）
    indexed_lines = {r["line"] for r in rows}
    body_nonempty = 0
    for i in range(body_start, len(lines)):
        if lines[i].strip():
            body_nonempty += 1
    untitled = body_nonempty - len(indexed_lines)
    return rows, untitled


def parse_chuxue(lines, book_title):
    """初学记：条目级（【小题】正文）。"""
    rows = []
    volume, section, current_class = "", "", ""
    untitled = 0
    body_start = _body_start_second_header(lines, VOL_CHUXUE)
    for i in range(body_start, len(lines)):
        raw = lines[i]
        s = raw.strip()
        if not s:
            continue
        m = VOL_CHUXUE.match(s)
        if m:
            volume, section = "卷" + m.group(1), m.group(2).strip()
            continue
        cm = CLASS_CHUXUE.match(s)
        if cm:
            current_class = cm.group(1).strip()
            continue
        if s in CHUXUE_LABELS:
            continue
        bm = BRACKET.match(s)
        if bm:
            rows.append({"book": book_title, "volume": volume,
                         "section": current_class, "title": bm.group(1).strip(),
                         "line": i + 1, "head": _snippet(s[bm.end():])})
            continue
        untitled += 1
    return rows, untitled


PARSERS = {
    "yulan": parse_yulan,
    "leiju": parse_leiju,
    "shuchao": parse_shuchao,
    "chuxue": parse_chuxue,
}


def collect():
    """重算全部索引产物；返回 (entries_rows, meta)。纯函数，不落盘。"""
    all_rows = []
    per_book = {}
    sources = {}
    for cfg in BOOKS:
        path = os.path.join(BOOKS_DIR, cfg["file"])
        raw = open(path, "rb").read()
        text = raw.decode("utf-8")
        lines = text.splitlines()
        rows, untitled = PARSERS[cfg["kind"]](lines, cfg["title"])
        for ord_, r in enumerate(rows):
            r["_ord"] = ord_  # 行内原始次序，防全局标题排序打乱 inline 条目先后
            all_rows.append(r)
        # 域抽样：正文非空行命中启发式（互不排斥）
        # 书钞引文收在【】内、不用《某书》曰句式，典故域按括号对数计，避免漏计
        domain_hits = {k: 0 for k in DOMAIN_PATTERNS}
        nonempty = 0
        for ln in lines:
            if not ln.strip():
                continue
            nonempty += 1
            if cfg["kind"] == "shuchao":
                domain_hits["gudian"] += len(BRACKET.findall(ln))
                rest = ("zhidu", "mingwu", "diming")
            else:
                rest = DOMAIN_PATTERNS.keys()
            for k in rest:
                if DOMAIN_PATTERNS[k].search(ln):
                    domain_hits[k] += 1
        per_book[cfg["title"]] = {
            "indexed": len(rows),
            "untitled_lines": untitled,
            "nonempty_lines": nonempty,
            "domains": domain_hits,
        }
        sources[cfg["file"]] = {
            "bytes": len(raw),
            "chars": sum(1 for c in text if not c.isspace()),
            "lines": nonempty,
            "sha256": _sha256_bytes(raw),
        }
    # 确定性排序：书序 → 行号 → 行内原始次序（不按标题重排，保 inline 条目先后）
    order = {cfg["title"]: idx for idx, cfg in enumerate(BOOKS)}
    all_rows.sort(key=lambda r: (order[r["book"]], r["line"], r["_ord"]))
    meta = {"per_book": per_book, "sources": sources, "total": len(all_rows)}
    return all_rows, meta


def render_entries(rows):
    header = "book\tvolume\tsection\ttitle\tline\thead\n"
    body = "".join(
        "\t".join(_esc(r[c]) for c in ("book", "volume", "section", "title", "line", "head")) + "\n"
        for r in rows
    )
    return (header + body).encode("utf-8")


def render_index(meta, entries_bytes):
    files = {
        "entries.tsv": {
            "rows": meta["total"],
            "bytes": len(entries_bytes),
            "sha256": _sha256_bytes(entries_bytes),
        }
    }
    doc = {
        "layer": "leishu-index",
        "schemaVersion": 1,
        "note": "由四部类书底本派生的只读条目索引；只收有明确小题或部类的条目，无标题散条不入索引（见 untitled_lines）。line 为底本 1-based 物理行号，head 为条目首句前 24 个非空白字符，可回查原行。",
        "schema": {
            "entries.tsv": "book 书名；volume 卷次；section 部/类名；title 条目小题（类级条目为类名，条目级条目为标目/小题）；line 回源行号；head 条目首句片段。",
            "granularity": "太平御览/艺文类聚收类级条目；北堂书钞/初学记收条目级条目；四书体例不一，分级口径见 build-leishu-index.py docstring。",
            "domains": "gudian 典故引文 / zhidu 制度 / mingwu 名物 / diming 地名，均为行级启发式抽样，互不排斥，仅给量级。",
        },
        "sources": meta["sources"],
        "files": files,
        "totals": {
            "books": len(BOOKS),
            "entries": meta["total"],
            "by_book": {b: meta["per_book"][b]["indexed"] for b in meta["per_book"]},
            "untitled_lines": {b: meta["per_book"][b]["untitled_lines"] for b in meta["per_book"]},
            "domains": {b: meta["per_book"][b]["domains"] for b in meta["per_book"]},
        },
    }
    return (json.dumps(doc, ensure_ascii=False, indent=1, sort_keys=False) + "\n").encode("utf-8")


def _existing_sha(path):
    if not os.path.exists(path):
        return None, 0
    raw = open(path, "rb").read()
    return _sha256_bytes(raw), len(raw)


def cmd_update():
    rows, meta = collect()
    entries_bytes = render_entries(rows)
    index_bytes = render_index(meta, entries_bytes)
    os.makedirs(LEX_DIR, exist_ok=True)
    with open(ENTRIES_TSV, "wb") as f:
        f.write(entries_bytes)
    with open(INDEX_JSON, "wb") as f:
        f.write(index_bytes)
    print("LEISHU-INDEX: UPDATE（条目 %d / 四书 %s）" % (
        meta["total"],
        " / ".join("%s %d" % (b, meta["per_book"][b]["indexed"]) for b in meta["per_book"])))
    return 0


def cmd_check():
    rows, meta = collect()
    entries_bytes = render_entries(rows)
    index_bytes = render_index(meta, entries_bytes)
    problems = []
    for path, fresh in ((ENTRIES_TSV, entries_bytes), (INDEX_JSON, index_bytes)):
        old_sha, old_len = _existing_sha(path)
        if old_sha is None:
            problems.append("%s：产物缺失" % os.path.basename(path))
        elif old_sha != _sha256_bytes(fresh):
            problems.append("%s：产物与重算不一致（%d B）" % (os.path.basename(path), old_len))
    if problems:
        for p in problems:
            print("  ✗ " + p)
        print("LEISHU-INDEX: FAIL（条目 %d）" % meta["total"])
        return 1
    print("LEISHU-INDEX: OK（条目 %d / 四书 %s）" % (
        meta["total"],
        " / ".join("%s %d" % (b, meta["per_book"][b]["indexed"]) for b in meta["per_book"])))
    return 0


if __name__ == "__main__":
    mode = sys.argv[1] if len(sys.argv) > 1 else "--update"
    if mode == "--check":
        sys.exit(cmd_check())
    sys.exit(cmd_update())
