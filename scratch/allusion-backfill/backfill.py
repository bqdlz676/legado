#!/usr/bin/env python3
# -*- coding: utf-8 -*-
# 典故出处就地回填（dry-run 默认；--apply 才写盘）。
# 纪律：只接受「唯一命中 + 紧邻可解析卷/篇头」的条目；头为 generic 列传/本纪第N 不收；
# 不改词条/拼音/释义；列数 5、行数不变；每条回源锚 = books/<file>:<line>。
import argparse, csv, hashlib, re, sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
A = ROOT / "app/src/main/assets"
B = A / "books"
SRC = A / "allusion.txt"

ALIAS = {"庄子": "庄子集释", "左传": "春秋左传", "诗": "诗经", "论语": "论语集注",
         "老子": "老子道德经王弼注", "楚辞": "楚辞补注", "孟子": "孟子集注",
         "书": "尚书", "易": "周易", "列子": "列子"}
RE_JUAN = re.compile(r"^\s*#{0,2}\s*卷([0-9一二三四五六七八九十百千]+)(上|下|中)?\s+(.+?)\s*$")
# 泛称篇尾：列传第N / 本纪第N / 志第N，无具体篇名，不收。
RE_GENERIC = re.compile(r"^(列传|本纪|志|表|世家)第?[一二三四五六七八九十百千]*$")
NOVEL_BOOKS = {"初刻拍案惊奇", "二刻拍案惊奇"}
COMPENDIUM = {"初学记", "太平御览", "北堂书钞", "艺文类聚", "太平广记"}


def load_catalog():
    t = {}
    for line in (B / "_catalog.tsv").read_text(encoding="utf-8").splitlines()[1:]:
        c = line.split("\t")
        if len(c) >= 6:
            t[c[5]] = c[0]
    return t


def channel_l_entries():
    """类书/政书索引 title 列精确对齐；返回 {term: [row...]}。"""
    out = {}
    for rel, ti in (("lexicon/leishu/entries.tsv", 3), ("lexicon/dianzhang/entries.tsv", 3)):
        with open(A / rel, encoding="utf-8") as f:
            r = csv.reader(f, delimiter="\t")
            next(r)
            for row in r:
                if len(row) > ti:
                    out.setdefault(row[ti].strip(), []).append(row)
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--apply", action="store_true")
    args = ap.parse_args()

    catalog = load_catalog()
    entries_l = channel_l_entries()
    raw = SRC.read_bytes()
    lines = raw.split(b"\n")
    if lines and lines[-1] == b"":
        lines = lines[:-1]

    records = []
    for i, raw_line in enumerate(lines, 1):
        f = raw_line.decode("utf-8").split("\t")
        records.append({"line": i, "fields": f})

    cache = {}
    plan = []  # (line, term, old_src, new_src, conf, anchor)
    rejected = []

    for rec in records:
        f = rec["fields"]
        if len(f) != 5:
            continue
        term, src, conf = f[0].strip(), f[3].strip(), f[4]
        if "·" in src or src in ("", "待考"):
            continue
        target = ALIAS.get(src, src)
        if target not in catalog:
            continue
        fn = catalog[target]
        if fn not in cache:
            ls = (B / fn).read_text(encoding="utf-8", errors="ignore").splitlines()
            hd = [(i, m.group(1), m.group(3).strip())
                  for i, l in enumerate(ls, 1) if (m := RE_JUAN.match(l))]
            cache[fn] = (ls, hd)
        ls, hd = cache[fn]
        hits = [i for i, l in enumerate(ls, 1) if term in l]
        if len(hits) != 1:
            if len(hits) == 0:
                rejected.append((rec["line"], term, src, "仓内文件未检出该词"))
            else:
                rejected.append((rec["line"], term, src, f"多处命中 {len(hits)}，不定卷篇"))
            continue
        h = hits[0]
        hdr = next((x for x in reversed(hd) if x[0] <= h), None)
        # Channel L：索引 title 对齐优先（北堂书钞等头行格式未被文本正则覆盖的情形）。
        l_match = None
        for e in entries_l.get(term, []):
            if e[0] == src:
                l_match = e
                break
        if l_match:
            _, juan, section, title, lline = l_match[:5]
            new_src = f"{src}·{juan}·{section}"
            anchor = f"{fn}:{lline}"
            plan.append((rec["line"], term, src, new_src, "high", anchor))
            continue
        if not hdr or not hdr[2]:
            rejected.append((rec["line"], term, src, "卷/篇头未解析出具体篇名"))
            continue
        juan, pian = "卷" + hdr[1], hdr[2]
        if RE_GENERIC.match(pian):
            rejected.append((rec["line"], term, src, f"篇尾泛称（{pian}），无具体篇名"))
            continue
        if src in NOVEL_BOOKS:
            new_src = f"{src}·{pian}"
        elif src in COMPENDIUM:
            new_src = f"{src}·{juan}·{pian}"
        else:
            new_src = f"{src}·{juan}·{pian}"
        plan.append((rec["line"], term, src, new_src, "high", f"{fn}:{h}"))

    print(f"拟升级 {len(plan)} 条；不收 {len(rejected)} 条")
    for p in plan:
        print("  +", p[0], p[1], "|", p[2], "→", p[3], "|", p[5])
    print("-- 不收样例 --")
    for r in rejected[:20]:
        print("  -", r)

    if not args.apply:
        print("DRY-RUN：未写盘")
        return 0

    # 写前安全闸：行数不变、列数不变；只改第 4 列（source）与第 5 列（confidence）。
    by_line = {p[0]: p for p in plan}
    out = []
    changed = 0
    for rec in records:
        f = rec["fields"]
        if rec["line"] in by_line:
            p = by_line[rec["line"]]
            assert len(f) == 5, f"列数异常 {rec['line']}"
            f[3] = p[3]
            f[4] = p[4]
            changed += 1
        out.append("\t".join(f).encode("utf-8"))
    assert len(out) == len(lines), "行数漂移"
    SRC.write_bytes(b"\n".join(out) + b"\n")
    new_raw = SRC.read_bytes()
    print(f"APPLY：写 {SRC.relative_to(ROOT)}，改 {changed} 行；行数 {len(out)}；"
          f"新 sha256 {hashlib.sha256(new_raw).hexdigest()}")

    # 回源锚审计清单（中间产物，留 scratch 备查）。
    audit = ROOT / "scratch/allusion-backfill/upgrade_anchors.tsv"
    with open(audit, "w", encoding="utf-8") as fh:
        fh.write("# line\tterm\told_source\tnew_source\tconf\tanchor\n")
        for p in plan:
            fh.write("\t".join(map(str, p)) + "\n")
    print(f"锚点清单 {audit.relative_to(ROOT)}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
