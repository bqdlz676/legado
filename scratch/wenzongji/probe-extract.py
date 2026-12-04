#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""探测：从文总集引文行抽候选词条，各阶段计数 + 样证（只读，不写盘）。"""
import json, os, re, sys, collections

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
BOOKS = os.path.join(ROOT, "app", "src", "main", "assets", "books")
MAN = os.path.join(ROOT, "data_scripts", "_cache", "wenzongji-import-20261202.json")
MAIN = os.path.join(ROOT, "app", "src", "main", "assets", "allusion.txt")
PERSON = os.path.join(ROOT, "app", "src", "main", "assets", "person.txt")
PLACES = os.path.join(ROOT, "app", "src", "main", "assets", "map", "ancient", "ancient_places.tsv")

RE_QUOTE = re.compile(r"《([^》]{1,12})》(?:曰|云|言|谓|称|记|传)")
RE_QSEG = re.compile(r"[「『“‘]([^」』”’]{1,40})[」』”’]")
CL_SPLIT = re.compile(r"[，。、；：！？「」『』“”‘’（）()《》\s]")
CJK = re.compile(r"[一-鿿]")

def load_main_terms():
    t = set()
    for ln in open(MAIN, encoding="utf-8"):
        p = ln.rstrip("\n").split("\t")
        if p and p[0].strip():
            t.add(p[0].strip())
    return t

def load_persons():
    s = set()
    for ln in open(PERSON, encoding="utf-8", errors="replace"):
        p = ln.rstrip("\n").split("\t")
        if not p: continue
        s.add(p[0].strip())
        if len(p) > 1 and p[1].strip():
            for a in p[1].split("、"):
                if a.strip(): s.add(a.strip())
    return s

def load_places():
    s = set()
    for ln in open(PLACES, encoding="utf-8", errors="replace"):
        if ln.startswith("#"): continue
        p = ln.rstrip("\n").split("\t")
        if len(p) > 4 and p[4].strip():
            s.add(p[4].strip())
    return s

def clauses_of(seg):
    out = []
    for cl in CL_SPLIT.split(seg):
        cl = cl.strip()
        if 2 <= len(cl) <= 8 and len(CJK.findall(cl)) >= 2:
            out.append(cl)
    return out

def main():
    main_terms = load_main_terms()
    persons = load_persons()
    places = load_places()
    man = json.load(open(MAN, encoding="utf-8"))
    files = [e["file"] for e in man["entries"]]

    stages = collections.Counter()
    reject = collections.Counter()
    cand = {}  # term -> evidence
    samples_ok, samples_rej = [], []

    for fn in files:
        path = os.path.join(BOOKS, fn)
        if not os.path.exists(path): continue
        title = fn[:-4]
        for i, raw in enumerate(open(path, encoding="utf-8", errors="replace").read().splitlines(), 1):
            line = raw.strip()
            if not line: continue
            for m in RE_QUOTE.finditer(line):
                stages["quote_hit"] += 1
                cited = m.group(1).strip()
                after = line[m.end():]
                qm = RE_QSEG.search(after)
                if not qm:
                    reject["无引号原句"] += 1; continue
                seg = qm.group(1).strip()
                if not seg:
                    reject["无原句上下文"] += 1; continue
                cl = seg
                stages["candidate_raw"] += 1
                if not (3 <= len(cl) <= 8):
                    reject["长度越界"] += 1; continue
                if len(CJK.findall(cl)) < 2:
                    reject["汉字不足"] += 1; continue
                if any("\ue000" <= c <= "\uf8ff" for c in cl):
                    reject["含私用乱码"] += 1; continue
                if cl in main_terms:
                    reject["主表已有"] += 1; continue
                if cl in persons:
                    reject["纯人名"] += 1
                    if len(samples_rej) < 10: samples_rej.append(("person", cl, line[:80]))
                    continue
                if cl in places:
                    reject["纯地名"] += 1
                    if len(samples_rej) < 10: samples_rej.append(("place", cl, line[:80]))
                    continue
                if cl in cand:
                    reject["候选内部重复"] += 1; continue
                cand[cl] = dict(book=title, file=fn, line=i, cited=cited,
                                context=line[:120])
                if len(samples_ok) < 25: samples_ok.append((cl, cited, fn, i, line[:80]))

    print("files", len(files))
    print("stages", dict(stages))
    print("reject", dict(reject))
    print("accepted unique", len(cand))
    print("--- samples ok ---")
    for s in samples_ok: print(" ", s)
    print("--- samples rej ---")
    for s in samples_rej: print(" ", s)

if __name__ == "__main__":
    main()
