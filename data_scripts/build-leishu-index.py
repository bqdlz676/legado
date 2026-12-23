#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · 类书条目索引（只读底本，派生 ``lexicon/leishu/`` 索引产物）。

为什么是这段
  四部类书（太平御览 / 艺文类聚 / 北堂书钞 / 初学记）是典故与名物事对的
  铺底语料。本单只入底本与条目索引，不改消费侧代码。
  索引按「卷/部—子目—条目」回源：``line`` 为底本 1-based 物理行号，
  ``head`` 为条目所在行首句前 24 个非空白字符，锚点可逐字回查原行。

口径（各书体例不一，逐书识别，不在索引内强行拉平）
  - 太平御览：卷标行 ``卷X　部Y`` 定卷/部；裸短行为子目（类名）；
    子目下每条起手为 ``《某书》曰/云`` 或 ``又曰/又云`` 的独立引文，
    作为该子目下的条目入索引。尾部 ``（附）/（亦名X）`` 夹注保留在题名内，
    仅在长度/标点判定时剥离。
  - 艺文类聚：``●卷X 部上〔…〕`` 定卷；``◇类名`` 为子目；
    行首 ``【体裁】``（诗/赋/赞/表…）为体裁细目；其下引文同御览口径。
  - 北堂书钞：``○子目`` 定目；标目 + 【引文注】括号对切条；
    括号内纯校勘案语 / 郑注夹注（无主引文）不立条，登记 unresolved。
  - 初学记：``○ 类第一`` 定目；``【事对 事对】`` 括号内按空白拆为多个事对题名。

