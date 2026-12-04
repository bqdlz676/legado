#!/usr/bin/env python3
# -*- coding: utf-8 -*-
# D 扩容：方志/小说/别集 引文候选抽取；复用 import-legacy-luowen 的同一套清洗/映射/定档。
# dry-run 默认；--apply 才幂等追加进 allusion.txt（既有行逐字节不动，只追加尾行）。
import argparse, importlib.util, json, re, sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
A = ROOT / "app/src/main/assets"
SPEC = importlib.util.spec_from_file_location(
    "il", str(ROOT / "data_scripts" / "import-legacy-luowen.py"))
il = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(il)


def corpus_files():
    """按目录归类：方志=史藏/地理；小说=集藏/小说；别集=四库数字化文本。"""
    groups = {"方志": [], "小说": [], "别集": []}
    for line in (A / "books/_catalog.tsv").read_text(encoding="utf-8").splitlines()[1:]:
        c = line.split("\t")
        if len(c) < 11:
            continue
        src, fn, title = c[9], c[0], c[5]
        if "史藏/地理/" in src:
            groups["方志"].append((fn, title))
        elif "集藏/小说/" in src:
            groups["小说"].append((fn, title))
        elif "四库全书数字化文本" in src:
            groups["别集"].append((fn, title))
    return groups


def extract():
    persons = il.load_person_names()
    places = il.load_place_names()
    _data, _rows, main_terms = il.read_allusion_main()
    candidates: dict[str, dict] = {}
    reject: dict[str, int] = {}
    source_fail = 0

    def bump(reason: str) -> None:
        reject[reason] = reject.get(reason, 0) + 1

    for group, files in corpus_files().items():
        for fn, title in files:
            path = A / "books" / fn
            if not path.exists():
                source_fail += 1
                continue
            lines = path.read_text(encoding="utf-8", errors="replace").splitlines()
            for lineno, raw in enumerate(lines, 1):
                line = raw.strip()
                if not line:
                    continue
                for m in il.RE_QUOTE.finditer(line):
                    cited = m.group(1).strip()
                    qm = il.RE_QSEG.search(line[m.end():])
                    if not qm:
                        bump("无引号原句")
                        continue
                    term, why = il._clean_wenzongji_term(qm.group(1))
                    if term is None:
                        bump(why or "长度或字符越界")
                        continue
                    if term in main_terms:
                        bump("主表已有")
                        continue
                    if term in persons:
                        bump("纯人名")
                        continue
                    if term in places:
                        bump("纯地名")
                        continue
                    if term in candidates:
                        bump("候选内部重复")
                        continue
                    anchor = f"{fn}:{lineno}"
                    if cited in il.META_CITED_TITLES:
                        src = anchor
                    else:
                        src = f"{cited} · {anchor}"
                    gloss = line[:120].replace("\t", " ").replace("\n", " ").strip()
                    candidates[term] = {"term": term, "src": src, "mean": gloss,
                                         "use": "", "group": group}
    return candidates, reject, source_fail


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--apply", action="store_true")
    args = ap.parse_args()
    candidates, reject, source_fail = extract()
    _data, rows, terms = il.read_allusion_main()
    pending = [c for c in candidates.values() if c["term"] not in terms]
    composed = [il.compose_allusion_row(c["term"], c["src"], c["mean"], c["use"])
                for c in pending]
    high = sum(1 for r in composed if r[4] == "high")
    medium = sum(1 for r in composed if r[4] == "medium")
    low = sum(1 for r in composed if r[4] == "low")
    print(f"候选 {len(candidates)} / 主表现有 {len(rows)} / 待追加 {len(composed)}")
    print(f"档 high {high} / medium {medium} / low {low}；回源失败 {source_fail}")
    for reason, n in sorted(reject.items()):
        print(f"  剔除 · {reason}: {n}")
    from collections import Counter
    print("  分组:", Counter(c["group"] for c in pending))
    for c in pending[:15]:
        print("  +", c["term"], "|", c["src"], "|", c["group"])
    dump = ROOT / "scratch/allusion-backfill/expand_candidates.tsv"
    with open(dump, "w", encoding="utf-8") as fh:
        fh.write("# group\tterm\tsrc\tgloss\n")
        for c in pending:
            fh.write(f"{c['group']}\t{c['term']}\t{c['src']}\t{c['mean']}\n")

    if args.apply and composed:
        path = A / "allusion.txt"
        out = path.read_bytes()
        if not out.endswith(b"\n"):
            out += b"\n"
        out += ("\n".join("\t".join(r) for r in composed)).encode("utf-8") + b"\n"
        path.write_bytes(out)
        print(f"APPLY：追加 {len(composed)} 行；既有 {len(rows)} 行字节未动")
    elif not composed:
        print("无需追加（幂等重跑，主表字节不变）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
