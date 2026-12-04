#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""20261203 典故待考回源轮 · 分批回源驱动（dry-run 默认；--apply 才写盘）。

纪律（沿用 build-allusion.py / build-allusion-resolve.py / 前轮 backfill.py）：
  - 只碰 allusion.txt、_unresolved/allusion.tsv、_retired.tsv；不改词条/释义；
    confidence 列不动；列数 5、行数不变。
  - 出处必须可回查：书名取目录标题；卷/篇取骨架区间或紧邻结构头原文；
    证据必须是锚定行逐字子串；泛称篇尾（列传/本纪/志/表/世家第N）不收。
  - 来源限定仓内公版古籍 books/、类书/典章索引、仓内词典基线（ci_pinyin.bin /
    zh_ci.bin）与种子；仓内抓不到的归档台账，写全 triedSources / nextSources /
    retryPolicy，不造出处、不猜篇目。
  - 幂等：轮次戳固定；落盘按行号序；无随机序。
"""
from __future__ import annotations

import argparse
import csv
import hashlib
import re
import struct
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
A = ROOT / "app" / "src" / "main" / "assets"
BOOKS = A / "books"
SRC = A / "allusion.txt"
LEDGER = A / "_unresolved" / "allusion.tsv"
RETIRED = A / "_unresolved" / "_retired.tsv"
SEED_KT = ROOT / "app/src/main/java/io/legado/app/help/allusion/AllusionSeed.kt"
RESOLVED = A / "lexicon/allusion/allusion_resolved.tsv"
SKELETON = A / "lexicon/book_skeleton.tsv"
GAPS = A / "lexicon/book_gaps.tsv"
CATALOG = BOOKS / "_catalog.tsv"
ZH_BIN = A / "zh_ci.bin"
PY_BIN = A / "ci_pinyin.bin"

FIXED_TS = "2026-12-03T00:00:00Z"
ROUND = "r20261203"
BATCH_SIZE = 500

TONE = set("āáǎàēéěèīíǐìōóǒòūúǔùǖǘǚǜ")
ALPHA = set("abcdefghijklmnopqrstuvwxyzü")
NEUTRAL = {"de","le","me","ne","ba","ma","zi","men","zhe","guo","li","jia","hu",
           "lu","tai","shang","xi","er","bo"}
# 保守别名表：仅 1:1 明确对应（与 build-allusion.py / 前轮 scan.py 核定集一致）。
ALIAS = {"庄子": "庄子集释", "左传": "春秋左传", "春秋左传": "春秋左传",
         "诗": "诗经", "诗经": "诗经", "论语": "论语集注",
         "老子": "老子道德经王弼注", "楚辞": "楚辞补注", "孟子": "孟子集注",
         "书": "尚书", "书经": "书经集传", "易": "周易", "礼记": "礼记",
         "列子": "列子", "孙子": "孙子兵法", "吕氏春秋": "吕氏春秋",
         "颜氏家训": "颜氏家训", "国语": "国语", "战国策": "战国策",
         "淮南子": "淮南子", "荀子": "荀子", "论衡": "论衡", "人物志": "人物志",
         "仪礼": "仪礼", "尔雅": "尔雅", "仪礼": "仪礼",
         "荆楚岁时记": "荆楚岁时记", "文心雕龙": "文心雕龙", "风俗通义": "风俗通义"}

RE_JUAN = re.compile(r"^\s*#{0,2}\s*(?:[一-龥]{2,8}?)?卷([0-9一二三四五六七八九十百千]+)(上|下|中)?\s+(.+?)\s*$")
RE_PIAN = re.compile(r"^\s*[　 ]*([一-龥]{2,10}第[一二三四五六七八九十]+)\s*$")
RE_GENERIC = re.compile(r"^(列传|本纪|志|表|世家)第?[一二三四五六七八九十百千]*$")
RE_HAN = re.compile(r"[一-鿿]")

LEDGER_COLS = ["id", "domain", "subject", "missingFields", "triedSources",
               "nextSources", "retryPolicy", "attempts", "lastAttemptUtc",
               "status", "note"]


# ---------------------------------------------------------------------------
# 基线装载
# ---------------------------------------------------------------------------

def py_audit(py: str) -> tuple[str, str]:
    py = py.strip()
    if not py:
        return "hard", "拼音为空"
    if "　" in py:
        return "hard", "全角空格"
    for syl in py.split(" "):
        if not syl:
            return "hard", "空音节"
        if set(syl) - ALPHA - TONE:
            return "hard", "非法字符"
    for syl in py.split(" "):
        if syl and not (set(syl) & TONE) and syl not in NEUTRAL:
            return "untoned", syl
    return "ok", ""


def decode_ldic(blob: bytes) -> dict[str, str]:
    if blob[:4] != b"LDIC":
        raise ValueError("词库魔数不是 LDIC")
    count, idx_off, data_off = struct.unpack(">iii", blob[4:16])
    out: dict[str, str] = {}
    for i in range(count):
        rel = struct.unpack(">i", blob[idx_off + i * 4:idx_off + i * 4 + 4])[0]
        off = data_off + rel
        end = blob.find(b"\n", off)
        raw = blob[off:end].decode("utf-8", "replace")
        k, _, rest = raw.partition("\t")
        out[k] = rest.split("\t")[0] if rest else ""
    return out


def load_catalog() -> tuple[dict[str, str], dict[str, str]]:
    file_to_title, title_to_file = {}, {}
    for line in CATALOG.read_text(encoding="utf-8").splitlines()[1:]:
        c = line.split("\t")
        if len(c) >= 6 and c[0].endswith(".txt"):
            file_to_title[c[0]] = c[5]
            title_to_file.setdefault(c[5], c[0])
    for fn in sorted(BOOKS.iterdir()):
        if fn.name.endswith(".txt") and fn.name not in file_to_title:
            file_to_title[fn.name] = fn.name[:-4]
            title_to_file.setdefault(fn.name[:-4], fn.name)
    return file_to_title, title_to_file


def load_seeds() -> dict[str, tuple[str, str]]:
    kt = SEED_KT.read_text(encoding="utf-8")
    out: dict[str, tuple[str, str]] = {}
    for block in kt.split("AllusionEntry(")[1:]:
        mw = re.search(r'word\s*=\s*"([^"]+)"', block)
        ms = re.search(r"《([^》]+)》", block)
        mpy = re.search(r'phonetic\s*=\s*"([^"]+)"', block)
        if mw:
            out[mw.group(1)] = (ms.group(1) if ms else "", mpy.group(1) if mpy else "")
    return out


def load_resolved() -> dict[str, list[dict]]:
    out: dict[str, list[dict]] = {}
    for raw in RESOLVED.read_text(encoding="utf-8").splitlines():
        if not raw.strip() or raw.startswith("#"):
            continue
        c = raw.split("\t")
        if len(c) >= 6:
            out.setdefault(c[1], []).append(
                {"book": c[2], "volume": c[3], "line": c[4], "evidence": c[5]})
    return out


def load_skeleton() -> tuple[dict[str, list[dict]], dict[str, set[str]]]:
    sk: dict[str, list[dict]] = {}
    for raw in SKELETON.read_text(encoding="utf-8").splitlines()[1:]:
        if not raw.strip():
            continue
        c = raw.split("\t")
        if len(c) < 5:
            continue
        sk.setdefault(c[0], []).append(
            {"volume_no": c[1], "volume_title": c[2],
             "start": int(c[3]), "end": int(c[4])})
    for iv in sk.values():
        iv.sort(key=lambda r: r["start"])
    gaps: dict[str, set[str]] = {}
    for raw in GAPS.read_text(encoding="utf-8").splitlines()[1:]:
        if not raw.strip():
            continue
        c = raw.split("\t")
        if len(c) >= 2:
            gaps.setdefault(c[0], set()).add(c[1])
    return sk, gaps


def load_channel_l() -> dict[str, list[dict]]:
    """类书 / 典章索引：title → 锚定条目；证据列为 head 原文子串。"""
    out: dict[str, list[dict]] = {}
    channels = [("lexicon/leishu/entries.tsv", "leishu", 0, 1, 2, 3, 4, 5),
                ("lexicon/dianzhang/entries.tsv", "dianzhang", 0, 1, 2, 3, 4, 5)]
    for rel, ch, bi, vi, si, ti, li, hi in channels:
        p = A / rel
        if not p.exists():
            continue
        for raw in p.read_text(encoding="utf-8").splitlines()[1:]:
            if not raw.strip():
                continue
            c = raw.split("\t")
            if len(c) > ti:
                out.setdefault(c[ti].strip(), []).append(
                    {"channel": ch, "book": c[bi], "volume": c[vi],
                     "section": c[si], "line": c[li], "head": c[hi]})
    return out


def headers_of(lines: list[str]) -> list[tuple[int, str, str]]:
    out: list[tuple[int, str, str]] = []
    for i, l in enumerate(lines, 1):
        m = RE_JUAN.match(l)
        if m:
            out.append((i, m.group(1), (m.group(3) or "").strip()))
            continue
        m = RE_PIAN.match(l)
        if m:
            out.append((i, "", m.group(1)))
    return out


def skeleton_volume(sk: dict[str, list[dict]], book: str, line: int) -> str:
    for iv in sk.get(book, []):
        if iv["start"] <= line <= iv["end"]:
            return iv["volume_title"]
    return ""


# ---------------------------------------------------------------------------
# 主表装载
# ---------------------------------------------------------------------------

def load_main() -> tuple[list[dict], bytes]:
    data = SRC.read_bytes()
    rows: list[dict] = []
    for i, raw in enumerate(data.split(b"\n"), 1):
        if i == len(data.split(b"\n")) and raw == b"":
            break
        f = raw.decode("utf-8").split("\t")
        if len(f) != 5:
            raise ValueError(f"allusion.txt:{i} 列数={len(f)}")
        rows.append({"line": i, "word": f[0], "py": f[1], "def": f[2],
                      "src": f[3], "conf": f[4], "fields": f})
    return rows, data


def han_count(word: str) -> int:
    return len(RE_HAN.findall(word))


# ---------------------------------------------------------------------------
# 本地书内锚定
# ---------------------------------------------------------------------------

class BookAnchor:
    """流式书内锚定：标题→文件缓存；逐词定位命中行与卷/篇头。"""

    def __init__(self, title_to_file: dict[str, str],
                 sk: dict[str, list[dict]], gaps: dict[str, set[str]]):
        self.t2f = title_to_file
        self.sk = sk
        self.gaps = gaps
        self.cache: dict[str, tuple[list[str], list[tuple[int, str, str]]]] = {}

    def _load(self, title: str) -> tuple[list[str], list[tuple[int, str, str]]] | None:
        fn = self.t2f.get(title)
        if not fn:
            return None
        if fn not in self.cache:
            lines = (BOOKS / fn).read_text(encoding="utf-8", errors="ignore").splitlines()
            self.cache[fn] = (lines, headers_of(lines))
        return self.cache[fn]

    def locate(self, term: str, title: str) -> list[dict]:
        """在指定书内找 term 命中行（≤3 条）；返回锚定清单。"""
        loaded = self._load(title)
        if loaded is None:
            return []
        lines, hdrs = loaded
        hits: list[dict] = []
        for ln, text in enumerate(lines, 1):
            if term in text:
                hdr = next((h for h in reversed(hdrs) if h[0] <= ln), None)
                pian = hdr[2] if hdr else ""
                juan = hdr[1] if hdr else ""
                vol_sk = skeleton_volume(self.sk, title, ln)
                hits.append({"line": ln, "text": text.strip(), "juan": juan,
                             "pian": pian, "vol_sk": vol_sk})
                if len(hits) >= 3:
                    break
        return hits

    def resolve_pian(self, title: str, hit: dict) -> str:
        """从锚定行解析可落表的篇名；泛称 / 空 / 缺口卷次返回空（不收）。

        骨架区间优先（小说回目 / 史志卷题均由骨架核定）；骨架未覆盖再退结构头正则。
        缺口书目（book_gaps.tsv）骨架不完整，不采骨架卷题，避免编卷号。
        """
        if hit["vol_sk"] and title not in self.gaps:
            vol = re.sub(r"^" + re.escape(title), "", hit["vol_sk"]).strip()
            if vol and not RE_GENERIC.match(vol):
                return vol
        pian = hit["pian"]
        if pian and not RE_GENERIC.match(pian):
            return pian
        return ""


def global_scan(terms: list[str], file_to_title: dict[str, str]) -> dict[str, list[dict]]:
    """全库流式扫描：term → 命中清单（≤3）。

    逐书读入文本，逐词 fastsearch（C 级）；命中后再行扫定位行号。
    不用大分支正则：500 支 NFA 交替在 1.1GB 文本上回溯退化，实测远慢于 fastsearch。
    """
    terms = [t for t in terms if t]
    hits: dict[str, list[dict]] = {t: [] for t in terms}
    if not terms:
        return hits
    pending = [t for t in terms]
    for fn in sorted(BOOKS.iterdir()):
        if not fn.name.endswith(".txt"):
            continue
        if not pending:
            break
        text = fn.read_text(encoding="utf-8", errors="ignore")
        title = file_to_title.get(fn.name, fn.name[:-4])
        still: list[str] = []
        for t in pending:
            if len(hits[t]) >= 3:
                continue
            if t in text:
                lines = text.splitlines()
                found = 0
                for ln, line in enumerate(lines, 1):
                    if t in line:
                        hits[t].append({"title": title, "file": fn.name,
                                        "line": ln, "text": line.strip()})
                        found += 1
                        if found >= 3:
                            break
            still.append(t)
        pending = still
    return hits


# ---------------------------------------------------------------------------
# 台账读写
# ---------------------------------------------------------------------------

def load_ledger() -> tuple[list[str], dict[str, dict], dict[str, list[dict]]]:
    kept_header: list[str] = []
    rows: dict[str, dict] = {}
    by_subject: dict[str, list[dict]] = {}
    for raw in LEDGER.read_text(encoding="utf-8").splitlines():
        if raw.startswith("#") or raw.startswith("id\t"):
            kept_header.append(raw)
            continue
        c = raw.split("\t")
        if len(c) < len(LEDGER_COLS):
            c += [""] * (len(LEDGER_COLS) - len(c))
        row = {col: c[i] for i, col in enumerate(LEDGER_COLS)}
        rows[row["id"]] = row
        by_subject.setdefault(row["subject"], []).append(row)
    return kept_header, rows, by_subject


def render_ledger(kept_header: list[str], rows: dict[str, dict]) -> str:
    body = kept_header + ["\t".join(rows[k][c] for c in LEDGER_COLS)
                           for k in sorted(rows)]
    return "\n".join(body) + "\n"


def load_retired_ids() -> set[str]:
    if not RETIRED.exists():
        return set()
    out: set[str] = set()
    for raw in RETIRED.read_text(encoding="utf-8").splitlines():
        if raw.startswith("#") or raw.startswith("id\t") or not raw.strip():
            continue
        out.add(raw.split("\t")[0])
    return out


def append_retired(additions: list[dict], existing_ids: set[str]) -> str:
    cols = ["id", "domain", "subject", "retiredFromSource", "retiredAtUtc", "note"]
    existing: list[str] = []
    if RETIRED.exists():
        for raw in RETIRED.read_text(encoding="utf-8").splitlines():
            if raw.startswith("#") or raw.startswith("id\t"):
                continue
            existing.append(raw)
    new = [r for r in additions if r["id"] not in existing_ids]
    new.sort(key=lambda r: r["id"])
    out = ["# _retired.tsv — --sync-ledger 销账留痕；源表已无的 id 从域台账移出，不在此删除。",
           "\t".join(cols)]
    out.extend(existing)
    out.extend("\t".join(r[c] for c in cols) for r in new)
    return "\n".join(out) + "\n"


# ---------------------------------------------------------------------------
# 分批回源
# ---------------------------------------------------------------------------

def normalize_pinyin(py: str) -> str | None:
    """机械归一：全角空格 / ɡ / @；结果合法才返回。"""
    p = py.replace("　", " ").replace("ɡ", "g").replace("@", " ")
    cat, _ = py_audit(p)
    return p if cat == "ok" else None


def resolve_py(rec: dict, pymap: dict, seeds: dict) -> tuple[str, str] | None:
    word, old = rec["word"], rec["py"]
    mp = pymap.get(word)
    if mp and py_audit(mp)[0] == "ok" and len(mp.split(" ")) == han_count(word):
        return mp, "ci_pinyin.bin|-|exact-match"
    seed_src, seed_py = seeds.get(word, ("", ""))
    if seed_py and py_audit(seed_py)[0] == "ok" and \
            len(seed_py.split(" ")) == han_count(word):
        return seed_py, "AllusionSeed.kt|-|phonetic-match"
    norm = normalize_pinyin(old)
    if norm and len(norm.split(" ")) == han_count(word):
        return norm, "mechanical-normalize|-|fullwidth-space/g/@"
    return None


def resolve_src(rec: dict, seeds: dict, channel: dict,
                anchor: BookAnchor, global_hits: dict[str, list[dict]],
                precedent_books: set[str]) -> dict | None:
    word = rec["word"]
    # ① 种子出处
    seed_src, _ = seeds.get(word, ("", ""))
    if seed_src:
        return {"src": seed_src, "anchor": "AllusionSeed.kt",
                "evidence": seed_src, "basis": "种子互证"}
    # ② 类书 / 典章索引标题对齐
    for e in channel.get(word, []):
        new = f'{e["book"]}·{e["volume"]}·{e["section"]}'
        if word in e["head"] or e["section"] == word or e["volume"] == word:
            return {"src": new, "anchor": f'{e["book"]}:{e["line"]}',
                    "evidence": e["head"][:40], "basis": f'渠道索引 {e["channel"]}'}
    # ③ 仓内原文唯一命中 + 可解析篇名；书名须在既有出处先例集内（方志/总集/评注本
    #    只见用例不记为典源，避免把偶见出处误写成典故本源）。
    hits = global_hits.get(word, [])
    if len(hits) == 1:
        h = hits[0]
        known = h["title"] in precedent_books or \
            next((b for b, t in ALIAS.items() if t == h["title"]), "") in precedent_books
        if not known:
            return None
        loaded = anchor._load(h["title"])
        if loaded is not None:
            lines, hdrs = loaded
            hdr = next((x for x in reversed(hdrs) if x[0] <= h["line"]), None)
            hit = {"line": h["line"], "pian": hdr[2] if hdr else "",
                   "vol_sk": skeleton_volume(anchor.sk, h["title"], h["line"])}
            pian = anchor.resolve_pian(h["title"], hit)
            if pian:
                return {"src": f'{h["title"]}·{pian}',
                        "anchor": f'{h["file"]}:{h["line"]}',
                        "evidence": h["text"][:40], "basis": "仓内原文唯一命中·篇头对齐"}
    return None


def resolve_vol(rec: dict, channel: dict, anchor: BookAnchor,
                resolved: dict[str, list[dict]]) -> dict | None:
    word, old_src = rec["word"], rec["src"]
    # ① 渠道索引书名对齐
    for e in channel.get(word, []):
        if e["book"] == old_src:
            appendix = f'{e["volume"]}·{e["section"]}'
            return {"src": f"{old_src}·{appendix}",
                    "anchor": f'{e["book"]}:{e["line"]}',
                    "evidence": e["head"][:40], "basis": f'渠道索引 {e["channel"]} 书名对齐'}
    # ② 仓内原文唯一命中 + 篇头
    target = ALIAS.get(old_src, old_src)
    hits = anchor.locate(word, target)
    if len(hits) == 1:
        pian = anchor.resolve_pian(target, hits[0])
        if pian:
            return {"src": f"{old_src}·{pian}",
                    "anchor": f'{anchor.t2f.get(target, "")}:{hits[0]["line"]}',
                    "evidence": hits[0]["text"][:40], "basis": "仓内原文唯一命中·篇头对齐"}
    # ③ 既有锚定表带卷次（去掉卷次前导阿拉伯序号，保留中文回目原文）
    for e in resolved.get(word, []):
        if e["volume"]:
            vol = re.sub(r"^\d+\s+", "", e["volume"])
            return {"src": f"{old_src}·{vol}",
                    "anchor": f'{e["book"]}:{e["line"]}',
                    "evidence": e["evidence"], "basis": "既有锚定表卷次"}
    return None


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--apply", action="store_true", help="写盘开关；缺省 dry-run")
    ap.add_argument("--batch", type=int, default=BATCH_SIZE)
    args = ap.parse_args()

    rows, data = load_main()
    pymap = decode_ldic(PY_BIN.read_bytes())
    seeds = load_seeds()
    resolved = load_resolved()
    sk, gaps = load_skeleton()
    file_to_title, title_to_file = load_catalog()
    channel = load_channel_l()
    anchor = BookAnchor(title_to_file, sk, gaps)

    py_pool, src_pool, vol_pool, def_pool = [], [], [], []
    precedent_books: set[str] = set()
    for r in rows:
        cat, _ = py_audit(r["py"])
        if cat in ("hard", "untoned"):
            py_pool.append(r)
        if not r["src"].strip() or r["src"].strip() == "待考":
            src_pool.append(r)
        else:
            precedent_books.add(r["src"].split("·", 1)[0].strip())
            if "·" not in r["src"]:
                vol_pool.append(r)
        if not r["def"].strip() or "待考" in r["def"]:
            def_pool.append(r)

    b_py = py_pool[:args.batch]
    b_src = src_pool[:args.batch]
    b_vol = vol_pool[:args.batch]
    print(f"池总量: 缺拼音 {len(py_pool)} | 缺出处 {len(src_pool)} | "
          f"缺卷次 {len(vol_pool)} | 缺释义 {len(def_pool)}")
    print(f"本批尝试: 拼音 {len(b_py)} | 出处 {len(b_src)} | 卷次 {len(b_vol)} | 释义 {len(def_pool)}")

    plan: list[dict] = []
    archives: list[dict] = []

    # —— 批次一：缺拼音 ——
    for r in b_py:
        res = resolve_py(r, pymap, seeds)
        if res and res[0] != r["py"].strip():
            plan.append({"line": r["line"], "word": r["word"], "col": 1, "batch": "py",
                         "old": r["py"], "new": res[0], "basis": res[1],
                         "anchor": "", "evidence": ""})
        else:
            archives.append({"line": r["line"], "word": r["word"], "batch": "py",
                "missingFields": "回源待补：拼音缺失/脱调；本地词库与种子无核定读音",
                "tried": "ci_pinyin.bin|-|exact-miss; AllusionSeed.kt|-|phonetic-miss",
                "next": "外部PD韵书/辞典|-|pending; 异体字逐字复核|-|pending",
                "policy": "weekly: 周更重跑拼音核定；词库扩容后复核",
                "note": f'al:{r["line"]:05d}；拼音「{r["py"] or "空"}」本地基线未核定'})

    # —— 批次二：缺出处（先全库流式锚定，再逐词裁决；命中清单落盘缓存，避免重复扫库） ——
    src_words = [r["word"] for r in b_src]
    cache_path = ROOT / "scratch/allusion-backfill-20261203/global_hits.tsv"
    if cache_path.exists():
        global_hits: dict[str, list[dict]] = {t: [] for t in src_words}
        for raw in cache_path.read_text(encoding="utf-8").splitlines()[1:]:
            c = raw.split("\t")
            if c[0] in global_hits:
                global_hits[c[0]].append({"title": c[1], "file": c[2],
                                          "line": int(c[3]), "text": c[4]})
    else:
        global_hits = global_scan(src_words, file_to_title)
        with open(cache_path, "w", encoding="utf-8") as fh:
            fh.write("# word\ttitle\tfile\tline\ttext\n")
            for t, hs in global_hits.items():
                for h in hs:
                    fh.write("\t".join([t, h["title"], h["file"], str(h["line"]),
                                        h["text"][:60]]) + "\n")
    for r in b_src:
        res = resolve_src(r, seeds, channel, anchor, global_hits, precedent_books)
        if res:
            plan.append({"line": r["line"], "word": r["word"], "col": 3, "batch": "src",
                         "old": r["src"], "new": res["src"], "basis": res["basis"],
                         "anchor": res["anchor"], "evidence": res["evidence"]})
        else:
            n_hit = len(global_hits.get(r["word"], []))
            reason = "仓内原文未检出该词" if n_hit == 0 else \
                     (f"多处命中 {n_hit}，不定卷篇" if n_hit >= 2 else "唯一命中但卷/篇头不可解析")
            archives.append({"line": r["line"], "word": r["word"], "batch": "src",
                "missingFields": f"回源锚定未解：断在出处待考；{reason}",
                "tried": "AllusionSeed.kt|-|source-miss; leishu/dianzhang entries|-|title-miss; books/公版原文|-|anchor-miss",
                "next": "外部公版典故语料|-|pending; 异体字逐字复核|-|pending",
                "policy": "weekly: 周更重跑回源脚本；语料扩容后复核",
                "note": f'al:{r["line"]:05d}；{reason}'})

    # —— 批次三：缺卷次 ——
    for r in b_vol:
        res = resolve_vol(r, channel, anchor, resolved)
        if res:
            plan.append({"line": r["line"], "word": r["word"], "col": 3, "batch": "vol",
                         "old": r["src"], "new": res["src"], "basis": res["basis"],
                         "anchor": res["anchor"], "evidence": res["evidence"]})
        else:
            archives.append({"line": r["line"], "word": r["word"], "batch": "vol",
                "missingFields": "回源锚定未解：断在卷次；已署书名对得上，但骨架/结构头未解析出具体篇名",
                "tried": "leishu/dianzhang entries|-|book-title-miss; books/公版原文|-|header-miss; allusion_resolved.tsv|-|volume-miss",
                "next": "外部公版典故语料|-|pending; 骨架/篇目目录扩容|-|pending",
                "policy": "weekly: 周更重跑卷次反查；骨架扩容后复核",
                "note": f'al:{r["line"]:05d}；书名「{r["src"]}」卷次未锚定'})

    solved_by_batch = {"py": 0, "src": 0, "vol": 0}
    for p in plan:
        solved_by_batch[p["batch"]] += 1
    arch_by_batch = {}
    for a in archives:
        arch_by_batch[a["batch"]] = arch_by_batch.get(a["batch"], 0) + 1

    print(f"\n拟落主表 {len(plan)} 条；归档台账 {len(archives)} 条")
    for k in ("py", "src", "vol"):
        print(f"  [{k}] 解决 {solved_by_batch.get(k,0)} / 归档 {arch_by_batch.get(k,0)}")
    for p in plan[:30]:
        print(f"  + {p['line']} {p['word']} | col{p['col']} | {p['old']} → {p['new']} | {p['basis']}")

    # —— 台账同步（dry-run 也先算清销账 / 归档清单） ——
    header, ledger_rows, by_subject = load_ledger()
    solved_words = {p["word"] for p in plan}
    retired_add: list[dict] = []
    for subj in solved_words:
        for row in by_subject.get(subj, []):
            retired_add.append({
                "id": row["id"], "domain": "allusion", "subject": subj,
                "retiredFromSource": f"allusion.txt:{next(p['line'] for p in plan if p['word']==subj)}",
                "retiredAtUtc": FIXED_TS,
                "note": f"{ROUND} 回源轮落表；依据 {next(p['basis'] for p in plan if p['word']==subj)}"})
            ledger_rows.pop(row["id"], None)

    existing_retired = load_retired_ids()
    for a in archives:
        exist = by_subject.get(a["word"], [])
        for row in exist:
            row["triedSources"] = (row["triedSources"] + ";" + a["tried"]).strip(";")
            row["missingFields"] = a["missingFields"]
            row["attempts"] = str(int(row["attempts"] or "0") + 1)
            row["lastAttemptUtc"] = FIXED_TS
            row["note"] = a["note"]
            row["status"] = "NEW"
        if not exist:
            rid = f"allusion-{ROUND}-al:{a['line']:05d}"
            ledger_rows[rid] = {
                "id": rid, "domain": "allusion", "subject": a["word"],
                "missingFields": a["missingFields"], "triedSources": a["tried"],
                "nextSources": a["next"], "retryPolicy": a["policy"],
                "attempts": "1", "lastAttemptUtc": FIXED_TS, "status": "NEW",
                "note": a["note"]}

    if not args.apply:
        print("\nDRY-RUN：未写盘。台账将销账", len(retired_add), "条；新增/更新归档", len(archives), "条")
        return 0

    # —— 写主表：安全闸先行 ——
    by_line = {p["line"]: p for p in plan}
    out: list[bytes] = []
    raw_lines = data.split(b"\n")
    if raw_lines and raw_lines[-1] == b"":
        raw_lines = raw_lines[:-1]
    assert len(raw_lines) == len(rows), "行数与体检不符"
    changed = 0
    for rec in rows:
        f = rec["fields"]
        assert len(f) == 5, f"列数异常 {rec['line']}"
        if rec["line"] in by_line:
            p = by_line[rec["line"]]
            f[p["col"]] = p["new"]
            changed += 1
        out.append("\t".join(f).encode("utf-8"))
    assert len(out) == len(raw_lines), "写前行数漂移"
    SRC.write_bytes(b"\n".join(out) + b"\n")

    LEDGER.write_text(render_ledger(header, ledger_rows), encoding="utf-8")
    RETIRED.write_text(append_retired(retired_add, existing_retired), encoding="utf-8")

    audit_dir = ROOT / "scratch/allusion-backfill-20261203"
    with open(audit_dir / "plan.tsv", "w", encoding="utf-8") as fh:
        fh.write("# line\tword\tcol\told\tnew\tbasis\tanchor\tevidence\n")
        for p in sorted(plan, key=lambda x: x["line"]):
            fh.write("\t".join(map(str, [p["line"], p["word"], p["col"], p["old"],
                                         p["new"], p["basis"], p["anchor"], p["evidence"]])) + "\n")
    with open(audit_dir / "archive.tsv", "w", encoding="utf-8") as fh:
        fh.write("# line\tword\tbatch\tmissingFields\ttriedSources\tnextSources\tretryPolicy\tnote\n")
        for a in sorted(archives, key=lambda x: x["line"]):
            fh.write("\t".join(map(str, [a["line"], a["word"], a["batch"], a["missingFields"],
                                         a["tried"], a["next"], a["policy"], a["note"]])) + "\n")

    new_sha = hashlib.sha256(SRC.read_bytes()).hexdigest()
    print(f"\nAPPLY：主表改 {changed} 行；行数 {len(out)}；台账销账 {len(retired_add)}；"
          f"归档 {len(archives)}；新 sha256 {new_sha[:16]}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
