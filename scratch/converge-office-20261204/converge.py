#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""职官未解收敛 · 20261204 批次驱动（scratch 工作脚本，不改 data_scripts 判定逻辑）。

口径（调度侧 2026-12-04 增补，优先于原步骤 2–7）：
  1. 先去噪：person 空 → person_empty；person 字面命中 office_name.tsv name/aliases
     → person_is_office。两类写入 _retired.tsv 留痕（reason 标签 + 原 8 列入 note），
     从未解表移除。
  2. 迁转语歧义按 (book,line) 归并：一句一行，候选 action/office 以 `|` 分隔打包；
     act 空占位 UNKNOWN。
  3. 去噪 + 归并后复用 data_scripts/converge-person-office.py 的 Converger 做判定：
     过硬闸者入主表；判不出者留 refinement 子类（写入 sidecar，主表未解账 col7 保持
     五类裸值——verify-person-office.py 冻结 8 列与 reason 枚举，脚本不许改）。
  4. 其余四类按原候选行留存。
只读输入：books/、people/ 主表与名册/官名表、未解账。写出口径同 build 模块常量。
"""
from __future__ import annotations

import collections
import datetime
import hashlib
import importlib.util
import json
import os
import sys
from collections import OrderedDict

HERE = os.path.dirname(os.path.abspath(__file__))
REPO = os.path.dirname(os.path.dirname(HERE))
sys.path.insert(0, os.path.join(REPO, "data_scripts"))

_spec = importlib.util.spec_from_file_location(
    "converge_person_office", os.path.join(REPO, "data_scripts", "converge-person-office.py"))
cv = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(cv)
b = cv.b  # build-person-office.py 模块（converge 内部已按连字符文件名加载）

ASSETS = b.ASSETS
PEOPLE = b.PEOPLE
UNRES = b.OUT_UNRES
MAIN = b.OUT_MAIN
HOLDERS = b.OUT_HOLDERS
INDEX = b.OUT_INDEX
OFFICE_NAME = b.OUT_OFFICE_NAME
RETIRED = os.path.join(ASSETS, "_unresolved", "_retired.tsv")
SUBSID = os.path.join(ASSETS, "_unresolved", "_person_office_subreason.tsv")
STATE = os.path.join(ASSETS, "_unresolved", "_person_office_converge_state.json")

TS = datetime.datetime.now(datetime.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")


def sha256_text(text: str) -> str:
    return hashlib.sha256(text.encode("utf-8")).hexdigest()


def load_office_names() -> set[str]:
    """去噪口径：office_name.tsv 的 name + aliases（与调度侧实测 26,667 对齐）。"""
    s: set[str] = set()
    if not os.path.exists(OFFICE_NAME):
        return s
    with open(OFFICE_NAME, encoding="utf-8", errors="ignore") as f:
        f.readline()
        for ln in f:
            if ln.startswith("#") or not ln.strip():
                continue
            p = ln.rstrip("\n").split("\t")
            if p and p[0].strip():
                s.add(p[0].strip())
            if len(p) > 1:
                for a in p[1].split("、"):
                    if a.strip():
                        s.add(a.strip())
    return s


def load_unres() -> list[dict]:
    rows: list[dict] = []
    with open(UNRES, encoding="utf-8", errors="ignore") as f:
        f.readline()
        for ln in f:
            if not ln.strip() or ln.startswith("#"):
                continue
            p = ln.rstrip("\n").split("\t")
            if len(p) < 8:
                p += [""] * (8 - len(p))
            rows.append({
                "person": p[0].strip(), "office": p[1].strip(), "act": p[2].strip(),
                "year": p[3].strip(), "book": p[4].strip(), "line": int(p[5]),
                "reason": p[6].strip(), "excerpt": p[7].strip()})
    return rows


def clean_cell(v: str) -> str:
    return b._cf(v)


def main() -> int:
    office_names = load_office_names()
    raw = load_unres()
    pre_total = len(raw)

    # ---- 1. 去噪分流 ----
    noise_empty: list[dict] = []
    noise_office: list[dict] = []
    clean: list[dict] = []
    for r in raw:
        if not r["person"]:
            noise_empty.append(r)
        elif r["person"] in office_names:
            noise_office.append(r)
        else:
            clean.append(r)

    # 去噪前按句爆炸点统计（全量原始候选）
    pre_by_key = collections.defaultdict(list)
    for r in raw:
        pre_by_key[(r["book"], r["line"])].append(r)
    clean_by_key = collections.defaultdict(list)
    for r in clean:
        clean_by_key[(r["book"], r["line"])].append(r)

    # ---- 2. 收敛判定（复用 Converger，不改其逻辑）----
    conv = cv.Converger()

    # 与 verify-person-office.py 同口径的名册闸门：人名面须在名册键或归属本名集合内。
    # 注意：verify 走 b.load_person()（不含 l1 桥接面），不能用 conv.person_surf（含桥接），
    # 否则会把二筛放开的非名册人名放进主表。引擎 len≥3 逃生口放入者回落留存，禁编造落库。
    _vp = b.load_person()
    roster_owners = set(_vp.values()) | set(_vp.keys())

    # 内存护栏：底本 1.09GB / 1009 部，单机 3.9GB 撑不起全量缓存；LRU 只留最近 N 部，
    # 逐出时连带清掉该书的行级分析缓存（不改引擎源码，仅在驱动侧限界）。
    class BoundedBooks(cv.BookLines):
        def __init__(self, cap: int = 20) -> None:
            super().__init__()
            self._cache = OrderedDict()
            self._cap = cap
            self.conv = conv

        def get(self, book: str):
            if book in self._cache:
                self._cache.move_to_end(book)
                return self._cache[book]
            lines = super().get(book)
            self._cache[book] = lines
            self._cache.move_to_end(book)
            while len(self._cache) > self._cap:
                evict, _ = self._cache.popitem(last=False)
                for k in [k for k in self.conv.line_analysis if k[0] == evict]:
                    del self.conv.line_analysis[k]
            return lines

    conv.books = BoundedBooks(20)
    existing, _entries, offices = cv.load_existing()
    seen_keys = {cv._main_key(r) for r in existing}
    new_main: list[dict] = []
    retained: list[dict] = []
    n_converged = 0
    dup_skip = 0

    for row in clean:
        rec, sub = conv.converge_row(row)
        if rec is not None:
            if rec["person"] not in roster_owners:
                retained.append({**row, "sub": "人名未对上注册表"})
                continue
            key = cv._main_key(rec)
            if key in seen_keys:
                dup_skip += 1
                continue
            seen_keys.add(key)
            new_main.append(rec)
            n_converged += 1
        else:
            retained.append({**row, "sub": sub})

    # 守恒：clean == 已落表（新入表 + 与既有主表重复已在表）+ 留存（去噪行不计入）
    resolved = n_converged + dup_skip
    assert resolved + len(retained) == len(clean), \
        "守恒失败：已落表 %d（新 %d / 重复 %d）+ 留存 %d ≠ 去噪后 %d" % (
            resolved, n_converged, dup_skip, len(retained), len(clean))

    # ---- 3. 主表 / 聚合 / 索引装配（与 cv.run 同序同口径）----
    merged = existing + new_main
    merged.sort(key=lambda r: (r["book"], r["line"], r["person"], r["office"], r["act"]))
    holders = b.build_holders(merged)

    def _idx_key(r: dict) -> tuple:
        return (r["book"], r["line"], r["person"], r["office"], r["act"])

    existing_entry_map = {_idx_key(r): r["_entry"] for r in existing if "_entry" in r}
    new_entries = [{
        "book": r["book"], "line": r["line"], "person": r["person"],
        "person_id": r["person_id"], "person_offset": list(r["person_span"]),
        "office": r["office"], "office_offset": list(r["office_span"]),
        "char_offset": r["char_off"], "act": r["act"],
        "year": r["year"] if r["year"] not in (None, "") else "",
    } for r in new_main]
    new_entry_map = {_idx_key(r): e for r, e in zip(new_main, new_entries)}
    index_entries: list[dict] = []
    for r in merged:
        e = existing_entry_map.get(_idx_key(r)) or new_entry_map.get(_idx_key(r))
        if e is not None:
            index_entries.append(e)
    index = {"schemaVersion": 1, "generator": "build-person-office.py",
             "entryCount": len(index_entries), "entries": index_entries, "offices": offices}

    # ---- 4. 留存未解账装配：迁转语歧义按句归并，其余按行 ----
    AMB = b.R_AMBIG
    amb_groups: dict[tuple[str, int], list[dict]] = collections.defaultdict(list)
    other_rows: list[dict] = []
    for r in retained:
        if r["reason"] == AMB:
            amb_groups[(r["book"], r["line"])].append(r)
        else:
            other_rows.append(r)

    ledger: list[dict] = []
    for (book, line), g in amb_groups.items():
        persons: list[str] = []
        acts: list[str] = []
        pairs: list[str] = []
        year = ""
        excerpt = ""
        for r in g:
            if r["person"] and r["person"] not in persons:
                persons.append(r["person"])
            if r["act"] and r["act"] not in acts:
                acts.append(r["act"])
            act_t = r["act"] or "UNKNOWN"
            off_t = r["office"] or "UNKNOWN"
            pair = "%s:%s" % (act_t, off_t)
            if pair not in pairs:
                pairs.append(pair)
            if not year and r["year"]:
                year = r["year"]
            if not excerpt and r["excerpt"]:
                excerpt = r["excerpt"]
        ledger.append({
            "person": "|".join(persons), "office": "|".join(pairs),
            "act": "|".join(acts) if acts else "UNKNOWN", "year": year,
            "book": book, "line": line, "reason": AMB, "excerpt": excerpt})

    for r in other_rows:
        ledger.append({
            "person": r["person"], "office": r["office"],
            "act": r["act"] or "UNKNOWN", "year": r["year"],
            "book": r["book"], "line": r["line"], "reason": r["reason"],
            "excerpt": r["excerpt"]})

    ledger.sort(key=lambda r: (r["book"], r["line"], r["reason"],
                               r["person"], r["office"], r["excerpt"]))

    # sidecar：逐条候选的 refinement 子类（主未解账不塞 9 列，verify 冻结 8 列）
    sub_lines = ["# book\tline\tperson\toffice\treason\tsubreason\texcerpt"]
    for r in retained:
        sub_lines.append("\t".join([
            clean_cell(r["book"]), str(r["line"]), clean_cell(r["person"]),
            clean_cell(r["office"]), clean_cell(r["reason"]), clean_cell(r["sub"] or ""),
            clean_cell(r["excerpt"])]))
    subsid_text = "\n".join(sub_lines) + "\n"

    # ---- 5. 退役留痕块（追加到既有 _retired.tsv）----
    retired_block_lines: list[str] = []
    seq = 0
    for reason_tag, rows in (("person_empty", noise_empty),
                             ("person_is_office", noise_office)):
        for r in rows:
            seq += 1
            rid = "office-noise-%s-%s:%d-%06d" % (reason_tag, r["book"], r["line"], seq)
            orig = ("person=%s|office=%s|act=%s|year=%s|book=%s|line=%d|reason=%s|excerpt=%s"
                    % (r["person"], r["office"], r["act"], r["year"], r["book"],
                       r["line"], r["reason"], r["excerpt"]))
            note = "reason=%s; orig8=%s" % (reason_tag, orig)
            retired_block_lines.append("\t".join([
                rid, "people", clean_cell(r["person"]),
                "%s:%d" % (r["book"], r["line"]), TS, clean_cell(note)]))
    retired_block_text = "\n".join(retired_block_lines) + ("\n" if retired_block_lines else "")

    # ---- 6. 落盘 ----
    b._write_text(MAIN, b.render_main(merged))
    b._write_text(HOLDERS, b.render_holders(holders))
    b._write_text(INDEX, json.dumps(index, ensure_ascii=False, indent=1) + "\n")
    b._write_text(UNRES, b.render_unres(ledger))
    b._write_text(SUBSID, subsid_text)

    with open(RETIRED, "a", encoding="utf-8", newline="\n") as f:
        f.write(retired_block_text)

    # 爆炸点 Top10（去噪前候选 / 去噪后候选 / 归并后账内行数）
    explosion = []
    for key in sorted(pre_by_key, key=lambda k: -len(pre_by_key[k]))[:10]:
        pre_n = len(pre_by_key[key])
        clean_n = len(clean_by_key.get(key, []))
        merged_n = 1 if key in amb_groups or any(
            o["book"] == key[0] and o["line"] == key[1] for o in other_rows) else 0
        explosion.append({"book": key[0], "line": key[1], "pre": pre_n,
                          "after_denoise": clean_n, "after_merge": merged_n})

    by_reason_clean = collections.Counter(r["reason"] for r in clean)
    by_reason_retain = collections.Counter(r["reason"] for r in retained)
    by_sub = collections.Counter((r["reason"], r["sub"]) for r in retained)

    stats = {
        "schemaVersion": 1, "generator": "scratch/converge-office-20261204/converge.py",
        "timestamp": TS,
        "preDenoise": pre_total,
        "retiredPersonEmpty": len(noise_empty),
        "retiredPersonIsOffice": len(noise_office),
        "retiredTotal": len(noise_empty) + len(noise_office),
        "cleanAfterDenoise": len(clean),
        "convergedNew": n_converged,
        "dupAlreadyMain": dup_skip,
        "resolvedTotal": resolved,
        "retainedCandidates": len(retained),
        "ledgerRowsAfterMerge": len(ledger),
        "mainRows": len(merged),
        "holderRows": len(holders),
        "indexEntries": len(index_entries),
        "cleanByReason": dict(by_reason_clean),
        "retainedByReason": dict(by_reason_retain),
        "retainedBySubreason": {"%s·%s" % (k[0], k[1]): v for k, v in sorted(by_sub.items())},
        "explosionTop": explosion,
        "retiredBlockSha256": sha256_text(retired_block_text),
    }
    b._write_text(STATE, json.dumps(stats, ensure_ascii=False, indent=1) + "\n")

    print("PRE=%d 退役 empty=%d office=%d 合计=%d 去噪后=%d"
          % (pre_total, len(noise_empty), len(noise_office),
             stats["retiredTotal"], len(clean)))
    print("收敛入表=%d（重复跳过=%d） 留存候选=%d 归并后账行=%d"
          % (n_converged, dup_skip, len(retained), len(ledger)))
    print("主表=%d 聚合=%d 索引=%d" % (len(merged), len(holders), len(index_entries)))
    print("退役块 sha256=%s" % stats["retiredBlockSha256"])
    for k, v in stats["retainedBySubreason"].items():
        print("  · %s：%d" % (k, v))
    print("爆炸点 Top5:")
    for e in explosion[:5]:
        print("  %s:%d 前=%d 去噪后=%d 归并后=%d" % (e["book"], e["line"],
              e["pre"], e["after_denoise"], e["after_merge"]))
    return 0


if __name__ == "__main__":
    sys.exit(main())
