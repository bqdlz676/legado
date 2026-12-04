#!/usr/bin/env python3
# -*- coding: utf-8 -*-
# 同名同题歧义回源消歧 · 干跑解析器（不写台账；产物只落 scratch）。
# 三轮回扫：轮1 原词逐字；轮2 opencc 简繁归一（t2s）；轮3 后半句。
# 命中正文行 → 向上取最近 `## ` 头行 → 头行 `题 · 作者` 拆出作者。
# 采信口径：命中头行作者唯一且非空 → unique；≥2 作者 → multiHit；三轮无命中 → exhausted。
import os, re, json, csv
import opencc

REPO = "/home/user/Doubao/chats/38454122521460994/legado"
LEDGER = os.path.join(REPO, "app/src/main/assets/_unresolved/poetry.tsv")
BOOKS = os.path.join(REPO, "app/src/main/assets/books")

PUNCT = "，。、；：？！「」『』（）《》〈〉·…—～.,;:!?()[]{}\"'’‘“”~-—· "
MASK = "□▢▣▤▥▦▧▨▩�"
MIN_PROBE = 1  # 占位符剥净后无实字才判无命中；1–2 字短探针走整行精确相等，不做子串扩散

def norm_punct(s: str) -> str:
    return "".join(ch for ch in s if ch not in PUNCT and ch not in MASK and not ch.isspace())

def match(probe: str, line_n: str, line_raw: str, raw: bool) -> bool:
    """短探针（1–2 字）整行精确相等；长探针子串包含。防单字子串全库扩散。"""
    if not probe:
        return False
    if len(probe) <= 2:
        return line_n == probe
    return (probe in line_raw) if raw else (probe in line_n)

def load_book(book):
    with open(os.path.join(BOOKS, book), encoding="utf-8", errors="ignore") as f:
        return f.read().splitlines()

def header_above(lines, idx):
    i = idx
    while i >= 0:
        if lines[i].startswith("## "):
            return i + 1, lines[i][3:].strip()
        i -= 1
    return None, ""

def split_author(header: str):
    # 调名本身可能含「·」（如 十二时·忆少年），作者取最后一个 · 之后
    if "·" in header:
        title, author = header.rsplit("·", 1)
        return title.strip(), author.strip()
    return header.strip(), ""

