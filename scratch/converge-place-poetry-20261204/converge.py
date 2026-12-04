# -*- coding: utf-8 -*-
"""落文 · place / poetry 两域未解台账收敛（20261204，离线、只读判定逻辑）。

为什么有这件
  place 54,400 / poetry 7,633 行台账里混着三类东西：已有裁定纪律的既定结论、
  抽取噪声、本地源表扫尽仍无着落的条目，以及真正带锚点可继续推进的待办。
  本脚本按既定规则把前两类从活动台账退役留痕（不物理删除证据），唯一可离线
  唯一命中的补边界销账，其余压缩为带明确 nextSources 的待办。

纪律边界
  - 纯标准库 + 复用 collect-unresolved.py 的适配器/读写口径；不改 data_scripts 判定逻辑。
  - 退役记录追加/覆盖进 _retired/part-*.tsv（id/reason/原行 note 全留痕）。
  - 不联网、不跑编译；主表不改写，回填条目进销账留痕，待下轮构建入主表。
  - 只动本脚本点名的 place/poetry 源表与 _unresolved 留痕；其余域不碰。

输出
  - 改写点名源表（保留待办行原样；退役行移出）。
  - collect.write_retired 落新退役留痕。
  - scratch/converge-place-poetry-20261204/tally.json 计数证据。
"""
from __future__ import annotations

import importlib.util
import json
import os
import sys
import collections
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent.parent
ASSETS = ROOT / "app" / "src" / "main" / "assets"
SCRIPTS = ROOT / "data_scripts"
STAMP = "2026-12-04T00:00:00Z"

# ---- 复用 collect-unresolved.py 的现成口径（只读导入，不改其代码） ----
spec = importlib.util.spec_from_file_location(
    "collect_unresolved", SCRIPTS / "collect-unresolved.py")
collect = importlib.util.module_from_spec(spec)
spec.loader.exec_module(collect)

R_MULTI = "policy_settled:same_name_multi_candidate"
R_NOISE = "policy_settled:extraction_noise"
R_EXHAUSTED_PLACE = "source_exhausted:no_modern_match_in_local_tables"
R_EXHAUSTED_POETRY = "source_exhausted:no_boundary_in_books"
R_BACKFILL = "resolved:boundary_backfilled"

# ---- place 源表配置：reason 列下标 + 前缀规则 ----
# 规则返回 (处置, reason code, 说明)；处置 = retire / retain。
PLACE_SOURCES = [
    ("map/modern/coord_unresolved.tsv", 4, "coord"),
    ("map/modern/modern_unresolved.tsv", 4, "modern_unit"),
    ("map/modern/cn_adm_unresolved.tsv", 3, "generic"),
    ("map/modern/cn_same_name_unresolved.tsv", 3, "generic"),
    ("map/ancient/ancient_unresolved.tsv", 3, "generic"),
    ("map/ancient/ancient_coords_unresolved.tsv", 4, "generic"),
    ("map/ancient/ancient_alias_unresolved.tsv", 7, "generic"),
    ("map/ancient/terrain_unresolved.tsv", 4, "generic"),
    ("map/ancient/village_unresolved.tsv", 2, "generic"),
]

MULTI_PREFIX = ("同省同名多候选", "三元组多候选")
EXHAUSTED_PREFIX = ("山川无坐标", "无同名今地", "标准名未收录：山川表未收录")
NOISE_PREFIX = ("地名不明", "缺字", "地名残片", "体例不同", "专名噪声",
                "标准名未收录：主体为叙述残片", "别名 token 抽取失败",
                "标准名未收录：句内与标题栈均无主体", "异称与标准名同形",
                "句式未收录：州境")


def classify_place(reason: str) -> tuple[str, str, str]:
    r = (reason or "").strip()
    if r.startswith(MULTI_PREFIX):
        return ("retire", R_MULTI, "多候选按纪律不择优；离线无第二源可消歧，既定结论")
    if r.startswith(EXHAUSTED_PREFIX):
        return ("retire", R_EXHAUSTED_PLACE,
                "本地底表/别名/上级/索引交叉命中仍无今地落位；候选快照为质心占位不可回填")
    if r.startswith(NOISE_PREFIX):
        return ("retire", R_NOISE, "抽取噪声：残片/缺字/注疏叙述/同形异称，不构成可考地名条目")
    return ("retain", "", "带 book:line 锚点的真待办；按下级源表上下文层级回挂继续推进")


# ---- poetry 边界回扫 ----
BOOK_CACHE: dict[str, list[str]] = {}
PHRASE_MISSING = ("（缺词文）", "（缺文）", "缺词文")
VERSE_PUNCT = "。！？，、；：·"


def book_lines(book: str) -> list[str]:
    if book not in BOOK_CACHE:
        p = ASSETS / "books" / book
        with open(p, encoding="utf-8", errors="ignore") as f:
            BOOK_CACHE[book] = f.read().split("\n")
    return BOOK_CACHE[book]