纪律
  - 纯标准库；幂等：行序按（书序、行号、题名）排定，产物无时间戳、无随机序。
  - 底本只读：本脚本不回写 books/*.txt；``--check`` 重算产物并逐字节比对。
  - 无法定位到原行 / 无法归目的候选进 ``_unresolved.tsv``，reason 写明具体原因，
    不写「待人工」；可回源条目一律带 book+line 锚点。

用法（仓库根）
  python3 data_scripts/build-leishu-index.py            # = --update
  python3 data_scripts/build-leishu-index.py --update
  python3 data_scripts/build-leishu-index.py --check

产物（app/src/main/assets/lexicon/leishu/）
  entries.tsv    列：book volume section title line head
  _unresolved.tsv 列：book line title reason
  _index.json     各书实测条数 / 未归目行数 / 空子目 / 回源失败 / 产物与底本 sha256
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
UNRESOLVED_TSV = os.path.join(LEX_DIR, "_unresolved.tsv")
INDEX_JSON = os.path.join(LEX_DIR, "_index.json")

HEAD_LEN = 24  # head 列截取的非空白字符数

# 各书配置：file 底本文件名；title 规范书名；style 解析体例。
BOOKS = [
    {"file": "太平御览.txt", "title": "太平御览", "style": "yulan"},
    {"file": "艺文类聚.txt", "title": "艺文类聚", "style": "leiju"},
    {"file": "北堂书钞.txt", "title": "北堂书钞", "style": "shuchao"},
    {"file": "初学记.txt", "title": "初学记", "style": "chuxue"},
]

VOL_YULAN = re.compile(r"^卷([一二三四五六七八九十百千零〇]+)[　\s]+(.+)$")
VOL_LEIJU = re.compile(r"^●卷([0-9一二三四五六七八九十]+)\s+(.+?)[［\[].*?$")
VOL_SHUCHAO = re.compile(r"^●?北堂书钞卷第([一二三四五六七八九十百零〇]+)\s*(.*)$")
VOL_CHUXUE = re.compile(r"^卷([0-9一二三四五六七八九十]+)\s+(.+?)(?:\u3000○.*)?$")

# 引文起手标记：类书条目以某书引文或「又」续引起首。
CITATION = re.compile(r"(《[^》]{1,12}》|又曰|又云|又引)")
# 正文句读：题名短行不得夹带这些句读；夹注括号单独剥离判定。
SENT_PUNCT = re.compile(r"[，。！？；、]")
# 纯校勘/注文起手：括号内只有注疏案语时不立条。
NOTE_PREFIX = re.compile(
    r"^(郑云|郑注|郑司农云|郑氏注|又注|注云|○?今案|谨案|案曰|疏曰|"
    r"陆德明曰|释文曰|正义曰|刘兆曰|逵曰)")

BRACKET = re.compile(r"【([^】]*)】")
GENRE_TAG = re.compile(r"^【([^】]+)】")
PLACEHOLDER = re.compile(r"^[□-\s]+$")


def _snippet(text):
    """取首句前 HEAD_LEN 个非空白字符。"""
    return "".join(text.split())[:HEAD_LEN]


def _esc(value):
    return value.replace("\t", " ").replace("\n", " ").strip()


def _sha256_bytes(data):
    return hashlib.sha256(data).hexdigest()


def _body_start_second_header(lines, vol_rx):
    """目录与正文各出一次卷标；正文起始为第二次出现同一卷标行处。"""
    first = next((i for i, ln in enumerate(lines) if vol_rx.match(ln.strip())), None)
    if first is None:
        return 0
    first_line = lines[first].strip()
    for i in range(first + 1, len(lines)):
        if lines[i].strip() == first_line:
            return i
    return first


def _next_nonblank(lines, i):
    j = i + 1
    while j < len(lines) and not lines[j].strip():
        j += 1
    return lines[j].strip() if j < len(lines) else ""


def _clean_class_title(raw):
    """剥离尾部夹注（附/亦名X）后判定题名；返回 (判定名, 原名)。"""
    base = re.sub(r"（[^）]*）\s*$", "", raw).strip()
    return base, raw


def parse_yulan(lines, title):
    """御览：卷—子目（父条）—引文条目（条目级，一条引文一行）。

    返回 (类级 rows, untitled, unresolved, 引文级 cite_rows)。
    cite_rows 的 title 继承父类名，line 指到引文原行，head 为该行逐字片段。
    """
    rows, unresolved, cite_rows = [], [], []
    volume = section = klass = ""
    untitled = 0
    cite_in_class = 0  # 当前子目下已收引文数（判空类目）
    body_start = _body_start_second_header(lines, VOL_YULAN)

    def flush_empty():
        if klass and cite_in_class == 0:
            # 子目下无任何可归引文：记一条 unresolved，原因写明空目。
            unresolved.append({"book": title, "line": 0, "title": klass,
                               "reason": "子目下未识别到起手引文，空类目暂不立条目"})

    for i in range(body_start, len(lines)):
        s = lines[i].strip()
        if not s:
            continue
        m = VOL_YULAN.match(s)
        if m:
            flush_empty()
            volume = "卷" + m.group(1)
            section = m.group(2).strip()
            klass = ""
            cite_in_class = 0
            continue
        if CITATION.search(s):
            # 条目级：一条起手引文成一条，父条为当前子目；取不到父类名进 unresolved。
            if klass:
                cite_rows.append({"book": title, "volume": volume, "section": section,
                                   "title": klass, "line": i + 1, "head": _snippet(s)})
                cite_in_class += 1
            else:
                unresolved.append({"book": title, "line": i + 1, "title": "",
                                   "reason": "引文行位于首个子目之前，无法归入子目"})
            untitled += 1
            continue
        base, raw = _clean_class_title(s)
        if (base and len(base) <= 12 and not SENT_PUNCT.search(base)
                and not PLACEHOLDER.match(base)):
            flush_empty()
            klass = raw
            cite_in_class = 0
            nxt = _next_nonblank(lines, i)
            rows.append({"book": title, "volume": volume, "section": section,
                         "title": raw, "line": i + 1, "head": _snippet(nxt)})
            continue
        untitled += 1
    flush_empty()
    return rows, untitled, unresolved, cite_rows


def parse_leiju(lines, title):
    """类聚：卷—◇子目—体裁细目/引文条目。"""
    rows, unresolved = [], []
    volume = section = klass = ""
    untitled = 0
    cite_in_class = 0
    body_start = next((i for i, ln in enumerate(lines) if VOL_LEIJU.match(ln.strip())), 0)

    def flush_empty():
        if klass and cite_in_class == 0:
            unresolved.append({"book": title, "line": 0, "title": klass,
                               "reason": "子目下未识别到起手引文，空类目暂不立条目"})

    for i in range(body_start, len(lines)):
        s = lines[i].strip()
        if not s:
            continue
        m = VOL_LEIJU.match(s)
        if m:
            flush_empty()
            volume = "卷" + m.group(1)
            section = m.group(2).strip()
            klass = ""
            cite_in_class = 0
            continue
        if s.startswith("◇"):
            flush_empty()
            klass = s.lstrip("◇ ").strip()
            cite_in_class = 0
            nxt = _next_nonblank(lines, i)
            rows.append({"book": title, "volume": volume, "section": section,
                         "title": klass, "line": i + 1, "head": _snippet(nxt)})
            continue
        gm = GENRE_TAG.match(s)
        if gm:
            rows.append({"book": title, "volume": volume, "section": section,
                         "title": "【%s】" % gm.group(1), "line": i + 1,
                         "head": _snippet(s)})
            cite_in_class += 1
            continue
        if CITATION.search(s):
            # 引文为子目下正文，不逐条立目；体裁细目（【诗】【赋】…）单独成条。
            if klass:
                cite_in_class += 1
            else:
                unresolved.append({"book": title, "line": i + 1, "title": "",
                                   "reason": "引文行位于首个子目之前，无法归入子目"})
            untitled += 1
            continue
        untitled += 1
    flush_empty()
    return rows, untitled, unresolved


def parse_shuchao(lines, title):
    """书钞：○子目 + 标目【引文注】；纯注文括号不立条。"""
    rows, unresolved = [], []
    volume = section = klass = ""
    untitled = 0
    body_start = _body_start_second_header(lines, VOL_SHUCHAO)
    for i in range(body_start, len(lines)):
        s = lines[i].strip()
        if not s:
            continue
        m = VOL_SHUCHAO.match(s)
        if m:
            volume = "卷" + m.group(1)
            section = m.group(2).strip()
            continue
        if s.startswith("○"):
            klass = s.lstrip("○ ").strip()
            nxt = _next_nonblank(lines, i)
            rows.append({"book": title, "volume": volume, "section": section,
                         "title": klass, "line": i + 1, "head": _snippet(nxt)})
            continue
        prev_end = 0
        for pm in BRACKET.finditer(s):
            label = s[prev_end:pm.start()].strip()
            prev_end = pm.end()
            body = pm.group(1).strip()
            if not label or len(label) > 12 or re.search(r"[【】《》云曰]", label):
                unresolved.append({"book": title, "line": i + 1, "title": label,
                                   "reason": "标目与括号错位或越界，无法切出干净题名"})
                continue
            if NOTE_PREFIX.match(body):
                unresolved.append({"book": title, "line": i + 1, "title": label,
                                   "reason": "括号内为郑注/校勘案语，无主引文，注文不立条"})
                continue
            rows.append({"book": title, "volume": volume, "section": section,
                         "title": label, "line": i + 1, "head": _snippet(body)})
        if not BRACKET.search(s):
            untitled += 1
    return rows, untitled, unresolved


def parse_chuxue(lines, title):
    """初学记：○类第一 + 【事对 事对】拆条。"""
    rows, unresolved = [], []
    volume = section = klass = ""
    untitled = 0
    body_start = next((i for i, ln in enumerate(lines) if VOL_CHUXUE.match(ln.strip())), 0)
    for i in range(body_start, len(lines)):
        s = lines[i].strip()
        if not s:
            continue
        m = VOL_CHUXUE.match(s)
        if m:
            volume = "卷" + m.group(1)
            section = m.group(2).strip()
            continue
        if s.startswith("○"):
            klass = s.lstrip("○ ").strip()
            nxt = _next_nonblank(lines, i)
            rows.append({"book": title, "volume": volume, "section": section,
                         "title": klass, "line": i + 1, "head": _snippet(nxt)})
            continue
        brackets = BRACKET.findall(s)
        if brackets:
            for inner in brackets:
                labels = [t for t in re.split(r"[　\s]+", inner) if t]
                if not labels:
                    unresolved.append({"book": title, "line": i + 1, "title": inner,
                                       "reason": "事对括号内无有效题名"})
                    continue
                for label in labels:
                    rows.append({"book": title, "volume": volume, "section": section,
                                 "title": label, "line": i + 1, "head": _snippet(inner)})
            continue
        untitled += 1
    return rows, untitled, unresolved


PARSERS = {"yulan": parse_yulan, "leiju": parse_leiju,
           "shuchao": parse_shuchao, "chuxue": parse_chuxue}


def _anchor_check(rows, lines, book, unresolved):
    """回源校验：line 落在区间且原行非空；失配登记 unresolved，返回可锚定行。"""
    anchor_bad = 0
    anchored = []
    for r in rows:
        ln = r["line"]
        if ln < 1 or ln > len(lines) or not lines[ln - 1].strip():
            anchor_bad += 1
            unresolved.append({"book": book, "line": ln, "title": r["title"],
                               "reason": "锚点行号越界或原行为空，无法回查原句"})
            continue
        anchored.append(r)
    return anchored, anchor_bad


def collect():
    # phase1＝既有类级/条目级行（前缀保持不变）；phase2＝条目级新增引文行，追加在后。
    phase1, phase2, unresolved = [], [], []
    stats = {}
    order = {c["title"]: i for i, c in enumerate(BOOKS)}
    for cfg in BOOKS:
        path = os.path.join(BOOKS_DIR, cfg["file"])
        with open(path, encoding="utf-8") as fh:
            lines = fh.read().splitlines()
        res = PARSERS[cfg["style"]](lines, cfg["title"])
        if len(res) == 4:
            rows, untitled, unres, cite_rows = res
        else:
            rows, untitled, unres = res
            cite_rows = []

        anchored, anchor_bad = _anchor_check(rows, lines, cfg["title"], unresolved)
        for ord_, r in enumerate(cite_rows):
            r["_ord"] = ord_
        anchored_cite, cite_bad = _anchor_check(cite_rows, lines, cfg["title"], unresolved)
        anchor_bad += cite_bad

        phase1.extend(anchored)
        phase2.extend(anchored_cite)
        unresolved.extend(unres)

        per_vol = {}
        for r in anchored + anchored_cite:
            per_vol[r["volume"]] = per_vol.get(r["volume"], 0) + 1
        stats[cfg["title"]] = {
            "file": cfg["file"],
            "indexed": len(anchored) + len(anchored_cite),
            "class_level": len(anchored),
            "citation_level": len(anchored_cite),
            "untitled_lines": untitled,
            "unresolved": sum(1 for u in unres if u["book"] == cfg["title"]),
            "anchor_bad": anchor_bad,
            "empty_sections": sum(1 for u in unres
                                  if u["book"] == cfg["title"] and "空类目" in u["reason"]),
            "nonempty_lines": sum(1 for ln in lines if ln.strip()),
            "volumes": len(per_vol),
            "entries_per_volume": {
                "min": min(per_vol.values()) if per_vol else 0,
                "max": max(per_vol.values()) if per_vol else 0,
                "avg": round(sum(per_vol.values()) / len(per_vol), 2) if per_vol else 0,
            },
            "source_sha256": _sha256_bytes(open(path, "rb").read()),
        }

    # 既有行按原口径排序；新增引文行按行号稳定追加在后，不重排既有前缀。
    phase1.sort(key=lambda r: (order[r["book"]], r["line"], r["title"]))
    phase2.sort(key=lambda r: (order[r["book"]], r["line"], r["_ord"]))
    entries = phase1 + phase2
    unresolved.sort(key=lambda u: (u["book"], u["line"], u["title"]))
    return entries, unresolved, stats


def render_entries(entries):
    out = ["# book\tvolume\tsection\ttitle\tline\thead"]
    for r in entries:
        out.append("\t".join([_esc(r["book"]), _esc(r["volume"]), _esc(r["section"]),
                              _esc(r["title"]), str(r["line"]), _esc(r["head"])]))
    return "\n".join(out) + "\n"


def render_unresolved(unresolved):
    out = ["# book\tline\ttitle\treason"]
    for u in unresolved:
        out.append("\t".join([_esc(u["book"]), str(u["line"]), _esc(u["title"]),
                              _esc(u["reason"])]))
    return "\n".join(out) + "\n"


def render_index(entries, unresolved, stats):
    by_book = {t: s["indexed"] for t, s in stats.items()}
    unres_book = {}
    for u in unresolved:
        unres_book[u["book"]] = unres_book.get(u["book"], 0) + 1
    payload = {
        "schema": "lexicon-leishu-entries-v2",
        "columns": ["book", "volume", "section", "title", "line", "head"],
        "note": "卷/部—子目（父条）—引文条目（条目级）回源；line 为底本 1-based 物理行号，head 为该行逐字片段前24非空白字符。既有类级行为前缀，条目级引文行追加在后。",
        "totals": {
            "entries": len(entries),
            "unresolved": len(unresolved),
            "by_book": by_book,
            "citation_level": {t: stats[t]["citation_level"] for t in stats},
            "unresolved_by_book": unres_book,
            "untitled_lines": {t: s["untitled_lines"] for t, s in stats.items()},
            "anchor_bad": {t: s["anchor_bad"] for t, s in stats.items()},
            "empty_sections": {t: s["empty_sections"] for t, s in stats.items()},
        },
        "per_book": stats,
        "source_files": [{"file": c["file"], "title": c["title"],
                          "sha256": stats[c["title"]]["source_sha256"]} for c in BOOKS],
    }
    return json.dumps(payload, ensure_ascii=False, indent=2, sort_keys=False) + "\n"


def write_outputs(entries, unresolved, stats):
    os.makedirs(LEX_DIR, exist_ok=True)
    with open(ENTRIES_TSV, "w", encoding="utf-8") as fh:
        fh.write(render_entries(entries))
    with open(UNRESOLVED_TSV, "w", encoding="utf-8") as fh:
        fh.write(render_unresolved(unresolved))
    with open(INDEX_JSON, "w", encoding="utf-8") as fh:
        fh.write(render_index(entries, unresolved, stats))


def cmd_update():
    entries, unresolved, stats = collect()
    write_outputs(entries, unresolved, stats)
    print("leishu entries=%d unresolved=%d" % (len(entries), len(unresolved)))
    for title, s in stats.items():
        print("  %s indexed=%d untitled=%d unresolved=%d anchor_bad=%d empty=%d"
              % (title, s["indexed"], s["untitled_lines"], s["unresolved"],
                 s["anchor_bad"], s["empty_sections"]))
    return 0


def cmd_check():
    entries, unresolved, stats = collect()
    expect = {p: open(p, "rb").read() for p in (ENTRIES_TSV, UNRESOLVED_TSV, INDEX_JSON)}
    actual_entries = render_entries(entries).encode("utf-8")
    actual_unres = render_unresolved(unresolved).encode("utf-8")
    actual_index = render_index(entries, unresolved, stats).encode("utf-8")
    ok = (expect[ENTRIES_TSV] == actual_entries
          and expect[UNRESOLVED_TSV] == actual_unres
          and expect[INDEX_JSON] == actual_index)
    print("LEISHU-INDEX: %s (entries=%d unresolved=%d)"
          % ("OK" if ok else "MISMATCH", len(entries), len(unresolved)))
    return 0 if ok else 1


if __name__ == "__main__":
    if "--check" in sys.argv:
        sys.exit(cmd_check())
    sys.exit(cmd_update())