def main():
    rows = []
    with open(LEDGER, encoding="utf-8") as f:
        all_rows = list(csv.reader(f, delimiter="\t"))
    for cols in all_rows[2:]:
        if len(cols) < 11:
            continue
        if cols[3] == "同名同题歧义":
            rows.append(cols)
    print("入口同名同题歧义行:", len(rows))

    t2s = opencc.OpenCC("t2s")
    book_cache = {}

    def get_book(book):
        if book not in book_cache:
            lines = load_book(book)
            book_cache[book] = {
                "lines": lines,
                "norm": [norm_punct(x) for x in lines],
                "simp": [t2s.convert(x) for x in lines],
                "simp_norm": [norm_punct(t2s.convert(x)) for x in lines],
            }
        return book_cache[book]

    stats = {"unique": 0, "multiHit": 0, "exhausted": 0}
    out = []

    for cols in rows:
        rid, subject, note = cols[0], cols[2], cols[10]
        m = re.match(r"poetry-(.*):(\d+)-(\d+):同名同题歧义", rid)
        book, start = m.group(1), int(m.group(2))
        fl_raw = note.split("首行：", 1)[1].strip() if "首行：" in note else ""
        fl = fl_raw.rstrip("。\n ").strip()

        probe_raw = "".join(ch for ch in fl if ch not in MASK).strip()
        probe_n = norm_punct(fl)
        clauses = [norm_punct(x) for x in re.split(r"[，。、；：？！]", fl) if norm_punct(x)]
        if clauses:
            half = clauses[-1]
            if half == probe_n and len(probe_n) >= MIN_PROBE:
                half = probe_n[len(probe_n) // 2:]
        else:
            half = probe_n[len(probe_n) // 2:]

        bookd = get_book(book)
        lines, norm_lines, simp_norm = bookd["lines"], bookd["norm"], bookd["simp_norm"]

        hits = []  # (line_idx, source_kind)
        round_used = 0

        # 轮1 原词逐字（整句，保留标点；去占位符与首尾空）
        if probe_n and probe_raw:
            hits = [(i, "raw") for i, ln in enumerate(lines)
                    if match(probe_raw, norm_lines[i], ln, raw=True)]
        round_used = 1 if hits else 0

        # 轮2 opencc 简繁归一（去标点字串比对）
        if not hits and probe_n:
            q_s = t2s.convert(probe_n)
            hits = [(i, "simp") for i, ln in enumerate(simp_norm)
                    if match(q_s, simp_norm[i], lines[i], raw=False)]
            round_used = 2 if hits else 0

        # 轮3 后半句（先原字后简繁归一）
        if not hits and half:
            hits = [(i, "half-raw") for i, ln in enumerate(norm_lines)
                    if match(half, norm_lines[i], lines[i], raw=False)]
            if not hits:
                q_h = t2s.convert(half)
                hits = [(i, "half-simp") for i, ln in enumerate(simp_norm)
                        if match(q_h, simp_norm[i], lines[i], raw=False)]
            round_used = 3 if hits else 0

        verdict, anchor, authors, headers, excerpt = "exhausted", "", [], [], ""
        header_lines, hit_linenos = [], []
        if hits:
            hit_linenos = sorted({i + 1 for i, _k in hits})
            # 就近锚点：距原锚 start 最近的命中行
            pick = min(hits, key=lambda t: abs((t[0] + 1) - start))
            hno, header = header_above(lines, pick[0])
            # 全部命中头行归集
            seen = {}
            for idx, _kind in hits:
                hn, hd = header_above(lines, idx)
                if hd:
                    seen.setdefault(hd, hn)
            authors = sorted({split_author(hd)[1] for hd in seen if split_author(hd)[1]})
            headers = sorted(seen.keys())
            header_lines = sorted(seen.values())
            if hno:
                anchor = f"{book}:{hno}"
                excerpt = header
            elif hit_linenos:
                anchor = f"{book}:{hit_linenos[0]}"
            if len(authors) == 1:
                verdict = "unique"
            elif len(authors) >= 2:
                verdict = "multiHit"
            else:
                # 头行无作者署名（如鼓词）：不能消歧作者，并列留痕
                verdict = "multiHit"

        stats[verdict] += 1
        out.append({"id": rid, "book": book, "anchor_start": start, "first": fl,
                    "first_raw": fl_raw,
                    "verdict": verdict, "anchor": anchor, "authors": authors,
                    "headers": headers[:6], "header_lines": header_lines,
                    "hit_linenos": hit_linenos, "round": round_used, "hits": len(hits),
                    "excerpt": excerpt})

    print("统计:", stats)
    os.makedirs(os.path.join(REPO, "scratch/poetry-sametitle-20261204"), exist_ok=True)
    with open(os.path.join(REPO, "scratch/poetry-sametitle-20261204/dryrun.json"),
              "w", encoding="utf-8") as f:
        json.dump({"stats": stats, "rows": out}, f, ensure_ascii=False, indent=1)

    for v in ("unique", "multiHit", "exhausted"):
        print(f"\n=== {v} 抽样 ===")
        n = 0
        for o in out:
            if o["verdict"] == v:
                print(f"  id={o['id']}")
                print(f"    首行={o['first']}")
                print(f"    锚={o['anchor']} 作者={o['authors']} 轮={o['round']} 命中={o['hits']}")
                print(f"    头行={o['excerpt']}")
                n += 1
                if n >= 5:
                    break

if __name__ == "__main__":
    main()