# 原始抽取已判为散文/词条形态的条目：源书里就不是韵文，不存在可辨诗文边界。
PROSE_NOTES = ("超长无标点散文行", "非题集形态且无句读（散文）",
               "顿号枚举罗列（词条形态）", "单行超长（注释散文段落）",
               "首行夹注括号未闭合（词条注释）", "单行无句读长片段（散文）")


def rescan_boundary(book: str, start: int, end: int, note: str) -> dict:
    """回扫原文题名行/作者行/相邻题目标记，判定边界可否定出。

    返回 disposition: backfill / exhausted / retain，detail 带证据。
    """
    if any(p in note for p in PROSE_NOTES):
        return {"disposition": "exhausted",
                "detail": "条目为散文/词条/夹注形态；回扫邻近行无韵文题名归属，源书无诗文边界"}
    L = book_lines(book)

    def g(i: int) -> str:
        return L[i - 1] if 1 <= i <= len(L) else ""

    lo, hi = max(1, start - 6), min(len(L), end + 6)
    heads = [i for i in range(lo, hi + 1) if g(i).startswith("## ")]
    above = [i for i in heads if i <= start]
    below = [i for i in heads if i > end]

    if not above:
        return {"disposition": "exhausted",
                "detail": "回扫 ±6 行无题名行/作者行；题集形态与句读边界均不可辨"}
    h = above[-1]
    nxt = below[0] if below else len(L) + 1
    body = [(i, g(i)) for i in range(h + 1, nxt) if g(i).strip()]
    if not body:
        return {"disposition": "exhausted",
                "detail": f"题名行 {h} 后正文为空；源书该题未载正文"}
    joined = "".join(b[1] for b in body)
    if any(p in joined for p in PHRASE_MISSING):
        return {"disposition": "exhausted",
                "detail": f"题名行 {h} 后正文为缺文占位（缺词文/缺文），源书未载可辨正文"}
    if not any(p in joined for p in VERSE_PUNCT) and len(joined) > 30:
        return {"disposition": "exhausted",
                "detail": f"题名行 {h} 后为无句读长散文（{len(joined)} 字），非韵文边界"}
    return {"disposition": "backfill", "detail":
            f"题名行 {h} 至下一题名行 {nxt - 1} 边界可定；正文 {len(body)} 行",
            "body_end": body[-1][0], "body": [b[1] for b in body]}


def build_retired_note(ledger_row: dict, reason: str, evidence: str,
                       extra: str = "") -> str:
    parts = [f"reason={reason}"]
    if extra:
        parts.append(extra)
    if ledger_row:
        mf = collect.clean(ledger_row.get("missingFields", ""))
        tried = collect.clean(ledger_row.get("triedSources", ""))
        nxt = collect.clean(ledger_row.get("nextSources", ""))
        status = collect.clean(ledger_row.get("status", ""))
        note = collect.clean(ledger_row.get("note", ""))
        if mf:
            parts.append(f"原行: missingFields={mf}")
        if tried:
            parts.append(f"triedSources={tried}")
        if nxt:
            parts.append(f"nextSources={nxt}")
        if status:
            parts.append(f"status={status}")
        if note:
            parts.append(f"note={note}")
    parts.append(f"收敛判定: {evidence}")
    return "; ".join(parts)


def main() -> int:
    registry = collect.load_existing_registry()
    retired = collect.load_retired()

    tally = {
        "place": {"original": len(registry.get("place", {})),
                  "policy_multi": 0, "policy_noise": 0,
                  "exhausted": 0, "backfill": 0, "retain": 0,
                  "by_reason": collections.Counter()},
        "poetry": {"original": len(registry.get("poetry", {})),
                   "policy_multi": 0, "policy_noise": 0,
                   "exhausted": 0, "backfill": 0, "retain": 0,
                   "by_reason": collections.Counter()},
    }

    # 两遍法：先扫全部源表定保留 id 集合；退役计划只有在 id 未被任何保留行占用时
    # 才落留痕——避免同名归并后同一 id 既在活动台账又挂退役标签的双状态。
    retained_ids: dict[str, set[str]] = {"place": set(), "poetry": set()}
    # 退役计划：id -> 记录素材
    plan: dict[str, dict] = {}
    # 每个源表的落盘内容：表头行 + 保留行（已按需改写）
    out_files: dict[str, tuple[str, list[str]]] = {}

    # ---------- place 源表 ----------
    for rel, reason_col, adapter_name in PLACE_SOURCES:
        path = ASSETS / rel
        header, _rows, _skipped = collect.read_source_file(path)
        raw_lines = path.read_text(encoding="utf-8").splitlines()
        kept_lines: list[str] = []
        header_line = ""
        data_idx = 0
        adapter = collect.ADAPTERS.get(adapter_name, collect.ad_generic)
        for line in raw_lines:
            if not line.strip():
                continue
            if line.lstrip().startswith("#"):
                header_line = line
                continue
            cols = line.split("\t")
            if len(cols) < 2:
                continue
            data_idx += 1
            row = adapter(rel, cols, data_idx, "place", header)
            if row is None:
                kept_lines.append(line)
                continue
            reason = cols[reason_col].strip() if reason_col < len(cols) else ""
            disposition, code, evidence = classify_place(reason)
            if disposition == "retain":
                kept_lines.append(line)
                retained_ids["place"].add(row["id"])
                continue
            plan[row["id"]] = {"domain": "place", "rel": rel, "row": row,
                               "code": code, "evidence": evidence, "extra": ""}
        out_files[rel] = (header_line, kept_lines)

    # ---------- poetry 源表 ----------
    rel = "poetry/_unresolved.tsv"
    path = ASSETS / rel
    header, _rows, _ = collect.read_source_file(path)
    raw_lines = path.read_text(encoding="utf-8").splitlines()
    kept_lines: list[str] = []
    header_line = ""
    data_idx = 0
    for line in raw_lines:
        if not line.strip():
            continue
        if line.lstrip().startswith("#"):
            header_line = line
            continue
        cols = line.split("\t")
        if len(cols) < 2:
            continue
        data_idx += 1
        row = collect.ad_poetry(rel, cols, data_idx, "poetry", header)
        if row is None:
            kept_lines.append(line)
            continue
        reason = cols[3].strip() if len(cols) > 3 else ""
        if reason != "正文边界不明":
            kept_lines.append(line)
            retained_ids["poetry"].add(row["id"])
            continue
        book = cols[0].strip()
        try:
            start = int(cols[1].strip())
            end = int(cols[2].strip())
        except ValueError:
            start = end = 0
        note_col = cols[6].strip() if len(cols) > 6 else ""
        res = rescan_boundary(book, start, end, note_col)
        disp = res["disposition"]

        if disp == "backfill":
            extra = f"补边界: {book}:{start}-{res['body_end']}"
            plan[row["id"]] = {"domain": "poetry", "rel": rel, "row": row,
                                "code": R_BACKFILL, "evidence": res["detail"],
                                "extra": extra}
            continue
        if disp == "exhausted":
            plan[row["id"]] = {"domain": "poetry", "rel": rel, "row": row,
                                "code": R_EXHAUSTED_POETRY, "evidence": res["detail"],
                                "extra": ""}
            continue
        # retain：候选归属仍不明；卷次行号范围与回扫证据补进 note 列
        range_hint = f"卷次范围 {book}:{start}-{end}"
        cols[6] = (note_col + f"；{range_hint}；回扫：" + res["detail"]).strip("；")
        kept_lines.append("\t".join(cols))
        retained_ids["poetry"].add(row["id"])
    out_files[rel] = (header_line, kept_lines)

    # ---------- 落盘源表 ----------
    for rel, (header_line, kept_lines) in out_files.items():
        with open(ASSETS / rel, "w", encoding="utf-8", newline="\n") as f:
            if header_line:
                f.write(header_line + "\n")
            for ln in kept_lines:
                f.write(ln + "\n")

    # ---------- 退役留痕：排除仍被保留行占用的 id ----------
    new_retired: dict[str, dict] = {}
    for id_, item in plan.items():
        dom = item["domain"]
        if id_ in retained_ids[dom]:
            continue  # 同名归并后活动台账仍占此 id，不挂退役标签
        ledger_row = registry.get(dom, {}).get(id_)
        note = build_retired_note(ledger_row, item["code"],
                                  item["evidence"], item["extra"])
        retired[id_] = {
            "id": id_, "domain": dom,
            "subject": item["row"]["subject"],
            "retiredFromSource": item["rel"],
            "retiredAtUtc": STAMP, "note": note,
        }
        new_retired[id_] = retired[id_]
        tally[dom]["by_reason"][item["code"]] += 1
        if dom == "place":
            if item["code"] == R_MULTI:
                tally["place"]["policy_multi"] += 1
            elif item["code"] == R_NOISE:
                tally["place"]["policy_noise"] += 1
            else:
                tally["place"]["exhausted"] += 1
        else:
            if item["code"] == R_BACKFILL:
                tally["poetry"]["backfill"] += 1
            else:
                tally["poetry"]["exhausted"] += 1

    tally["place"]["retain"] = len(retained_ids["place"])
    tally["poetry"]["retain"] = len(retained_ids["poetry"])
    collect.write_retired(retired)

    tally["place"]["retired_total"] = (tally["place"]["policy_multi"]
                                       + tally["place"]["policy_noise"]
                                       + tally["place"]["exhausted"])
    tally["poetry"]["retired_total"] = (tally["poetry"]["exhausted"]
                                        + tally["poetry"]["backfill"])
    tally["new_retired_ids"] = len(new_retired)
    tally["place"]["by_reason"] = dict(tally["place"]["by_reason"])
    tally["poetry"]["by_reason"] = dict(tally["poetry"]["by_reason"])

    out = ROOT / "scratch" / "converge-place-poetry-20261204" / "tally.json"
    out.write_text(json.dumps(tally, ensure_ascii=False, indent=2), encoding="utf-8")
    print(json.dumps(tally, ensure_ascii=False, indent=2))
    return 0


if __name__ == "__main__":
    sys.exit(main())
